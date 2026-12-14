# Architecture improvement plan

**Date:** 2026-12-14. **Status: proposal awaiting approval.**
**Source:** EXISTING_APPLICATION_AUDIT.md, Appendix A §A (Agent 2) and Appendix B §B (Agent 5). The lead resolved the conflicts noted in §7.

## 1. Principles

1. **Keep the stack:** Java 17-level source, XML ViewBinding, Material, MVVM, Room, WorkManager, desugared `java.time`.
   - No Kotlin or Compose rewrite. It would discard working, tested code and delay the product vision.
   - Revisit only if new screens become unmanageable after the controller/fragment split.
2. **Pure domain:**
   - All financial logic lives in `domain/` as plain Java with no Android imports, so it can be JVM-tested.
   - `MainActivity` and `ScenarioScreen` currently compute totals. That logic moves out.
3. **One write path:** every mutation goes through repository use cases inside a Room transaction on the serial executor, and returns field-level errors.
4. **One projection engine:** dashboard, scenarios, daily checklist, budgets and affordability all call the same `ScenarioEngine` and `RecurrenceEngine`, so no two screens disagree.
5. **History is append-only:** archive, void and revise; never rewrite. Cached balances can always be recomputed from history.
6. **Offline by construction:** no network permission. Future sync sits behind the repository.

## 2. Target package structure

```
com.example.financebuddy
├─ domain/
│  ├─ money/        Money (long minor + currency, exact ops), MoneyParser, Rounding
│  ├─ time/         Clock (injected), DateRange, Windows (month/ISO week/next-7/year/next-12)
│  ├─ recurrence/   RecurrenceEngine, RecurringSpec (anchor-based)
│  ├─ scenario/     ScenarioEngine, ScenarioSpec, ItemSpec, Delta (sealed-style), WhatIfResult, Comparison, ProposedBudget
│  ├─ cashflow/     ProjectionService, CashFlowTimeline, AffordabilityService
│  ├─ debt/         AmortisationEngine (REDUCING/FLAT/FIXED_FEE), PayoffPlanner
│  └─ (existing)    FinanceMath, BudgetCalculations, FinancialAnalytics, DailyReconciliation, ScenarioCalculations*
├─ data/
│  ├─ entity/       Room entities (+ v4 entities)
│  ├─ dao/          FinanceDao, ScenarioDao, DailyScenarioDao (+ AccountDao, IncomeSourceDao, DebtScheduleDao)
│  ├─ usecase/      LedgerWriter, BudgetWriter, ScenarioWriter, DebtWriter, GoalWriter (the only write path)
│  ├─ mapper/       Entity ↔ domain spec mappers
│  ├─ backup/       FinanceBackup (format 4), BackupCodec with defaults
│  └─ export/       ReportExporter (CSV/PDF), out of the Activity
├─ platform/        ScheduledFinanceWorker, ReminderWorker, AppLockController, Notifications
└─ ui/
   ├─ common/       ViewFactory/FormFactory (extracted from MainActivity), MoneyInput, DatePickerField
   ├─ home/ budgets/ activity/ goals/ more/ debts/ schedules/   (controller → Fragment)
   ├─ scenario/     ScenarioListFragment, ScenarioDetailFragment, WhatIfSheet, CompareFragment, ProposeBudgetFragment
   └─ daily/        DailyChecklistFragment, ReconciliationFragment
```

`*` `ScenarioCalculations` stays as a thin adapter over the new `ScenarioEngine` until its 14 tests are ported. Then it is deprecated.

## 3. Shared contracts

These are agreed before parallel work starts. The full code sketch is in Audit Appendix A §A12.

```java
public interface Clock { LocalDate today(); long nowMillis(); }

public interface RecurrenceEngine {
    List<LocalDate> dueDates(RecurringSpec spec, LocalDate through, int cap);
    LocalDate next(RecurringSpec spec, LocalDate after);          // anchor-based, never chained
}

public interface ScenarioEngine {
    Projection project(ScenarioSpec spec, Case c, DateRange range);
    ScenarioSpec apply(ScenarioSpec base, List<Delta> deltas);     // pure, base untouched
    WhatIfResult whatIf(ScenarioSpec base, List<Delta> deltas, DateRange range);
    Comparison compare(List<ScenarioSpec> specs, Case c, DateRange range);  // same currency only
    ProposedBudget toProposedBudget(ScenarioSpec spec, Case c, DateRange range, long plannedIncomeMinor);
}

public interface ProjectionService {                               // dashboard + cash flow
    CashFlowTimeline timeline(ScenarioSpec spec, Case c, long openingMinor, LocalDate asOf, int months);
    MonthEndForecast forecast(LedgerSnapshot ledger, List<RecurringSpec> upcoming, LocalDate asOf);
}

public interface AffordabilityService {
    AffordabilityVerdict check(Purchase p, FinancialPosition pos, Case c);   // YES | YES_BUT | NOT_YET + terms
}

public interface AmortisationEngine {
    List<Installment> schedule(LoanTerms terms);                   // Σ principal == P, final balance 0
}

public final class Result<T> { T value; List<FieldError> errors; }  // returned by every use case
```

**Value types:**
- Immutable final fields.
- Money is `long` minor units plus an ISO currency.
- Rates are basis points as `int`.
- Dates are `LocalDate`.
- Intermediates are BigDecimal with `MathContext.DECIMAL128`.
- Rounding:
  - Interest: `HALF_UP`.
  - Level installments: `UP`.
  - Allocations: largest remainder.
- `float` and `double` are prohibited (enforced by a lint/grep check in CI).

## 4. State management

**Today:** `FinanceViewModel` merges 10 full-table LiveData sources into one shared mutable state, and the Activity computes on the main thread.

**Target:**
1. One ViewModel per screen (or per tab slice). Each exposes `LiveData<XxxUiState>`, which is immutable.
2. A `MediatorLiveData` collects sources, debounces, and computes the UI state on the repository executor. It then posts one consistent snapshot. This also removes the intermediate visual states noted in TESTING_REPORT.
3. DAO queries become filtered: `WHERE currency = ? AND date BETWEEN ? AND ?`, plus a `(currency, date)` index in v4, instead of loading full tables.
4. The what-if sheet holds its deltas in the ViewModel (survives rotation) and never persists them until Save or Apply.

## 5. UI layer migration (incremental, no rewrite)

| Step | Change | Safety net |
|---|---|---|
| U1 | Extract `ui/common` view/form helpers from `MainActivity.java:305-328`; ScenarioScreen and DailyTrackerScreen reuse them | Existing Espresso smoke test + manual pass |
| U2 | Extract one controller class per tab (same views, moved code) | Smoke test per tab |
| U3 | Move export/PDF to `data/export/ReportExporter`; backup IO to a ViewModel; remove report text from saved state | Unit tests for CSV escaping |
| U4 | `AppLockController` (ProcessLifecycleOwner, grace period, `FLAG_SECURE`) | Manual + flag assertion test |
| U5 | Controllers → Fragments with the Navigation component (back stack, dialog retention); forms become full screens or DialogFragments | Rotation tests |
| U6 | New Scenario Planner fragments (spec §10) | Espresso + AccessibilityChecks |

## 6. Data layer

### 6.1 Schema v4

v4 is additive and history-preserving. Full SQL is in Audit Appendix B §B.5. It adds:
- `accounts` (wallets).
- `transfers` and `mobile_money_fee_bands`.
- `income_sources`.
- Recurrence `anchorDate`.
- `categoryNameSnapshot` and a void status.
- `audit_log`.
- `budget_periods` and `budget_period_category_plans`.
- Scenario `kind`, `baseScenarioId`, income range and `itemKey`, plus `scenario_deltas` and the budget's source-scenario link.
- Debt terms, `debt_schedule_entries`, `debt_charges`, and payment principal/interest/fee split.

**Migration rules:**
- One `Migration(3,4)`.
- Only nullable or defaulted ADD COLUMN; new tables use exactly the SQL that Room generates.
- Backfill in SQL:
  - One cash account per currency; MoMo/Bank accounts from `paymentMethod`.
  - Category name snapshots.
  - Old payments marked as principal.
  - `anchorDate = nextDate`.
  - Budget period plans using HALF_UP rounding identical to Java.
- End with `PRAGMA foreign_key_check`, throwing on any row, so the migration rolls back.
- No table rebuilds in v4.

### 6.2 Same release as v4 (mandatory)

- Backup format 4 with tolerant decode and defaults.
- Category archive instead of delete.
- Void instead of delete for ledger rows.
- DAO payment-history edit/delete removed or audited.
- Balance recompute check.

### 6.3 v5 (later)

- Table rebuilds to change `scenario_actuals.transactionId` CASCADE → RESTRICT, and `scenario_items`/`revisions` CASCADE → RESTRICT.
- Optional SQLCipher encryption at rest (passphrase in Android Keystore).
- Optional unified journal (double-entry) table.

## 7. Conflicts resolved by the lead

| Topic | Positions | Decision | Reason |
|---|---|---|---|
| P0 definition | Agent 2/6: no P0. Agent 5: five P0s | Use the brief's definition (integrity + security = P0) | The brief is explicit |
| Recurrence anchor before v4? | Fix in code vs wait for the schema | **Interim code fix in Phase 0.** `RecurringTransaction` has no start-date column. Derive the anchor day from the **earliest posted occurrence** (its `clientReference` is `recurring:<id>:<date>`), falling back to `nextDate` when nothing has been posted. This recovers the true day even for schedules that have already drifted. Add a persistent `anchorDate` in v4 | The drift writes wrong ledger dates today |
| Kotlin/Compose | Not proposed by any agent | Stay on Java/XML | Brief: follow the established stack unless justified |
| Schema numbering (2026-12-14) | Anchor column now (v4) vs wait | **Product owner chose v4 now.** The Phase 2 additive schema becomes v5 (rebuilds v6) | An interim code fix could undo user schedule edits |
| Custom scenario | A 4th amount column vs a variant | Variant with overriding deltas | Keeps item entry fast; reuses the what-if engine |
| Double-entry journal | Agent 5 proposes it as optional | Defer to v5 / P3 | Large change; not needed for the P1 features |
| Encryption at rest | P0 vs later | P3 (R3.3); `FLAG_SECURE` and the lock fixes are P0 | The OS sandbox already protects files; visual leakage is the immediate risk |

## 8. Security and privacy plan

| Item | Phase |
|---|---|
| `FLAG_SECURE` while the lock is enabled; hide dialogs; grace period | 0 |
| Remove the `INTERNET` permission and bundle the splash image; update Play Data-safety to "no data collected/shared" | 0 |
| Keep `allowBackup` exclusions; never log amounts | 0 |
| Warn that exported CSV/PDF/JSON is unencrypted (already done); optional password-protected backup (AES-GCM with a PBKDF2 key) | P3 |
| BiometricPrompt with device-credential fallback | P2 |
| SQLCipher | P3 |

## 9. Quality gates (every phase)

1. `:app:testDebugUnitTest` is green, and new domain code has tests first.
2. `:app:connectedDebugAndroidTest` is green on a device or emulator, using the test DB seam (no real data touched).
3. `MigrationTestHelper` passes for every version path when the schema changes.
4. The grep gate finds no `float`/`double` in `domain/` or `data/`.
5. Manual device checklist (Audit Appendix A §C6) for UI phases.

# Existing application audit

**Date:** 2026-12-14
**Authors:**
- Agent 2 (Architecture), Agent 3 (UI/UX) and Agent 6 (QA): Appendix A.
- Agent 4 (Financial logic) and Agent 5 (Database): Appendix B.
- Lead: build and test execution, spot-checks of the key claims, and priority rulings.

**Scope:** every source file under `app/src`, the Room schemas v1–v3, the existing docs and the tests.

**Evidence markers:** `[V]` means verified in code (with `file:line`). `[D]` means claimed only in the docs. Paths are relative to `app/src/main/java/com/example/financebuddy/` unless stated.

## 1. Verified execution evidence (lead, 2026-12-14)

This section replaces the "not built / not executed" status in the root `TESTING_REPORT.md`, which is dated 2026-11-03.

| Check | Command | Result |
|---|---|---|
| Debug build | `gradlew :app:assembleDebug` (JBR from Android Studio) | **Pass.** `app-debug.apk` built (8.4 MB) |
| JVM unit tests | `:app:testDebugUnitTest` | **49 / 49 pass**: FinanceMath 9, BudgetCalculations 5, FinancialAnalytics 5, ScenarioCalculations 14, DailyReconciliation 16 |
| Instrumentation APK | `:app:assembleDebugAndroidTest` | **Pass** |
| Instrumented tests | `:app:connectedDebugAndroidTest` on a Pixel 3a, Android 12 | **33 / 34 pass**: FinanceDatabaseTest 10/10, RecurrenceDatabaseTest 5/5, ScenarioRepositoryTest 7/7, DailyScenarioRepositoryTest 11/11. **NavigationSmokeTest 0/1** fails with `NoActivityResumedException`. The phone was dozing with the keyguard showing, so this is probably an environment failure, not a code defect. Re-run with the screen unlocked to confirm. |
| Migration SQL | `python -I -B tools/verify_scenario_schema.py` (Agent 5) | **Pass** for 1→2, 2→3 and 1→3. In-memory SQLite only, not Room's `MigrationTestHelper`. |

Note: `NavigationSmokeTest` launches `MainActivity` against the **real app database** and enqueues real WorkManager jobs. Run it only on a device with no personal data, or give it a test database seam (Audit A, C3).

## 2. Executive summary

FinanceBuddy is further along than a "basic expense tracker":
- It already has independent budgets, a ledger, debts, goals and recurring entries.
- It has a best/realistic/worst Scenario Planner with revision snapshots and actual-vs-estimate links.
- It has a daily checklist with reconciliation, CSV/PDF/JSON export and backup, and an optional device-credential lock.
- Money handling is sound: there is no `float`/`double` anywhere, arithmetic is checked `long` minor units with BigDecimal at explicit scale, and currencies are never mixed.
- Repository mutations are transactional and idempotent.

The weaknesses fall into four groups:
1. **Recurrence and history-integrity defects.** These are the P0s below.
2. **Calendar logic in the scenario projections.** Partial months, ISO-week double counting, and the daily checklist ignoring the schedules.
3. **A 73 KB god `MainActivity`.** It holds 8 screens built in code, bypasses repository validation for most create and edit flows, and computes on the main thread. Scenario and Daily screens are stacks of dialogs with no back stack and no rotation safety.
4. **The what-if layer is missing.** There is no what-if, no variant of a base plan, no cash-flow timeline, no affordability check and no income ranges. That is the heart of the product vision.

## 3. Consolidated status

| Area | Works | Partially works | Missing | Poorly implemented | Refactor | Keep unchanged |
|---|---|---|---|---|---|---|
| Money and currency | Minor units, BigDecimal parsing, overflow checks, currency isolation | — | `Money` value type | — | — | **Keep** all parsing and arithmetic rules |
| Budgets | Independent budgets, fixed/% categories, archive, duplicate, utilisation | Periods are one-off date ranges | Rolling budget periods, scenario link | Validation lives in MainActivity lambdas, not the repository | Move into `LedgerWriter` use cases | Archive-not-delete semantics |
| Transactions | Income/expense CRUD, filters, search, atomic income split | Payment method is text | Accounts/wallets, transfers, MoMo fees | 5 taps + typing; dates typed as YYYY-MM-DD; hard deletes | Quick-entry sheet | Idempotent `clientReference` |
| Recurring | Idempotent posting, backlog bound | Reminders | Catch-up preview, "needs attention" state | **Silent disable; monthly drift; poison-pill retry** | `RecurrenceEngine` with anchors | Unique occurrence identities |
| Debts | Atomic repayments, history, snowball/avalanche ordering | Payoff estimates (interest-free) | Interest accrual, amortisation, flat-rate SACCO and fixed-fee MoMo loans | Payment > principal rejected; debt marked COMPLETED while interest is owed | Principal/interest split | Append-only payment history |
| Goals | Contributions/withdrawals, estimates | — | Goal-aware affordability | Edit form can overwrite the balance (lost update) | Edit via a repository transaction | — |
| Dashboard / analytics | Period/currency filters, bars, utilisation | Month-end forecast (linear extrapolation is wrong) | Cash-flow timeline, plan-vs-actual trend | Totals computed on the UI thread; most of `FinancialAnalytics` unused | `ProjectionService` + immutable `DashboardUiState` | — |
| Scenario Planner | B/R/W items, schedules, revisions, actuals, budget conversion | Comparison (mixes currencies, start-month anchored) | What-if, variants, income ranges, loans, timeline, affordability | Weekly double count; partial month vs full income; cap breaks WEEKLY; 5-year limit | `ScenarioEngine` (pure) | Revision snapshots, "never post estimates" |
| Daily tracker | Snapshot isolation, outcomes, corrections, payment linking, reconciliation | — | — | Copies every template item onto every day | Use `occurrences()` per date | Audit history, link rules |
| Backup / export | Validated restore, rollback, formats 1–3 | — | Size guard, defaults for missing fields | Restore needs every field (breaks on any new column); CSV turns negatives into text; report text in saved state | `ReportExporter`, backup format 4 | Validate-before-replace |
| Security | Device-credential lock, OS cloud backup excluded | Lock hides only the root view | `FLAG_SECURE`, grace period, encryption at rest | INTERNET permission only for the splash photo | `AppLockController` | No account, no telemetry |
| Tests | 49 unit + 33 instrumented passing | 1 Espresso smoke test | Migration tests, ViewModel tests, a11y checks, injected `Clock` | Smoke test hits the real DB | — | Existing suites |
| Docs | README, SCENARIO_PLANNER, DAILY_TRACKER | — | — | DATABASE_SCHEMA/ARCHITECTURE say schema v1 (actually v3, 19 tables); TESTING_REPORT says 19 tests (actually 49) | Update after Phase 0 | — |

## 4. Consolidated defect list with lead priority rulings

**The disagreement:**
- Agent 2/6 reported "no P0", using the narrow reading "corrupts committed data in normal use".
- Agent 5 reported five P0s.

**The ruling:** the project's framework defines P0 as "critical bugs, data integrity and security", so we apply it as written:
- A defect that silently writes wrong or missing ledger records, or destroys history, is P0.
- A missing confidentiality control for financial data is P0.

| ID | Pri | Defect | Evidence | Lead check |
|---|---|---|---|---|
| D1 | P0 | Recurring schedule silently disabled when its linked budget ends; salary and rent stop posting with no notice | `data/FinanceRepository.java:50-56` | Verified |
| D2 | P0 | Monthly recurrence drifts (31 Jan → 28 Feb → 28 Mar … forever); reminders too | `FinanceRepository.java:81,94`; `platform/ScheduledFinanceWorker.java` | Verified by agents; the existing test asserts the drift as correct |
| D3 | P0 | Deleting a category nulls `categoryId` on past expenses and schedules with no name snapshot; history is rewritten irreversibly | `MainActivity.java:193` | Verified |
| D4 | P0 | Goal/debt edit forms write stale cached balances outside a transaction; DAO allows editing or deleting payment history without touching balances; nothing reconciles | `MainActivity.java:218,224`; `FinanceDao` | Agent-verified |
| D5 | P0 | No `FLAG_SECURE`: Recents thumbnail and open dialogs show financial data while "locked" | `MainActivity.java:83-84` | Verified (0 occurrences) |
| D6 | P0 (gate) | Backup restore requires every entity field, so adding any column makes all format 1–3 backups unrestorable; export has no size cap but restore rejects >20 MB | `data/FinanceBackup.java:305` | Agent-verified; blocks any v4 schema |
| D7 | P0 (gate) | No `MigrationTestHelper` tests; `room-testing` not a dependency | `app/build.gradle.kts` | Verified; blocks any v4 schema |
| D8 | P1 | Interest never accrues: a real final repayment including interest is rejected, and the debt is marked COMPLETED while interest is still owed | `FinanceRepository.java:206`; `domain/FinanceMath.java:68-73` | Agent-verified; README documents it as a limitation |
| D9 | P1 | Scenario "month" runs from the plan start date to month-end, but income is a full month (overstates remaining money); projections never move from the start month | `ui/ScenarioScreen.java:118-128` | Verified |
| D10 | P1 | 7-day window crosses ISO weeks → WEEKLY items counted twice | `ScenarioScreen.java:124`; `domain/ScenarioCalculations.java:46` | Verified (logic) |
| D11 | P1 | Month-end forecast linearly extrapolates one-off spending (rent on the 1st → −14.5M forecast) | `domain/FinanceMath.java:134-139` | Verified |
| D12 | P1 | Daily checklist copies all template items (monthly rent on a Saturday) | `data/DailyScenarioRepository.java` (session creation) | Agent-verified |
| D13 | P1 | Catch-up posting of up to 366 occurrences per schedule with no preview (after restore or a long absence); one bad row blocks the rest; worker retries forever | `FinanceRepository.java:49`; `ScheduledFinanceWorker.java:48` | Agent-verified |
| D14 | P1 | Report text stored in `onSaveInstanceState` → `TransactionTooLargeException` risk | `MainActivity.java:85` | Agent-verified |
| D15 | P1 | `INTERNET` permission and an Unsplash fetch at every launch without a cached image; contradicts the offline claim | `AndroidManifest.xml:6`; `SplashActivity.java` | Verified |
| D16 | P1 | Most create/edit flows bypass repository validation; workers write outside the serial executor | `MainActivity.java:175-256`; `ScheduledFinanceWorker.java:32-45` | Agent-verified |
| D17 | P2 | Monthly day cap converts WEEKLY/CUSTOM frequencies; 5-year projection limit breaks old scenarios | `ScenarioCalculations.java:31,42` | Agent-verified |
| D18 | P2 | CSV injection guard turns negative numbers into text | `MainActivity.java:259` | Agent-verified |
| D19 | P2 | Scenario actuals accept future dates (the main form rejects them) | `data/ScenarioRepository.java:106-108` | Agent-verified |
| D20 | P2 | TalkBack never reads category amounts; no back navigation; forms lost on rotation; lock re-prompts on every rotation | `MainActivity.java:173,84-85` | Agent-verified |
| D21 | P2 | Snowball lists paid-off debts first; `savingsRate` throws on net withdrawals; budgets created from scenarios show 0 % used because scenario payments carry no budget | `MainActivity.java:222`; `FinanceMath.java:129` | Agent-verified |
| D22 | P2 | `scenario_actuals.transactionId ON DELETE CASCADE` silently deletes the frozen estimate when an expense is deleted | entity `ScenarioActual` | Verified |
| D23 | P3 | Plaintext database and backups (no encryption at rest) | — | Verified; OS sandbox only |

---

# Appendix A: Architecture, UI/UX and QA audit (Agents 2, 3, 6)

> Lead note: where this appendix says "no instrumentation test has ever been executed", that is superseded by §1 above (33/34 passed on 2026-12-14).


Scope: read-only review of `C:/Users/ALVIN/AndroidStudioProjects/FinanceBuddy` on 2026-12-14. No Gradle run, no files changed in the project.
Paths below are relative to `app/src/main/java/com/example/financebuddy/` unless they start with `app/`, `res/` or a doc name.
Tags: **[V]** = Verified-in-code (file:line read). **[D]** = Doc-claim-only (stated in docs, not proven by code or execution).

Important note on line numbers: `MainActivity.java` has 330 physical lines but is 73 KB. Many lines are 1,000 to 4,000 characters long and contain whole methods. A cited line can contain several statements.

---

## 0. Priority summary (P0 / P1 / P2)

I found no P0 defect that corrupts or loses committed financial data in normal use. Repository mutations are transactional and idempotency keys exist. The issues closest to P0 are below.

| # | Sev | Finding | Evidence |
|---|---|---|---|
| 1 | P1 (near-P0, integrity) | **Recurring schedules silently disable themselves when their linked budget ends.** The background worker sets `enabled=false` with no notification. A recurring rent/salary linked to a monthly budget stops posting after month one, and the user is not told. | [V] `data/FinanceRepository.java:51-56` |
| 2 | P1 (integrity) | **Monthly recurrence drifts:** an anchor on the 31st becomes 28 Feb, then 28 Mar, 28 Apr, and so on for ever, because it advances from the previous clamped date. The README calls this "clamping" but it is a permanent drift. | [V] `FinanceRepository.java:90-95`, [D] TESTING_REPORT "Jan31 advances to Feb28 then Mar28" |
| 3 | P1 (integrity/UX) | **A restore or a long app absence backfills up to 366 occurrences per schedule per pass with no preview.** After an old backup is restored, months of recurring transactions are posted automatically on next launch. | [V] `FinanceRepository.java:49`, `MainActivity.java:80-81`, `FinanceBackup.java:222-260` |
| 4 | P1 (security/privacy) | **The app lock does not protect the Recents thumbnail or open dialogs.** There is no `FLAG_SECURE`, and data renders before authentication. The lock hides only the root view (`INVISIBLE`). Dialogs (forms, scenario detail, daily checklist) are separate windows and stay visible. | [V] `MainActivity.java:83-84`, no `FLAG_SECURE` anywhere (grep) |
| 5 | P1 (crash) | **The whole CSV/PDF report text is put in `onSaveInstanceState`.** Large reports can throw `TransactionTooLargeException` when the document picker opens (Activity stops, then saves state). This also writes financial data into the saved-state Bundle. | [V] `MainActivity.java:85` (`exportText`), `:257` |
| 6 | P1 (privacy/claims) | **`INTERNET` permission plus a network fetch from Unsplash on every launch with no cached photo.** This contradicts "offline / no network" positioning and leaks the device IP and launch times to a third-party CDN. | [V] `AndroidManifest.xml:6`, `SplashActivity.java:24,63-81` |
| 7 | P1 (architecture/integrity) | **Budget, category, goal, debt, reminder and schedule CRUD bypass repository validation.** The UI calls `model.repository.dao.insert/update…` directly, and the rules live only in `MainActivity` lambdas, evaluated against a possibly stale UI snapshot. | [V] `MainActivity.java:175,190,195,218,224,246,249,254,256` |
| 8 | P1 (concurrency) | **Workers write outside the serial executor.** `ScheduledFinanceWorker` does read-modify-write on reminders and runs `processRecurring` on a WorkManager thread while UI writes run on `FinanceRepository.executor`. Lost updates are possible, though duplicate postings are prevented by unique `clientReference`. | [V] `platform/ScheduledFinanceWorker.java:32,37-45`; `FinanceRepository.java:16,36` |
| 9 | P1 (QA) | **0 migration tests with `MigrationTestHelper`.** `room-testing` is not a dependency. Migrations 1→2→3 are checked only by a Python script. **No instrumentation test has ever been executed** (TESTING_REPORT). | [V] `app/build.gradle.kts` deps; [D] TESTING_REPORT, SCENARIO_PLANNER |
| 10 | P2 (data quality) | **The CSV injection guard prefixes every value that starts with `-`.** Negative amounts (withdrawals, negative available cash) export as text `'-500`, which breaks spreadsheet arithmetic. | [V] `MainActivity.java:259` |
| 11 | P2 (consistency) | **Scenario "Record actual expense" accepts future dates.** The main expense form rejects them. | [V] `data/ScenarioRepository.java:106-108` vs `MainActivity.java:295` |
| 12 | P2 (UX) | **The daily checklist copies all template items, including weekly, monthly and ONCE items, into every day,** whatever the day's applicability. Daily planned totals are inflated until the user cancels items by hand. | [V] `data/DailyScenarioRepository.java:31-37`; [D] DAILY_TRACKER "Review weekly/monthly items … cancel those that do not apply" |
| 13 | P2 (a11y) | **The category row's `contentDescription` replaces its visible text,** so TalkBack never reads the spent/limit amounts. | [V] `MainActivity.java:173` |
| 14 | P2 (UX) | **Back from Debts, Schedules or Scenario Planner exits the app.** There is no `OnBackPressedCallback`. Every form is a non-retained AlertDialog, so input is lost on rotation. Each rotation also asks for the device credential again, because `unlocked` is not saved. | [V] grep finds no back handling; `MainActivity.java:84-85,321-328` |

---

## A. Architecture (Agent 2)

### A1. Project structure [V]

```
app/src/main/java/com/example/financebuddy/
  MainActivity.java      73 KB  - 8 screens, all forms, export/PDF, backup IO, lock, permissions
  SplashActivity.java     4 KB  - launcher, 2.8 s timer, Unsplash download
  ui/   FinanceViewModel (2.8 KB), ScenarioViewModel (3.6 KB),
        ScenarioScreen (36 KB), DailyTrackerScreen (28 KB)   - "screen" helper classes, not Fragments
  domain/ FinanceMath, BudgetCalculations, FinancialAnalytics, ScenarioCalculations, DailyReconciliation (pure Java)
  data/ FinanceDatabase (v3, 19 entities), FinanceDao, ScenarioDao, DailyScenarioDao,
        FinanceRepository, ScenarioRepository, DailyScenarioRepository, FinanceBackup (26 KB)
  data/entity/ 19 Room entities with public mutable fields
  platform/ AppSecurity, ReminderWorker, ScheduledFinanceWorker
res/layout: activity_main.xml (shell only), activity_splash.xml.  strings.xml has only app_name.
app/schemas/.../1.json, 2.json, 3.json exported.  tools/verify_scenario_schema.py.
```

- Build: AGP 9.2.1, compileSdk 36.1, minSdk 24, targetSdk 36, Java 11 plus desugaring, ViewBinding [V] `app/build.gradle.kts`. Release has `optimization { enable = false }` (no R8/minify) [V].
- Deps: appcompat, material, lifecycle-livedata/viewmodel, room-runtime and compiler, work-runtime 2.9.0, desugar. Tests: junit 4, espresso-core, ext-junit. **No** `room-testing`, `work-testing`, `arch core-testing`, `fragment`, `navigation`, `recyclerview` (it is transitive via material, but unused), `biometric` or `core-splashscreen` [V].
- `docs/strategy` is an empty file [V]. `ARCHITECTURE.md` and `DATABASE_SCHEMA.md` still say "schema version 1". The code is at version 3 (`data/FinanceDatabase.java:8`), so these docs are stale [V].
- Prior Gradle attempts failed (configuration-cache serialization error in `daily-build.log`; missing offline artifacts per TESTING_REPORT) [V for log content]. `domain-test.log` shows only "OK (19 tests)". The claim that all 49 unit tests pass is [D].

### A2. Layering

| Layer | Works | Partially works / problems |
|---|---|---|
| domain | Pure, side-effect-free Java with exact `long` minor units, `Math.*Exact`, and BigDecimal parsing with `RoundingMode.UNNECESSARY` [V `domain/FinanceMath.java:19-23`]. ScenarioCalculations enumerates occurrences from the anchor, so counts are stable across ranges [V `ScenarioCalculations.java:24-53`]. | **Large parts of the tested domain are not used by the UI.** `FinancialAnalytics.summarize`, `FinanceMath.savingsCompletion/progress/available/repay/withdraw/month/savingsRate/categoryInsight`, `BudgetCalculations.summarizePlan` and `FinancialAnalytics.isUnusualExpense` have zero production callers [V grep]. `MainActivity` re-implements sums, `percent`, `ceil`, money formatting and goal completion inline (`MainActivity.java:96-103,217,283-284,299`). So the unit tests prove code that the shipped screens do not run. |
| data | Repository methods for income, expense, debt payment, savings, duplication, recurring, scenarios and daily tracking run in `runInTransaction`, with unique `clientReference` idempotency [V `FinanceRepository.java:105-255`, `entity/LedgerTransaction.java:11`]. Explicit migrations and no destructive fallback [V `FinanceRepository.java:19-20`]. | `FinanceViewModel.repository` and `.dao` are public, and the UI writes straight to the DAO for most entity types (see P1 #7). `ScenarioRepository` and `DailyScenarioRepository` are new instances on every `scenarios()` call (`FinanceRepository.java:37-38`). They are stateless, so this is harmless but confusing. The serial executor is owned by `FinanceRepository`, but the scenario repos depend on the caller to use it (`ScenarioViewModel.java:52`). |
| ui | ViewModels survive rotation and observe Room LiveData. | No real presentation layer. `MainActivity` holds UI state in fields (`screen`, `period`, `currency`, `query`, `customStart`… `MainActivity.java:47-55`) and computes every aggregate on the main thread in `render()`. The "screens" are plain classes that call `removeAllViews()` and rebuild. |
| platform | Workers use `getApplicationContext()` and unique work names [V]. | Workers import `MainActivity` (platform depends on UI), and they bypass the executor. |

### A3. State management [V]

- `FinanceViewModel` is one `MediatorLiveData<State>` fed by **10 full-table LiveData sources** (`ui/FinanceViewModel.java:21-30`). It mutates a **single shared mutable `State` instance** and re-emits the same object. Effects:
  - On cold start `render()` runs up to 10 times, and each pass rebuilds the full view tree.
  - Intermediate, non-transactional states are visible. For example, after a debt repayment the `payments` list can update before `debts`. TESTING_REPORT acknowledges this [D].
  - Every list is loaded whole (all transactions for all time) and filtered in Java on the main thread (`MainActivity.java:97-102,124,133-139,159,273-278`). The category loop is O(categories × transactions). The design does not scale past a few thousand records.
- `ScenarioViewModel` exposes 9 public mutable `List` fields and bumps an `Integer` version on every source (`ui/ScenarioViewModel.java:16-38`). On screen 7, MainActivity re-renders on both `model.state` and `scenarioModel.changes`, so every ledger change triggers a double render (`MainActivity.java:77,79,90`).
- UI-only state (screen, filters, export text) goes into `onSaveInstanceState` (`MainActivity.java:85`), not into `SavedStateHandle`. `unlocked` is not saved. Open dialogs and their inputs are not saved.
- Each re-render rebuilds the Activity search field, so a background emission (for example the worker posting a recurring item) drops keyboard focus mid-typing (`MainActivity.java:88,200`).

### A4. How screens are built and navigation [V]

- All screens are **built in code**: `TextView`, `MaterialCardView`, `MaterialButton`, `Spinner` and `TableLayout` are created in helper methods (`MainActivity.java:307-319`, `ScenarioScreen.java:382-395`, `DailyTrackerScreen.java:249-260`). XML covers only the shell (`res/layout/activity_main.xml`: brand header, ScrollView `content`, FAB, BottomNavigationView) and the splash.
- Bottom nav items are added in code with legacy `android.R.drawable.ic_menu_*` icons (`MainActivity.java:66-70`). No menu resource, no vector icons, and no RecyclerView anywhere, so long lists inflate every row.
- Navigation is a manual `int screen` switch (0 Overview, 1 Budgets, 2 Activity, 3 Goals, 4 More, 5 Debts, 6 Schedules, 7 Scenario Planner) (`MainActivity.java:87-92`). There is no back stack, so Back finishes the Activity. Scenario detail, daily checklist, sessions list, comparison, history and reconciliation are all **stacked AlertDialogs** (`ScenarioScreen.java:80,336,364,392`, `DailyTrackerScreen.java:40,54,242,253`).

### A5. Threading and executors [V]

- `FinanceRepository.executor` is a single-thread executor that is never shut down. That is fine for an app singleton (`FinanceRepository.java:16`).
- UI writes go through `write()`, which runs on the executor, then `runOnUiThread(toast)` (`MainActivity.java:300`). The lambdas capture the Activity, so after rotation the Snackbar is posted to a dead view and the Activity can briefly leak.
- Export and restore IO run on the same serial executor using `getContentResolver()` of the captured Activity (`MainActivity.java:265,268`). A 20 MB restore blocks all other writes while it runs. That is acceptable, but there is no progress UI.
- `ScheduledFinanceWorker.doWork` calls `processRecurring` and `dao.updateReminder` directly on a WorkManager thread (`platform/ScheduledFinanceWorker.java:32,45`). That is a second writer, outside the serial executor. Room/SQLite serialize the statements, but read-modify-write sequences can interleave. Example: the user pauses a schedule using a detached stale copy (`MainActivity.java:246`) that carries an old `nextDate`. Idempotent references prevent duplicates, but the rewind causes re-processing work.
- Main-thread risk: all aggregation in `render()`, PDF line splitting, and `currencies()` (`MainActivity.java:159`) run on the UI thread.

### A6. Error handling [V]

- Forms use exception-as-validation. Lambdas throw `IllegalArgumentException`, and the dialog catches it and shows "Check your entry" (`MainActivity.java:327`). This is simple and works. However, Scenario and Daily forms call `LocalDate.parse` and `Integer.parseInt` directly (`ScenarioScreen.java:207,209,286,299`; `DailyTrackerScreen.java:36,194`). Users then see raw messages such as `Text '2026-13-01' could not be parsed…` or `For input string: ""`.
- `render()` catches only `ArithmeticException` (`MainActivity.java:91`). Any other runtime exception in rendering crashes the app, for example a malformed `customDates` restored from backup, though the scenario screens catch RuntimeException locally.
- Workers turn any RuntimeException into `Result.retry()` (`ReminderWorker.java:48`, `ScheduledFinanceWorker.java:48`). A deterministic failure, such as one bad schedule row (unknown `type` throws at `FinanceRepository.java:80`), retries for ever with backoff. Worse, because the exception escapes the `for` loop, **one bad schedule blocks every later schedule**.
- `processRecurring` never reports why a schedule stopped (P1 #1).

### A7. Validation [V]

- Money: `FinanceMath.parseMoney` rejects excess precision and overflow (`FinanceMath.java:19-23`). It does **not** accept grouping separators ("14,000") or a locale decimal comma. Number keyboards in comma-decimal locales will be rejected with a generic message (`MainActivity.java:297`).
- Dates: free-text `YYYY-MM-DD` everywhere. There is no `MaterialDatePicker`.
- Currency: free-text ISO code on every form (`MainActivity.java:180,207,210,218,224,252`; `ScenarioScreen.java:196`; `DailyTrackerScreen.java:183`, which defaults to a hard-coded "UGX").
- Duplicated rules: budget, category and allocation rules exist only in `MainActivity` (`:186-189,195`), and they are checked against the in-memory snapshot, not inside the write transaction. Income and expense rules exist in both the UI (`:208,210`) and the repository (`FinanceRepository.java:147-193`). Scenario rules are mostly in the repository (`ScenarioRepository.java:25-37`). There is no single validation contract.
- Inconsistency: the main expense form forbids future dates (`MainActivity.java:295`). `ScenarioRepository.recordActual` does not (`:106-108`). Daily payments do check it (`DailyScenarioRepository.java:87`).

### A8. Security

| Area | Status |
|---|---|
| Exported components | Only `SplashActivity` (launcher). `MainActivity` is `exported=false` [V `AndroidManifest.xml:16-27`]. Good. |
| Backup rules | `allowBackup=false`, and both `fullBackupContent` and `dataExtractionRules` exclude database, sharedpref and file [V `res/xml/*.xml`]. Good. |
| Network | `INTERNET` is used only by the splash Unsplash download over HTTPS [V `SplashActivity.java:24,69`]. Cleartext is off by default on targetSdk 36, and there is no network security config. Recommend bundling the image and **removing `INTERNET`** to make "offline" true and verifiable. |
| DB at rest | Plain Room/SQLite in app-private storage, so it relies on Android file-based encryption [V `FinanceRepository.java:19`]. SQLCipher is optional, and it is justified only if the threat model includes rooted or forensic access. |
| Exports | JSON backup (all records), CSV and PDF are written **unencrypted** to a user-chosen SAF location [V `MainActivity.java:239,257,268`]. Recommend an optional passphrase-encrypted backup (AES-GCM, PBKDF2/Argon2 key, format v4). |
| App lock | Uses `KeyguardManager.createConfirmDeviceCredentialIntent` (deprecated API) [V `platform/AppSecurity.java:17-21`]. Gaps [V]: no `FLAG_SECURE`; data renders before auth; dialogs are not hidden; `onStop` clears `unlocked`, so every SAF picker, share sheet or rotation asks again (`MainActivity.java:84`); `unlocked` is not in saved state; no grace timeout. Recommend `BiometricPrompt` with `BIOMETRIC_STRONG | DEVICE_CREDENTIAL`, `FLAG_SECURE` (or `setRecentsScreenshotEnabled(false)` on API 33+), an overlay that hides all windows, and a 30-60 s grace period. |
| Restore | 20 MB cap and thorough referential validation [V `MainActivity.java:265`, `FinanceBackup.java:47-220`], all in one transaction. Good. Reflection-based decode requires every public field to be present (`FinanceBackup.java:305`). **Adding any entity column breaks restore of every older backup with the same formatVersion,** unless the format is bumped and given defaults. |
| CSV | Formula-injection guard exists, but it mangles negatives (P2 #10). Fix: prefix only `= + @ \t \r`, and `-` only when the value is not a valid number. |
| Saved state | `exportText` (full financial report) is stored in the Bundle (`MainActivity.java:85`). Keep it in the ViewModel instead. |
| Notifications | `PendingIntent.FLAG_IMMUTABLE` [V]. Reminder text shows the user's reminder title on the lock screen. Consider `setVisibility(VISIBILITY_PRIVATE)` plus a public version. |

### A9. Dependency choices

Keep: Java, ViewBinding, Material 3, LiveData/ViewModel, Room, WorkManager and desugaring. They fit an offline, low-end-device app, and a rewrite to Kotlin or Compose is not justified for this audit's goals.
Add (justified): `androidx.room:room-testing` (MigrationTestHelper), `androidx.work:work-testing`, `androidx.arch.core:core-testing`, `androidx.test:core`, `androidx.fragment` (or `navigation-fragment`) for retained screens and dialogs, `androidx.biometric`, and `androidx.core:core-splashscreen` (replace the 2.8 s custom splash).
Consider: RecyclerView with `ListAdapter`/DiffUtil for the Activity list and the daily checklist. A small charting approach: either a custom `View`, or MPAndroidChart if bar and donut charts are wanted (adds ~1 MB).

### A10. Scalability and god classes

- `MainActivity` is a god class: 8 screens, ~25 forms, report/CSV/PDF generation, SAF IO, backup/restore orchestration, app lock, permission requests, theme switching and validation, in 73 KB with multi-thousand-character lines (`MainActivity.java:189,208,258`). It cannot be meaningfully reviewed, diffed or unit-tested.
- `ScenarioScreen` (36 KB) and `DailyTrackerScreen` (28 KB) follow the same pattern.
- Full-table observation and in-memory filtering (A3).

### A11. Verdict per concern

| Concern | Works | Partial | Missing | Poorly implemented | Refactor | Keep unchanged |
|---|---|---|---|---|---|---|
| Money and arithmetic | Exact minor units, overflow checks | Two formatters (`MainActivity.money` vs `FinanceMath.formatMoney`) produce different strings | Locale-tolerant parsing | | Single `MoneyFormatter` | `FinanceMath.parseMoney` semantics |
| Persistence | Transactions, FKs, unique refs, migrations 1-3 | Validation split UI/repo | Migration tests, indices on `date`/`currency` | UI writes DAO directly | All writes via repository use cases | Schema and idempotency design |
| Recurrence | Idempotent posting, bounded backlog | Monthly drift, silent disable | Anchor day, catch-up preview, failure surfacing | One bad row blocks all | `RecurrenceEngine` with anchorDay | `clientReference` scheme |
| State | ViewModel survives rotation | Combined LiveData, but mutable and non-atomic | Immutable UI state, SavedStateHandle | Main-thread aggregation | `DashboardState` built off-main | Room as source of truth |
| Navigation | Bottom nav works (re-tapping More returns, because there is no reselect listener) | | Back stack, deep links | Dialog stacks | Fragments or a back-aware screen stack | 5-tab IA (with tweaks) |
| Security | Backup exclusion, non-exported main | App lock | FLAG_SECURE, encrypted export | Re-auth on every onStop | BiometricPrompt-based lock | No-account, local-only model |
| Scenario planner | Engine, revisions, idempotent actuals, budget conversion | Static projection anchored to plan start | Live what-if, deltas, base-scenario preservation | Detail in dialog, "Refresh totals" button | ScenarioEngine and screen | Snapshot and revision model |

### A12. Proposed shared contracts (for future agents)

Keep them small, Java, immutable value objects, unit-testable without Android.

```java
// domain/scenario
public interface ScenarioEngine {
    /** Pure: no Room, no clock; all dates explicit. */
    Projection project(ScenarioSpec spec, EstimateType type, LocalDate from, LocalDate to);
    ScenarioComparison compare(List<ScenarioSpec> specs, DateRange range);          // same-currency columns only
    WhatIfResult whatIf(ScenarioSpec base, List<ScenarioChange> changes, DateRange range); // deltas vs base
    ProposedBudget toProposedBudget(ScenarioSpec spec, EstimateType type, DateRange range, long plannedIncomeMinor);
}
public final class ScenarioSpec { final long id; final String currency; final Schedule schedule;
    final List<ItemSpec> items; final Long plannedIncomeMinor; final Long baseScenarioId; /* immutable */ }
public final class Projection { final String currency; final DateRange range; final int applicableDays;
    final long totalMinor; final Map<String,Long> byCategoryMinor; final Map<Long,Long> byItemMinor; }
public final class WhatIfResult { final Projection base, variant; final long deltaMinor;
    final Map<String,Long> categoryDeltaMinor; final Long incomeRemainingDeltaMinor; }
public enum EstimateType { BEST, REALISTIC, WORST }

// domain/projection (dashboard + reports)
public interface ProjectionService {
    PeriodSummary summarize(LedgerSnapshot ledger, String currency, DateRange range); // wraps FinancialAnalytics
    MonthEndForecast forecast(LedgerSnapshot ledger, String currency, LocalDate asOf, List<RecurringSpec> upcoming);
}
public interface Clock { LocalDate today(); long nowMillis(); } // inject; replaces 36 LocalDate.now() calls

// domain/recurrence
public interface RecurrenceEngine { List<LocalDate> dueDates(RecurringSpec spec, LocalDate through, int cap);
    LocalDate next(RecurringSpec spec, LocalDate after); }   // spec carries anchorDayOfMonth

// data (use cases; the ONLY write path)
public interface LedgerWriter { Result<Long> saveExpense(ExpenseDraft d); Result<Long> saveIncome(IncomeDraft d);
    Result<Long> saveBudget(BudgetDraft d); Result<Long> saveCategory(CategoryDraft d); ... }
public final class Result<T> { final T value; final List<FieldError> errors; } // field-level errors for forms

// ui (immutable state + controllers)
public final class DashboardUiState { final String currency; final DateRange range; final long availableMinor;
    final List<BudgetHealth> budgets; final List<CategoryBar> categories; final List<Insight> insights;
    final List<ActivityRow> recent; final boolean loading; }   // built off-main in ViewModel via Transformations/executor
public interface ScreenController { View create(ViewGroup parent); void bind(Object uiState); void onDestroy(); }
```

MainActivity split (incremental, no rewrite):
1. Extract `FormFactory`/`ViewFactory` (the `text/card/stat/button/spinner/Form` helpers, `MainActivity.java:305-328`) into `ui/common`, shared by ScenarioScreen and DailyTrackerScreen. This also fixes the Button/EditText inconsistency.
2. Extract one controller per tab: `DashboardController`, `BudgetsController`, `ActivityController`, `GoalsController`, `MoreController`, `DebtsController`, `SchedulesController`. Each receives an immutable UI state from a per-screen ViewModel (or a `MainUiState` with per-tab slices). Then migrate each to a Fragment so back stack and dialog retention come free.
3. Move `report()`/`writePdf()` to `data/export/ReportExporter`, and backup IO to `BackupController` in the ViewModel. Keep export text out of the Bundle.
4. Move lock logic into `platform/AppLockController` (a lifecycle observer on `ProcessLifecycleOwner` with a grace period).
5. Replace `FinanceViewModel.State` with a `MediatorLiveData` that recomputes the derived `DashboardUiState` on a background executor and posts an immutable result. Later, switch the DAO to filtered queries (`WHERE currency=? AND date BETWEEN ? AND ?`) plus indices on `(currency, date)`.

What should stay unchanged: minor-unit long arithmetic and parse rules; Room as single source of truth; transactional repository mutations with `clientReference` idempotency; snapshot/revision model for scenarios and daily sessions; backup validation-before-replace; exclusion of OS backup; offline/no-account stance.

---

## B. UI/UX (Agent 3)

### B1. Screens and flows that exist [V]

| Screen | How reached | Content (verified) |
|---|---|---|
| Splash | Launcher | Unsplash photo or coin fallback, tagline, "Let's get started", auto-advance after 2.8 s (`SplashActivity.java:47`). Shown on **every** cold start. |
| Overview (0) | Tab 1 "Overview" | Heading, period and currency spinners, hero "AVAILABLE CASH", income/expense/savings/debt rows, "Where you stand" all-time balances, income-vs-expense bars, budget health cards, spending-by-category bars, text insights, "Upcoming payments" (debt **final deadlines**, not next due dates, `:227`), and the 4 most recent expenses (`MainActivity.java:93-149`) |
| Budgets (1) | Tab 2 | Create button, budget cards with categories and progress, "Manage categories", "Budget options" (edit, duplicate, compare, archive) (`:165-197`) |
| Activity (2) | Tab 3 | Filters, "+ Expense", "+ Income", "Allocate income across budgets", search, and a combined income/expense list. Tap a row to edit or delete (`:199-215`) |
| Goals (3) | Tab 4 | Goal cards with progress, estimated date, contribute/withdraw, details/history dialog (`:217-220`) |
| More (4) | Tab 5 | Debts link, Reports & exports (CSV/PDF for the current Overview filter), Appearance (3 theme buttons), Privacy text, **"Scenario Planner" button (floating outside any card)**, Recurring activity link, reminder and lock switches, Backup/Restore (`:90,229-241`) |
| Debts (5) | More → "Debts & repayment strategies" | Add debt, filters, strategy spinner (custom, snowball, avalanche), debt cards with repay and history (`:222-226`) |
| Schedules (6) | More → "Manage schedules & reminders" | Recurring transactions and reminders with edit, pause and delete (`:242-256`) |
| Scenario Planner (7) | More → "Scenario Planner" | Create, Daily sessions, Reconciliation, Compare, plan cards → "Open spending plan" **dialog** (`ScenarioScreen.java:36-116`) |
| Scenario detail (dialog) | Plan card | Start daily checklist, projections table (day, 7-day, month, rest of year × best/realistic/worst), category table, planned-vs-actual table, edit, add item, "Refresh totals", history, convert to budget, per-item edit / record actual / move up / move down / remove, archive |
| Daily checklist (dialog) | Detail → Start daily checklist, or Sessions list | Summary block, add unplanned, close/reopen, history, per-item outcome buttons (`DailyTrackerScreen.java:68-100`) |
| Reconciliation (dialog) | Planner or Sessions | Form, then report dialog (`DailyTrackerScreen.java:179-243`) |
| Compare scenarios (dialog) | Planner | Month table across all non-archived plans (`ScenarioScreen.java:307-337`) |

FAB: on Budgets, Goals, Debts and Scenario it opens that screen's create form. Elsewhere it opens the generic "Add to your finances" menu (`MainActivity.java:73,272`). Its static `contentDescription` ("Add income, expense, budget…") is wrong on the Scenario screen (`activity_main.xml:10`).

### B2. Transaction entry speed [V]

Fastest expense: FAB(1) → "Expense"(2) → focus Amount(3) and type → focus Description(4) and type → Save(5). That is **5 taps plus 2 typed fields**. From Activity, "+ Expense" saves one tap (4).
Friction:
- The currency text field is pre-filled but always visible.
- Description is **required**, even though a category could serve (`:208`, `required(description)`).
- The date is typed text.
- There is no category-first, amount-first keypad.
- **If the user has not recorded income, every expense triggers an extra "exceeds your plan or recorded funds" confirmation** (`cashBeforeExpense`, `:208,278`). That is 6 taps for expense-only trackers, which in Uganda is a very common use.
- Amount fields have no auto-focus and no keyboard auto-open.

Recommendation: a "Quick expense" bottom sheet with an amount keypad, recent and favourite categories as chips, payment method chips (Cash and Mobile Money first), and date defaulting to today with a chip for "Yesterday". Target 3 taps: FAB → amount → category chip (auto-save) with an "undo" Snackbar. Hide currency unless the user has more than one currency. Show the funds warning inline, not as a blocking dialog.

### B3. Dashboard clarity

Good [V]:
- The label "Recorded income less expenses, savings transfers and debt payments" explains Available Cash honestly.
- All-time balances are labelled.
- Insights are data-driven and phrased without judgement.
- Empty states offer CTAs.

Problems [V]:
- About 10 sections in one long scroll, all text-heavy.
- The hero uses 34sp numbers with 4 stat rows.
- "Upcoming payments" lists debt final deadlines with minimum payment, but ignores recurring schedules and reminders (`:227`), so it is misleading.
- Re-selecting "Custom range" cannot edit the range (`:155`).
- Raw enum strings are shown ("ACTIVE", "MONTHLY", "PAID_AS_PLANNED", "BEST").

### B4. Charts [V]

The only "charts" are `LinearProgressIndicator` bars with text labels: income vs expenses, category share, budget utilisation (`MainActivity.java:314-315`). There is no time series, no week/month/year trend, and no donut. `FinancialAnalytics.Summary` exists but is unused. This is accessible by accident, because the bars have text, but the analytics are weak.

### B5. Accessibility

- Positive [V]: Touch targets of 48dp min on MainActivity buttons, spinners and switches (`:235,237,316,319`). Text sizes set in sp, so they scale. The FAB has a content description. Splash images are `importantForAccessibility="no"`. Scenario forms use `setLabelFor` (`ScenarioScreen.java:398`).
- Defects [V]:
  - The category row `contentDescription` hides the amounts (`MainActivity.java:173`).
  - Progress bars have no `stateDescription`, so TalkBack reads a bare percentage with no label.
  - Clickable cards (`:205-206`) have no action label ("Double-tap to edit or delete").
  - Headings are not marked `accessibilityHeading`, so TalkBack users cannot navigate by heading through the long scroll.
  - Bottom nav uses low-contrast legacy system icons.
  - Scenario and daily tables (`TableLayout` in `HorizontalScrollView`) read cell by cell with no header association.
  - Colour carries meaning (red/green/orange). Text usually also states it ("OVERDUE", "over plan"), which is acceptable.
  - At 200% font size, the `stat()` rows squeeze the label against long amounts. Hero 34sp at 2x will wrap. Device verification is pending [D].
- Contrast (computed from hex) [V values]: light GREEN #167354 on white ≈ 5.9:1, ORANGE #9A5B10 ≈ 5.3:1, RED #BB3535 ≈ 5.6:1. Dark-mode pastels on a dark surface are fine. Splash: #D1E5DD on a photo with a gradient shade depends on the photo.
- No localization: every string is hard-coded English. `strings.xml` has only `app_name` [V]. This blocks Luganda/Swahili and RTL review.

### B6. Dark mode [V]

`values-night/themes.xml` exists (Material3 DayNight). The hard-coded semantic colours are swapped once in `onCreate` from `uiMode` (`MainActivity.java:61`). The theme can be chosen as System, Light or Dark (`:229-230`); the `setDefaultNightMode` call recreates the Activity. Scenario and daily screens use theme defaults. Works. Recommend moving the colours to `res/values[-night]/colors.xml` as theme attributes (`colorIncome`, `colorExpense`, `colorWarning`).

### B7. Responsive layouts and rotation [V]

- One single-column `ScrollView` for every size. No `layout-land`/`sw600dp`. Tables scroll horizontally.
- Rotation:
  - The Activity is recreated, so every open form or dialog is **dismissed and input lost** (non-retained `AlertDialog`).
  - The app lock asks again for the credential (`unlocked` field reset, `:84-85`).
  - Scroll position is partly lost by `removeAllViews`.
- `targetSdk 36` enforces edge-to-edge on Android 15+. The shell uses `fitsSystemWindows="true"` (`activity_main.xml:2`), which needs a device check for gesture-nav and IME overlap of the FAB. Splash handles insets explicitly.

### B8. Consistency [V]

| Aspect | MainActivity | ScenarioScreen / DailyTrackerScreen |
|---|---|---|
| Buttons | `MaterialButton` outlined, 48dp (`:316`) | framework `Button` (`ScenarioScreen.java:387`, `DailyTrackerScreen.java:252`) |
| Inputs | `TextInputLayout` + `TextInputEditText` (`:324`) | caption `TextView` + plain `EditText` (`ScenarioScreen.java:398`) |
| Save label | "Save" | "Review / save" vs "Save / review" |
| Money format | `"UGX 14,000"` via NumberFormat (`:299`) | `NumberFormat.getCurrencyInstance` (could render "USh 14,000" in an en-UG locale) (`FinanceMath.java:25-31`) |
| Containers | Cards | Plain padded LinearLayouts |
| Navigation | Bottom-nav screens | Nested dialogs |

### B9. Comparison with the "Finora" reference

| Finora pattern | FinanceBuddy today | Fit for offline / Uganda? | Recommendation |
|---|---|---|---|
| Green gradient balance card | Hero card, flat, "Available cash" | Yes | Adopt the visual (brand green #167354 gradient) but **keep the honest label and sub-caption**. Show the currency chip in the card. |
| Quick actions Send / Receive / Bills / More | None (FAB menu) | **Send/Receive: no.** They imply moving money (MoMo/bank), which the app cannot do and could mislead users into thinking it is a wallet. | Replace with **"+ Expense", "+ Income", "Plan day" (Scenario/daily checklist), "Bills"** (schedules/reminders). Verbs should be "Record…", not "Send". |
| Recent transactions | Last 4 expenses, as cards | Yes | Use compact rows (icon, description, category, amount, date), include income, and add "See all" → Activity. |
| Analytics tab with Week/Month/Year bar chart and top categories | Progress bars only; period spinner | Yes, high value | Add a segmented control (Week/Month/Year), a bar chart of daily/weekly/monthly spend from `FinancialAnalytics`, and top-5 categories with share bars. Offline-computed. |
| Budget donut and "Money Tip" | Progress bars and text insights | Donut: yes. Tip: yes **if derived from user data** (existing insight rules). Avoid generic "tips" content that needs updates from a server. | Donut of category allocation vs spent; one rotating insight card from existing `insights`. |
| Goals list with progress bars | Already present | Yes | Keep. Add a compact list mode and "Contribute" as an inline button. |
| Investments | Not present | **No** (scope creep; no market data offline; low relevance for the target user) | Omit. Debts deserve this slot. |
| Profile with "Financial Health 92%" | Not present | **Risky.** A single opaque score can mislead, and inventing a methodology conflicts with the app's "no invented values" principle. | Optional "Money check" with **transparent sub-metrics** (savings transfer rate, budget adherence, debt-to-income from recorded data), each explained, and no single headline score unless the formula is documented and tested. |
| 5-tab nav Home / Analytics / Budget / Goals / Profile | Overview / Budgets / Activity / Goals / More | Partly | Proposed: **Home · Activity · Plan (Budgets + Scenario Planner + Daily) · Goals & Debts · More**. Analytics can live in Home (summary) plus a full-screen report reachable from Home. Activity must stay one tap away, because entry speed matters more than analytics. |
| Mobile-money aware | Payment method "Mobile Money" exists (`:207`) | Yes | Make Cash and Mobile Money the first chips. Optionally add an MTN/Airtel tag (text only, no integration). |
| Profile / avatar | None (no account) | Not needed | "More" holds settings, lock, backup and theme. |

### B10. Proposed Scenario Planner UX (text wireframes)

Principles:
- Full screens, not dialogs.
- The **base scenario is immutable once marked "Base"**. All what-ifs are variants with a `baseScenarioId`.
- Deltas are always shown against the base, in the same currency only.
- Nothing posts to the ledger without explicit confirmation (keep the existing rule).

**Entry points**
1. Home quick action **"Plan day"**: opens today's checklist for the pinned scenario, or the planner if there is none.
2. Plan tab → segmented control `[Budgets | Scenarios | Daily]`.
3. Budget card overflow → "Model this budget as a scenario" (prefills items from categories).
4. Reconciliation suggestion → "Adjust estimate" deep-links to the item editor with the average prefilled. The user must still approve.

**S1. Scenario list**
```
┌ Scenarios ───────────────────────────── [+ New] ┐
│ ★ Base: Work month (UGX)         Realistic/mo   │
│   Mon–Fri · 22 days              UGX 1,240,000  │
│   ▸ Variants: "Boda only" (+86,000) "Lifts" (−132,000)
│─────────────────────────────────────────────────│
│   Holiday trip (USD)             USD 640.00     │
│ [Compare selected (2)]   [Show archived]        │
└─────────────────────────────────────────────────┘
```

**S2. Quick create: "day template" in about 60 seconds**
```
┌ New scenario ───────────────────────────────────┐
│ Name [Work day            ]  Currency [UGX ▾]    │
│ Days  (M)(T)(W)(T)(F) ( S)( S)  Days/month [all▾]│
│ Start [ 1 Jan 2027 📅 ]   Expected income [     ] │
│ Start from: (•) Blank ( ) Copy "Work month"      │
│             ( ) My last 30 days of expenses      │
│ ── Items (per occurrence) ──────────────────────│
│ Transport  [Boda to work ] B[5,000] R[7,000] W[10,000] Daily ▾ │
│ Food       [Lunch        ] B[6,000] R[8,000] W[12,000] Daily ▾ │
│ [+ add row]   (Tip: only R is required; B/W default to R)      │
│ ── Live total (realistic) ───────────────────── │
│ Day UGX 15,000 · Week 75,000 · Month 330,000     │
│                             [Cancel] [Save]      │
└─────────────────────────────────────────────────┘
```
Inline repeating rows (not one dialog per item). Number keypad. "Copy from last 30 days" uses the existing recorded-history logic, grouped by description, and requires the user to accept each row.

**S3. Scenario detail with best / realistic / worst editing**
```
┌ Work month ★Base  UGX · from 1 Jan · 22 days ─ ⋮ ┐
│ View [Day | Week | Month | Year]   As of [Today▾] │
│ ┌ Best ──────┬ Realistic ─┬ Worst ─────┐        │
│ │ 264,000    │ 330,000    │ 484,000    │ /month │
│ │ left 536k  │ left 470k  │ left 316k  │        │
│ └────────────┴────────────┴────────────┘        │
│ Items                              B / R / W     │
│ ≡ Boda to work  Daily   5,000 / 7,000 / 10,000 ✎ │
│ ≡ Lunch         Daily   6,000 / 8,000 / 12,000 ✎ │
│ ≡ Rent          Monthly 300k / 300k / 300k     ✎ │
│ (drag ≡ to reorder; swipe to remove with Undo)   │
│ [What-if]  [Start today's checklist]  [Propose budget] │
│ Actuals vs plan ▸   History (12 versions) ▸      │
└─────────────────────────────────────────────────┘
```
The projection is anchored to **"As of today"** by default, not to the plan's start month. The current code always shows the start month (`ScenarioScreen.java:118,124`). Drag to reorder replaces the "Move up/Move down" buttons (`:107-108`).

**S4. Live what-if panel (bottom sheet over S3)**
```
┌ What if…   (changes are NOT saved to Base) ──────┐
│ Lunch realistic   [ 8,000 ]──●────── 5,000       │
│ Boda days/month   [22] → [18]   (lift 4 days)     │
│ + Add one-off     [School fees  250,000  15 Jan] │
│ Remove            [x] Airtime                    │
│ ── Impact (Realistic, month) ─────────────────── │
│ Base 330,000 → Variant 286,000   Δ −44,000 ▼     │
│ Income left 470,000 → 514,000    Δ +44,000 ▲     │
│ By category: Food −54,000 · Transport −28,000 · Fees +250,000 │
│ [Discard]  [Save as variant…]  [Apply to Base…]  │
└─────────────────────────────────────────────────┘
```
Rules:
- Computed with `ScenarioEngine.whatIf` on each change (debounced 150 ms, off the main thread for year ranges).
- Deltas are signed, and the arrow and word ("lower" / "higher") do not rely on colour alone.
- "Apply to Base" asks for confirmation and creates a new revision, so the prior base remains in History. "Save as variant" creates a new plan with `baseScenarioId`.

**S5. Side-by-side comparison**
```
┌ Compare  (UGX only — 1 USD scenario hidden) ─────┐
│ Period [Month ▾]  Type [Realistic ▾]  Δ vs [Base ▾] │
│               Base       Boda only    Lifts       │
│ Total       330,000     416,000      198,000      │
│ Δ vs base       —       +86,000      −132,000     │
│ Transport    154,000    240,000       22,000      │
│ Food         176,000    176,000      176,000      │
│ Days            22          22           22       │
│ Income left 470,000     384,000      602,000      │
│ [Pin column]  [Export CSV]                        │
└─────────────────────────────────────────────────┘
```
The current compare mixes currencies in one table and shows only monthly totals for each plan's own start month (`ScenarioScreen.java:312-334`). The proposal compares one currency and one common date range, with a category breakdown and a Δ row.

**S6. Preserve original / base scenario**
- A "★ Mark as Base" action on the plan. A Base cannot be deleted, only archived. Its edits always produce revisions (already true: `ScenarioRepository.snapshot`).
- Variants reference `baseScenarioId`, and "Reset variant to base" copies the base items.
- History screen: version list with "Restore this version as a new variant" (never overwrite).

**S7. Convert to proposed budget**
```
┌ Propose budget from "Lifts" ─────────────────────┐
│ Type (•)Realistic ( )Best ( )Worst                │
│ Period [1 Feb] → [28 Feb]  (20 applicable days)   │
│ Planned income [ 800,000 ]                        │
│ Category allocations           amount   % income  │
│  Transport                     22,000     2.8%    │
│  Food                         176,000    22.0%    │
│  Savings reserve   [ 100,000 ]                    │
│  Unallocated                  502,000             │
│ ⚠ Category "food" merged with "Food"              │
│ [Back]                     [Create budget (draft)] │
└─────────────────────────────────────────────────┘
```
Rules:
- Show the preview **before** confirmation, with editable savings and debt reserves.
- Merge case-insensitive duplicate categories. Today `createBudget` keys by the exact string (`ScenarioRepository.java:136-139`), while `categoryForm` rejects case-insensitive duplicates (`MainActivity.java:195`).
- Drop zero-amount categories.
- Never create transactions (keep).

**S8. Daily checklist (full screen)**
Pre-filter items by applicability for that date using `ScenarioCalculations.occurrences` for the date. Weekly and monthly items appear only on their first applicable day, with a "Show all template items" toggle. Each row has one-tap chips: `[✓ As planned] [Less] [More] [Free/lift] [Skip]`, and the amount keypad opens only for Less/More. The summary sticks at the top: "Spent 12,000 of 15,000 planned · 2 pending".

---

## C. QA (Agent 6)

### C1. Test inventory [V] (counts from `@Test` occurrences)

| Class | Type | Tests | Covers |
|---|---|---|---|
| `domain/FinanceMathTest` | JVM unit | 9 | Currency precision (0, 2, 3 decimals), available cash, % allocation rounding, progress, repay overpay, debt-free months, savings estimates, leap-year and year-boundary ranges, month-end projection |
| `domain/BudgetCalculationsTest` | JVM unit | 5 | Fixed and % limits, reserves counted once, rounding over-allocation, actual cash with withdrawals, overflow |
| `domain/FinancialAnalyticsTest` | JVM unit | 5 | Inclusive dates and currency isolation, withdrawals, zero baseline, unusual expense median, overflow. **The production UI does not call most of this.** |
| `domain/ScenarioCalculationsTest` | JVM unit | 14 | 22 working days, weekends, custom dates, custom interval anchor, ONCE, weekly/monthly first applicable day, ISO week year boundary, leap year and monthly cap, precision, overflow, invalid inputs |
| `domain/DailyReconciliationTest` | JVM unit | 16 | Pending ≠ savings, skipped/cancelled vs genuine savings, unplanned, OTHER, empty day, average rounding, status validation, overflow |
| **Unit total** | | **49** | Only 19 have log evidence of passing (`domain-test.log`) |
| `data/FinanceDatabaseTest` | Instrumented, Room in-memory | 10 | Atomic repayment, savings, category delete, archive, duplicate debt event, backup round trip and corrupt input, cross-budget category/currency, FK restore rollback, income allocation rollback, reminder schedule restore |
| `data/RecurrenceDatabaseTest` | Instrumented, in-memory | 5 | No duplicates, February crossing, rewind idempotency, archived budget stops posting, 366 backlog bound |
| `data/ScenarioRepositoryTest` | Instrumented, in-memory | 7 | Estimates never post, revisions, idempotent actual, stale estimate, budget conversion, backup, reorder/remove, stale budget confirmation |
| `data/DailyScenarioRepositoryTest` | Instrumented, in-memory | 11 | Snapshot isolation, day edits, zero-cost outcomes, payment corrections, manual linking, duplicates, stale forms, ledger guards, closed-day corrections, backup |
| `ui/NavigationSmokeTest` | Espresso | 1 | Tab navigation and empty budget form validation |
| **Instrumented total** | | **34** | **None executed** [D TESTING_REPORT] |

### C2. Coverage gaps

| Area | Gap |
|---|---|
| ViewModels | 0 tests. `FinanceViewModel` combination and `ScenarioViewModel.write` messaging are untested. There is no `InstantTaskExecutorRule` dependency. |
| MainActivity logic | All dashboard maths (`:96-140`), budget/category validation (`:186-195`), the expense warning rule (`:208`), `cashBeforeExpense`, `report()`/CSV escaping (`:258-259`), PDF pagination (`:270`) and the custom range are untestable without UI, because they are private methods of the Activity. |
| Migrations | No `MigrationTestHelper` tests for 1→2, 2→3 and 1→3 (missing `room-testing`; schemas are not added as androidTest assets). The Python verifier is not a substitute: it does not run Room's `validateMigration` or the Android SQLite version. |
| Backup/restore | Round trips are covered. Not covered: backward-compat restore of v1/v2 files **after a future column addition** (reflection requires all fields, `FinanceBackup.java:305`); a size limit test; the restore-then-recurring-backfill interaction. |
| Recurrence | No anchor test for 31st → 30th → 31st. The existing test asserts the drift as correct behaviour [D TESTING_REPORT]. Not covered: silent disable when the budget ends; reminder advancement in `ScheduledFinanceWorker`; one-bad-row-blocks-all; `work-testing` of the workers. |
| Scenario engine | Good unit coverage. Missing: projection beyond 5 years (throws, `ScenarioCalculations.java:26`), DST/timezone `LocalDate.now()` around midnight, `monthlyDays` combined with WEEKLY frequency, custom dates spanning years, case-insensitive category merge in `createBudget`, and future-dated actuals. |
| Edge cases | Parsing "14,000" / comma decimal / Arabic digits; JPY (0 dp) and KWD/BHD (3 dp) through the **UI** path; `Long.MAX_VALUE` totals in render (only `ArithmeticException` is caught); a leap-day budget end (29 Feb); "This week" on a Sunday; "Last three months" boundaries; month-end clamping for budgets duplicated from 31 Jan. |
| Security | No test that the lock hides content, that `FLAG_SECURE` is set, or that the lock survives rotation; manual only. |
| Accessibility | No Espresso `AccessibilityChecks.enable()`. |
| Performance | No large-dataset test (for example 10k transactions on the render time of Overview). |

### C3. Flaky or untestable designs [V]

- `LocalDate.now()` is called directly 36 times (MainActivity, repositories, workers, ScenarioScreen, DailyTrackerScreen). No `Clock` is injected, so tests that touch "today" are date-dependent.
- `FinanceRepository.getInstance` singleton with a hard-coded DB name. `NavigationSmokeTest` therefore runs against the **real user database**, and launching `MainActivity` enqueues real WorkManager jobs (`MainActivity.java:80-81`). Results depend on device state, and the test skips itself if the lock is enabled.
- UI built in code with no view IDs. Espresso must match by text, which is fragile to copy changes and ambiguous when a button and a dialog title share text ("Create budget" appears as both the empty-state button and the dialog title).
- Async writes through the executor plus a Snackbar, with no IdlingResource, so UI tests after "Save" will race.
- Dialog-based screens are hard to assert, and they are lost on recreation (so `ActivityScenario.recreate()` tests would fail).

### C4. Acceptance criteria (core flows)

**Record expense**
1. Given today's date and UGX, when the user enters 14000 and "Lunch" and saves, exactly one `ledger_transactions` row exists with `amountMinor=14000`, `currency=UGX`, and `date=today`. Overview Expenses increases by UGX 14,000 within 1 s.
2. An amount of "14000.5" in UGX is rejected with a currency-precision message, and no row is written. "140.505" in USD is rejected.
3. A future date is rejected **in every entry path** (Activity, Scenario actual, Daily outcome).
4. After rotation mid-form, the entered values are preserved (after the fragment migration).
5. With zero recorded income, saving an expense needs no extra blocking dialog (an inline warning is allowed).

**Budgets**
1. Total allocations (fixed plus % rounded, plus reserves) can never exceed planned income. The rule is enforced in the repository transaction, not only in the UI.
2. Archiving keeps the budget's transactions visible in Activity and reports. Archived budgets are read-only.

**Recurring**
1. A monthly schedule anchored on the 31st posts on 31 Jan, 28 or 29 Feb, 31 Mar and 30 Apr (anchor preserved).
2. Processing twice for the same date creates no duplicates.
3. When a linked budget ends, the user sees a notification or in-app banner and the schedule state is "Needs attention", not silently disabled.
4. After a restore or a long absence, more than N pending occurrences require a user preview before posting.

**Backup/restore**
1. Export then restore on a clean install gives identical row counts and amounts for all 19 tables.
2. A corrupted file leaves the existing data unchanged.
3. A v1, v2 or v3 file restores into the current schema.
4. A backup written before a column addition still restores.

**App lock**
1. With the lock on, the Recents thumbnail shows no financial data.
2. No financial value is visible before successful authentication, including dialogs.
3. Rotation and file pickers within the grace period do not ask again.

**Export**
1. The CSV opens in a spreadsheet with numeric columns intact, including negative values. Cells starting with `= + @` are neutralised.
2. The PDF has every row and no lines are cut mid-cell.

### C5. Acceptance criteria: Scenario Planner what-if and comparison

1. **Base preservation:** editing a variant, or any what-if, never changes the Base scenario's items or revisions. Verify that the Base's latest revision id and snapshot JSON are unchanged.
2. **What-if is non-persistent:** opening the what-if panel, changing values and pressing Discard writes 0 rows to any table.
3. **Delta correctness:** for a Base with Lunch R=8,000 daily on 22 days, changing Lunch R to 5,000 shows Δ = −66,000 for the month (and category Food Δ = −66,000), computed in exact minor units. Applying a one-off of 250,000 adds exactly 250,000 in its month and 0 in other months.
4. **Live update:** the panel updates within 300 ms of input on a mid-range device, for up to 100 items and a year range.
5. **Currency isolation:** comparison never sums or diffs across currencies. Scenarios in other currencies are excluded with a visible note.
6. **Common range:** all compared columns use the same selected range, and applicable-day counts are shown per column.
7. **Save as variant** creates a new plan with `baseScenarioId` set and an initial revision. **Apply to Base** creates exactly one new revision, and the previous revision remains restorable.
8. **Convert to proposed budget:** the preview total equals the `ScenarioEngine.project` total for the range. Case-insensitive category duplicates are merged and zero amounts dropped. Confirmation creates 1 budget and N categories and 0 ledger rows. A stale preview (scenario changed after opening) is rejected (existing behaviour, keep it).
9. **Daily checklist applicability:** starting a checklist on a Saturday for a Mon–Fri scenario warns that the day is not applicable. A monthly item appears only on its first applicable day of the month.
10. **Overflow:** projections that exceed `Long` show a recoverable message and never crash.

### C6. Test strategy

| Level | Tooling | What |
|---|---|---|
| JVM unit (fast, run on every commit) | JUnit 4, injected `Clock` | All domain (keep the 49). Add `ScenarioEngine.whatIf/compare/toProposedBudget`, `RecurrenceEngine` with anchor day, CSV escaping (`ReportExporter`), money parsing and formatting per locale, `DashboardUiState` builder. Move all MainActivity maths here first. |
| ViewModel unit | `core-testing` `InstantTaskExecutorRule`, fake repository | State combination produces one immutable snapshot per DB change. Error messages map to field errors. |
| Room in-memory (instrumented or Robolectric) | `Room.inMemoryDatabaseBuilder` (already used) | Keep the 33 repository tests. Add repository-level budget/category validation, the recurrence anchor, the disable notification flag, and worker logic through `work-testing` `TestListenableWorkerBuilder`. |
| Migration | `room-testing` `MigrationTestHelper` + `app/schemas` as androidTest assets (`sourceSets["androidTest"].assets.srcDir("$projectDir/schemas")`) | `1→2`, `2→3`, `1→3` with seeded rows, plus `runMigrationsAndValidate`. Mandatory for every future version bump. Keep the Python script as a pre-check. |
| Backup compatibility | Golden files in `androidTest/assets/backups/v1.json, v2.json, v3.json` | Restore each into the current schema, then assert counts and amounts. Add a golden for every new format. |
| UI | Espresso + `AccessibilityChecks`, IdlingResource on the repository executor, test-only DB name via a DI seam | Smoke: each tab, quick expense (≤3 taps target), rotation keeps form input, back navigation, lock hides content (manual, plus `FLAG_SECURE` assertion). |
| Manual / device | Checklist | TalkBack pass, 200% font, dark mode, gesture nav and edge-to-edge, low-end device (2 GB RAM) with 10k transactions, PDF/CSV opened in Sheets/Excel, WorkManager after reboot and with Doze. |
| CI order | `testDebugUnitTest` → `assembleDebugAndroidTest` → emulator `connectedDebugAndroidTest` (API 24, 34, 36) | Gate merges on unit + migration tests. |

---

## D. Quick reference: recommended next actions (ordered)

1. **Recurrence:** store an anchor day; replace the silent disable with a visible "needs attention" state; add a catch-up preview after restore; skip bad rows instead of retrying for ever (`FinanceRepository.java:41-98`, `ScheduledFinanceWorker.java:48`).
2. **App lock:** add `FLAG_SECURE`, hide dialogs, add a grace period, and move to BiometricPrompt (`MainActivity.java:83-84,262`, `AppSecurity.java`).
3. Remove `exportText` from saved state (`MainActivity.java:85`). Fix the CSV negative-number escaping (`:259`).
4. Bundle the splash image and remove the `INTERNET` permission (`AndroidManifest.xml:6`, `SplashActivity.java`).
5. Route all writes through repository use cases with validation (A7). Add `room-testing` and migration tests (C6).
6. Extract the UI helpers, then the per-tab controllers and immutable UI state (A12). Then build the Scenario Planner screens (B10).
7. Quick-expense sheet, date pickers, string resources, a11y fixes (B2, B5).

---

# Appendix B: Financial logic and database audit (Agents 4, 5)


Scope: read-only review of `C:/Users/ALVIN/AndroidStudioProjects/FinanceBuddy`. No project files were changed and Gradle was not run.
Paths below are relative to `app/src/main/java/com/example/financebuddy/` unless they start with `app/` or name a doc.

Executed: `python -I -B tools/verify_scenario_schema.py`. It reads the Room schema JSONs and `FinanceDatabase.java`, then replays the migration SQL in **in-memory** SQLite (no file writes). Result: 1→2, 2→3 and 1→3 all PASS (the table_info, foreign_key_list and index_list output matches Room's exported schema, and the seeded users/scenario rows survive). Schema identity hashes: v1 `8197b301…` (11 tables), v2 `56d746b1…` (15), v3 `9db729de…` (19).

---

## 0. Documentation claims vs code

| Claim | Where | Verdict |
|---|---|---|
| "Room schema version 1", 11 entities | DATABASE_SCHEMA.md:3, table | **Stale.** The code is at v3 with 19 entities (data/FinanceDatabase.java:8). Scenario, daily, actual and audit tables are not documented. |
| "Initial database schema is version 1 … destructive fallback is prohibited" | ARCHITECTURE.md:11 | Version is stale. The no-destructive-fallback rule holds: there is no `fallbackToDestructiveMigration` anywhere, and the builder adds only MIGRATION_1_2 and MIGRATION_2_3 (data/FinanceRepository.java:19-20). |
| "19 tests passed … FinanceMath 9, Budget 5, Analytics 5" | TESTING_REPORT.md:7 | Stale. There are 49 JVM tests now: FinanceMath 9, Budget 5, Analytics 5, Scenario 14, Daily 16. This matches the "49" in SCENARIO_PLANNER.md and DAILY_TRACKER.md. The report is dated 2026-11-03 and predates v2/v3. |
| "Explicit migrations 1→2→3 preserve existing data", verified by the python tool | SCENARIO_PLANNER.md | **True for the SQL shape** (I ran the tool and it passes). **No on-device migration test**: there is no `room-testing`/`MigrationTestHelper` dependency (app/build.gradle.kts:27-33), and every androidTest uses `inMemoryDatabaseBuilder`, so none of them exercises a migration. |
| "Money uses integer minor units … no currency mixing" | README, ARCHITECTURE | **True.** There is no `double`/`float` anywhere in `app/src` (grep), and aggregates filter by currency. |
| "Monthly recurrence … clamping invalid month days" | README:27; TESTING_REPORT:83 admits Jan31→Feb28→Mar28 | Accurate description of a **bug** (see A-B3). |
| "Category deletion detaches historical expenses, preserving financial history" | DATABASE_SCHEMA.md | **Partially true.** The rows survive, but the category attribution is lost permanently (see P0-1). |
| "Debt interest is metadata … the app does not accrue interest" | README:34 | True, and it makes repayment recording incorrect for any interest-bearing debt (A-B6). |
| Month projection "from the start date to that month's end", "year through 31 December" | SCENARIO_PLANNER.md | Accurately documented, but the design is flawed (A-B1, A-B2). |

---

# PART A — Financial logic (Agent 4)

## A.1 Verdict table (every calculation)

| # | Calculation | Location | Verdict | Notes / counter-example |
|---|---|---|---|---|
| 1 | Money parsing | domain/FinanceMath.java:19-23 | **Correct** | BigDecimal, then `movePointRight(currency digits)`, then `setScale(0, UNNECESSARY)` and `longValueExact`. Excess precision throws `ArithmeticException`. UGX = 0 dp, KWD = 3. Accepts `"-5"`, `"1e3"` and `"+5"`; all callers reject negatives (MainActivity.java:297, ui/ScenarioScreen.java:379, ui/DailyTrackerScreen.java:246). `"14,000"` throws `NumberFormatException` (an `IllegalArgumentException`), which the UI catches. Minor: grouping separators are not accepted, which hurts UX for UGX amounts. |
| 2 | Money formatting | FinanceMath.java:25-32 | Correct | Uses `Locale.getDefault()` with an explicit currency and fraction digits. |
| 3 | Minor-unit precision | FinanceMath.java:34-38 | Correct | Rejects currencies with no minor unit (XXX etc.). |
| 4 | `available()` | FinanceMath.java:40-43 | Correct | Checked arithmetic. Inputs must be non-negative. |
| 5 | `allocatePercent` | FinanceMath.java:46-51 | Correct | HALF_UP to a minor unit, 0–100 %. |
| 6 | Budget category limit (FIXED/PERCENT bp) | domain/BudgetCalculations.java:10-16 | Correct | Basis points → `BigDecimal.valueOf(bp, 2)`. |
| 7 | Plan summary / over-allocation | BudgetCalculations.java:19-30 | **Correct but unused (dead code)** | `summarizePlan`, `requireWithinIncome` and `allocationsFit` are never called. The same rule is re-implemented inline in MainActivity.java:189 (budget form). Rounding each percentage category separately can push the total over income: 3×33.33 % of 2 gives 3 > 2. The UI blocks this but offers no largest-remainder fix. |
| 8 | Actual available cash | BudgetCalculations.java:33-36; used at MainActivity.java:103 | **Correct as a period net flow, misleading as "cash"** | Income − expenses − net savings − debt payments **within the selected period** (MainActivity.java:96-103). There are no accounts and no opening balances, so "AVAILABLE CASH · This month" ignores money carried in from earlier months. `cashBeforeExpense` (MainActivity.java:278) is all-time cumulative, so the two "cash" numbers disagree. |
| 9 | Budget utilisation | MainActivity.java:168-171, 273-275, 283 | Partially correct | `percent(spent, plannedIncome)` uses HALF_UP and is correct. It measures spend against **planned income**, not against allocated categories. Only transactions tagged with `budgetId` count, and **scenario actuals and daily-checklist payments never set budgetId or categoryId** (data/ScenarioRepository.java:117-120, data/DailyScenarioRepository.java:293-296). A budget created from a scenario therefore always shows 0 % used from checklist spending. |
| 10 | Savings rate | FinanceMath.java:129-131 | **Latent bug (unused)** | `progress(savings, income)` throws `IllegalArgumentException` when net savings is negative, i.e. when withdrawals exceed contributions. Example: `savingsRate(100000, -5000)` throws. |
| 11 | Savings goal progress / completion | FinanceMath.java:61-66, 110-117; UI MainActivity.java:217 | Correct (simple) | ceil(remaining / monthly) months, then `now.plusMonths(n)` (end-of-month clamp is fine). It ignores contributions already made this month. `FinanceMath.savingsCompletion` is unused because the UI duplicates the formula. |
| 12 | Goal status on edit | MainActivity.java:218 | **Bug (minor)** | Editing the target below the current balance leaves `status="ACTIVE"`. Status is only recomputed on a contribution (data/FinanceRepository.java:251). Example: current 600,000, new target 500,000 → still ACTIVE, shows "Goal reached", and the reminder logic disagrees with the status. |
| 13 | Debt payoff estimate (interest) | FinanceMath.java:89-107 | **Correct as an illustration** | Monthly nominal rate = APR/12, interest HALF_UP each month, non-amortising cases detected, 1,200-month cap. I verified 10,000 @12 %, 1,000/month → 11 months by hand. It only runs for MONTHLY debts (MainActivity.java:223). WEEKLY/DAILY interest-bearing debts get no estimate. |
| 14 | Debt payoff (interest-free) | MainActivity.java:223 (`ceil`, 284) | Correct | Counts from `LocalDate.now()`, not from the next due date. |
| 15 | Snowball / avalanche | MainActivity.java:222 | **Partially correct (ordering only)** | Snowball sorts by `outstandingMinor` ascending, so **paid-off debts (0) appear first**. Avalanche sorts by rate with no tie-break (it should fall back to the smaller balance). Neither simulates the rollover of freed payments or a total payoff date or interest, so the strategies are labels, not plans. |
| 16 | Debt repayment | data/FinanceRepository.java:200-224; FinanceMath.repay | **Bug for interest-bearing debts** | See A-B6. |
| 17 | Interest handling | Debt.interestRateBasisPoints; MainActivity.java:224 | Partially correct | Rate parsed exactly (`movePointRight(2).intValueExact`, ≤ 1000 %). Interest is never accrued (A-B6). |
| 18 | Recurrence date maths | FinanceRepository.java:81, 90-98; platform/ScheduledFinanceWorker.java:389 | **Bug** | A-B3 (month-end drift). |
| 19 | Recurring backlog | FinanceRepository.java:41-88 | Correct / idempotent | Reference `recurring:<id>:<date>` plus a unique `clientReference`, at most 366 per pass, inside a transaction. One schedule that throws (for example an unparsable `nextDate`) aborts the whole loop → `Result.retry()`, so every later schedule stalls. |
| 20 | Month-end projection | FinanceMath.java:134-139; MainActivity.java:140 | **Flawed model** | A-B4. |
| 21 | Spending comparison / unusual expense | domain/FinancialAnalytics.java | Correct | Median via BigDecimal (no overflow). Previous = 0 gives an empty percentage. |
| 22 | Scenario occurrences | domain/ScenarioCalculations.java:24-53 | Mostly correct; see A-B1, A-B2, A-B7, A-B8 | |
| 23 | Scenario projection total | ScenarioCalculations.java:54-57; ScenarioRepository.java:46-48 | Correct arithmetic (`multiplyExact`) | The windows it is given are wrong (A-B1/A-B2). |
| 24 | Best / realistic / worst totals | ui/ScenarioScreen.java:124-128, 137-140, 366-369 | Arithmetic correct | Income is a single number (no min/max), so "worst" only stresses expenses. "Month income remaining" subtracts **partial-month** spend from **full-month** income (A-B2). |
| 25 | Scenario → budget | ScenarioRepository.java:128-153 | Mostly correct | Category merge is case-sensitive ("Food" ≠ "food"). Zero-amount categories are created. Reserves are always 0. The source scenario is not linked (no FK). |
| 26 | Daily reconciliation | domain/DailyReconciliation.java | **Correct** against its spec | Variance = resolved planned − actual. Savings come only from PAID_LESS/FREE. Overspending excludes skipped/cancelled. Overflow is checked. `summarize` does not re-check status/amount consistency (it relies on `validate` at write time and in backup). |
| 27 | Daily checklist content | DailyScenarioRepository.java:214-220 | **Design bug** | A-B5. |
| 28 | Daily averages | DailyReconciliation.java:57-60; ui/DailyTrackerScreen.java:214,233,240 | Correct | HALF_UP. Future dates are excluded from the denominator. |
| 29 | Currency mixing | all | **None found** | Dashboard (`matches()`, MainActivity.java:163), budgets (currency must equal budget), debt payments and contributions (inherit the parent currency), scenario actuals (locked to plan currency, FinanceRepository.java:165-170), daily links (validateLink :316-323), reconciliation (filtered by currency). Cross-currency totals are never summed. |
| 30 | Floating point | — | **None** | No `double`/`float` and no `doubleValue` on money. The only BigDecimal → int conversion is percent display (MainActivity.java:283), which is clamped. |

## A.2 Confirmed bugs with counter-examples

**A-B1 — Weekly projection double-counts WEEKLY items** (ui/ScenarioScreen.java:121-125 and 237; domain/ScenarioCalculations.java:46,49)
The "7-day period" is `start … start+6`, but a WEEKLY item fires on the first applicable day of each **ISO week**. Any window that does not start on Monday spans two ISO weeks.
Counter-example: plan start Wed 2026-12-16, weekdays=127, WEEKLY item 10,000 UGX → occurrences 2026-12-16 (W51) and 2026-12-21 (W52), so the weekly projection is **20,000**, not 10,000. Monthly items have the same problem in a "month" window that spans a month boundary (the budget-conversion range).

**A-B2 — "Month" is a partial month while income is a full month** (ScenarioScreen.java:118-128, 50, 137, 156, 229-238, 296, 317-332)
All projections anchor on `plan.startDate` and run to the end of that month.
Counter-example: start 2026-12-14 (Mon), Mon–Fri, DAILY 14,000, income 500,000 → "Selected month" = 14 weekdays × 14,000 = **196,000**; "Month income remaining" = **304,000**. A real month (22 working days) gives 308,000 → 192,000. The remaining money is overstated by 112,000.
Secondary effects:
- The anchor never moves. A plan started in January still shows January in December.
- "Remaining year" = start → 31 Dec of the **start year**. A plan started 14 Dec shows an 18-day "year".

**A-B3 — Monthly recurrence drifts to the shortest month-day** (data/FinanceRepository.java:81 & 94; ScheduledFinanceWorker.java:389 for reminders)
`due = due.plusMonths(1)` chains from the previous, already clamped date.
Counter-example: rent `nextDate=2026-01-31`, MONTHLY → posts 01-31, 02-28, **03-28, 04-28, …** forever. Reminders drift the same way.
Fix: store an anchor (`anchorDate` or `anchorDay`, with −1 meaning last day) and compute `anchor.plusMonths(k)`.

**A-B4 — Month-end forecast extrapolates one-off expenses linearly** (FinanceMath.java:134-139, MainActivity.java:140)
`projected = expensesSoFar × daysInMonth / dayOfMonth`.
Counter-example: on 1 Dec, rent 500,000 paid and income 1,000,000 → projected expenses 15,500,000 → "estimated month-end cash **−14,500,000 UGX**".
The forecast should separate scheduled or one-off spending (recurring and scenario items) from discretionary daily pace.

**A-B5 — Daily checklist copies every template item regardless of schedule** (data/DailyScenarioRepository.java:214-220)
Schedule, weekday mask and frequency are ignored. The `ScenarioCalculations.occurrences` engine exists but is not used here.
Counter-example: template = Rent MONTHLY 500,000 + Transport DAILY Mon–Fri 14,000. Starting a session on **Sat 2026-12-19** gives planned **514,000** instead of 0. If the user CANCELs the rent each day (as the UI text asks), the weekly report variance shows **+2,500,000 "planned minus actual"** across 5 sessions (DailyTrackerScreen.java:212). If they forget, "Unresolved expected" inflates instead.
Fix: plan only items with `occurrences(schedule, freq, interval, date, date)` non-empty, and let the user add the rest manually.

**A-B6 — Interest never accrues, and a real final repayment is rejected** (FinanceRepository.java:206-207; FinanceMath.repay:68-73)
`outstandingMinor` is principal only, and any payment above it throws "Payment exceeds outstanding debt".
Counter-example: loan 1,000,000 UGX at 24 %/yr, 1 month later the lender asks 1,020,000 → recording 1,020,000 is rejected. Recording 1,000,000 marks the debt COMPLETED while 20,000 is still owed. Interest paid is invisible in cash-flow reports, which is wrong for every SACCO or mobile loan.

**A-B7 — Monthly day cap silently converts WEEKLY/CUSTOM frequency** (ScenarioCalculations.java:42-44)
The cap is applied before the frequency logic.
Counter-example: weekdays=127, monthlyDays=1, WEEKLY over Dec 2026 → **1** occurrence instead of 5.

**A-B8 — Five-year enumeration limit breaks old scenarios** (ScenarioCalculations.java:31)
`to > start+5y` throws.
Counter-example: plan start 2021-06-01, weekly reconciliation for Dec 2026 → "The current template cannot project this date range" (DailyTrackerScreen.java:218-220). Enumeration is also O(days since start) on every call.

**A-B9 — `savingsRate` throws on net withdrawals** (FinanceMath.java:129-131). It is latent because nothing calls it yet.

**A-B10 — Goal or debt edits can overwrite cached balances (lost update)** (MainActivity.java:218 goalForm and 224 debtForm)
`detached(old)` copies `currentMinor` / `outstandingMinor` / `status` from the UI snapshot, then `dao.updateGoal/updateDebt` runs directly, outside the repository's read-modify-write transaction. If a contribution or repayment commits between the form opening and saving (a double-tap, or LiveData not yet refreshed), the stale balance is written back. The history row then exists without its balance effect. Nothing detects this (see P0-2).

**A-B11 — Snowball shows paid-off debts first; avalanche has no tie-break** (MainActivity.java:222).

## A.3 Improved Scenario Planner — calculation model

### Conventions (all engines)
- Money: `long` minor units in the currency's ISO precision (UGX = 0 dp). Every add, subtract or multiply uses `Math.*Exact`. A value object `Money(long minor, String currency)` throws on mixed-currency operations.
- Intermediates (rates, ratios, amortisation): `BigDecimal` with `MathContext.DECIMAL128`. Round to minor units only at **posting points** (an installment, a per-occurrence amount, a displayed total).
- Rounding:
  - Allocations and percentages: `HALF_UP`, plus **largest remainder** when a set must sum exactly to a whole.
  - Scaling an item ("cut food 20 %"): `HALF_UP` per occurrence amount.
  - Interest per period: `HALF_UP`.
  - Level loan payment: `UP` (ceiling), so the loan clears within n periods. The last installment absorbs the residue.
  - Percent displays: scale 1, `HALF_UP`.
- Dates: `LocalDate`, inclusive ranges, ISO week (Monday start, configurable later).
- Percentages are stored as basis points (`int`). Never store a percentage as a decimal string or a float.

### (1) Item templates → day/week/month/year projections
Template: `{key UUID, name, category, amounts{best,realistic,worst} (long minor), schedule}`.
Schedule (RRULE subset):

```
freq ∈ {ONCE, DAILY, WEEKLY, MONTHLY, YEARLY, EVERY_N_DAYS}
interval ≥ 1
byWeekdayMask (bit0=Mon)
byMonthDay ∈ {1..31, -1=last}
workingDaysOnly
monthlyCap
start, end?
```

Plus a `holidays` set that the user maintains. Do not hard-code public holidays; offer a seedable editable list.

- Occurrence rule: `dates(item, [a,b])` = an exact enumeration of the schedule intersected with `[a,b]`.
  - MONTHLY dates are `anchor.plusMonths(k)` clamped per month (never chained).
  - WEEKLY dates are `anchorWeekday + 7k·interval`.
- Projection: `Total(items, case, [a,b]) = Σ_i amount_i(case) × |dates(i,[a,b])|`.
  The formula never uses `daily × 30`, `× 4.33` or `× 52`.
- **Definition of "monthly"**: use the **calendar month** as the canonical period, because salaries, rent, school fees, budgets and MoMo statements are all calendar-month based.
  - The **working-day** count is derived, not assumed: `workingDays(m) = |{d ∈ m : weekdayMask(d) ∧ d ∉ holidays}|`, optionally capped (the existing "22 days" cap).
  - The **30-day convention is rejected**: it misstates February by about 7 % and 31-day months by about 3 %.
  - For cross-plan comparison only, show a **normalised monthly equivalent** = `Total(next 12 calendar months) / 12`, rounded HALF_UP and labelled "average month".
- Windows the UI should offer:
  - **This calendar month** (1st → last day), split into "already passed" and "remaining from today".
  - **This ISO week** (Mon–Sun) and, separately, **next 7 days** (rolling).
  - **Calendar year** and **next 12 months** (rolling).
  - All anchored on an **as-of date = today** (or a user-picked date), never on `plan.startDate`. `startDate` is only the earliest date an item can occur.
- Performance: generate occurrences only in `[max(start,a), b]` by arithmetic jumps instead of iterating every day since start. This removes the 5-year cap (A-B8).

### (2) What-if engine (immutable base + deltas)
```
record Scenario(String currency, LocalDate asOf, List<ItemTemplate> items, List<IncomeSource> incomes,
                List<Obligation> obligations, List<GoalPlan> goals, long openingLiquidMinor, BufferPolicy buffer)
sealed interface Delta permits SetItemAmount, ScaleItems, AddItem, RemoveItem, SetIncome, AddIncome,
                               AddLoan, ChangeSchedule, OneOffPurchase
Scenario apply(Scenario base, List<Delta> deltas)   // pure; returns a new Scenario, base untouched
```
- Deltas reference items by stable `itemKey` (UUID) or by `category`, never by row id. They are applied in `position` order. If two deltas target the same field, the later one wins (deterministic).
- Delta semantics:
  - `SetItemAmount(key, case|ALL, minor)`.
  - `ScaleItems(selector, bp)`: new = `round_HALF_UP(old × bp / 10000)` per occurrence ("cut food 20 %" = 8000 bp).
  - `AddItem(template)`: for example "add rent 450,000 MONTHLY byMonthDay=1".
  - `SetIncome(sourceKey, min, typical, max)`.
  - `AddLoan(principal, aprBp | flatRateBp, termMonths, method, firstDue, upfrontFeeMinor, disburseToBalance?)`: expands into a generated obligation schedule using (5) below. The disbursement adds to the balance at the start date; installments are obligations.
  - `OneOffPurchase(date, amount, feeMinor)`.
- **Monthly timeline** for months m = 1..H (default 12) and case c ∈ {BEST, REALISTIC, WORST}:

```
Income_m(c)      = Σ sources income(c) over dates in m      // c=WORST uses min, REALISTIC typical, BEST max
Spend_m(c)       = Σ items amount(c) × |dates in m|
Debt_m           = Σ installments due in m (exact schedule)
Save_m           = Σ planned goal contributions in m
Net_m(c)         = Income_m − Spend_m − Debt_m − Save_m       (Math.subtractExact)
Bal_0            = openingLiquidMinor (Σ liquid accounts at asOf, minus unpaid items due before asOf)
Bal_m(c)         = Bal_{m-1}(c) + Net_m(c)
Available_m(c)   = Bal_m(c) − Buffer
Utilisation_m(c) = Spend_m / Σ categoryPlan_m   (BigDecimal scale 4 HALF_UP; empty if plan = 0)
SavingsRate_m(c) = Save_m / Income_m             (empty if income = 0; may be negative)
```

- Output: base vs variant per month, plus Δ, the **minimum balance and its date** (computed on a daily grid, so a mid-month dip before payday is not hidden), and the first month with `Bal < Buffer` or `< 0`.
- Pairing of cases: best = (max income, best spend), worst = (min income, worst spend). The extremes are not mixed unless the user picks a "stress" view.

### (3) Affordability check — "Can I afford UGX 500,000?"
Inputs: price `P`, date `d` (default today), paying account (fee `F(P)` comes from user-maintained MoMo fee bands), case = WORST by default, horizon = until the next **guaranteed** income date `t1` and also 3 months ahead.

```
L  = Σ liquid account balances at d                       (cash + MoMo + bank current; exclude locked/savings accounts)
C  = Σ obligations due in [d, t1]  (worst-case expenses, debt installments, bills, rent)
G  = Σ planned goal contributions due in [d, t1]  + earmarked goal balances held in liquid accounts
B  = buffer = max(fixedBufferMinor, round_HALF_UP(essentialMonthlySpend × bufferBp/10000))
H0 = L − C − G − B − F(P)                                  // headroom now
Verdict:
  YES        if H0 ≥ P  and  min_{t∈(d, d+90]} Bal_t(WORST with purchase) ≥ B
  YES_BUT    if H0 ≥ P  but the 90-day worst-case path dips below B (report date & depth)
  NOT_YET    if H0 < P:  shortfall = P − H0;
             earliestDate = first payday t where the path with purchase at t keeps Bal ≥ B for 90 days;
             saveNeeded/month = ceil(shortfall / months until target date)
```

Worked example: L = 1,200,000; C = 620,000; G = 100,000; B = 200,000; F = 7,000 → H0 = 273,000. Since 273,000 < 500,000, the verdict is NOT_YET with shortfall 227,000.

Edge cases:
- P = 0 or negative.
- The buffer alone exceeds L.
- No income source.
- Purchase in another currency (reject).
- Fee band missing (warn, assume 0 and flag it).
- d in the past.

### (4) Irregular income
- `IncomeSource{min, typical, max, schedule, confidence label}` with the invariant `0 ≤ min ≤ typical ≤ max`. Casual or boda-boda income can have min = 0.
- When history exists, derive suggestions from the trailing 3–6 calendar months of actual income for that source: `min_hist = min(monthly totals)`, `typ_hist = median`, `max_hist = max`. The user must accept any suggestion; nothing is applied automatically.
- Plan **obligations against WORST income**. Any surplus (`actual − min`) is an allocation event (buffer, then goals, then extra debt).
- Metric: **runway months** = `L / worstEssentialMonthlySpend` (BigDecimal 1 dp, HALF_DOWN, conservative).
- Timeline: an income on an uncertain date takes the latest plausible date in WORST and the earliest in BEST.

### (5) Debt payoff projection with interest (exact)
Reducing-balance (amortising) loan, monthly:

```
r     = aprBp / 1_200_000             (BigDecimal, DECIMAL128; aprBp = APR in basis points)
A     = r == 0 ? ceil(P / n)
               : roundUP( P × r / (1 − (1 + r)^(−n)) )        // level installment, minor units
for k = 1..n:
  I_k   = roundHALF_UP(B_{k−1} × r)                            // interest this period
  Pr_k  = A − I_k
  if k == n or Pr_k ≥ B_{k−1}: Pr_k = B_{k−1}; A_k = Pr_k + I_k   // final installment absorbs residue
  B_k   = B_{k−1} − Pr_k
Invariants: Σ Pr_k = P exactly; B_n = 0; every I_k ≥ 0; A > I_1 (else NON_AMORTISING error)
```

- **Flat-rate** loans (common for Ugandan SACCO and microfinance offers, e.g. "3 % per month flat"):
  - `I = roundHALF_UP(P × flatBp/10000)` per period, constant.
  - `A = ceil((P + n·I)/n)`, with the last installment adjusted.
  - Show the **effective APR** by solving the IRR with Newton's method in BigDecimal (stop when |Δ| < 1e-10, at most 100 iterations).
- **Fixed-fee short loans** (mobile-money loans): `fee` upfront or added to the balance with a single repayment on the due date. Store this as method `FIXED_FEE`.
- Variable payment (the "minimum + extra" strategy): simulate month by month with the same rounding. Snowball and avalanche order the *extra* payment and roll freed minimums into the next debt.
- Payments split into `principalMinor` and `interestMinor` when recorded (see the v4 schema), so interest becomes visible spending.

### Tests the engines must cover
- Currencies: UGX (0 dp), USD (2), KWD (3).
- Overflow: `Long.MAX_VALUE` totals throw `ArithmeticException`.
- Calendar:
  - Leap year (29 Feb 2028).
  - Monthly anchor on the 31st across Feb, Apr and Jun with no drift.
  - Anchor −1 (last day).
  - Window spanning a year boundary (ISO week 53 / W01).
  - Week window not starting on Monday (A-B1 regression).
  - Partial versus full month (A-B2 regression).
- Schedule rules:
  - Cap with WEEKLY (A-B7).
  - Holidays removed from working days.
  - Schedules starting more than 5 years ago (A-B8).
- Daily checklist excludes non-occurring items (A-B5).
- What-if:
  - The base is unchanged after `apply` (deep-equality check).
  - Delta order is deterministic.
  - A delta targets a removed item.
  - 0 % and 100 % scaling, and a scale that leaves 1 minor unit.
- Affordability: exactly at the boundary (H0 == P), buffer > L, zero income, fee missing, negative price.
- Income: min > typical rejected; min = 0 casual income; worst-case timeline dips mid-month even when the month total is positive.
- Amortisation:
  - r = 0.
  - n = 1.
  - Payment ≤ interest → NON_AMORTISING.
  - Σ principal == P.
  - Last-installment residue.
  - The same loan in UGX and USD.
  - Flat-rate effective APR (known reference, e.g. 3 %/month flat over 12 months ≈ 64–65 % APR; assert IRR consistency rather than a quoted figure).
  - A recorded payment above principal is accepted when interest has accrued (A-B6 regression).
- Recurrence: Jan-31 monthly over 12 months gives 31, 28/29, 31, 30, …

---

# PART B — Database (Agent 5)

## B.1 Current schema (v3, 19 tables)

| Table | FKs (onDelete) | Indexes / unique | History protection |
|---|---|---|---|
| users | — | — | — |
| budgets | userId → users SET NULL | userId | `status` ARCHIVED (UI only archives; there is no delete path in MainActivity) |
| budget_categories | budgetId → budgets **RESTRICT** | budgetId | `status` exists, but the UI **hard-deletes** (MainActivity.java:193) |
| income | budgetId SET NULL, userId SET NULL | budgetId, userId, **clientReference UNIQUE** | hard delete from the UI (MainActivity.java:206) |
| ledger_transactions | budgetId SET NULL, **categoryId SET NULL**, userId SET NULL | budgetId, categoryId, userId, **clientReference UNIQUE** | `status` POSTED exists, but the UI hard-deletes (MainActivity.java:204) |
| debts | budgetId SET NULL, userId SET NULL | budgetId, userId | cached `outstandingMinor`; status ACTIVE/COMPLETED |
| debt_payments | debtId **RESTRICT**, budgetId SET NULL | debtId, budgetId, clientReference UNIQUE | append-only in the repository; the DAO exposes update/delete |
| savings_goals | budgetId SET NULL, userId SET NULL | budgetId, userId | cached `currentMinor` |
| savings_contributions | goalId **RESTRICT**, budgetId SET NULL | goalId, budgetId, clientReference UNIQUE | signed amounts; append-only in the repository |
| recurring_transactions | budgetId, categoryId, userId SET NULL | 3 FK indexes | `nextDate` only (no anchor) |
| financial_reminders | budgetId, debtId, goalId, userId SET NULL | 4 FK indexes | — |
| scenario_plans | — | — | `archived` flag; no delete DAO |
| scenario_items | scenarioId → plans **CASCADE** | scenarioId | soft `removed` |
| scenario_revisions | scenarioId → plans **CASCADE** | scenarioId | full JSON snapshot on every edit |
| scenario_actuals | itemId → items CASCADE; **transactionId → ledger CASCADE** | itemId, transactionId UNIQUE | frozen estimate, **deleted with the ledger row** |
| daily_scenario_sessions | scenarioId → plans SET NULL | (scenarioId,date) UNIQUE | `sourceSnapshot` JSON + sourceRevision (no FK) |
| daily_scenario_items | sessionId CASCADE; sourceItemId SET NULL | sessionId, sourceItemId | originalPlanned vs planned |
| actual_expense_records | dailyItemId CASCADE; **transactionId → ledger RESTRICT** | dailyItemId UNIQUE, transactionId UNIQUE | optimistic `version` |
| expense_adjustment_history | sessionId CASCADE; dailyItemId SET NULL | sessionId, dailyItemId | before/after JSON audit |

Other properties:
- **exportSchema = true**, and the schemas live in app/schemas (build.gradle.kts:12).
- Migrations are explicit and additive (CREATE TABLE/INDEX only). There is no destructive fallback.
- **No CHECK constraints** anywhere. Amounts, status strings and currency codes are validated only in Java.
- **No indexes on `date`/`currency`**. All screens load full tables into LiveData and filter in Java (MainActivity.java:96-101, 273-278; DailyScenarioRepository.java:290 scans all transactions for duplicates). Reads are O(n) per render.
- Missing uniqueness: `budget_categories(budgetId, name)`, `scenario_items(scenarioId, position)`.
- `daily_scenario_sessions.sourceRevision` has no FK.
- Money is split across 4 tables (income, ledger_transactions, debt_payments, savings_contributions), with no accounts and no unified journal.

Encryption at rest: **none**.
- Plain SQLite in app-private storage; there is no SQLCipher or EncryptedFile.
- `allowBackup=false`, and the backup/extraction rules exclude database, sharedprefs and files (AndroidManifest.xml:8-10, res/xml/*). This is good.
- The app lock is device credential only (platform/AppSecurity.java).
- JSON backups and CSV/PDF reports are **plaintext** files in a user-chosen location (documented).

## B.2 Backup / restore (data/FinanceBackup.java)
- Export (13-44): `formatVersion` 3. Every table is dumped by reflecting over public fields, inside one transaction (a consistent snapshot). Output is pretty-printed (`toString(2)`), with **no size check**.
- Restore (46-265):
  - Rejects input over 20 MB (also enforced while reading, MainActivity.java:265).
  - Decodes strictly: **every entity field must be present** (`"Missing backup field"`, :305). Unexpected nulls, negative `*Minor` amounts, bad currencies, dates and duplicate IDs or clientReferences are all rejected.
  - Validates cross-references: scenario parents, actual links and currency, daily session/item/record/payment link consistency, budget/currency matches, category belongs to budget, debt payment and goal currency, recurring and reminder enum values.
  - Then DELETE-all plus INSERT in one transaction. Foreign-key violations roll back (there is a test for this, FinanceDatabaseTest.java:164).
- Gaps:
  1. **Export can produce a file that restore refuses.** There is no size guard on export, while restore caps at 20 MB. Revisions store a full snapshot per edit (O(edits × items)), and pretty-printing inflates the size. The user's only backup can become unrestorable.
  2. **Forward-compatibility trap for v4.** Because decode requires every current field, adding any column to an existing entity makes **all** format 1–3 backups unrestorable unless decode supplies defaults for missing fields when `formatVersion < 4`.
  3. Cached balances are not reconciled: `debt.outstandingMinor` vs `original − Σpayments`, and `goal.currentMinor` vs `Σcontributions`. Not checked: budget `status`, ledger `status` and debt `status` enums; a `debt.currency` that differs from its payments only when budgetId is null (this one is checked); category `budgetId` existence (left to the FK).
  4. No checksum, encryption or app/schema version in the file.
  5. Restore is whole-database replacement only. A format-1 backup silently wipes all scenario and daily data. The confirmation is generic.

## B.3 Data-integrity risks (prioritised)

**P0-1 Deleting a category erases expense history attribution.**
- The "Delete category" UI calls `dao.deleteCategory` (MainActivity.java:193).
- That fires `ledger_transactions.categoryId ON DELETE SET NULL` and `recurring_transactions.categoryId SET NULL`.
- No category name is snapshotted on the transaction.
- Effect: past months' per-category utilisation changes retroactively and irreversibly, and future recurring expenses become uncategorised without warning.

**P0-2 Cached balances can diverge from their history, with no detection.**
- Goal and debt edit forms write `currentMinor` / `outstandingMinor` / `status` back from a stale UI copy, outside a transaction (A-B10).
- The DAO exposes `updateDebtPayment`/`deleteDebtPayment`/`deleteContribution`, which change history without touching the balance.
- Neither restore nor any job recomputes balances.

**P0-3 Debt balances are financially wrong for interest-bearing debts.**
- Real repayments are rejected, and debts are marked COMPLETED while interest is still owed (A-B6).

**P0-4 Backups can become unrestorable** (B.2 gap 1). For the v4 work, the decode strictness (B.2 gap 2) must be fixed **in the same release** as any column addition.

**P0-5 No on-device migration tests.**
- There is no MigrationTestHelper. Room's runtime validation (identity hash, TableInfo) is never exercised by the tests.
- The python tool seeds only `users` / `scenario_*`.
- Today's migrations are pure CREATE statements, so the current risk is low. v4 needs ALTER + backfill, which makes this blocking.

P1 risks:
- `scenario_actuals.transactionId ON DELETE CASCADE` means deleting an Activity expense silently deletes the frozen estimate comparison.
- `scenario_items`/`scenario_revisions` CASCADE from plans is safe only while no plan-delete path exists.
- Unencrypted DB and backups.
- Hard deletes of income and expenses, with no void or audit trail outside the daily tracker.
- O(n) full-table reads.
- `processRecurring` poison pill (A.1 #19).

## B.4 Missing entities and relationships
1. **Accounts / wallets**: cash, MTN MoMo, Airtel Money, bank, SACCO; opening balances; liquid flag.
2. **Transfers** between accounts, with **mobile-money fees** (send, withdraw) posted as linked expenses, and user-maintained fee bands.
3. **Income sources** with expected schedules and min/typical/max ranges. Today `income.source` is free text and the frequency is descriptive only.
4. **Scenario variants**: base + variant with ordered **deltas**.
5. **Scenario ↔ budget link** (source scenario, revision, estimate type) and scenario/daily payments tagged to budget and category.
6. **Budget periods**: planned vs actual per period (a budget row today is a single period; "duplicate" creates unrelated copies).
7. **Debt terms and amortisation schedules**: method, term, first due date; versioned schedule rows; payment split into principal, interest and fee; interest/penalty charges.
8. **Recurrence anchors** (`anchorDate`, `anchorDay`) to fix the drift.
9. A **generic audit log** / void status for core ledger tables.

## B.5 Proposed migration v3 → v4 (additive, history-preserving)

General rules:
- Run as one `Migration(3,4)`. Room already wraps it in a transaction.
- Use `ALTER TABLE … ADD COLUMN` only for nullable or defaulted columns. Create new tables with exactly the SQL Room would generate.
- Declare `@ColumnInfo(defaultValue=…)` in the entities so the v4 schema JSON matches the migration.
- Finish with `PRAGMA foreign_key_check` and throw if any rows are returned. That aborts and rolls back, so the old v3 database stays intact.
- No table rebuilds in v4. FK action changes such as cascade → restrict are deferred to v5 and done with the 12-step rebuild.
- Add no SQL CHECK constraints via migration: Room's TableInfo ignores them, so fresh installs would differ from migrated ones. Enforce invariants in the repository, plus optional triggers created identically in both the migration and `RoomDatabase.Callback.onCreate`.

```sql
-- 1. Accounts / wallets
CREATE TABLE accounts (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  clientReference TEXT NOT NULL,
  name TEXT NOT NULL,
  type TEXT NOT NULL,                 -- CASH | MOBILE_MONEY | BANK | SACCO | OTHER
  provider TEXT NOT NULL DEFAULT '',  -- e.g. MTN_MOMO, AIRTEL_MONEY, bank name (free text, user-chosen)
  currency TEXT NOT NULL,
  openingBalanceMinor INTEGER NOT NULL DEFAULT 0,
  openingDate TEXT NOT NULL,
  liquid INTEGER NOT NULL DEFAULT 1,
  status TEXT NOT NULL DEFAULT 'ACTIVE',  -- ACTIVE | ARCHIVED (never deleted once referenced)
  createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL);
CREATE UNIQUE INDEX index_accounts_clientReference ON accounts(clientReference);
CREATE UNIQUE INDEX index_accounts_name_currency ON accounts(name, currency);

-- 2. Account links on existing money tables (nullable at DB level; repository requires them for new rows)
ALTER TABLE ledger_transactions   ADD COLUMN accountId INTEGER REFERENCES accounts(id) ON DELETE RESTRICT;
ALTER TABLE income                ADD COLUMN accountId INTEGER REFERENCES accounts(id) ON DELETE RESTRICT;
ALTER TABLE debt_payments         ADD COLUMN accountId INTEGER REFERENCES accounts(id) ON DELETE RESTRICT;
ALTER TABLE savings_contributions ADD COLUMN accountId INTEGER REFERENCES accounts(id) ON DELETE RESTRICT;
CREATE INDEX index_ledger_transactions_accountId ON ledger_transactions(accountId);
CREATE INDEX index_income_accountId ON income(accountId);
CREATE INDEX index_debt_payments_accountId ON debt_payments(accountId);
CREATE INDEX index_savings_contributions_accountId ON savings_contributions(accountId);
-- performance for period/currency filters
CREATE INDEX index_ledger_transactions_currency_date ON ledger_transactions(currency, date);
CREATE INDEX index_income_currency_date ON income(currency, date);

-- Backfill: one "Cash" account per currency seen anywhere; Mobile Money / Bank accounts only where
-- paymentMethod already says so. Opening balance 0 => all-time account balances equal today's
-- all-time "available cash", so no historical number changes.
INSERT INTO accounts (clientReference,name,type,provider,currency,openingBalanceMinor,openingDate,liquid,status,createdAt,updatedAt)
  SELECT 'migr4:cash:'||c, 'Cash ('||c||')', 'CASH', '', c, 0, '1970-01-01', 1, 'ACTIVE', strftime('%s','now')*1000, strftime('%s','now')*1000
  FROM (SELECT currency c FROM income UNION SELECT currency FROM ledger_transactions
        UNION SELECT currency FROM debt_payments UNION SELECT currency FROM savings_contributions);
INSERT INTO accounts (...) SELECT 'migr4:momo:'||currency, 'Mobile Money ('||currency||')', 'MOBILE_MONEY', '', currency, 0, '1970-01-01',1,'ACTIVE',…
  FROM ledger_transactions WHERE paymentMethod='Mobile Money' GROUP BY currency;
INSERT INTO accounts (...) SELECT 'migr4:bank:'||currency, 'Bank ('||currency||')', 'BANK', '', currency, 0, '1970-01-01',1,'ACTIVE',…
  FROM ledger_transactions WHERE paymentMethod IN ('Bank transfer','Debit card') GROUP BY currency;
UPDATE ledger_transactions SET accountId = (SELECT id FROM accounts a WHERE a.clientReference =
  CASE WHEN paymentMethod='Mobile Money' THEN 'migr4:momo:' WHEN paymentMethod IN ('Bank transfer','Debit card') THEN 'migr4:bank:' ELSE 'migr4:cash:' END || ledger_transactions.currency);
UPDATE income SET accountId = (SELECT id FROM accounts WHERE clientReference='migr4:cash:'||income.currency);
UPDATE debt_payments SET accountId = (SELECT id FROM accounts WHERE clientReference='migr4:cash:'||debt_payments.currency);
UPDATE savings_contributions SET accountId = (SELECT id FROM accounts WHERE clientReference='migr4:cash:'||savings_contributions.currency);
-- Post-migration UI: one-time "review your accounts" screen to rename/merge (MTN vs Airtel) — merging is a
-- repository operation that re-points rows in a transaction and writes audit_log entries.

-- 3. Transfers with fees (a transfer is neither income nor expense; the fee IS an expense)
CREATE TABLE transfers (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, clientReference TEXT NOT NULL,
  fromAccountId INTEGER NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  toAccountId   INTEGER NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  amountMinor INTEGER NOT NULL, feeMinor INTEGER NOT NULL DEFAULT 0,
  feeTransactionId INTEGER REFERENCES ledger_transactions(id) ON DELETE RESTRICT,
  currency TEXT NOT NULL, date TEXT NOT NULL, notes TEXT NOT NULL DEFAULT '',
  status TEXT NOT NULL DEFAULT 'POSTED',            -- POSTED | VOID
  createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL);
CREATE UNIQUE INDEX index_transfers_clientReference ON transfers(clientReference);
CREATE INDEX index_transfers_fromAccountId ON transfers(fromAccountId);
CREATE INDEX index_transfers_toAccountId ON transfers(toAccountId);
CREATE UNIQUE INDEX index_transfers_feeTransactionId ON transfers(feeTransactionId);
-- v4 rule: from/to currencies equal (cross-currency later via toAmountMinor + rate as text)
CREATE TABLE mobile_money_fee_bands (           -- user-maintained; app ships empty, no hard-coded tariffs
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, provider TEXT NOT NULL, operation TEXT NOT NULL, -- SEND | WITHDRAW | PAY
  currency TEXT NOT NULL, minAmountMinor INTEGER NOT NULL, maxAmountMinor INTEGER NOT NULL,
  feeMinor INTEGER NOT NULL, effectiveFrom TEXT NOT NULL, createdAt INTEGER NOT NULL);
CREATE UNIQUE INDEX index_fee_bands_key ON mobile_money_fee_bands(provider, operation, currency, minAmountMinor, effectiveFrom);

-- 4. Income sources with expectations
CREATE TABLE income_sources (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, currency TEXT NOT NULL,
  kind TEXT NOT NULL DEFAULT 'OTHER',          -- SALARY | BUSINESS | CASUAL | TRANSFER_IN | OTHER
  accountId INTEGER REFERENCES accounts(id) ON DELETE RESTRICT,
  frequency TEXT NOT NULL DEFAULT 'IRREGULAR', intervalCount INTEGER NOT NULL DEFAULT 1,
  anchorDate TEXT NOT NULL DEFAULT '', anchorDay INTEGER NOT NULL DEFAULT 0,      -- -1 = last day
  expectedMinMinor INTEGER NOT NULL DEFAULT 0, expectedTypicalMinor INTEGER NOT NULL DEFAULT 0,
  expectedMaxMinor INTEGER NOT NULL DEFAULT 0, status TEXT NOT NULL DEFAULT 'ACTIVE',
  createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL);
CREATE UNIQUE INDEX index_income_sources_name_currency ON income_sources(name, currency);
CREATE INDEX index_income_sources_accountId ON income_sources(accountId);
ALTER TABLE income ADD COLUMN incomeSourceId INTEGER REFERENCES income_sources(id) ON DELETE RESTRICT;
CREATE INDEX index_income_incomeSourceId ON income(incomeSourceId);
INSERT INTO income_sources (name,currency,kind,frequency,createdAt,updatedAt)
  SELECT DISTINCT trim(source), currency, 'OTHER', 'IRREGULAR', strftime('%s','now')*1000, strftime('%s','now')*1000
  FROM income WHERE trim(source) <> '';
UPDATE income SET incomeSourceId = (SELECT s.id FROM income_sources s WHERE s.name=trim(income.source) AND s.currency=income.currency);
-- expectations stay 0 (unknown) until the user sets/accepts history-derived suggestions; nothing invented.

-- 5. Recurrence anchors (fix drift) — backfill anchor = current nextDate (best available truth)
ALTER TABLE recurring_transactions ADD COLUMN anchorDate TEXT NOT NULL DEFAULT '';
ALTER TABLE recurring_transactions ADD COLUMN occurrenceIndex INTEGER NOT NULL DEFAULT 0;
ALTER TABLE recurring_transactions ADD COLUMN accountId INTEGER REFERENCES accounts(id) ON DELETE RESTRICT;
ALTER TABLE recurring_transactions ADD COLUMN incomeSourceId INTEGER REFERENCES income_sources(id) ON DELETE RESTRICT;
UPDATE recurring_transactions SET anchorDate = nextDate;
ALTER TABLE financial_reminders ADD COLUMN anchorDate TEXT NOT NULL DEFAULT '';
UPDATE financial_reminders SET anchorDate = dueDate;
-- (indexes for the two new FK columns)

-- 6. Protect category history
ALTER TABLE ledger_transactions ADD COLUMN categoryNameSnapshot TEXT NOT NULL DEFAULT '';
UPDATE ledger_transactions SET categoryNameSnapshot =
  COALESCE((SELECT name FROM budget_categories c WHERE c.id = ledger_transactions.categoryId), '');
-- Repository change (same release): "Delete category" becomes ARCHIVE when referenced; hard delete only if unreferenced.
ALTER TABLE ledger_transactions ADD COLUMN voidedAt INTEGER;          -- void instead of delete
ALTER TABLE ledger_transactions ADD COLUMN voidReason TEXT NOT NULL DEFAULT '';
ALTER TABLE income ADD COLUMN status TEXT NOT NULL DEFAULT 'POSTED';
ALTER TABLE income ADD COLUMN voidedAt INTEGER;

-- 7. Budget periods: planned vs actual per period
CREATE TABLE budget_periods (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  budgetId INTEGER NOT NULL REFERENCES budgets(id) ON DELETE RESTRICT,
  periodStart TEXT NOT NULL, periodEnd TEXT NOT NULL,
  plannedIncomeMinor INTEGER NOT NULL, savingsAllocationMinor INTEGER NOT NULL, debtAllocationMinor INTEGER NOT NULL,
  status TEXT NOT NULL DEFAULT 'OPEN',            -- OPEN | CLOSED
  closedAt INTEGER, actualSnapshot TEXT NOT NULL DEFAULT '',   -- frozen actuals JSON at close
  createdAt INTEGER NOT NULL);
CREATE UNIQUE INDEX index_budget_periods_budgetId_periodStart ON budget_periods(budgetId, periodStart);
CREATE TABLE budget_period_category_plans (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  periodId INTEGER NOT NULL REFERENCES budget_periods(id) ON DELETE RESTRICT,
  categoryId INTEGER REFERENCES budget_categories(id) ON DELETE SET NULL,
  categoryNameSnapshot TEXT NOT NULL, allocationType TEXT NOT NULL, basisPoints INTEGER NOT NULL DEFAULT 0,
  plannedMinor INTEGER NOT NULL);
CREATE UNIQUE INDEX index_bpcp_period_category ON budget_period_category_plans(periodId, categoryId);
CREATE INDEX index_bpcp_categoryId ON budget_period_category_plans(categoryId);
INSERT INTO budget_periods (budgetId,periodStart,periodEnd,plannedIncomeMinor,savingsAllocationMinor,debtAllocationMinor,status,createdAt)
  SELECT id,startDate,endDate,incomeMinor,savingsAllocationMinor,debtAllocationMinor,
         CASE status WHEN 'ARCHIVED' THEN 'CLOSED' ELSE 'OPEN' END, createdAt FROM budgets;
-- Percentage limit resolved exactly like BigDecimal HALF_UP for non-negative values: (income*bp + 5000) / 10000
-- (overflow guard: verify income*bp < 2^63 in Kotlin/Java pre-check; abort migration otherwise)
INSERT INTO budget_period_category_plans (periodId,categoryId,categoryNameSnapshot,allocationType,basisPoints,plannedMinor)
  SELECT p.id, c.id, c.name, c.allocationType, c.allocationPercentBasisPoints,
         CASE c.allocationType WHEN 'PERCENTAGE' THEN (b.incomeMinor * c.allocationPercentBasisPoints + 5000) / 10000 ELSE c.limitMinor END
  FROM budget_categories c JOIN budgets b ON b.id=c.budgetId JOIN budget_periods p ON p.budgetId=b.id;
ALTER TABLE ledger_transactions ADD COLUMN budgetPeriodId INTEGER REFERENCES budget_periods(id) ON DELETE RESTRICT;
UPDATE ledger_transactions SET budgetPeriodId = (SELECT id FROM budget_periods p WHERE p.budgetId = ledger_transactions.budgetId)
  WHERE budgetId IS NOT NULL;
-- (same for income.budgetPeriodId; indexes)

-- 8. Scenarios: base + variant + deltas, budget link, income range
ALTER TABLE scenario_plans ADD COLUMN kind TEXT NOT NULL DEFAULT 'BASE';            -- BASE | VARIANT
ALTER TABLE scenario_plans ADD COLUMN baseScenarioId INTEGER REFERENCES scenario_plans(id) ON DELETE RESTRICT;
ALTER TABLE scenario_plans ADD COLUMN incomeMinMinor INTEGER NOT NULL DEFAULT 0;
ALTER TABLE scenario_plans ADD COLUMN incomeMaxMinor INTEGER NOT NULL DEFAULT 0;
UPDATE scenario_plans SET incomeMinMinor = incomeMinor, incomeMaxMinor = incomeMinor;   -- typical = existing incomeMinor
ALTER TABLE scenario_items ADD COLUMN itemKey TEXT NOT NULL DEFAULT '';
UPDATE scenario_items SET itemKey = lower(hex(randomblob(16)));                       -- stable key for deltas
ALTER TABLE scenario_items ADD COLUMN byMonthDay INTEGER NOT NULL DEFAULT 0;
ALTER TABLE scenario_items ADD COLUMN accountId INTEGER REFERENCES accounts(id) ON DELETE SET NULL;
CREATE UNIQUE INDEX index_scenario_items_itemKey ON scenario_items(itemKey);
CREATE INDEX index_scenario_plans_baseScenarioId ON scenario_plans(baseScenarioId);
CREATE TABLE scenario_deltas (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  scenarioId INTEGER NOT NULL REFERENCES scenario_plans(id) ON DELETE RESTRICT,   -- the VARIANT
  position INTEGER NOT NULL, deltaType TEXT NOT NULL,
  -- SET_ITEM_AMOUNT | SCALE_ITEMS | ADD_ITEM | REMOVE_ITEM | SET_INCOME | ADD_INCOME | ADD_LOAN | ONE_OFF
  targetItemKey TEXT NOT NULL DEFAULT '', targetCategory TEXT NOT NULL DEFAULT '',
  estimateType TEXT NOT NULL DEFAULT 'ALL', amountMinor INTEGER, basisPoints INTEGER,
  payload TEXT NOT NULL DEFAULT '{}',          -- typed JSON for ADD_ITEM template / ADD_LOAN terms, versioned
  label TEXT NOT NULL DEFAULT '', createdAt INTEGER NOT NULL, removed INTEGER NOT NULL DEFAULT 0);
CREATE UNIQUE INDEX index_scenario_deltas_scenario_position ON scenario_deltas(scenarioId, position);
ALTER TABLE budgets ADD COLUMN sourceScenarioId INTEGER REFERENCES scenario_plans(id) ON DELETE SET NULL;
ALTER TABLE budgets ADD COLUMN sourceRevisionId INTEGER REFERENCES scenario_revisions(id) ON DELETE SET NULL;
ALTER TABLE budgets ADD COLUMN sourceEstimateType TEXT NOT NULL DEFAULT '';
-- No heuristic backfill of sourceScenarioId (name/description matching is unreliable) — leave NULL.

-- 9. Debt terms, schedules, principal/interest split, charges
ALTER TABLE debts ADD COLUMN interestMethod TEXT NOT NULL DEFAULT 'NONE';   -- NONE | REDUCING_BALANCE | FLAT | FIXED_FEE
ALTER TABLE debts ADD COLUMN termPeriods INTEGER NOT NULL DEFAULT 0;
ALTER TABLE debts ADD COLUMN firstDueDate TEXT NOT NULL DEFAULT '';
ALTER TABLE debts ADD COLUMN accountId INTEGER REFERENCES accounts(id) ON DELETE RESTRICT;
ALTER TABLE debt_payments ADD COLUMN principalMinor INTEGER NOT NULL DEFAULT 0;
ALTER TABLE debt_payments ADD COLUMN interestMinor INTEGER NOT NULL DEFAULT 0;
ALTER TABLE debt_payments ADD COLUMN feeMinor INTEGER NOT NULL DEFAULT 0;
UPDATE debt_payments SET principalMinor = amountMinor;        -- history: all past payments were principal-only by app rule
CREATE TABLE debt_charges (                                     -- interest accrual / penalties / fees raise the balance
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, clientReference TEXT NOT NULL,
  debtId INTEGER NOT NULL REFERENCES debts(id) ON DELETE RESTRICT,
  type TEXT NOT NULL, amountMinor INTEGER NOT NULL, date TEXT NOT NULL, notes TEXT NOT NULL DEFAULT '', createdAt INTEGER NOT NULL);
CREATE UNIQUE INDEX index_debt_charges_clientReference ON debt_charges(clientReference);
CREATE INDEX index_debt_charges_debtId ON debt_charges(debtId);
CREATE TABLE debt_schedule_entries (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  debtId INTEGER NOT NULL REFERENCES debts(id) ON DELETE RESTRICT,
  scheduleVersion INTEGER NOT NULL, installmentNo INTEGER NOT NULL, dueDate TEXT NOT NULL,
  openingMinor INTEGER NOT NULL, interestMinor INTEGER NOT NULL, principalMinor INTEGER NOT NULL,
  paymentMinor INTEGER NOT NULL, closingMinor INTEGER NOT NULL, createdAt INTEGER NOT NULL);
CREATE UNIQUE INDEX index_dse_debt_version_no ON debt_schedule_entries(debtId, scheduleVersion, installmentNo);
-- Balance rule (repository): outstanding = original + Σcharges − Σprincipal; payment ≤ outstanding + accrued interest.

-- 10. Generic audit log (written by repositories, same transaction as the change)
CREATE TABLE audit_log (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, entityTable TEXT NOT NULL, entityId INTEGER NOT NULL,
  action TEXT NOT NULL, beforeJson TEXT NOT NULL DEFAULT '', afterJson TEXT NOT NULL DEFAULT '',
  reason TEXT NOT NULL DEFAULT '', createdAt INTEGER NOT NULL);
CREATE INDEX index_audit_log_entity ON audit_log(entityTable, entityId);

PRAGMA foreign_key_check;   -- in code: if any row returned -> throw IllegalStateException (rolls back migration)
```

Note on `ALTER … ADD COLUMN … REFERENCES`: SQLite allows it when the column default is NULL, and the FK then appears in `PRAGMA foreign_key_list`, which Room validates. The Room entity must declare the same `@ForeignKey`, `@Index` and `@ColumnInfo(defaultValue)`. Otherwise `runMigrationsAndValidate` fails, and that failure is exactly what the tests should catch.

### Same-release code changes required for safety
- **Backup format 4.** Decode must supply defaults for fields that are absent when `formatVersion < 4`, then run the same backfill logic in Java: create accounts per currency, snapshot category names, split debt payments as principal. Add export size guards (refuse or warn above 20 MB). Compact output: drop `toString(2)`, and optionally gzip. Add a reconciliation check on restore (Σpayments vs outstanding).
- **Category delete → archive.** Recurring schedules switch to anchor-based dates. Edits to debts and goals go through repository transactions that recompute balances from history.
- **Delete → void.** Hard delete is replaced by void for ledger, income and transfers. The DAO `update/delete` methods for `debt_payments` and `savings_contributions` are removed, or made package-private and audited.
- **Daily checklist** inserts only occurring items. Scenario and daily payments get `accountId`, plus `budgetId`/`budgetPeriodId`/`categoryId` when a linked budget covers the date.

### Later (v5, table rebuilds)
- Change `scenario_actuals.transactionId` from CASCADE to RESTRICT with void semantics.
- Change `scenario_items`/`scenario_revisions` from CASCADE to RESTRICT.
- Add a FK on `daily_scenario_sessions.sourceRevision`.
- Optionally unify money movements into one `journal_entries` table (double-entry: account, amount ±, type), with income/expense/transfer/debt/savings as typed views. Optionally add SQLCipher (`net.zetetic:sqlcipher-android` + `SupportOpenHelperFactory`, passphrase in Android Keystore) with an encrypt-in-place migration (`sqlcipher_export`).

## B.6 Migration testing approach
1. Add `androidTestImplementation("androidx.room:room-testing:2.8.5")` and expose the schemas to the tests with `sourceSets["androidTest"].assets.srcDir("$projectDir/schemas")`.
2. Use `MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FinanceDatabase.class)`. For each start version (1, 2, 3):
   - `createDatabase(name, v)` and seed **every** table with realistic rows via raw SQL. Seeds must include:
     - multi-currency rows (UGX, USD);
     - `paymentMethod` values Cash, Mobile Money and Bank transfer;
     - percentage and fixed categories, including the rounding case `income=101, bp=3333 → 34`;
     - an archived budget;
     - a debt with payments, and a goal with signed contributions;
     - an uncategorised expense, and an expense whose category was already deleted (categoryId NULL);
     - recurring entries with `nextDate=…-31`;
     - scenario plan, items, revisions and actuals;
     - daily session, items, records and history, including a RESTRICT-linked payment.
   - Run `runMigrationsAndValidate(name, 4, true, MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)`.
3. Assertions:
   - Row counts per table are unchanged.
   - **Per-currency sums are unchanged**: Σincome, Σexpenses, Σdebt payments, Σcontributions, all-time available cash = Σ account balances.
   - Every money row has a non-null `accountId`.
   - `categoryNameSnapshot` equals the old category name.
   - `budget_period_category_plans.plannedMinor` == `BudgetCalculations.categoryLimit(...)` for every category (Java vs SQL rounding parity).
   - `debt_payments.principalMinor == amountMinor`.
   - `recurring.anchorDate == old nextDate`.
   - `PRAGMA foreign_key_check` is empty.
   - Room opens the migrated database (`Room.databaseBuilder(...).addMigrations(...).build().getOpenHelper().getWritableDatabase()`), and repository reads and computed dashboards return the same values as before migration.
4. Failure path: seed a deliberately orphaned row (FKs off) and assert that the migration throws and the v3 file is unchanged (rollback).
5. Backups: restore golden backup files of formats 1, 2 and 3 (checked into `androidTest/assets`) into v4 and compare the totals. Export v4 → restore v4 round-trip. Check the size guard.
6. Extend `tools/verify_scenario_schema.py` with the paths 3→4, 2→4 and 1→4 and seeds for **all** tables, and keep it in CI as a fast pre-check. Room's exported 4.json stays the authority.
7. Property test (JVM): random ledgers → migrate in-memory SQLite (python or Robolectric) → the invariants in item 3 hold.
8. Upgrade smoke test on a real device or emulator: install a v3 APK, add data, install the v4 APK over it, and verify there was no data loss.

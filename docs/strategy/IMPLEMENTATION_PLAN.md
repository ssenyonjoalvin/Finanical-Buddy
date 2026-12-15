# Implementation plan: benchmarking and improvement programme

**Date:** 2026-12-14. **Status: awaiting approval. No production code has been changed.**
The root `IMPLEMENTATION_PLAN.md` records the original build and is left unchanged.

**Rules (brief §11):**
- Small, testable stages.
- Preserve working features.
- Money in `long` minor units or BigDecimal only.
- Migrations for every schema change.
- Run the app and verify before calling anything done.

**Starting baseline (verified 2026-12-14):**
- `assembleDebug` passes.
- 49/49 unit tests pass.
- 33/34 instrumented tests pass on a Pixel 3a (Android 12). The smoke test failure is likely because the device was locked; re-run to confirm.

## Phase 0: Hardening (P0). About 2 weeks

| Stage | Work (Roadmap ID) | Tests first (A6) | Done when |
|---|---|---|---|
| 0.1 | Re-run NavigationSmokeTest unlocked; add a test DB seam so Espresso never touches real data | Smoke passes on a clean test DB | 34/34 green |
| 0.2 | `FLAG_SECURE`, hide dialogs while locked, grace period, keep the unlocked state across rotation (R0.4); remove INTERNET and bundle the splash image (R1.11) | Flag assertion; manual Recents check; manifest check | No financial UI visible while locked; APK has no INTERNET permission |
| 0.3 | `room-testing` + `MigrationTestHelper` 1→2, 2→3, 1→3 with seeded rows in every table (R0.6) | These *are* the tests | Pass on device |
| 0.4 | Backup format 4 decoder with defaults, export size guard, golden v1/v2/v3 files (R0.5); CSV negatives fix (D18); report text out of the Bundle (D14) | Golden restores; CSV unit tests | Old backups restore; large export does not crash |
| 0.5 | RecurrenceEngine with anchors (interim anchor from the earliest posted occurrence); "Needs attention" state + notification instead of silent disable; skip-and-flag bad rows; catch-up preview above N occurrences (R0.1, D13). **Update the existing test that asserts drift.** | 31st → 28/29 Feb → 31 Mar → 30 Apr; disable notifies; idempotent re-run | Unit + RecurrenceDatabaseTest green |
| 0.6 | Category archive (hide, keep the FK); goal/debt edits via repository transactions; remove or lock payment-history edit/delete; balance-recompute check on startup and restore (R0.2 interim, R0.3) | Delete-category keeps history; stale edit does not overwrite the balance; recompute equals cached | FinanceDatabaseTest extended, green |

**Gate 0:** all suites green, migration tests in place, P0 list closed, `TESTING_REPORT.md` updated with real output.

> **Status 2026-12-14: Phase 0 complete. Gate 0 passed.** 65/65 unit tests and 52/52 device tests pass (see the root TESTING_REPORT.md).
> - **Deviation, approved by the product owner:** recurrence anchors were added as a real column (schema **v4**) instead of the interim code-only fix. That fix would have silently undone user edits to schedule dates.
> - **Consequence:** the larger additive schema described as "v4" in Phase 2 and in the Architecture plan §6.1 is now **v5**. Table rebuilds move to v6.
> - **Changed behaviour:** stage 0.6 implemented "category archive" as "categories in use cannot be deleted". A real archive flag comes with the v5 schema.
> - **Still manual:** the app-lock credential, grace-period and notification checks are listed in TESTING_REPORT.md.

## Phase 1: Engine correctness. About 2 weeks

| Stage | Work | Tests first | Done when |
|---|---|---|---|
| 1.1 | `Clock`, `DateRange`, `Windows` (calendar month, ISO week, next 7, year, next 12) | Window boundary tests incl. leap year and ISO week 53 | — |
| 1.2 | Arithmetic occurrence generation; cap only on DAILY; no 5-year limit (D10, D17) | All 14 ScenarioCalculationsTest + new regressions | Old tests unchanged and green |
| 1.3 | `ScenarioEngine.project/compare/toProposedBudget` (pure); ScenarioScreen calls it; projection anchored "as of today" and full month for income and spending (D9) | Spec §3.2 worked example exact; D9/D10 regressions | UI shows correct numbers on device |
| 1.4 | Daily checklist plans only occurring items (D12) | Saturday/monthly-item tests | DailyScenarioRepositoryTest green |
| 1.5 | Month-end forecast = scheduled + discretionary pace (D11) | Rent-on-the-1st regression | Dashboard sane |

**Gate 1:** device check that the Scenario detail totals match the spec example.

> **Status 2026-12-14: Phase 1 complete. Gate 1 passed.** `ScenarioScreenDeviceTest` reads the spec's totals from the screen on the Pixel 3a. 87/87 unit tests and 54/54 device tests pass.
> - **Deviation:** MONTHLY items stay on the "first applicable day of each month" rule. It is already drift-free, and the plan required the original tests to stay unchanged. `plusMonths` from a chosen day of the month needs the `byMonthDay` field, which arrives with the v5 schema (Phase 2).
> - **Not yet done:** the `Clock` abstraction is covered by passing an explicit as-of date into the engine. Income sources and the passed/remaining income split come with v5.

## Phase 2: Schema v4 and write path. About 2–3 weeks

| Stage | Work | Tests first | Done when |
|---|---|---|---|
| 2.1 | Lead approves the final v4 SQL (Audit Appendix B §B.5) | — | Signed off |
| 2.2 | Entities + `Migration(3,4)` with backfill + `foreign_key_check` (R1.9) | MigrationTestHelper 1→4, 2→4, 3→4; per-currency sums unchanged; orphan-row rollback test; python verifier extended | Green on device; upgrade smoke test (install the v3 APK, add data, install v4) |
| 2.3 | Backup format 4 encode/decode of the new tables | v4 round trip; v1–v3 goldens restore into v4 | Green |
| 2.4 | `LedgerWriter` and the other use cases as the only write path; workers on the serial executor (R1.12) | Validation tests per entity at repository level | MainActivity no longer calls `dao.insert/update` directly |
| 2.5 | Wallets UI (minimal): list, opening balance, default wallet on expense, transfer with fee | Transfer + fee atomicity | Device check |

**Gate 2:** no data loss on upgrade, verified on a real device with a populated v3 database.

> **Status 2026-12-14: stages 2.2–2.5 done** (schema numbered v5, see the Phase 0 note). 90/90 unit tests and 69/69 device tests pass. MainActivity has no direct DAO calls, and the worker runs on the serial executor (R1.12).
> - **Scope (approved split):** budget periods, scenario variants and deltas, income ranges per scenario, and loan schedules move to a later schema.
> - **Void instead of delete** applies to expenses and income. Schedules and reminders are still deleted, because they hold no history.
> - **`byMonthDay`** is stored but not yet used by the MONTHLY rule. It is wired in with the scenario-item form in Phase 3.

## Phase 3: Simulation (the differentiator). About 3–4 weeks

| Stage | Work | Tests first |
|---|---|---|
| 3.1 | Income sources with min/typical/max; scenario income from sources (R1.6) | Invariants; case pairing |
| 3.2 | AmortisationEngine REDUCING / FLAT / FIXED_FEE; debt payments with principal/interest split; accept interest-covering payments (R1.7, D8) | Spec §12.8 cases; effective-APR IRR consistency |
| 3.3 | Deltas + `apply` + `whatIf`; persistence of variants and deltas; Discard / Save as variant / Apply to base (R1.4) | Base deep-equality; Discard writes 0 rows; delta ordering; removed-target delta |
| 3.4 | Comparison (same currency, common window, Δ rows) (R1.5) | Currency isolation; common range |
| 3.5 | Cash-flow timeline (daily-grid minimum) + affordability (R1.8) | Spec §8 examples and edge cases |
| 3.6 | Scenario → linked budget; payments tagged to the budget (R1.13); forecast vs actual (R2.5) | 0 ledger rows on conversion; utilisation > 0 after a tagged payment |

An interim what-if sheet goes on the existing ScenarioScreen so the features are usable before the Phase 4 redesign.

**Gate 3:** all spec §12 criteria pass. Manual device demo of the brief's questions: rent 200k, purchase 500k, salary change, transport change, new loan.

> **Status 2026-12-15: done.** Stages 3.1–3.6 were built under schema v6, with the user's choices:
> - income lines belong to each plan;
> - loans cover both real debts and hypothetical what-ifs.
>
> Gate 3 was run on the phone. It found two problems, both fixed: income was counted for months before the plan started, and tables were cut off at the screen edge. See TESTING_REPORT.md.

## Phase 4: UX. About 4–6 weeks, incremental

1. U1–U3: extract helpers, controllers and the exporter.
2. U4: lock controller.
3. U5: Fragments + Navigation.
4. Scenario Planner screens S1–S8 (R2.3).
5. Quick-add (R2.2).
6. Home redesign (R2.4).
7. Debt planner (R2.6).
8. a11y/i18n (R2.7).
9. Presets and categories (R2.8).
10. Rolling budget periods (R2.9).

Each step: Espresso + AccessibilityChecks, rotation tests, and a manual device checklist (TalkBack, 200 % font, dark mode, 2 GB device with 10k transactions).

## Phase 5: Future (P3)

Research spikes first (A1):
- Play SMS policy and alternatives (R3.1).
- Statement formats (R3.2).

Then encryption at rest (R3.3) and recommendations (R3.4), prioritised by user feedback.

## Testing strategy (summary; full version in Audit Appendix A §C6)

| Level | Runs | Gate |
|---|---|---|
| JVM unit (domain, engines, exporters) | Every change | Required |
| ViewModel (InstantTaskExecutorRule, fake repo) | Every change | Required from Phase 2 |
| Room in-memory repository tests | Every change touching data | Required |
| MigrationTestHelper + golden backups | Every schema/backup change | Required |
| Espresso + AccessibilityChecks on a test DB | UI phases | Required from Phase 4 |
| Manual device checklist | End of each phase | Required |

## Learning-mode note (from the project owner's preferences)

You asked to write the key parts yourself. These are good candidates for `TODO(human)` hand-offs during implementation. Scaffolding, tests and wiring would be prepared for you.
1. `RecurrenceEngine.next()`: anchor-based monthly dates (Phase 0.5).
2. `Windows.calendarMonth/isoWeek`: date-range maths (Phase 1.1).
3. `ScenarioEngine.apply(base, deltas)`: the immutable delta application (Phase 3.3).
4. `AmortisationEngine.schedule()` for REDUCING loans (Phase 3.2).
5. `AffordabilityService.check()`: the verdict logic (Phase 3.5).

## Open decisions for the product owner

1. Approve the P0/P1 scope and phase order, or reprioritise.
2. Approve schema v4 in principle (additive; existing data backfilled).
3. Confirm the Home quick actions: *Add expense / Plan day / What-if / Transfer*, replacing Finora's Send/Receive.
4. Decide whether MoMo SMS capture (R3.1) is worth a policy investigation now or later.
5. Confirm the default buffer for affordability: for example, the larger of UGX 100,000 or 10 % of essential monthly spend.

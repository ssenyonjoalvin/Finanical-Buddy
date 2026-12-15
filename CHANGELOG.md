# Changelog

## Phase 3 simulation (schema v6) — 2026-12-15
- Schema v6 (`SchemaV6.MIGRATION_5_6`): `scenario_incomes`, `scenario_deltas`, `debt_terms`, `debt_installments`; plan `kind` (STANDALONE / BASE / VARIANT), `baseScenarioId`, `bufferMinor`; budget link to its plan, version and case; debt payments split into principal and interest. A plan's old single income becomes an "Expected income" line; old debt payments count as principal. Rolls back on any orphan row.
- Plan income: lines with lowest, usual and highest amounts, monthly (pay day), weekly or daily. Best case pairs the highest income with the lowest spending, worst the lowest with the highest. Income counts from the plan's first month onwards. Lines can be copied from income sources.
- Loans: reducing balance, flat rate or fixed fee, with a repayment schedule and the true yearly cost. A repayment pays interest due first, then principal; paying only the interest is accepted (fixes D8).
- What-if: try changes (amounts, % per category, new or stopped expenses, income, a loan, a one-off purchase, working days) without touching the plan. Discard, save as a what-if that follows its plan, or apply to the plan as one new version.
- Compare 2–4 plans in one currency over the same dates, with differences against a chosen plan, income left and lowest balance; CSV export.
- Cash flow from today's liquid wallets, day by day, with debt installments and goal contributions. "Can I afford it?" answers Yes / Yes, but… / Not yet and shows every term of the calculation.
- Payments made through a plan count towards the budget made from it (fixes D21). Planned vs actual per month and category.
- Tables in the planner fit the phone screen (Gate 3).

## Phase 2 wallets, transfers and a single write path (schema v5)
- Schema v5 (`MIGRATION_4_5`): wallets (`accounts`), `transfers`, `mobile_money_fee_bands`, `income_sources`, `audit_log`. Every money row gets a wallet: Cash per currency, plus Mobile Money and Bank inferred from the payment method. All wallets open at 0, so every existing total is unchanged. The upgrade runs `PRAGMA foreign_key_check` and rolls back completely on any orphan row.
- Void instead of delete: expenses and income are voided with a reason. They stay in Activity → Voided entries and count in no total. Every edit and void writes an `audit_log` entry holding the before and after values.
- Expenses keep the category name they had when recorded (`categoryNameSnapshot`).
- Transfers between wallets (for example cashing out at a mobile money agent) are neither income nor spending. The fee is an expense from the sending wallet. The transfer and its fee save together, a repeated Save cannot record twice, and they are voided together.
- Mobile money fee bands are entered by the user (the app ships no tariffs). A matching band fills in the transfer fee, and the user can change it.
- Wallet balances = opening balance + income − expenses − debt and savings payments ± transfers.
- Expense and income forms have a wallet choice.
- Backup format 5 includes the new tables. Formats 1–4 still restore and get the same wallet backfill as the upgrade.
- All screens write through validated repository methods (no direct DAO calls). The background worker shares the app's single write thread.

## Phase 1 engine correctness — 2026-12-14
- Scenario projections are anchored on today (or a chosen date) with whole-month spending vs monthly income (D9); windows: today, ISO week, next 7 days, month (so far / rest), year, next 12 months, average month.
- Weekly items repeat every 7 days from their first day and are never counted twice in a 7-day window (D10).
- The monthly day limit applies to daily items only (D17); the five-year projection limit is gone.
- One pure `ScenarioEngine` computes every scenario total (detail, comparison, saved versions, proposed budget). The spec's worked example is a unit test.
- Daily checklist copies only items planned for that date; non-planned days are refused with an explanation (D12).
- Month-end forecast counts scheduled bills once and extrapolates only day-to-day spending, from day 7 (D11).

## Phase 0 hardening — 2026-12-14
- Schema v4: recurrence `anchorDate`. Monthly/yearly entries no longer drift (31st → 28th); already drifted schedules are repaired by the migration.
- Recurring schedules are never silently disabled: NEEDS_ATTENTION status plus a notification. A broken schedule no longer blocks the others, and the worker stops retrying after 3 attempts.
- Entries missed for more than 31 days wait for review ("Record missed entries" / "Skip to today") instead of being posted automatically.
- App lock: screenshots and Recents thumbnail blocked (FLAG_SECURE). No re-prompt on rotation or within 60 s of a file-picker trip.
- Removed the INTERNET permission; the splash photo is bundled.
- Categories in use can no longer be deleted. Debt and savings payment history is append-only. Goal and debt edits cannot overwrite balances. Balance-vs-history check after restore.
- Backup format 4: compact, tolerant of fields added later, refuses exports that restore could not read (over 20 MB).
- CSV keeps negative amounts numeric. Report text is no longer stored in the saved-state Bundle.
- Tests: room-testing migration tests, RecurrenceEngineTest, an in-memory database for UI tests. 65 unit and 52 device tests pass.

## 1.0 development � 2026-11-03
- Replaced Compose starter with Java/XML ViewBinding Material navigation and offline MVVM/Room architecture.
- Added independent budgets, fixed/percentage categories, validation, archive/restore, atomic plan duplication and comparisons.
- Added income/expense management, search/filters, payment methods and atomic income allocation across budgets.
- Added actual-data dashboard, charts, financial insights and CSV/PDF export.
- Added atomic debt repayments and savings contributions/withdrawals with history and estimates.
- Added idempotent recurring income/expenses, configurable local notifications, backup/restore and optional device-credential app lock.
- Added 19 passing pure-domain tests and 16 Android tests awaiting execution.
- Release validation incomplete: Android build blocked by unavailable offline dependencies; see TESTING_REPORT.md.

# Database schema

Room schema version 4 (19 tables); generated JSON under app/schemas is the authoritative column/index representation. Migrations: 1→2 scenario planner, 2→3 daily tracker (see SCENARIO_PLANNER.md, DAILY_TRACKER.md), 3→4 recurrence anchors. Every path is covered by `MigrationTest` (MigrationTestHelper) on a device.

| Entity | Purpose / relationships |
|---|---|
| User | Optional local profile parent |
| Budget | Independent currency, period, status, planned income/savings/debt allocation |
| BudgetCategory | Budget FK, fixed minor-unit or basis-point allocation |
| Income | Actual positive income, optional budget FK, source/date/frequency |
| LedgerTransaction | Expense ledger, optional budget and category FKs, payment method/date |
| Debt | Creditor, original/outstanding balance, optional interest basis points, payment terms |
| DebtPayment | Debt FK restricted deletion; optional budget FK; append-only repayment |
| SavingsGoal | Target/current balance, planned monthly contribution and deadline |
| SavingsContribution | Goal FK restricted deletion; signed contribution or withdrawal |
| RecurringTransaction | Recurrence definition, next occurrence and `anchorDate` (v4). Status ACTIVE, NEEDS_ATTENTION (cannot post, e.g. budget ended) or CATCH_UP (missed entries awaiting review) |
| FinancialReminder | Optional budget/debt/goal links, scheduling metadata and `anchorDate` (v4) |

Records use generated primary keys, createdAt/updatedAt audit timestamps and appropriate foreign-key indexes. Monetary records retain currency. Ledger client identifiers prevent duplicate inserts where provided. Category deletion detaches historical expenses, preserving financial history. Normal UI archives budgets instead of deleting them. Repayment and savings updates execute in a Room transaction.

## Version 4 (recurrence anchors)

`MIGRATION_3_4` adds `anchorDate TEXT NOT NULL DEFAULT ''` to `recurring_transactions` and `financial_reminders`. Reminders take their due date as anchor. Schedules take their next date, except schedules that had already drifted to the 28th–30th from a later day: their earliest posted entry becomes the anchor and the next date moves to the anchored day of the same month. Nothing is posted or deleted by the migration. Backups from formats 1–3 restore with an empty anchor, which means "use the next date".

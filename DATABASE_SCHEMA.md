# Database schema

Room schema version 6 (28 tables); generated JSON under app/schemas is the authoritative column/index representation. Migrations: 1→2 scenario planner, 2→3 daily tracker (see SCENARIO_PLANNER.md, DAILY_TRACKER.md), 3→4 recurrence anchors, 4→5 wallets and void, 5→6 simulation. Every path is covered by `MigrationTest` (MigrationTestHelper) on a device.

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

| Account (v5) | Wallet: Cash, Mobile money, Bank, SACCO or Other. One currency, an opening balance and date, `liquid` (counts as available), ACTIVE or ARCHIVED. Unique (name, currency) |
| Transfer (v5) | Money moved between two wallets of the same currency. Optional `feeTransactionId` (unique) pointing to the fee expense on the sending wallet. POSTED or VOID |
| MobileMoneyFeeBand (v5) | User-entered tariff: provider, operation (SEND, WITHDRAW, PAY), amount range, fee, effective-from date |
| IncomeSource (v5) | Named income (unique per currency) with an optional default wallet and an expected min ≤ typical ≤ max |
| AuditEntry (v5) | `audit_log`: table, row id, action (UPDATE, VOID, ARCHIVE, RESTORE), before/after JSON and reason |

Records use generated primary keys, createdAt/updatedAt audit timestamps and appropriate foreign-key indexes. Monetary records retain currency. Ledger client identifiers prevent duplicate inserts where provided. Category deletion detaches historical expenses, preserving financial history. Normal UI archives budgets instead of deleting them. Repayment and savings updates execute in a Room transaction.

## Version 4 (recurrence anchors)

`MIGRATION_3_4` adds `anchorDate TEXT NOT NULL DEFAULT ''` to `recurring_transactions` and `financial_reminders`. Reminders take their due date as anchor. Schedules take their next date, except schedules that had already drifted to the 28th–30th from a later day: their earliest posted entry becomes the anchor and the next date moves to the anchored day of the same month. Nothing is posted or deleted by the migration. Backups from formats 1–3 restore with an empty anchor, which means "use the next date".

## Version 5 (wallets, transfers, void, audit)

`SchemaV5.MIGRATION_4_5` makes only additive changes, in one transaction:
1. It creates the five tables above.
2. It adds nullable `accountId` (FK, ON DELETE RESTRICT) to expenses, income, debt payments, savings contributions and schedules. It also adds `categoryNameSnapshot`, `voidedAt` and `voidReason` to expenses; `incomeSourceId`, `status` (default POSTED), `voidedAt` and `voidReason` to income; and `itemKey` and `byMonthDay` to scenario items.
3. It backfills only rows that still have no wallet:
   - A Cash wallet is created for each currency. Its opening date is the earliest money row.
   - Mobile Money and Bank wallets are created where a payment method names them ("Mobile Money"; "Bank transfer" or "Debit card").
   - Every row is linked to a wallet.
   - Category names are copied onto expenses.
   - An income source is created for each distinct trimmed `source`.
   - Every scenario item gets a random `itemKey`.
4. It runs `PRAGMA foreign_key_check`. On any violation it throws "Upgrade stopped: … Your data is unchanged.", and the transaction leaves the database at version 4.

Totals read posted rows only (`status = 'POSTED'`). Backups export every row, voided ones included. `getAll*` DAO queries exist for that.

## Version 6 (simulation)

`SchemaV6.MIGRATION_5_6`, in one transaction:
1. New tables:
   - `scenario_incomes`: a plan's income lines. Frequency MONTHLY / WEEKLY / DAILY, `byMonthDay`, min ≤ typical ≤ max, unique `incomeKey`, optional income source.
   - `scenario_deltas`: a what-if's changes. Type, target key and JSON values, unique (plan, position).
   - `debt_terms`: one per debt. REDUCING (rate per year) / FLAT (rate per installment) / FIXED_FEE, count, frequency, first due date, fees.
   - `debt_installments`: the repayment schedule, unique (debt, number).
2. Added columns:
   - `scenario_plans`: `kind`, `baseScenarioId` (RESTRICT), `bufferMinor`.
   - `budgets`: `sourceScenarioId`, `sourceRevisionId` (SET NULL) and `sourceCase`.
   - `debt_payments`: `principalMinor` and `interestMinor`.
3. Backfill:
   - Old payments count as principal.
   - A plan with a fixed income gets one MONTHLY "Expected income" line on day 1 with min = typical = max. The old columns are then cleared.
4. `PRAGMA foreign_key_check`: any orphan row rolls back the upgrade.

Backups are format 6. Formats 1–5 restore with the same backfill. Verified on the phone with a real v5 database: 414 values identical across 24 tables.


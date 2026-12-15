# Architecture

FinanceBuddy is an offline Android application. Java Activity + XML ViewBinding renders state from an AndroidViewModel. Room LiveData updates a combined observable state; Room is the source of truth. FinanceRepository serializes writes on a background executor. Database transactions atomically append repayment/contribution history and change cached balances.

Packages: `ui` presentation and ViewModel; `domain` pure financial calculations; `data` Room database, DAO, repository; `data.entity` normalized persistence records. Future sync/auth should sit behind the repository; no financial data leaves the app automatically.

Money is signed 64-bit currency minor units. Parsing and percentage calculations use BigDecimal and explicit currency scale, rejecting excess precision and checked arithmetic overflow. ISO local dates represent financial dates; epoch milliseconds represent audit timestamps. Reports use inclusive date boundaries and one currency at a time.

Budget income is a plan, distinct from actual recorded income. Category allocations are plans, distinct from actual expenses. Debt/savings movements have their own history. Budgets are archived for historical reporting. Parent deletion is restricted or nullable references are set null to preserve ledgers.

Writes go through repository methods only; the UI never calls the DAO. Money rows go through `data/LedgerWriter`, the single place that assigns a wallet, snapshots the category name, links the income source and writes the audit log. Expenses and income are voided, never deleted. All writes run on the repository's single-thread executor (`execute`, or `runSerially` for background workers), so a restore never interleaves with other writes. Wallet balances and fee suggestions are pure functions in `data/WalletMath`.

The database schema is version 6. Exported schemas are retained under app/schemas and packaged into the test APK. Every version change needs an explicit migration, a `MigrationTest` path from every older version, and backup-format handling (`FinanceBackup.FIELD_INTRODUCED_IN`); destructive fallback is prohibited. Recurrence dates come from `domain/RecurrenceEngine` (anchor-based). UI tests use `FinanceRepository.useInMemoryDatabaseForTesting` and never touch real records. Improvement plans live in docs/strategy/.

Simulation (Phase 3) is pure Java in `domain` and has no Android or Room dependencies:
- `WhatIf`: an immutable plan plus ordered changes.
- `ScenarioEngine`: projections and comparisons.
- `AmortisationEngine`: loan schedules, true cost and the repayment split.
- `PlanComparison`, `CashFlow`, and `ForecastVsActual`.

The `data` layer converts rows into these values:
- `ScenarioRepository.resolve`: a variant is its base as it is now, with its saved changes applied.
- `CashFlowInputs` and `BudgetLinks`.

Nothing in the simulation writes money rows. Only an explicit "Apply to base" or "Save as a what-if" writes plan rows.


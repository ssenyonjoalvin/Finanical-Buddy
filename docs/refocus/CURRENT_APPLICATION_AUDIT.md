# Current application audit (December 2026)

FinanceBuddy is an offline Android app with this stack:

- **Language and UI:** Java 11, XML layouts with ViewBinding, Material 3.
- **Architecture:** MVVM, with AndroidViewModel and LiveData.
- **Storage:** a Room database at schema v8. Every schema change has a migration.
- **Background work:** WorkManager.

Money is stored as whole minor units (`long`), never as floats.

This audit looks at the app's state in three branches:

- `main`
- `phase-5-statement-import`: CSV import. Not merged yet.
- `phase-5-ui-refresh`: modern look. Not merged yet.

## 1. What exists today

| Area | What it does | Main code |
|---|---|---|
| **Home** | Balance hero, safe to spend today, quick actions, recent entries, totals, charts, budget health, insights, upcoming debt payments | `ui/main/OverviewScreen`, `OverviewCalculator`, `OverviewState` |
| **Wallets** | Wallets of type cash, mobile money, bank, SACCO or other, with an opening balance and a "counts as available" flag. Transfers with a fee, and mobile money fee bands. | `Account`, `Transfer`, `MobileMoneyFeeBand`, `WalletMath`, `WalletsScreen` |
| **Income** | Income records with a wallet and a saved income source. Income can be split across budgets. | `Income`, `IncomeSource`, `ActivityScreen.incomeForm/splitIncomeForm` |
| **Expenses** | Expense records with a wallet, a budget and category, and a payment method. Records are voided with a reason, never deleted. Audit trail. Quick-add sheet with limit warnings. | `LedgerTransaction`, `LedgerWriter`, `AuditEntry`, `QuickExpenseSheet`, `ExpenseChecks` |
| **Budgets** | Budgets with categories (fixed or percentage), savings and debt reserves, repeating monthly periods with their own plans, close and reopen, trend, compare, duplicate. | `Budget`, `BudgetCategory`, `BudgetPeriod*`, `BudgetsScreen` |
| **Goals** | Savings goals with a target, a date, a monthly plan and a priority number. Contributions and withdrawals take money out of a wallet. | `SavingsGoal`, `SavingsContribution`, `GoalsScreen` |
| **Debts** | Creditor, original amount, outstanding balance, interest, minimum payment, frequency, deadline and priority. Repayments from a wallet. Optional loan terms with installments. Snowball or avalanche payoff planner. | `Debt`, `DebtPayment`, `DebtTerms`, `DebtInstallment`, `DebtPlanner`, `DebtsScreen`, `DebtPayoffCard` |
| **Scenarios** | What-if plans with items, income lines, loans and revisions. Compare plans, and propose a budget from one. | `ScenarioPlan`, `ScenarioItem`, `ScenarioIncome`, `ScenarioDelta`, `ScenarioScreen`, `ui/planner/*` |
| **Daily** | A day session copied from a scenario. Each item gets an outcome: paid as planned, paid less, paid more, free or avoided, or skipped. Unplanned extras, closing the day, and estimate vs actual. Only confirmed items post expenses. | `DailyScenarioSession`, `DailyScenarioItem`, `ActualExpenseRecord`, `DailyScenarioRepository`, `DailyTrackerScreen` |
| **Bills** | Recurring income and expenses, recorded on their date. Missed entries are offered for review, never posted silently. Reminders. | `RecurringTransaction`, `FinancialReminder`, `ScheduledFinanceWorker`, `SchedulesScreen` |
| **Import** | CSV statement import with duplicate detection, all or nothing (not merged yet). | `StatementImport`, `StatementImportScreen` |
| **More** | CSV and PDF report, JSON backup and restore, theme, daily reminder, device lock. | `MoreScreen`, `FinanceBackup`, `ReportExporter`, `AppSecurity` |

## 2. How well the app answers the five questions

| Question | Today | Gap |
|---|---|---|
| **What money do I have?** | Wallet total and safe to spend | Money saved into goals is **removed from wallets**, so wallet balances no longer match the real bank or mobile money balance (see bug 1 below). |
| **Where is it kept?** | Wallet list | There's no view of how much of each wallet is free and how much is reserved. |
| **What am I trying to achieve?** | Goals | No annual plan, wishlist, goal description or notes, goal reordering, or paused and not-started statuses. |
| **What do I owe and need to spend?** | Debts and bills | Debts **require** a deadline, a minimum payment and a frequency. The focus is on monthly schedules, not "clear one, then the next". |
| **What can I safely use?** | Safe to spend | It depends on **budget** reserves, so users who don't budget get a weaker number. There are no user-made reservations. |

## 3. Problems to fix first (P0)

1. **Saving into a goal lowers the wallet balance.** `WalletMath` subtracts `SavingsContribution` amounts from the wallet. Example: the bank holds 300,000, of which 200,000 is for land. The app shows the bank at 100,000, and the 200,000 sits in no wallet. Nothing is double counted, but the wallet no longer matches reality, and the brief needs reserved-but-still-there money.
2. **Debts complete automatically.** `FinanceRepository` line 857 sets `COMPLETED` as soon as the outstanding balance reaches 0. The brief wants the user to confirm first.
3. **Goal status gets overwritten.** Every contribution resets the status to `ACTIVE` or `COMPLETED`, so a paused goal can't stay paused.
4. **Daily items have no wallet choice.** Confirmed daily expenses go to the default wallet (`LedgerWriter.accountFor(null)`, which is Cash). Mobile money spending then shows on the wrong wallet.
5. **Two finished branches aren't merged** (import and the UI refresh). They need a full device test run before merging, so the new work starts from one base.

## 4. What to keep, simplify, combine, rename or replace

| Existing | Decision | Why |
|---|---|---|
| Room, migrations, backup, voiding, audit, LedgerWriter checks | **Keep** | They are the data-safety core. |
| Wallets, transfers, fee bands, income sources | **Keep, make central** | This is already most of "My Money". |
| Activity list | **Combine** into My Money | It's the history of the money. |
| Goals and contributions | **Keep, change the savings model** | Saving becomes a reservation inside a wallet (see the data model doc). |
| Budgets and categories | **Simplify and make optional** | The brief says not to force budgeting. Budgets move to Plan tools. Categories stay for expenses. |
| Debt planner (snowball, avalanche), loan terms, installments | **Keep but hide** behind "More options" on a debt | The user clears one debt at a time. Schedules become optional. |
| Scenarios (what-if) | **Keep, optional** | P2 forecasting lives under Plan tools. |
| Daily (scenario-based) | **Rename to Daily Routine** and give it its own templates | The engine is already right: planned vs actual, skip, extras, only confirmed items post. |
| Bills and reminders | **Keep** | Shown as "Coming up" on Home. |
| Import, export, backup, theme, lock | **Keep** in Settings | |
| Home's charts, budget health and insights | **Simplify** | Answer the seven dashboard questions first; details one tap away. |
| Annual plan, wishlist, reservations, debt confirmation, routine schedules | **New** | Not in the app today. |

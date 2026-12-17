# Implementation roadmap

Each stage lands as small commits on its own branch.

- **Per commit:** unit tests plus the affected device tests.
- **Per stage:** the full device suite before asking to merge.
- **Schema:** exactly one migration (v8 → v9), with migration tests that prove totals are unchanged.

## P0: protect data and fix critical bugs

| # | Work | Done when |
|---|---|---|
| 0.1 | Full device suite on `phase-5-statement-import`, then on `phase-5-ui-refresh`; merge both into `main` | Suite green; one base branch |
| 0.2 | Schema v9 migration: the new tables and columns, plus moving goal money into a "Savings (before update)" wallet with reservations | Migration tests: every wallet balance and total money unchanged; backup format 9; a format-8 backup restores |
| 0.3 | `WalletMath` stops subtracting savings; reservations, free and reserved amounts in the repository and `OverviewCalculator` | Invariant tests in the data model doc pass |
| 0.4 | Debts need confirmation to complete; goals keep the status the user set | Repository tests |

## P1: the core journey

| # | Work |
|---|---|
| 1.1 | **Money tab:** wallet cards with free and reserved amounts, combined history, the Income / Expense / Move / Allocate actions, and the new bottom navigation |
| 1.2 | **Allocate sheet** after income: actual payments vs reservations, and "still to decide" |
| 1.3 | **Goals:** description, notes, statuses, drag and Move up/down ordering, top-priority card, reserve or release, linked savings fund |
| 1.4 | **Savings** segment: funds, deposit and withdraw as transfers, which goal each fund serves |
| 1.5 | **Wishlist:** items, Start saving (becomes a goal), Bought it (records an expense), Drop |
| 1.6 | **Debts:** optional fields, ordering, Clear next card, Settle in full plus confirmation, a crossed-out Completed section; strategies and schedules behind "More options" |
| 1.7 | **Routine:** routine templates (`kind = ROUTINE`, days, wallet per item), today's checklist with one-tap confirm, edit the amount, skip, extra, wallet chip, day-end summary |
| 1.8 | **Annual plan:** create the plan for a year, carry over unfinished items, review progress since the start snapshot |

## P2: dashboard and planning

| # | Work |
|---|---|
| 2.1 | **Home** rebuilt around the seven questions. Charts and insights move behind "See details". |
| 2.2 | **Forecasts:** saving needed per month for a goal, time to a goal at a chosen rate, routine cost per week and month, money left after clearing a debt. Each one shows its assumptions. |
| 2.3 | **What-if:** existing scenarios under Plan tools, plus quick what-ifs from a goal or debt. Estimates only. |

## P3: optional

- Advanced reports.
- More import formats.
- Optional automation, such as routine reminders.
- Budgets polish.

## Final check

The 17-step journey in `PRODUCT_USER_JOURNEY.md` becomes one device test, `AnnualJourneyTest`, against the in-memory database. It asserts:

- the wallet balances
- free to use and reserved
- the debt crossed out after confirmation
- goal progress at each step

## Decisions needed before P0.2

1. **Savings model:** goals become **reservations inside wallets**. Existing goal money moves to one "Savings (before update)" wallet, so totals don't change.
2. **Navigation:** 5 tabs (Home, Money, Goals, Debts, Routine). Budgets and what-if move to Settings → Plan tools.
3. **Budgets become optional.** Expenses keep categories, and a budget isn't required.
4. **Debt completion** needs user confirmation. Schedules and strategies stay but are hidden.

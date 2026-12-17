# Product user journey

FinanceBuddy helps one person run their money around six things: **My Money, Goals, Savings, Wishlist, Debts and Daily Routine**. The app shows the numbers and the user makes every decision.

## Rules every journey follows

- **Only real events change balances.** Income, expenses, debt payments and transfers are real. Plans, estimates, wishlist items and reservations never change a wallet balance.
- **A reservation earmarks money without moving it.** "200,000 of the bank is for land" leaves the bank at 300,000 and shows 200,000 reserved and 100,000 free.
- **A transfer between wallets is never income or spending.** Only its fee is an expense.
- **Nothing is spread, deducted or completed automatically.** The app suggests; the user confirms.
- **History is never reset.** A new year starts a new plan, and old plans and records stay readable.

## The main journey (the acceptance test)

| # | User does | Screen | What the app records | What the user sees |
|---|---|---|---|---|
| 1 | Starts "My 2027 plan" | Plan → New annual plan | `AnnualPlan(2027)` with a snapshot of starting totals | A plan checklist: goals, wishlist, debts, wallets |
| 2–3 | Adds Land, Laptop, Apartment with costs and dates, then drags them into order | Goals → + Goal | `SavingsGoal` rows with a position and the plan | Ranked list; the #1 goal gets the green "Top priority" card |
| 4 | Adds Watch, Phone cover, E-bike | Goals → Wishlist → + Item | `WishlistItem(WANTED)` rows | A wishlist total that does **not** reduce available money |
| 5 | Records debts and picks which comes first | Debts → + Debt, drag to order | `Debt` rows with a position | "Clear next: <debt>" card |
| 6 | Creates Bank, MoMo, Cash and SACCO wallets with opening balances | Money → + Wallet | `Account` rows | Total money and each wallet's balance |
| 7 | Records salary into Bank and freelance pay into MoMo | Money → Income | `Income` rows with a source and wallet | Balances go up; then the "Decide what this money is for" sheet opens |
| 8 | Looks at the totals | Home / Money | — | Total money, reserved, **free to use**, broken down by wallet |
| 9 | Reserves 200k of Bank for Land, 60k for transport and rent, and pays 50k of a debt from MoMo | Allocate sheet | 2 `Reservation` rows and 1 `DebtPayment` | Bank stays 300k (200k+60k reserved, 40k free); MoMo goes down by 50k; the debt goes down |
| 10–11 | Opens "Normal working day", ticks 4 items, changes breakfast to 6,000 paid by MoMo, skips one, adds a 1,000 extra | Routine → Today | One `LedgerTransaction` per confirmed item, in its wallet | Expected 14,000 vs actual 13,000; done 4, skipped 1, extras 1 |
| 12 | Checks the wallets | Money | — | Cash and MoMo show the day's spending |
| 13–14 | Gets more income, opens the "Clear next" debt, taps **Settle in full** and picks the wallet | Debts → debt → Settle | `DebtPayment` for the whole outstanding balance | A "Mark <debt> as fully paid?" confirmation |
| 15 | Confirms | — | `Debt.status = COMPLETED`, `completedAt` set | The debt moves to Completed, crossed out and faded |
| 16 | Looks at Debts and Home | — | — | Debt remaining, the next debt to clear, the top goal |
| 17 | Reviews the plan | Plan → 2027 | — | Each goal's progress, debts cleared since 1 January, saved since 1 January |

## Smaller journeys

- **Wishlist to goal:** on a wishlist item, "Start saving" creates a goal with the same name and cost. The item becomes `SAVING` and links to the goal.
- **Wishlist to purchase:** "Bought it" opens the expense form with the cost filled in. Saving records the expense, sets the item to `PURCHASED` and, if it's linked to a goal, offers to release that goal's reservations.
- **Savings fund:** a savings fund is a wallet with the "savings" type that doesn't count as free money (for example the SACCO). Deposits into it are transfers. A goal can be linked to a fund, so its reservations default to that wallet.
- **Paying from a reservation:** when an expense or debt payment comes from a wallet with reserved money, the app asks "Use the money reserved for <purpose>?" Choosing yes reduces that reservation.
- **New year:** from 1 January, Home shows "Start your 2027 plan" once. Starting it offers to carry over unfinished goals and wishlist items, which the user ticks. Nothing is reset.
- **What-if (optional):** Plan → What-if, e.g. "if I save 300k a month, when do I reach the land?" Estimates are shown with their assumptions and never posted.

## What the user never has to do

- Create a budget before using the app.
- Set a monthly installment for a debt.
- Choose a percentage split for their income.
- Fill in more than a name and an amount for an everyday entry. Everything else has defaults.

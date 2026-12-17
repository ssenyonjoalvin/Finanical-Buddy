# Simplified navigation plan

## Bottom navigation (5 tabs)

| Tab | Answers | Contains |
|---|---|---|
| **Home** | How much do I have, and what's next? | Money hero (total, free to use, reserved), the month's in, spent and saved, top goal, next debt, coming up (bills and today's routine) |
| **Money** | Where is it kept, and where did it go? | Wallets with free and reserved amounts, the Income / Expense / Move / Allocate actions, and the activity history (search, filters) |
| **Goals** | What am I working towards? | Segments **Goals \| Savings \| Wishlist**, with the annual plan banner on top |
| **Debts** | What do I owe, and what's next to clear? | "Clear next" card, active debts in the user's order, completed debts (crossed out) |
| **Routine** | What does today cost? | Today's routine checklist, the list of routines, and weekly and monthly cost |

**Settings** opens from the gear icon on Home. It holds Bills & reminders, Import statement, Export, Backup & restore, Theme, Lock, and **Plan tools** (budgets, what-if scenarios, debt strategies).

**Floating +** shows on Home, Money and Routine and opens one sheet: Expense, Income, Move money, Allocate.

## Where today's screens go

| Today | New home | Change |
|---|---|---|
| Home tab | Home | Slimmer: no charts or budget health on first view; "See details" opens them |
| Plan tab: Budgets | Settings → Plan tools → Budgets | **Optional**; still works for people who want limits |
| Plan tab: Scenarios | Settings → Plan tools → What-if | Optional; estimates only |
| Plan tab: Daily | **Routine** tab | Renamed; its own routine templates |
| Activity tab | Money tab (lower half) | Combined |
| Goals \| Debts tab | Split into **Goals** (Goals \| Savings \| Wishlist) and **Debts** | Debts gets its own tab |
| More tab | Settings (gear on Home) | Same rows, minus the moved items |
| Wallets (inside More) | Money tab (top half) | Central |
| Bills (inside More) | Settings, plus a "Coming up" row on Home | |
| Annual plan | Goals tab banner, plus "Review 2027" in Settings → Plan tools | New |

## Rules

- Every main action is at most **2 taps** from Home: record an expense, record income, confirm a routine item, settle a debt, reserve for a goal.
- Back always returns to the previous screen. Tapping the current tab returns to its top.
- Deep links keep working: the existing `nav_*` ids map to the new tabs, so old notifications and widgets still open the right place.

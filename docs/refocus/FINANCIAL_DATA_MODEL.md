# Financial data model (proposed schema v9)

The current Room v8 schema stays. One migration, `SchemaV9.MIGRATION_8_9`, adds what's missing. Amounts stay as `long` minor units, and dates stay as ISO `yyyy-MM-dd` text.

## 1. The three kinds of money record

| Kind | Changes wallet balances? | Tables |
|---|---|---|
| **Actual:** money really moved | Yes | `income`, `ledger_transactions` (expenses), `debt_payments`, `transfers` |
| **Reserved:** money earmarked inside a wallet | No; it only splits a balance into reserved and free | **new** `reservations` |
| **Planned or estimated** | No | `annual_plans`, `savings_goals` targets, `wishlist_items`, routines, scenarios, budgets |

**Formulas:**

- `wallet balance = opening + income − expenses − debt payments ± transfers`. **Savings are no longer subtracted**; this is the P0 fix.
- `reserved(wallet) = Σ active reservations in that wallet`
- `free(wallet) = balance − reserved` (shown as 0 with a warning when it would go below 0)
- `free to use = Σ free(wallet)` over wallets that count as available
- `goal saved = Σ reservations for the goal`. It's computed, not kept as a separately edited number.

## 2. New tables

**`annual_plans`**

- Columns: `id`, `year` (unique), `title`, `notes`, `status` (ACTIVE or ARCHIVED), `startSnapshot` (JSON of totals at the start: money, reserved, debt, goals saved), `createdAt`, `updatedAt`.

**`wishlist_items`**

- Columns: `id`, `planId?`, `name`, `description`, `estimatedMinor`, `currency`, `priority`, `position`, `addedDate`.
- `status` is one of WANTED, SAVING, PURCHASED or DROPPED.
- Links: `goalId?` (goal it was promoted to), `transactionId?` (the purchase), `purchasedDate?`.
- Bookkeeping columns: `clientReference`, `createdAt`, `updatedAt`.

**`reservations`**

- Columns: `id`, `accountId` (wallet the money sits in), `currency`, `amountMinor`, `date`, `notes`, `clientReference`, `createdAt`, `updatedAt`.
  - `amountMinor` is positive to reserve and negative to release.
- Purpose: `purpose` is GOAL, DEBT, BILL or OTHER. With it go `goalId?`, `debtId?`, and `label` (e.g. "Transport", "Rent").
- Links: `incomeId?` (the income that triggered it), `spentTransactionId?` and `spentPaymentId?` (when used).
- Status: `status` is ACTIVE or VOID, with a `voidReason`.
- Rule: at insert, the new reservation can't make a wallet's reserved total exceed its balance, unless the user confirms "reserve money you don't have yet".

## 3. Changed tables

| Table | New or changed columns | Why |
|---|---|---|
| `savings_goals` | `description`, `notes`, `position`, `planId?`, `fundAccountId?`. `status` gains NOT_STARTED and PAUSED. Status is no longer changed automatically. The one exception: the first saving into a not-started goal makes it active. Reaching the target only offers "Mark completed". | Goal fields from the brief, reordering, and a link to a savings fund |
| `debts` | `description`, `borrowedDate`, `position`, `completedAt?`. `deadline`, `minimumPaymentMinor` and `frequency` become optional. Status goes ACTIVE → COMPLETED, **only on user confirmation** at a zero balance. | Full-settlement approach |
| `accounts` | Type gains SAVINGS. SACCO and SAVINGS default to "doesn't count as free money". | Savings funds are wallets |
| `scenario_plans` | `planType` (WHAT_IF or ROUTINE; `kind` was already taken by standalone/base/variant) and `days` (bit mask Mon–Sun) | One table for routines and what-ifs |
| `scenario_items` | `accountId?` (expected wallet) | Routine payment source |
| `actual_expense_records` | `accountId?` (actual wallet) | Daily expenses land on the right wallet |

## 4. Moving existing data (in the migration)

1. **Goal money that left wallets.** For each currency that has goal money or contributions, create one wallet "Savings (before update)" of type SAVINGS that doesn't count as free money. It's archived if nothing is left in it.
2. **Each past contribution becomes a transfer** from its wallet into that savings wallet (a withdrawal becomes a transfer back). The old rule subtracted contributions and the new rule uses transfers instead, so **every existing wallet keeps exactly its balance**. The savings wallet ends up holding what the goals had saved. Its opening balance covers only savings that never left a wallet; that's normally 0, and it's never negative.
   - Then each goal with `currentMinor > 0` gets one reservation on that wallet for that amount, and the wallet becomes the goal's `fundAccountId`. The user can later move the money to its real place, e.g. Bank.
3. Keep `savings_contributions` as read-only history, shown as each goal's past history. New saving uses reservations.
4. Fill in the new columns:
   - `position = priority`
   - existing scenarios get `planType = WHAT_IF`
   - debts get `borrowedDate = createdAt` date
   - debts with an outstanding balance of 0 and status COMPLETED keep that status, with `completedAt = updatedAt`
5. Backup becomes format 9, with the new tables and fields. A format-8 backup restores through the same conversion.

## 5. Invariants (each gets a test)

- Total money, and every wallet balance except the new savings wallet, is unchanged by the migration.
- A reservation or release never changes any wallet balance.
- `free to use` never counts a reserved shilling, and never counts a wallet that doesn't count as available.
- A transfer changes two wallet balances by +x and −x, and the total by 0 (only the fee changes the total).
- A debt is COMPLETED only if its outstanding balance is 0 **and** the user confirmed. A payment larger than the outstanding balance is refused.
- A routine's planned amounts never create transactions. Each confirmed item creates exactly one, on the chosen wallet.
- A wishlist item never changes money totals until "Bought it" records a real expense.
- Starting a new annual plan deletes or changes no records.

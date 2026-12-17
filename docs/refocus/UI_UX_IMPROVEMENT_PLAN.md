# UI/UX improvement plan

This plan builds on the UI refresh kit (`ui/common/Kit`). The kit already has:

- colour tokens: green brand, soft surfaces, light and dark modes
- round icon tiles, list rows, pills, the big main button and bottom sheets
- the step bar, count-up numbers and rise-in motion, which turn off with reduced motion

## Principles

1. **One question per screen,** answered by the first thing you see: a hero number or the top item.
2. **Progressive disclosure:** details, history and advanced options sit one tap away ("⋯", "See details", "More options").
3. **Few words:** short labels, money first, no paragraphs on main screens. Explanations open from a "How?" link.
4. **Colour means something:** green for money in or progress, amber for nearly at a limit or reserved, red for overdue or over, grey for completed or skipped.
5. **The fast path is one tap:** tick a routine item, settle a debt, reserve for a goal.

## Screens

| Screen | First view | One tap away |
|---|---|---|
| **Home** | Hero: total money, **free to use** and reserved. Row: in, spent and saved this month. Top goal card. Next debt card. "Coming up" (2 bills plus today's routine) | Charts, insights, period switcher |
| **Money** | Wallet cards in a horizontal carousel: name, balance, and a thin bar showing reserved vs free. Action row: Income · Expense · Move · Allocate. History grouped by day | Wallet detail (its history and reservations), filters, search |
| **Allocate sheet** | "New money: 1,200,000 in Bank" and "Still to decide: X". Suggested rows to fill in (top goal, the next debt, bills due), each with an amount field and an Actual / Reserve label | "Add another purpose" |
| **Goals** | Annual plan banner ("2027 · 3 goals · 34%"). Top goal as a big green card with a ring. Other goals as rows with a drag handle | Goal detail: history, notes, status, linked fund |
| **Savings** | Savings funds (savings-type wallets) and how much of each is reserved for which goal | Deposit (transfer in), withdraw |
| **Wishlist** | Rows of name, cost and priority; total wanted | Start saving · Bought it · Drop |
| **Debts** | "Clear next" card with the balance, **Settle in full** and Pay part. Active list in order. Completed section, collapsed, crossed out and faded | Payment history, interest, optional schedule, strategy comparison |
| **Routine** | Today's routine title and expected total. A checklist: ✓ confirms at the expected amount; tapping the amount edits it; swipe to skip; "+ Extra" below. Sticky bar: actual / expected | Pick another routine, edit a routine, week and month cost |
| **Routine day end** | Expected, actual and difference; done, skipped and extra counts | Item-by-item comparison |

## Components to add to the kit

- `walletCard`: a balance with a reserved/free bar.
- `rankRow`: a row with a drag handle and a position badge. The top one gets the "Top priority" style.
- `checkRow`: a big tick target, the name, an editable amount and a wallet chip, with skipped and done states.
- `amountField`: a numeric field with the currency and quick chips (e.g. "All", "Remaining").
- `confirmSheet`: a short yes/no sheet used for "Mark fully paid?" and "Use reserved money?".
- `doneStyle`: strike-through plus 50% alpha plus a "Completed" pill.

## Accessibility (kept, and checked by tests)

- 48dp touch targets everywhere.
- Content descriptions on every icon-only control.
- Headings marked as headings.
- Drag reordering always has a "Move up / Move down" action, because dragging is hard for screen-reader users.
- Contrast is AA in light and dark.
- The existing Espresso AccessibilityChecks keep running in every UI test.

## Copy guide

- "Free to use", not "available unallocated funds".
- "Reserve", not "allocate", for money that stays where it is. "Move" for money that changes wallet.
- "Clear next", "Settle in full", "Pay part".
- "Bought it", "Start saving", "Skip", "+ Extra".

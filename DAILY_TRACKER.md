# Daily scenario checklists

Open **More → Scenario Planner**, open a scenario, and choose **Start daily checklist**. Select the date and best/realistic/worst estimates. Every template expense is copied with its name, category, notes, order and per-occurrence estimate. Review weekly/monthly items for that day and cancel those that do not apply. Starting the same scenario/date reopens its existing session and never replaces its snapshot.

**Daily spending sessions** lists saved days, including closed days. Each change saves automatically. Scenario template changes never alter a saved day's amounts or labels. Day-only edits preserve the original copied amount and append an adjustment record. New unplanned items have a zero planned amount; record their actual payment separately.

## Outcomes

| Outcome | Amount | Accounting |
| --- | --- | --- |
| PENDING | Unresolved; no actual payment | Remaining planned obligation; never savings |
| PAID_AS_PLANNED | Prefilled with the positive planned amount | Confirm before posting/linking a payment |
| PAID_LESS | Positive and below plan | Confirmed savings equal plan minus actual |
| PAID_MORE | Above plan | Overspending equals actual minus plan |
| FREE_OR_AVOIDED | Zero; optional reason | Confirmed genuine savings equal the avoided plan |
| SKIPPED | Zero; optional reason | Affects variance; not labelled genuine savings |
| CANCELLED | Zero; optional reason | Affects variance; not labelled genuine savings |
| OTHER | User-entered amount, custom outcome and explanation | A positive amount posts/links a payment; zero does not |

Tag a free/avoided or paid-less outcome as a **lift or alternative transport arrangement** to include it in the corresponding report. Reporting categories are chosen by the user; the app does not assume expense/category names.

The daily summary shows original and revised planned totals, confirmed actual spending, genuine savings, overspending, unplanned spending, pending costs and completion. Remaining expected expenses are pending planned amounts. Confirmed variance is the planned amount of resolved items minus their actual amount. Unplanned spending is included in actual/overspending totals and is not added twice. Skipped/cancelled costs can make variance positive without being genuine savings.

Closing a session does not resolve pending items. Corrections remain possible after closing; provide a reason. Every outcome correction retains before/after item, outcome and payment snapshots. Revising a paid item's daily plan reclassifies paid-as-planned/less/more against that new daily plan while keeping the actual payment unchanged.

## Payment integrity

- Choose an existing same-date, same-currency posted Activity expense to reconcile a manual payment without creating a second transaction. A payment can belong to only one daily item. An earlier ScenarioActual payment can also link to its matching source item; scenario-wide totals count that payment once.
- If a new payment's date/currency/amount matches an existing expense, link it or explicitly confirm this is a separate additional payment. The app does not silently assume similar payments are identical.
- Corrections update the same linked ledger payment and save audit history atomically. Stale forms are rejected before any payment is written. Future-dated payments cannot be confirmed.
- Resetting an outcome to pending/free/skipped/cancelled removes a payment created by the checklist. A manually linked payment is detached and retained in Activity; the confirmation explicitly says so. Detaching is not a refund or deletion of that manual payment.
- Linked payments must be corrected through their daily checklist, rather than edited/deleted independently in Activity. This preserves outcome consistency and history. Database foreign keys also prevent deleting a linked payment directly.
- Zero-cost outcomes never create monetary ledger transactions. Scenario templates are never posted as transactions.

## Weekly and monthly reconciliation

Choose a date range (or **Use this week**), currency and optionally one scenario. Select your own transport and food categories. The report shows original snapshot estimates, revised plans, confirmed actuals, resolved-only variance, pending obligations, savings/overspending, unplanned spending, average actual per elapsed tracked date, skipped-item counts, category overrun counts, transport savings and average food spending. A date with multiple sessions counts once in daily averages. Future tracked dates are excluded from the average denominator; open/incomplete dates remain explicitly included in confirmed-spending totals.

When one scenario is selected, the report also displays its current realistic schedule projection for the full selected period. This is labelled separately from historical daily snapshots. Untracked dates and unresolved expenses are never interpreted as savings. Manual payments appear when explicitly linked. Payment averages suggest estimates to review; users approve any template edits in the scenario editor. No scenario changes automatically.

## Persistence and validation

Room schema 3 adds `DailyScenarioSession`, `DailyScenarioItem`, `ActualExpenseRecord` and `ExpenseAdjustmentHistory`, with explicit migration 2 → 3. Database transactions encompass outcome changes, payment updates/links and audits. Unique indexes enforce one scenario/date session, one outcome per daily item, and one daily link per payment. Original scenario IDs/items remain referenced alongside the independent snapshot.

Backup format 3 includes daily sessions, items, outcomes and history and validates their amounts, statuses, references and ledger links before replacement. Formats 1 and 2 remain restorable under the existing whole-database restore confirmation; those backups contain no daily sessions.

`DailyReconciliationTest` adds 16 calculation/status cases. The full domain suite has 49 tests. `DailyScenarioRepositoryTest` adds 11 Android instrumentation tests for snapshot isolation, day edits, unplanned spending, zero-cost outcomes, corrections, manual linking, duplicates, stale forms, ledger guards, closing and backups. Run `python tools/verify_scenario_schema.py` to validate migrations 1 → 2, 2 → 3 and 1 → 3 against Room's exported schemas, including preservation of existing records.

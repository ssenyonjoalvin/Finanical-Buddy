# Scenario Planner

Open **More → Scenario Planner**. Create a scenario with your own name and currency, then add your own expense names, categories, notes and three estimates. No sample expenses or personal amounts are inserted.

Each item has best-case, realistic-case and worst-case amounts per occurrence. Edit estimates at any time; move items up/down or remove them. Totals update while editing amounts or frequency and after saved changes. Removed items remain available in historical snapshots and actual comparisons.

## Schedule and projections

- Select a projection start date and applicable weekdays, including weekends if relevant.
- Optionally enter specific dates separated by commas. These replace the weekday selection.
- The monthly day limit is optional and applies to **daily** items only: zero means all matching dates; N uses the first N matching dates in each month. Weekly, monthly, once and custom items are never changed by it. For example, UGX 14,000 on 22 applicable days gives UGX 308,000.
- Daily items occur on each applicable date. Once occurs on the first applicable date. Weekly items occur on the first applicable date and then every 7 days, so any 7-day window counts a weekly item once. Monthly items occur on the first applicable date of each calendar month. Custom repeats every N applicable dates, anchored to the first. There is no limit on how far from the start a projection may look.
- Projections are anchored on an **as-of date** (today, or a date you choose with "Project from another date"), never on the plan start. Windows: today, this week (Monday–Sunday), next 7 days, this whole calendar month (also split into "so far" and "rest of month"), this year, next 12 months, and an average month (year ÷ 12). Each row shows its dates and applicable days. Dates before the plan start have no planned spending. Category totals, plan vs actual, the comparison and saved versions all use the as-of month. Expected monthly income is compared with spending for the same whole month. All totals come from one engine (`domain/ScenarioEngine`).
- The daily checklist copies only items planned for the chosen date (monthly rent appears only on its day). A date outside the scenario's days, or before it starts, is refused with an explanation.
- All money uses checked integer minor units and existing currency precision rules. No currency conversion occurs. Side-by-side comparison labels each scenario's currency and projection dates.

## Actual expenses and budgets

**Record actual expense** represents one occurrence of an item. Enter the amount/date, choose the estimate type, and confirm the displayed details before it creates an Activity expense. Each actual retains its estimate, category and item name at confirmation. Repeated submission of the same confirmation token cannot create duplicates. Editing/deleting the transaction in Activity updates/removes its actual comparison. A linked actual cannot change currency.

The detail screen shows individual estimated/actual differences, matched-occurrence totals across all dates, selected-month projected/actual totals, and category over-estimate counts. Unrecorded expenses are not assumed to be savings. Multiple confirmations are separate occurrences.

**Review recorded history** matches posted Activity expenses by description and currency and shows their date range, count and mean amount. Only accepting that proposal fills the realistic amount; it never creates a personal estimate without the user's choice.

**Convert to proposed budget** previews the selected dates, estimate type, category allocations and user-entered planned income. Confirmation creates a budget and fixed category allocations; it creates no income or expense transactions. Planned income must cover the allocations, consistent with existing budget validation. Scenario changes invalidate an open expense/budget confirmation, requiring a fresh review.

## Persistence

Room schema version 2 added scenario plans, ordered items, immutable estimate revisions and actual-to-ledger links. Schema version 3 extends this with [daily spending checklists and reconciliation](DAILY_TRACKER.md). Explicit migrations 1 → 2 → 3 preserve existing data. Mutations and budget/actual creation run in database transactions on the repository's serial executor. ScenarioViewModel observes Room data; ScenarioScreen is embedded in MainActivity.

Every saved plan/item edit, removal or reorder records a complete estimate snapshot. History displays each revision's original schedule and three monthly totals, with item details. Archiving retains estimates and actuals. Backup format 3 includes planner and daily tables; formats 1 and 2 can still be restored and replace the entire database under the existing restore confirmation.

## Verification

`ScenarioCalculationsTest` covers 14 schedule, currency and overflow cases; with daily reconciliation the complete domain suite has 49 tests. `ScenarioRepositoryTest` covers estimate isolation, revisions, confirmed actuals, idempotency, ledger edits/deletes, stale confirmations, budget conversion, reorder/removal and backup round trips. The repository tests require Android instrumentation.

Run `python tools/verify_scenario_schema.py` to compare the SQLite tables, columns, foreign keys and indexes across migrations 1 → 2, 2 → 3 and 1 → 3 with Room's exported schemas and verify existing records survive. This complements Android migration/runtime testing.

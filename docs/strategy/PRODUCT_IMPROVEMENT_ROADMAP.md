# Product improvement roadmap

**Date:** 2026-12-14. **Status: proposal awaiting approval.** No code has been changed.

**Priority scale:**
- **P0:** critical bugs, data integrity and security.
- **P1:** essential for the product vision.
- **P2:** competitive UX improvements.
- **P3:** advanced or future work.

**Complexity:** S (≤2 days) · M (≤1 week) · L (1–3 weeks) · XL (more than 3 weeks).

**Evidence codes:** D# = defect in EXISTING_APPLICATION_AUDIT.md §4. B§ = COMPETITOR_BENCHMARK.md section.

## P0: Fix before any feature work

| ID | Improvement | Problem it solves | Evidence | User benefit | Cx | Depends on |
|---|---|---|---|---|---|---|
| R0.1 | Anchor-based recurrence (`anchorDate` / last-day flag); replace silent disable with a "Needs attention" state + notification; skip-and-flag bad rows; finite worker retries | Salary/rent stop posting silently; dates drift to the 28th | D1, D2, D13 | Recurring records are trustworthy | M | R0.6 if the anchor column is added in v4; interim fix: derive the anchor from the original `nextDate` in code |
| R0.2 | Category **archive** instead of delete; snapshot the category name on expenses | Deleting rewrites history | D3 | Past reports never change | S/M | R0.6 (snapshot column) |
| R0.3 | Goal/debt edits through repository transactions; remove or lock DAO edit/delete of payment history; "recompute balances from history" check (also run on restore) | Balances can drift from history | D4 | Totals can be trusted | M | — |
| R0.4 | `FLAG_SECURE` when the lock is on; hide dialogs until unlocked; 30 s grace period; save the `unlocked` state | Financial data visible in Recents and behind the lock | D5 | Privacy on shared phones | S | — |
| R0.5 | Backup format 4: tolerant decode with defaults, size guard on export, compact output | Any schema change would break old backups | D6 | Upgrades and restores keep working | M | — |
| R0.6 | `room-testing` + `MigrationTestHelper` for 1→2, 2→3, 1→3 (then →4); golden backup files; test DB seam for Espresso | No proof that migrations preserve data | D7 | Safe upgrades | M | — |

## P1: Essential for the product vision

| ID | Improvement | Problem it solves | Evidence | User benefit | Cx | Depends on |
|---|---|---|---|---|---|---|
| R1.1 | **Correct projection windows**: calendar month / ISO week / next 7 days / calendar year / next 12 months, anchored on "as of today"; arithmetic occurrence generation (no 5-year cap); cap applies to DAILY only | Wrong totals (partial month vs full income, double weekly) | D9, D10, D17 | Accurate "how much will I spend this month" | M | — |
| R1.2 | Daily checklist plans only items that occur that day | Inflated plans and variance | D12 | Honest plan vs actual | S | R1.1 |
| R1.3 | **Pure `ScenarioEngine`** (project / whatIf / compare / toProposedBudget) in `domain/`, fully JVM-tested | Logic currently lives in UI code (`ScenarioScreen`) | Audit A12 | Foundation for every scenario feature | L | R1.1 |
| R1.4 | **What-if sandbox**: deltas over a base (change amount, scale %, add/remove item, change income, add loan, one-off purchase); Discard / Save as variant / Apply to base (new revision) | No simulation exists | Brief §5C–D; ProjectionLab (B§3.1) | Answer "what if I rent for 200k?" safely | L | R1.3, R1.7 for loans |
| R1.5 | **Scenario comparison** (same currency, common range, category rows, Δ vs base) | Current compare mixes currencies and uses different months | Audit B10 S5 | Choose between options side by side | M | R1.3 |
| R1.6 | **Income sources with min/typical/max** and schedules; scenario income uses them; plan against worst | Irregular income cannot be planned | B§3.4.5 | Realistic plans for casual or variable earners | M | v4 schema (R1.9) |
| R1.7 | **Debt maths**: reducing-balance, flat-rate (SACCO) and fixed-fee (MoMo) loans; amortisation schedule; principal/interest split on payments; accept payments covering interest | Interest ignored; wrong "COMPLETED" | D8 | True cost of borrowing; correct payoff | L | R1.9 |
| R1.8 | **Cash-flow timeline + affordability check** (monthly running balance, lowest balance and date, YES / YES_BUT / NOT_YET with earliest date) | Nobody can answer "can I afford it?" | Brief §2; B§3.4 | Decide before committing money | L | R1.3, R1.6, R1.9 (accounts) |
| R1.9 | **Schema v4** (additive): accounts/wallets, transfers + fees, income sources, recurrence anchors, category snapshots, scenario kind/base/deltas, scenario→budget link, debt terms/schedule | Entities needed by R1.4–R1.8 | Audit B.4–B.5 | Enables the above | L | R0.5, R0.6 |
| R1.10 | Fix the month-end forecast: scheduled/recurring + scenario items + discretionary pace (no linear extrapolation of one-offs) | −14.5M false forecast | D11 | Credible dashboard | S | R1.3 |
| R1.11 | Remove INTERNET; bundle the splash image | Offline claim is false; IP leak | D15 | Truly offline; accurate Play Data-safety | S | — |
| R1.12 | Route all writes through repository use cases (`LedgerWriter`) with field errors; workers use the serial executor | Validation bypass, race conditions | D16 | Fewer invalid records | M | — |
| R1.13 | Proposed budget from scenario creates a **budget linked to the scenario**; scenario/daily payments tagged to the budget and category | Budgets from scenarios show 0 % used | D21 | Plan → Track loop actually closes | M | R1.9 |

## P2: Competitive UX improvements

| ID | Improvement | Problem / evidence | User benefit | Cx | Depends on |
|---|---|---|---|---|---|
| R2.1 | Split `MainActivity` into per-tab controllers then Fragments; immutable `UiState` computed off the main thread; Navigation back stack; rotation-safe forms | God class, lost input, no Back (D20; Audit A10/A12) | Smooth, reliable app; enables the new screens | XL (incremental) | R1.12 |
| R2.2 | Quick-add expense sheet: amount keypad, recent descriptions, default wallet, date chips (Today/Yesterday), ≤3 taps | 5+ taps (Audit B2) | Users keep records | M | R2.1 (can start earlier) |
| R2.3 | Full-screen Scenario Planner per wireframes S1–S8 (inline item rows, drag to reorder, B/R/W columns, what-if bottom sheet, compare, history restore-as-variant) | Dialog chains (Audit B10) | Fast, understandable simulation | L | R1.3–R1.5, R2.1 |
| R2.4 | Home redesign from the Finora reference: balance card (per currency, all wallets), quick actions *Add expense / Plan day / What-if / Transfer*, recent list, W/M/Y bar chart, donut, goals; "Safe to spend today" | Audit B9; Simplifi pattern (B§3.1) | Clarity at a glance | M | R1.9 (wallets), R2.1 |
| R2.5 | Forecast vs actual view per scenario/month; savings-opportunity insights computed from scenario deltas ("cut lunch by 2,000 → 44,000/month") | B§3.1 PocketSmith; brief §12.8 | Learn and improve | M | R1.3, R1.13 |
| R2.6 | Debt planner: extra payment → months and interest saved; snowball/avalanche with interest; fix the ordering bug | YNAB loan planner; D21 | Faster debt freedom | M | R1.7 |
| R2.7 | Accessibility & i18n: string resources, TalkBack amounts, 48 dp targets, font scaling, AccessibilityChecks in Espresso | D20 | Inclusive; localisation-ready | M | R2.1 |
| R2.8 | Starter local categories (opt-in) and life-event presets (rent, school fees term, boda loan, wedding contribution) with editable defaults | Monarch presets pattern | Faster setup | S | R1.4 |
| R2.9 | Rolling budget periods with per-period plans; plan-vs-actual trend chart | Audit B.4.6 | No monthly duplication | L | R1.9 |
| R2.10 | CSV negatives fix; report out of saved state; scenario actual future-date guard; CASCADE→RESTRICT for scenario actuals (v5) | D14, D18, D19, D22 | Correct exports, no crashes | S–M | — |

## P3: Advanced / future

| ID | Improvement | Benefit | Risk / note | Cx |
|---|---|---|---|---|
| R3.1 | Opt-in on-device MoMo/Airtel SMS suggestion → one-tap confirm | Biggest entry-friction cut | Play `READ_SMS` policy restricts this; investigate notification listener or share-intent alternatives; never auto-post | L |
| R3.2 | Statement import (MoMo/bank CSV/PDF) with duplicate matching | Bulk catch-up | Formats vary by provider | L |
| R3.3 | Encryption at rest (SQLCipher + Keystore) and password-protected backups | Lost-phone protection | Migration of existing DB; performance | L |
| R3.4 | Rule-based recommendations engine (runway, buffer, debt order, savings rate) with transparent reasons | Better decisions | Must avoid "advice" overreach; show formulas | M |
| R3.5 | Optional user-entered FX rates for combined display totals | Multi-currency households | Never alter stored amounts | M |
| R3.6 | Home-screen widget: safe-to-spend today + quick add | Engagement | — | M |
| R3.7 | Optional encrypted cloud backup / multi-device | Device loss | Needs accounts, a server, privacy review; conflicts with the offline positioning; behind the repository | XL |

## Sequencing (summary)

```
Phase 0  P0 hardening          R0.4 R1.11 (quick wins) → R0.6 → R0.5 → R0.1 R0.2 R0.3
Phase 1  Engine correctness    R1.1 → R1.2, R1.10 → R1.3 (ScenarioEngine)
Phase 2  Schema v4             R1.9 (+R1.12 write path)
Phase 3  Simulation            R1.6 → R1.7 → R1.4 → R1.5 → R1.8 → R1.13
Phase 4  UX                    R2.1 → R2.3, R2.2, R2.4 → R2.5–R2.10
Phase 5  Future                P3 items by user feedback
```

See IMPLEMENTATION_PLAN.md for the phase gates and tests.

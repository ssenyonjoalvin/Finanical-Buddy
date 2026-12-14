# Scenario Planner specification (v2)

**Date:** 2026-12-14. **Status: proposal awaiting approval.**
**Builds on:** the existing planner (root `SCENARIO_PLANNER.md`, `domain/ScenarioCalculations.java`, `ScenarioRepository`, revisions/actuals). This spec **extends** it; it does not replace it.
**Sources:**
- Calculation model: EXISTING_APPLICATION_AUDIT.md, Appendix B §A.3 (Agent 4).
- UX wireframes: Appendix A §B10 (Agent 3).
- Acceptance criteria: Appendix A §C5 (Agent 6).
- Competitor patterns: COMPETITOR_BENCHMARK.md §3.1.

## 1. Goals and non-goals

**Goals**
1. Estimate everyday spending from ordered items and project it accurately to day/week/month/year.
2. Best, realistic, worst and custom scenarios.
3. Interactive what-if over a protected base, with instant deltas on available money, budget use, savings and cash flow.
4. Side-by-side comparison.
5. Approved scenario → proposed budget, then plan vs actual.
6. Answer "Can I afford X?" from real balances and commitments.

**Non-goals**
- Estimates never become transactions automatically (existing rule, kept).
- No currency conversion inside scenarios.
- No probabilistic (Monte Carlo) modelling. Three explicit cases are more transparent for short horizons.
- No horizon beyond 24 months in v2.

## 2. Concepts

| Concept | Definition | Exists today? |
|---|---|---|
| **Scenario** | Named plan in one currency: items, income sources, obligations, schedule defaults | Yes (`ScenarioPlan`) |
| **Item** | Ordered expense template: name, category, notes, amounts per case, schedule, stable `itemKey` (UUID) | Partly (`ScenarioItem` has no `itemKey`) |
| **Case** | BEST · REALISTIC · WORST, plus **CUSTOM** | B/R/W yes. CUSTOM = a variant with its own amounts (see below) |
| **Base** | A scenario marked ★Base; it is never changed by a what-if. Edits create revisions | Revisions yes; Base flag no |
| **Variant** | Scenario with `baseScenarioId` + ordered **deltas**; resolved = `apply(base, deltas)` | No |
| **What-if session** | Unsaved list of deltas in memory; ends with Discard / Save as variant / Apply to base | No |
| **Income source** | `{name, schedule, min, typical, max}`; worst case uses min, realistic uses typical, best uses max | No (single fixed income) |
| **Obligation** | Debt installment schedule or fixed commitment (rent, school fees) | No |

**Custom scenario:** the brief asks for a "custom" type. We implement it as a variant whose deltas override any amounts. That gives users a fourth named case without a fourth amount column on every item, which keeps item entry fast.

## 3. Daily expense estimation (brief §5A)

### 3.1 Item entry
- Items are ordered: drag to reorder. Order is the order in which costs occur in the day.
- Only **Realistic** is required. Best and Worst default to Realistic until edited.
- Fields: name, category, amount per case (minor units, using the currency's precision), frequency, notes.
- Frequencies: `ONCE`, `DAILY`, `WEEKLY`, `MONTHLY`, `YEARLY`, `EVERY_N_DAYS`.
  - Options: `byMonthDay` (1–31, or −1 for the last day).
  - Weekday mask.
  - "Working days only" (excludes a user-editable holiday list).
  - Monthly cap (DAILY only).

### 3.2 Worked example: the brief's normal working day

| # | Item | Category | Realistic (UGX) |
|---|---|---|---|
| 1 | Home → town taxi | Transport | 2,000 |
| 2 | Town → work taxi | Transport | 2,000 |
| 3 | Snack | Food | 1,000 |
| 4 | Lunch | Food | 4,000 |
| 5 | Work → town taxi | Transport | 2,000 |
| 6 | Town → home taxi | Transport | 3,000 |
| | **Day total** | | **14,000** |

The schedule is Mon–Fri, DAILY. Projections for calendar year 2027 (1 Jan 2027 is a Friday):

| Window | Applicable days | Total |
|---|---|---|
| Day | 1 | 14,000 |
| ISO week (Mon–Sun) | 5 | 70,000 |
| January 2027 | 21 | 294,000 |
| February 2027 | 20 | 280,000 |
| Calendar year 2027 | 261 | 3,654,000 |
| "Average month" (year / 12) | — | 304,500 |

The 22-working-day figure (308,000) appears only if the user sets the monthly cap to 22 or a month really has 22 weekdays. **We never multiply by 30, 4.33 or 52.**

### 3.3 Projection rules (normative)

1. `Total(items, case, [a, b]) = Σ_i amount_i(case) × |dates_i ∩ [a, b]|`, using `Math.multiplyExact` and `Math.addExact`.
2. Occurrences are generated arithmetically within `[max(start, a), b]`:
   - MONTHLY dates are `anchor.plusMonths(k)`, clamped per month, never chained. This fixes D2-style drift.
   - WEEKLY dates are `anchorDate + 7k·interval`. They are not tied to "first day of each ISO week", which fixes D10.
3. Windows are anchored on **as-of date = today** (user-changeable), never on the plan start. This fixes D9. The windows are:
   - This calendar month, split into passed and remaining.
   - This ISO week.
   - Next 7 days.
   - This calendar year.
   - Next 12 months.
4. Income in a window is computed with the same rule from income sources, so **expenses and income always cover the same dates**.
5. The monthly cap applies only to DAILY items (fixes D17). There is no 5-year limit.

## 4. Scenario types (brief §5B)

- Each scenario shows three columns: Best / Realistic / Worst. A Custom variant adds a fourth column when compared.
- Case pairing for net results:
  - Best = max income with best spend.
  - Realistic = typical income with realistic spend.
  - Worst = min income with worst spend.
- An optional "stress" view pairs worst income with realistic spend.

## 5. What-if engine (brief §5C)

### 5.1 Delta types

| Delta | Example from brief | Semantics |
|---|---|---|
| `SetItemAmount(itemKey, case or ALL, minor)` | Daily transport 10,000 → 14,000 | Overrides the per-occurrence amount |
| `ScaleItems(selector, basisPoints)` | Reduce food expenses by 20 % | `new = round_HALF_UP(old × bp / 10 000)` per occurrence; the selector picks a category or items |
| `AddItem(template)` | Add monthly rent UGX 200,000 | New item; MONTHLY, byMonthDay = 1 by default |
| `RemoveItem(itemKey)` | Stop buying lunch | Excluded from the variant only |
| `SetIncome(sourceKey, min, typical, max)` | Salary increases or decreases | Invariant `0 ≤ min ≤ typical ≤ max` |
| `AddIncome(source)` | Side business | New source |
| `AddLoan(principal, method, rate, term, firstDue, fee)` | Add a new loan repayment | Generates an exact installment schedule (§7) as obligations; optionally adds the disbursement to the balance |
| `OneOffPurchase(date, amount, fee)` | Buy something worth 500,000 | A single outflow on a date |
| `ChangeSchedule(itemKey, schedule)` | Work 4 days instead of 5 | Replaces that item's schedule |

### 5.2 Rules

- `apply(base, deltas)` is **pure**: it returns a new immutable `ScenarioSpec`, and the base is deep-equal before and after.
- Deltas target items by `itemKey` or category, **never by row id**. They are applied in order; the later delta wins on conflict. A delta whose target has been removed shows "No longer applies" and is ignored.
- Recompute on each change, debounced 150 ms, off the main thread for year ranges. Target: ≤300 ms for 100 items over 12 months on a mid-range device.

### 5.3 Outputs (for each case, for base and variant, plus Δ)

| Output | Formula |
|---|---|
| Spending in window | §3.3 |
| Available money (month m) | `Income_m − Spend_m − Debt_m − SavingsPlan_m` |
| Budget utilisation | `Spend_m / Σ category plan_m`. BigDecimal scale 4, HALF_UP. Blank if the plan is 0 |
| Savings rate | `SavingsPlan_m / Income_m`. Blank if income is 0. Can be negative |
| **Cash-flow timeline** | `Bal_0 = Σ liquid wallet balances at as-of` (or a user-entered opening amount if there are no wallets yet). `Bal_m = Bal_{m−1} + Net_m`, monthly for H = 12 months (max 24) |
| **Lowest balance and date** | Computed on a **daily** grid, so a dip before payday is visible |
| First shortfall | First date where `Bal < buffer`, or where `Bal < 0` |

**Example from the brief: transport 10,000 → 14,000 per day, Mon–Fri, January 2027 (21 days).**

| | Base | Variant | Δ |
|---|---|---|---|
| Transport | 210,000 | 294,000 | **+84,000 ▲ higher** |
| Income left (typical salary 800,000; other spend 330,000) | 260,000 | 176,000 | **−84,000 ▼ lower** |

**Add rent 200,000 monthly:** Δ spending is +200,000 in every month. The timeline shows the first month where the balance goes below the buffer.

### 5.4 Exit (brief §5D: preserve the original)

Pattern adapted from ProjectionLab (Verified in the benchmark):
- **Discard:** writes nothing (0 rows).
- **Save as variant…:** creates a new scenario with `kind = VARIANT`, `baseScenarioId`, its deltas and an initial revision.
- **Apply to base…:** requires confirmation. Writes exactly one new revision of the base; the previous revision stays in History and can be restored **as a new variant** (never overwritten).
- A Base cannot be deleted, only archived.

## 6. Scenario comparison (brief §5D)

- Select 2–4 scenarios or variants **in the same currency**. Others are hidden with a visible note: "1 USD scenario hidden".
- One common window (Week / Month / Year / Next 12 months), one case selector, and "Δ vs" a chosen column.
- Rows:
  - Total.
  - Δ vs base.
  - Each category.
  - Applicable days.
  - Income.
  - Income left.
  - Lowest balance (date).
  - Months until each goal.
- Chart: base dashed, others solid, one Y axis. Arrows and the words "higher"/"lower" are shown, never colour alone.
- Export comparison as CSV (with the existing escaping rules, corrected for negative numbers per D18).

## 7. Debt and loans inside scenarios

Exact formulas are in Audit Appendix B §A.3(5). Summary:

| Method | Installment | Typical local use |
|---|---|---|
| `REDUCING` | `A = roundUP(P·r / (1 − (1+r)^−n))`; interest per period `roundHALF_UP(B·r)`; the last installment absorbs the residue | Bank loans |
| `FLAT` | `I = roundHALF_UP(P × flat rate)` per period; `A = ceil((P + n·I)/n)`; show the effective APR via IRR | SACCO / microfinance "3 % per month flat" |
| `FIXED_FEE` | One repayment of `P + fee` on the due date | Mobile-money loans |

Invariants:
- Σ principal = P exactly.
- The final balance is 0.
- An installment ≤ interest is rejected as `NON_AMORTISING`.

## 8. Affordability check ("Can I afford UGX 500,000?")

Inputs:
- Price `P`, date `d` (default today), paying wallet (fee `F` from user fee bands; if none, warn and use 0).
- Case: WORST by default.
- Horizon: to the next guaranteed income date `t1`, and 90 days.

```
L  = liquid wallet balances at d (cash + MoMo + bank current)
C  = obligations due in [d, t1]   (worst-case items, installments, rent, bills)
G  = goal contributions due in [d, t1]
B  = buffer = max(fixed buffer, essential monthly spend × buffer %)
H0 = L − C − G − B − F

YES      H0 ≥ P and the 90-day worst-case path with the purchase stays ≥ B
YES_BUT  H0 ≥ P but the path dips below B: show the date and depth
NOT_YET  H0 < P: shortfall = P − H0; earliest date the path stays ≥ B for 90 days;
         saving needed per month to reach the target date
```

Example:
- L = 1,200,000; C = 620,000; G = 100,000; B = 200,000; F = 7,000.
- H0 = 273,000, which is less than 500,000.
- Result: **NOT_YET**, shortfall 227,000, with the earliest feasible payday shown.

The verdict screen always shows every term above, so the user can see *why*. This is not a black box.

## 9. Integration (brief §5E)

1. **Propose budget** (existing flow, extended):
   - Choose the case and period. The preview shows category allocations, planned income, and editable savings and debt reserves.
   - Case-insensitive category merge; zero rows dropped.
   - Confirm → creates a budget **linked** to `{scenarioId, revisionId, case}`.
2. **Never** create income or expense transactions from estimates (keep the existing guarantee and tests).
3. Scenario actuals and daily checklist payments are tagged with the linked budget and category, so utilisation works (fixes D21).
4. **Forecast vs actual:** per month, the realistic snapshot is compared with the posted actuals. Example: "You planned 420,000, you spent 465,000 (+45,000). Transport ran over on 9 of 21 days."
5. **Savings opportunities:** suggested what-ifs computed from item-level variance, e.g. "Lunch averaged 5,200 vs 4,000 planned; returning to plan saves about 25,200/month". The user must open and accept them; nothing changes automatically.

## 10. UX

Implement wireframes S1–S8 from Audit Appendix A §B10:
- S1: list with Base and its variants.
- S2: quick create with inline rows and a live total. "Copy from last 30 days" needs the user to accept each row.
- S3: detail with B/R/W columns and View Day/Week/Month/Year.
- S4: what-if bottom sheet.
- S5: compare.
- S6: base/history.
- S7: propose budget.
- S8: full-screen daily checklist filtered by applicability.

Entry points:
- Home quick actions **Plan day** and **What-if**.
- Plan tab `[Budgets | Scenarios | Daily]`.
- Budget overflow menu → "Model as scenario".

## 11. Data model changes (from the v4 migration, Audit Appendix B §B.5)

- `scenario_plans`: add `kind` (BASE / VARIANT / STANDALONE, default STANDALONE), `baseScenarioId` (nullable FK), and income min/max.
- `scenario_items`: add `itemKey` (backfilled with UUIDs) and the extended schedule columns.
- New tables:
  - `scenario_deltas(id, scenarioId, position, type, targetKey, payloadJson)`.
  - `income_sources`.
  - `accounts` (wallets).
  - Debt terms and schedule tables.
- `budgets`: add `sourceScenarioId`, `sourceRevisionId` and `sourceCase`.
- All changes are additive, with defaults. Existing scenarios become STANDALONE with an identical resolved output. A migration test proves that.

## 12. Acceptance criteria

The planner is accepted when all of these pass. They include Audit Appendix A §C5.

1. The worked example in §3.2 produces exactly the totals shown (unit test).
2. A weekly item in a window starting Wednesday is counted once per 7-day window; the month projection uses the full calendar month for both income and spending (D9 and D10 regressions).
3. The base is unchanged after any what-if (deep equality of the base revision snapshot). Discard writes 0 rows.
4. Changing Lunch R 8,000 → 5,000 on a 22-day month shows Δ −66,000 overall and for Food.
5. A one-off of 250,000 changes only its month.
6. Comparison never sums or diffs across currencies; all columns share the window and show their applicable days.
7. Save as variant → new plan with `baseScenarioId` and a revision. Apply to base → exactly one new revision, and the previous one can be restored.
8. Amortisation: Σ principal = P; r = 0; n = 1; `NON_AMORTISING`; UGX (0 dp) and USD (2 dp) both correct.
9. Affordability: boundary H0 == P → YES; buffer > L → NOT_YET; no income source → NOT_YET with an explanation; missing fee band → warning.
10. Proposed budget: preview total = engine total. Confirm creates 1 budget, N categories and 0 ledger rows; a stale preview is rejected.
11. Daily checklist on a Saturday for a Mon–Fri plan warns that the day is not applicable; monthly items appear only on their date.
12. Overflow shows a recoverable message and never crashes. Live recompute ≤300 ms for 100 items × 12 months on a mid-range device.
13. Existing ScenarioRepositoryTest and DailyScenarioRepositoryTest still pass (no regression).

# Feature gap analysis

**Date:** 2026-12-14
**Inputs:** EXISTING_APPLICATION_AUDIT.md (defect IDs D1–D23) and COMPETITOR_BENCHMARK.md.
**Rule:** a gap is listed only if closing it gives our users a clear benefit. Being "something a competitor has" is not enough.

The 12 success criteria from the brief are used as the spine. For each, we state where FinanceBuddy is today, then rate the gap.

| # | Success criterion | Today | Gap | Rating |
|---|---|---|---|---|
| 1 | Enter their income | Income records with a free-text source; planned budget income is separate | No income *sources* with expected schedules or min/typical/max ranges; irregular income cannot be planned | **Missing** |
| 2 | Create a financial plan | Budgets with fixed/% categories; scenarios → proposed budget | Budgets are one-off date ranges (no rolling monthly periods); budgets made from scenarios show 0 % used (D21) | **Weak** |
| 3 | Estimate daily expenses | Ordered items with B/R/W amounts and schedules; occurrence-based projection | Day/week/month/year windows are wrong (D9, D10, D17); dialog-based entry is slow | **Incomplete** |
| 4 | Simulate financial situations | B/R/W totals only | **No what-if, no variants, no income/loan/rent changes, no cash-flow timeline** | **Missing (core differentiator)** |
| 5 | Know if a decision is affordable | — | No affordability check; no account balances to start from | **Missing** |
| 6 | Track actual activity | Ledger, recurring, daily checklist | No accounts/wallets (cash vs MoMo vs bank), no transfers or MoMo fees; recurring defects (D1, D2, D13); slow entry | **Incomplete** |
| 7 | Compare actuals with plans | Budget utilisation; scenario actuals; weekly/monthly reconciliation | Checklist inflates the plan (D12); no "forecast vs actual" history view; no trend over periods | **Weak** |
| 8 | Identify savings opportunities | Insights: spending trend, utilisation, pace | Insights are not tied to scenarios ("cut lunch 2,000/day → 44,000/month") | **Weak** |
| 9 | Manage debts and goals | Debts, payments, snowball/avalanche, goals | Interest is not modelled (D8); no flat-rate SACCO or fixed-fee MoMo loans; no "extra payment saves X"; balance integrity (D4) | **Incomplete** |
| 10 | Clear, understandable information | Charts, cards | God-activity UI, typed dates, no back stack, a11y gaps (D20) | **Weak** |
| 11 | Easy to use | — | 5+ taps per expense; scenario editing is a chain of dialogs | **Weak** |
| 12 | Financially accurate | Exact integer money | Calendar and recurrence defects above | **Fix first (P0/P1)** |

## Gaps by area

### Financial management
| Gap | User benefit | Evidence |
|---|---|---|
| Accounts / wallets (Cash, MTN MoMo, Airtel Money, Bank, SACCO) with balances | "How much do I actually have, and where?" This is the starting point for any affordability answer. | Audit B.4; MyPesa Guard tracks cash/MoMo/bank separately |
| Transfers with mobile-money fees | Withdrawal and send charges are a real, invisible monthly cost in Uganda | Audit B.4 |
| Income sources with schedules and ranges | Plan against worst-case income; casual or boda income can be 0 in a bad week | Benchmark §3.4.5; Simplifi opt-in pattern |
| Rolling budget periods (monthly/weekly repeat) | No need to duplicate budgets every month; planned vs actual over time | Audit B.4.6 |
| Debt terms: reducing-balance, flat-rate and fixed-fee loans | True cost of SACCO, bank and MoMo loans; correct "paid off" status | D8; Audit A.3(5) |

### Financial intelligence
| Gap | User benefit | Evidence |
|---|---|---|
| What-if engine (base + deltas, never mutating the base) | Answers "what if I move into a 200k rental?" in seconds, with no risk to the real plan | Brief §5C/D; ProjectionLab sandbox |
| Monthly cash-flow timeline with lowest-balance date | Shows the mid-month crunch before payday, not just the month total | PocketSmith daily forecast |
| Affordability check (YES / YES_BUT / NOT_YET + earliest date) | Direct answer to "Can I afford UGX 500,000?" | Brief §2; nobody offers it |
| Forecast vs actual | Learn how realistic one's estimates are | PocketSmith; our snapshots already exist |
| Corrected month-end forecast (scheduled vs discretionary pace) | Removes alarming false negatives (D11) | D11 |
| Debt payoff projection with interest and "extra payment saves" | Motivation and correct payoff dates | YNAB Loan Planner |

### User experience
| Gap | User benefit | Evidence |
|---|---|---|
| Quick-add expense (≤3 taps, number pad, recent items) | Users actually keep records | Audit B2 |
| Full-screen Scenario Planner with a live what-if sheet | Interactive simulation, not dialogs | Audit B10 wireframes |
| Date pickers, back navigation, rotation-safe forms | Fewer errors and less lost input | D20 |
| Home layout from the Finora reference: balance card, recent list, W/M/Y chart, donut, goals | Clear overview at a glance | Audit B9 |
| Accessibility: TalkBack-readable amounts, touch targets, string resources | Inclusive; localisation-ready (e.g. Luganda/Swahili later) | D20 |

### Data management
| Gap | User benefit | Evidence |
|---|---|---|
| Migration tests + backup format 4 with defaults | Upgrades never lose data | D6, D7 |
| Category archive instead of delete; name snapshots; void instead of delete | History stays true | D3; Audit B.5 |
| Balance reconciliation from history | Totals can always be trusted | D4 |
| Optional encryption at rest (SQLCipher) and encrypted backups | Protects a lost or shared phone | D23 |

### Regional suitability (Uganda and other African markets)
| Topic | Today | Recommendation | Mandatory? |
|---|---|---|---|
| UGX and other currencies | Per-currency precision (UGX 0 dp), no mixing | Keep. Add a default currency at first run (UGX); optional user-entered exchange rate only for display totals (P3) | Keep as is |
| Cash | Payment method text | Cash wallet account per currency | Yes (P1) |
| Mobile money | Payment method text | MoMo/Airtel wallet accounts; transfer fees from **user-maintained** fee bands (no hard-coded tariffs; they change) | Yes, manual (P1) |
| MoMo SMS capture | — | Opt-in, on-device parsing that suggests entries, with one-tap confirm. Needs `READ_SMS`, which Google Play restricts to default SMS apps or approved exceptions. **Feasibility is uncertain.** Alternative: share-to-app or notification listener | **Optional, investigate (P3)** |
| MoMo / bank API integration | — | MTN MoMo Open API and Airtel APIs are business/collection APIs, not personal-statement APIs. Statement import (CSV/PDF upload) is more feasible | **Optional (P3)** |
| Irregular income | — | Income ranges, plan on worst case, surplus allocation | Yes (P1) |
| Flexible payment schedules | Daily/weekly/monthly/custom items | Add EVERY_N_DAYS and "working days only" with an editable holiday list | P2 |
| Unreliable connectivity | Fully offline except the splash photo | Remove INTERNET (D15) | Yes (P1) |
| Local categories | User-defined | Optional starter set: Transport (taxi/boda), Airtime & data, Food, Rent, School fees, Utilities (Yaka/water), MoMo charges, SACCO, Church/giving, Family support | P2 |
| Informal and SACCO loans | Generic debts | Flat-rate monthly and fixed-fee loan types; "owed to me" | P1/P2 |

## Things we deliberately will NOT build
- **Bank aggregation.** Low coverage in the region, and the top complaint source for competitors.
- **Multi-decade Monte Carlo and tax modelling.** Wrong horizon for this audience.
- **AI chat assistant.** It needs connectivity and adds privacy risk. Rule-based, data-grounded recommendations come first.
- **Send/Receive/Investments screens** from the Finora image. The app does not move money, and investments are out of scope.
- **An unexplained "financial health %" score.** If we add a health indicator, it must show its formula, for example a runway in months.

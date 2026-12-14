# Competitor benchmark

**Date:** 2026-12-14
**Authors:** Agent 1a (MyPesa Guard, YNAB, PocketSmith) and Agent 1b (Monarch, ProjectionLab, Simplifi). Lead review and consolidation.
**Method:** desk research only, using official sites, help centres, app-store listings, pricing pages and third-party reviews. **No competitor app was installed or tested.**

**Evidence tags used throughout:**
- **Verified:** official docs or help centre.
- **Advertised:** marketing page only.
- **Reported:** third-party review or complaint.
- **Assumption.**
- **Unavailable.**

Sources are inline in the appendices. Prices were seen on 2026-12-14 and will change.

## 1. MyPesa Guard identification

Identified with high confidence. It is **"Mypesaguard: Money Tracker UG"**:
- Google Play package `com.mypesaguard.app`, developer "Mypesaguard".
- Website: https://mypesaguard.netlify.app/
- Built by an independent developer in Kampala.
- 100+ installs, no ratings. Last updated 7 Dec 2026.

Rejected candidates: PesaGuard (business M-Pesa reconciliation), PocketGuard (US), and other M-Pesa/MoMo SMS trackers. The reasons are in Appendix A §0.

**Caveat:** almost every MyPesa Guard claim is *Advertised* by the developer. There are no independent reviews.

**Trust issue found:** its Play "Data safety" section says "No data collected", but its privacy policy describes account data and Supabase sync.

## 2. Consolidated feature matrix

Legend: **A** Available · **P** Partial · **N** Not available · **U** Unverified.

The FinanceBuddy column is verified in our code (see EXISTING_APPLICATION_AUDIT.md). The other columns summarise Appendix A §4 and Appendix B §4, where each cell has its source.

| Feature | FinanceBuddy (today) | MyPesa Guard | YNAB | PocketSmith | Monarch | ProjectionLab | Simplifi |
|---|---|---|---|---|---|---|---|
| Budgets | A | A | A | A | A | N (expense streams) | A |
| Flexible budget periods | P (custom start/end; no rolling periods) | U (monthly) | P (targets) | A (daily/weekly/monthly) | U (monthly) | P (yearly streams) | N (monthly) |
| Multiple income sources | P (free-text source, no expected ranges) | A | A | A | A | A | A |
| Expense tracking | A (manual) | A (manual + MoMo SMS) | A | A | A | N | A |
| Planned vs actual | A | P | A | A | A | P | A |
| Recurring transactions | A (with P0 bugs) | U | A | A | A | N | A |
| Cash-flow forecast | P (linear, buggy) | U | U (not found) | **A (best in class)** | P/A (Plus) | A (Premium) | P (excludes planned spend) |
| Best/realistic/worst scenarios | **A** | U | U | P (generic) | N/U | A (probabilistic) | N |
| What-if simulation | **N** | U | P (loan planner) | A (toggle layers) | A (Plus) | **A (best UX)** | P (retirement only) |
| Scenario comparison | P (mixes currencies) | U | U | P (overlay) | U | A (Premium) | N |
| Debt payoff planning | P (ordering, no interest) | P (informal loans) | A (loan planner) | P | P | P | N |
| Savings goals | A | A | A | P | A | A | A |
| Dashboards | A | P | P | A | A | A | A |
| Reports / export | A (CSV/PDF) | P (CSV) | A | A | A | A | P |
| AI features | N | U | P (external connector) | A (categorisation) | A | N | A |
| Offline use | **A** | A (Advertised) | U | U | N/U | N | N/U |
| Mobile app | A (Android) | A (Android + PWA) | A | P (3.1★ iOS) | A | U (web) | A |
| Multi-currency | A (strictly separated) | P | P (one per plan) | A | P/U | P | N (USD/CAD) |
| Cash & mobile money | P (payment method only) | **A (MoMo/Airtel SMS)** | P (cash) | P (cash) | P (cash) | N | P (cash) |
| Bank sync | N (by design) | N (Assumption) | A (US/CA/UK/EU) | A (selected countries) | A (US/CA) | N (optional) | A (US/CA) |
| Data export / backup | A (JSON backup, CSV/PDF) | A (CSV, cloud backup) | A (web) | A | P | A | P (web CSV) |
| Price (seen 2026-12-14) | Free (not set) | Free, no ads | US$14.99/mo or $109/yr | Free; $14.95–$39.95/mo | $14.99/mo or $99.99/yr; Plus $199.99/yr | Free; $129/yr; $549/yr | $6.99/mo |

## 3. Lead synthesis

### 3.1 What competitors do especially well, and what we take from each

| Pattern | Who | Why it matters for our users | Adopt? |
|---|---|---|---|
| Sandbox over a protected baseline, with an explicit exit: **Revert / Keep / Save as new** | ProjectionLab (Verified) | Lets users experiment with no fear of breaking their real plan. This is a direct requirement in our brief (§5D). | **Yes, core of the what-if UX** |
| Baseline drawn dashed and the experiment solid on one chart; per-row **current / difference / baseline** | ProjectionLab (Verified) | Easy to read on a phone. The difference is what users actually care about. | Yes |
| Calendar-based daily balance forecast that shows the lowest point before payday | PocketSmith (Verified) | Ugandan users run out of cash mid-month, not at month-end. | Yes, as a lightweight version |
| Forecast vs actual ("you planned 420k, you spent 465k") | PocketSmith (Verified) | Closes the Analyse → Improve loop. | Yes; we already store snapshots |
| "Safe to spend" today: income − bills − savings − planned, per day | Simplifi (Verified) | Builds the month down to a daily figure. Our item lists build the day up to the month, so we can show both. | Yes |
| Irregular income excluded until the user opts it in | Simplifi (Verified) | A conservative default for casual or boda-boda income. | Yes, as income ranges (min/typical/max) |
| "Flex" bucket for variable spending | Monarch (Verified) | Users with irregular income cannot manage 30 categories. | Maybe (P3) |
| Life-event presets with visible, editable assumptions | Monarch (Advertised) | Speeds up what-if creation. | Yes, with local presets: rent, school fees, boda loan |
| Loan planner: "extra payment → time and interest saved" | YNAB (Advertised) | Concrete motivation to pay down debt. | Yes |
| Opt-in, on-device MoMo/Airtel SMS → one-tap confirm (never silent import) | MyPesa Guard (Verified in privacy policy) | The biggest friction cut for this market. | Investigate (P3); see the risks in the Roadmap |

### 3.2 Expected by users (table stakes)

- Fast expense entry.
- Category budgets with progress.
- Recurring bills.
- Savings goals with progress bars.
- A monthly analytics chart.
- Export.

FinanceBuddy already has all of these. Entry speed and visual clarity are weak; see the Audit, UI §B2–B4.

### 3.3 Unnecessary complexity (do not copy)

- Bank aggregation. It is the #1 complaint source for Monarch, PocketSmith and YNAB, and it barely covers Uganda.
- Multi-decade Monte Carlo simulation and US tax modelling (ProjectionLab).
- Scenarios tied to individual accounts, with primary/secondary/parked states (PocketSmith).
- YNAB's strict zero-based method and credit-card category mechanics.
- Two forecasts that disagree with each other (Simplifi: planned spend counts in the budget but not in the cash-flow projection). **We must use one projection engine everywhere.**
- Engagement gimmicks (streaks, referral tiers) and an unexplained "Financial Health 92%" score. The "Finora" reference image shows one; see the Audit, §B9.

### 3.4 Gaps in the market and our differentiation

1. **No product builds a budget from an ordered daily item list** (taxi + lunch + taxi = UGX 14,000/day) and projects it to week, month and year. We already have the engine.
2. **Short-horizon (week/month/year) scenario planning for everyday budgets is underserved.** ProjectionLab and Monarch Plus offer what-if only for long-term net worth, behind US$129–200/yr.
3. **Offline what-if is unoccupied.** MyPesa Guard is offline but has no simulation; the others simulate but are cloud-only.
4. **Approved scenario → proposed budget → planned vs actual.** None of the six documents this full loop.
5. **Irregular income as low/typical/high cases** is not offered as a first-class concept anywhere.
6. **UGX, cash and mobile money with flat-rate SACCO and MoMo loan maths.** Only MyPesa Guard targets this market, and it has no planning.

### 3.5 Competitive watch

MyPesa Guard is the only same-market competitor. It ships actively and has MoMo SMS capture. Our moat should be **planning and simulation**, not tracking parity.

A cheap trust win: keep our Play Data-safety declaration accurate. That means removing the unnecessary INTERNET permission (see the Audit).

---

# Appendix A: Research report (Agent 1a): MyPesa Guard, YNAB, PocketSmith


Prepared for FinanceBuddy (offline-first Android personal finance app for Uganda and other African markets).
Research date: **2026-12-14**. Author: Agent 1a.

## How to read this document

Every claim carries an evidence tag:

| Tag | Meaning |
|---|---|
| **Verified** | Stated in official docs, a help centre, release notes or a store listing's factual fields, with URL |
| **Advertised** | Stated only on a marketing page or a store description written by the vendor |
| **Reported** | From a third-party review or user complaint, with URL |
| **Assumption** | My inference; not stated by any source |
| **Unavailable** | I looked and found no reliable information |

- **No app was installed or tested.** Everything comes from web sources.
- Prices and feature sets change. Each price shows the date it was seen. Undated third-party reviews may be stale.
- Several third-party "YNAB complaints" pages are written by competing apps (Pocket Clear, Budget Utopia, unstar.app, Waypoint). I flag these as biased where they are used.

---

## 0. Identifying "MyPesa Guard"

**Result: identified with high confidence.** The product is **"Mypesaguard: Money Tracker UG"** on Google Play.

| Field | Value | Tag / Source |
|---|---|---|
| Play Store package | `com.mypesaguard.app` | Verified: https://play.google.com/store/apps/details?id=com.mypesaguard.app |
| Developer name on Play | "Mypesaguard" | Verified (Play listing developer link) |
| Developer | "An independent developer in Kampala, Uganda"; "Built by a Ugandan developer" | Verified: privacy policy https://mypesaguard.netlify.app/privacy ; Advertised: Play description |
| Website | https://mypesaguard.netlify.app/ (web app at https://app.mypesaguard.com) | Verified (site footer links) |
| Contacts | mypesaguard@gmail.com (Play listing); hello@mypesaguard.com (website, privacy policy) | Verified |
| Installs | 100+ | Verified (Play listing, fetched 2026-12-14) |
| Ratings / reviews | None shown on Play | Verified (no rating shown when fetched 2026-12-14) |
| Last updated | Dec 7, 2026 ("Improved notifications & alerts, Bug fixes") | Verified (Play listing) |
| Privacy policy last updated | 21 November 2026 | Verified (privacy policy) |

**Why it is the match:** the name matches once spacing is removed, and it targets Uganda and mobile money (MTN MoMo and Airtel Money), as the brief expected.

**Other candidates found and rejected:**

| Candidate | URL | Why it is not a match |
|---|---|---|
| PesaGuard (Victor Kipruto / DataForge) | https://dev.to/victor_kipruto_0f44ad2a3b/my-new-project-1k69 | B2B M-Pesa reconciliation engine on the Safaricom Daraja API. Not a consumer app and not named "MyPesa Guard". |
| PocketGuard | https://pocketguard.com/budgeting/ | A US budgeting app with a similar name. Not "Pesa". |
| Pesalytics, Hebua, Mula, FlowWise, CountPesa, GetMyCents, MobiSpend | e.g. https://play.google.com/store/apps/details?id=com.pesalytics , https://getmycents.com/ | Similar M-Pesa or MoMo SMS trackers with different names. A third-party page lists "MyPesaGuard" as a CountPesa alternative ([chrome-stats](https://chrome-stats.com/d/com.countpesa/reviews)). |

**Caveats:**
- This is a very young app (100+ installs, no ratings), so there is **no independent review evidence**.
- Nearly every MyPesa Guard claim below is **Advertised**. It comes from the developer's own Play description or website.

---

## 1. MyPesa Guard (Mypesaguard: Money Tracker UG)

Sources:
- Play listing: https://play.google.com/store/apps/details?id=com.mypesaguard.app (raw page fetched 2026-12-14)
- Website: https://mypesaguard.netlify.app/
- Privacy policy: https://mypesaguard.netlify.app/privacy
- Play Data safety: https://play.google.com/store/apps/datasafety?id=com.mypesaguard.app

### Positioning and target audience
- **Pitch:** "Ever reached the 20th and wondered where your salary went?" The app is a "free money tracker built for how people really handle money: mobile money, cash, and a salary that has to stretch". **Advertised** (Play).
- **Market:** built for Uganda, "ready for anywhere". Users pick a country and currency ("shillings, naira, rand, dollars and more"). **Advertised** (Play).
- **Audience:** salaried urban users. This is my reading of the "salary" framing, not something the developer states. **Assumption.**

### Main features (all **Advertised** unless noted)
- Log an expense in seconds, tagged by payment method: cash, mobile money, bank or card.
- **MoMo SMS capture (Uganda, Android only).** Opt-in. MTN MoMo and Airtel Money SMS become a "one-tap prompt to log the payment". Messages are parsed on the phone and never uploaded. **Verified** in the privacy policy: the app extracts amount, merchant and reference on-device and ignores other SMS.
- A monthly plan built around income, with category budgets and "warnings before you overspend". The site also mentions a **"daily spending figure"**.
- Income tracking: "salary, business and side income".
- Insights: "Insights that read like a mentor, not a spreadsheet". They cover where money went, what changed, habits, the last six months, "small spends that add up", "categories that keep growing" and "your calmest day of the week".
- Weekly summaries and reminders, streaks, a home-screen widget, app lock (fingerprint or PIN).
- "Money IQ" bite-size financial lessons.
- Savings goals with targets.
- Loans you owe or are owed, e.g. "SACCO loans or money from a friend" (website).
- CSV export.
- Referral programme: invite 3 friends to become a "Founding Member".

### Budget creation and management
- Monthly, category-based plan built around income, with overspend warnings. **Advertised.**
- Release notes cited by search mention a "simpler budget" in a recent update. **Reported** (search snippet of the Play listing; not seen in the fetched "What's new").
- Budget periods other than monthly: **Unavailable.**

### Income and expense tracking
- Manual entry, plus SMS-assisted prompts for MoMo. **Advertised / Verified** (privacy policy).
- Multiple income types. **Advertised.**
- A search snippet also mentioned "a monthly view of MoMo charges", i.e. transaction fees. **Reported** (search summary of the listing's update notes; not confirmed in the fetched page).

### Forecasting, scenarios and what-if
- No forecasting, best/realistic/worst scenarios or what-if simulation is mentioned on the Play listing or the website. **Unavailable.**
- "Daily spending figure" and "warnings while there is still time to adjust" suggest a simple run-rate check, not a forecast. **Assumption.**

### Debt, savings goals, dashboards, reports
- **Debt:** loan tracking, including informal loans (SACCO, friends). Payoff planning or interest calculation is not mentioned. **Advertised** / payoff **Unavailable**.
- **Savings goals:** **Advertised.**
- **Insights / analytics:** six-month history and pattern insights. **Advertised.** Chart types: **Unavailable.**
- **Reports / export:** CSV export. **Advertised**; data download is **Verified** in the privacy policy.

### UX and navigation
- Unavailable. There are no screenshots reviewed and no third-party reviews.

### Automation and recurring transactions
- SMS-to-prompt capture. Logging stays one tap and is not fully automatic. **Advertised.**
- Reminders. **Advertised.**
- Recurring transactions: **Unavailable.**

### AI features
- Nothing is described as AI. Whether the "mentor" insights are rule-based or AI-generated is **Unavailable.**

### Pricing and monetisation
- "Free to download and use", no card required. **Advertised** (website, seen 2026-12-14).
- Play shows no "In-app purchases" or "Contains ads" label. **Verified** (Play page fetched 2026-12-14).
- The privacy policy says there are "no ads, no advertising ID, and no data sales". **Verified.**
- The business model is unclear. A "Founding Member … first in line for every perk" line hints at a future premium tier. **Assumption.**

### Offline and mobile experience
- "Works offline and backs up when you're back online". Logging, budgets and insights work without internet; internet is needed only for backup. **Advertised** (Play and website).
- Platforms:
  - Native Android app.
  - Web app / PWA for iPhone and desktop. MoMo SMS capture is Android-only. **Advertised** (website).

### Privacy and security
- **Guest mode:** "No account needed", and data stays on the phone. **Advertised.** The privacy policy confirms local-only storage without an account. **Verified.**
- **Optional account:** email or Google sign-in. Records sync to **Supabase**; data "may be stored in a different country". **Verified** (privacy policy).
- **Analytics:** usage analytics carry a random install ID. They exclude amounts, notes and merchant names, can be switched off, and are kept for 13 months. **Verified** (privacy policy).
- **Data control:** data download and account deletion in-app and on the web. **Verified.**
- **Inconsistency:** the Play Data safety section says "No data collected". It also says "App interactions" and "Other app performance data" are shared for functionality or analytics. Yet the privacy policy describes collecting name, email, country, currency and synced records. **Verified** (both pages, 2026-12-14). This is a trust and accuracy issue in the declarations, not evidence of misuse.

### Limitations and complaints
- No user reviews exist yet. **Unavailable.**
- Observable limits:
  - Very small install base.
  - Single-person developer.
  - SMS capture is Uganda-only and Android-only.
  - No forecasting or scenario planning.

  **Verified / Assumption** (inferred from listing data).

---

## 2. YNAB (You Need A Budget)

### Positioning and target audience
- A method-led, **zero-based / envelope budgeting** product: "you decide what your money is for—before you spend it". The tagline is "get good at money". **Advertised:** https://www.ynab.com/features
- **Audience:** mainly North America, the UK, the EU and Australia. That is where bank sync works (US, Canada, UK, selected European countries). **Verified:** https://support.ynab.com/en_us/how-direct-import-works-H1IGYLgnxl.md , https://support.ynab.com/en_us/direct-import-in-europe-Syae1z_A9.md
- **Naming:** YNAB now calls a budget a **"plan"** (e.g. "How to Export Plan Data", "Plan Reset"). **Verified** (support article titles).

### Main features (**Advertised** at https://www.ynab.com/features unless noted)
- Assign every unit of money to categories ("Ready to Assign").
- Targets.
- Loan Planner.
- Spending and net worth reports.
- Direct Import (bank sync).
- Apple Card import.
- Card Mode: swipe-based transaction review. **Verified** in release notes, 22 Sep 2026: https://www.ynab.com/release-notes
- Photo/receipt upload.
- Category templates.
- Focused Views.
- Plan Reset.
- Subscription sharing with up to 6 people.

### Budget creation and management
- **Zero-based assignment, monthly plan.** Money is assigned to categories. A redesigned "assign" experience is in preview, with auto-assign by group, "Add Half" and undo (18 Nov 2026). **Verified:** https://www.ynab.com/release-notes
- **Targets** carry budget-period flexibility inside a monthly plan. **Verified:** https://support.ynab.com/en_us/getting-started-with-targets-ryAEP08xC.md
  - Periods: Weekly, Monthly, Yearly, Custom (due date, repeating or not).
  - Behaviours: "Set aside another…", "Refill up to…", "Fill up to…", "Have a balance of…".
  - The category shows the amount "needed to fund the target".
- **Plan Reset** pulls unspent money back to "Ready to Assign" for re-prioritisation and is undoable.
  - **Verified:** https://support.ynab.com/en_us/plan-resets-and-fresh-starts-HkXYR_c0q.md
  - Marketed as "A safe sandbox to imagine what your money could do without changing your current plan". **Advertised:** https://ynab.com/features
  - **Fresh Start** saves a copy of the old plan. **Verified** (same article).

### Income and expense tracking
- Manual entry and Direct Import (Plaid, MX; TrueLayer phased out in Europe from 21 Jan 2025). **Verified:** https://support.ynab.com/en_us/direct-import-in-the-uk-and-eu-an-overview-Syae1z_A9
- File import (QFX/OFX/QIF) on iOS, 3 Dec 2026. **Verified:** release notes.
- Income is not budgeted ahead. You assign money you already have, which suits the method but not irregular-income projection. **Verified** in principle (method; features page).

### Forecasting
- No cash-flow forecast feature appears in YNAB's features page or recent release notes (Sep–Dec 2026). **Unavailable / Not advertised.**
- Targets give forward-looking "needed" amounts, which act as a partial substitute. **Verified** (targets article).
- I found no reliable source on whether YNAB has a dedicated forecast view. **Unavailable.**

### Best/realistic/worst scenarios and what-if simulation
- **Best/realistic/worst scenarios:** none. **Unavailable.**
- **What-if:**
  - Plan Reset "sandbox" (re-assign current money). **Advertised.**
  - Loan Planner simulates extra payments: "how much time and interest you'll save". **Advertised:** https://www.ynab.com/ynab-loan-planner/ , https://ynab.com/blog/ynab-loan-planner
  - No general income or expense what-if. **Assumption** (absent from docs).

### Debt management and payoff planning
- Loan accounts can be paired with a category. This adds a payoff calculator, a "Record Payment" button and a Monthly Debt Payment target. **Verified:** https://support.ynab.com/en_us/loan-accounts-a-guide-HkNSkPHJi.md
- Credit-card interest gets its own handling (7 Oct 2026). **Verified:** release notes.

### Savings goals
- Implemented as Targets ("Have a balance of … by date", etc.). **Verified:** targets article.

### Dashboards, analytics, reports
- Spending and net worth reports with charts. **Advertised:** features page.
- "Reflection" data export exists. **Verified:** https://support.ynab.com/en_us/how-to-export-reflection-data-Bykou09.md (title only seen).

### UX and navigation
- Web, iPhone, Android, iPad and Apple Watch. **Advertised.**
- Mobile review flow: Card Mode, batch filters. **Verified:** release notes.
- Learning curve: reviewers and users call it steep. Estimates of "a few months" and "2–4 weeks to internalize" come from Trustpilot and from a competitor blog. **Reported:** https://www.trustpilot.com/review/youneedabudget.com , https://unstar.app/blog/ynab-rocket-money-monarch-everydollar-copilot-budget-apps-ranked-2026 (competitor, biased).

### Automation and recurring transactions
- Scheduled transactions are supported: repeating, with "Enter Now". **Verified:** https://support.ynab.com/en_us/scheduled-transactions-a-guide-BygrAIFA9
- Direct Import gives automatic transaction feeds. **Verified.**
- Auto-assign. **Verified** (release notes).

### AI features
- **YNAB MCP server** (19 Nov 2026) lets Claude or ChatGPT read the plan and optionally edit it: add transactions, move money. It is opt-in, read-only or write. **Verified:** https://www.ynab.com/release-notes , https://www.ynab.com/up-next
- No built-in in-app AI assistant is described. **Unavailable.**

### Pricing (seen 2026-12-14, USD)
**Verified:** https://www.ynab.com/pricing
- Monthly: US$14.99/month.
- Annual: US$109/year (about $9.08/month).
- Trial: 34 days, no card needed when signing up directly. Referral trials are 6 weeks (release notes, 25 Sep 2026).
- Students: free 365 days.
- No free tier.
- Sharing: up to 6 people on one subscription.
- Prices are USD only, and "exchange rates aren't reflected". The page detected an Australian locale, so regional pricing may differ.

Price-increase complaints (US$84 → $99 → $109) are **Reported:** https://pocketclear.app/blog/ynab-complaints-problems.html (competitor, biased), https://fortune.com/article/ynab-pros-and-cons

### Offline and mobile experience
- Official documentation on offline behaviour: **Unavailable.**
- The features page I fetched does not mention offline use. **Verified** (absence, 2026-12-14).
- A competitor blog says YNAB needs internet for most functions. **Reported** (biased): https://pocketclear.app/blog/ynab-complaints-problems.html
- Plan/CSV export is **web-only**, not available in the mobile apps. **Verified:** https://support.ynab.com/en_us/how-to-export-plan-data-Sy_CouWA9

### Multi-currency
- One currency per plan. YNAB recommends a separate plan per currency. **Verified:** https://support.ynab.com/en_us/using-multiple-currencies-in-ynab-a-guide-SyBF6PHno

### Privacy and security
**Verified:** https://ynab.com/ynab-privacy , https://www.ynab.com/features
- "YNAB doesn't sell your financial data". It does use targeted advertising to acquire users, with an opt-out.
- Encryption in transit and at rest; 2FA.
- Bank connections are read-only, via aggregators.
- Deletion is irreversible.

### Limitations and complaints
- **Price** and **learning curve.** **Reported** (above).
- **No African bank sync:** coverage is US/CA/UK/EU. **Verified** (Direct Import docs).
- **No forecasting or scenarios:** **Unavailable** in docs.
- **Weak multi-currency:** **Verified.**

---

## 3. PocketSmith

### Positioning and target audience
- A personal finance tool centred on **calendar-based cash-flow forecasting** ("accurate to the day, up to 60 years in the future") and **what-if scenarios**. **Advertised:** https://www.pocketsmith.com/features/budgets-and-planning
- **Audience:**
  - Planners, households, multi-currency users and digital nomads. **Advertised:** https://pocketsmith.com/community/digital-nomads
  - Mainly NZ, AU, US, UK and EU. **Assumption** (based on provider coverage below).

### Main features
- Calendar, forecasting, scenarios, budgets, bank feeds and multi-currency.
- Dashboards (widgets), net worth, Income & Expense reports.
- Files page for receipts and bills, launched 21 Jul 2026.
- MCP server and AI categorisation.

**Verified:** https://www.pocketsmith.com/news/ and plans page https://my.pocketsmith.com/plans

### Budget creation and management
- Each budget gets its own period ("daily coffee, weekly groceries, monthly rent"), start and end dates, roll-up and rollover. **Advertised:** budgets-and-planning page.
- Budgets are **scheduled events on the calendar** that drive the forecast. **Verified:** https://learn.pocketsmith.com/article/1246-using-the-calendar-and-forecast-graph
- Budget Analysis overhaul, stage 1 (9 Mar 2026). Rollover checkbox in the Income & Expense report (26 Mar 2026). **Verified:** news page.

### Income and expense tracking
- Bank feeds via Yodlee (global / North America), Salt Edge (UK/EU) and Akahu (NZ). Marketing claims "12,000 institutions in 49 countries".
  - **Verified** providers: https://learn.pocketsmith.com/article/249-about-yodlee-our-global-data-partner , https://learn.pocketsmith.com/article/1263-salt-edge-uk-eu-bank-feeds
  - **Advertised** count: https://www.pocketsmith.com/tour/automatic-bank-feeds/
- Uganda or Kenya bank coverage: **Unavailable.**
- Manual accounts and file imports are also supported. **Verified:** https://learn.pocketsmith.com/article/238-importing-bank-files-into-pocketsmith

### Forecasting (key strength)
**Verified:** https://learn.pocketsmith.com/article/1246-using-the-calendar-and-forecast-graph
- **Forecast graph:**
  - Daily balances for 3 months ahead, then weekly.
  - Hover to see the projected balance.
  - Colour coding: green/red for actual balances, blue/orange for positive/negative forecasts.
- **"Show actuals in history"** compares past actual balances with historic forecasts. Large gaps flag budgets that don't match real spending.
- **Forecast horizon by plan:** 6 months (Free), 10 years (Foundation), 30 years (Flourish), 60 years (Fortune). **Verified:** https://my.pocketsmith.com/plans (seen 2026-12-14)
- **Calendar sync:** the forecast calendar can be subscribed to via Webcal. **Reported** (search summary of help content).
- **Interest:** entering an interest rate models compounding. **Advertised.**

### Best/realistic/worst scenarios and what-if
- **Scenario model:** a scenario is "a set of scheduled budgets that can be assigned to an account". **Verified:** https://learn.pocketsmith.com/article/1248-everything-you-need-to-know-about-scenarios-in-pocketsmith
  - **Primary scenario:** the account's normal forecast.
  - **Secondary scenarios:** what-ifs that add to or subtract from the forecast and can be toggled on or off. Examples: car purchase, debt payoff, wedding.
  - You budget only the *difference* when changing an existing budget.
  - Parked scenarios are excluded from spending analysis.
- **Comparison:** done by **toggling scenarios on or off and watching the forecast line change**. There is no side-by-side table and no labelled best/realistic/worst cases. **Verified** (same article; the scenario guide: https://pocketsmith.com/plan-ahead/what-if-scenarios)
  - Best/realistic/worst could be modelled manually as three secondary scenarios. **Assumption.**
- **Plans:** the what-if guide lists "Plan PocketSmith Free", which suggests scenarios work on Free. **Verified** (guide metadata). Scenario count limits: **Unavailable.**
- **Promotion to budget:** turning a scenario into the real plan has no dedicated "promote" step. You would move budgets to the primary scenario or toggle permanently. **Assumption**; not documented in the sources read.
- **Mobile:** scenarios on mobile are **Unavailable** (not mentioned).

### Debt management and payoff planning
- Liability accounts, interest modelling, and transfer budgets that "automatically reduce the amount owing". **Reported/Advertised:** https://medium.com/pocketsmith/pocketprofiles-week-8-the-debt-crusher-b36b52465257 , https://www.pocketsmith.com/blog/amanda-tracks-her-debt-with-pocketsmith
- No dedicated snowball/avalanche payoff planner found. **Unavailable.**

### Savings goals
- No dedicated goals feature. Savings are handled through budgets and separate accounts, with help guides covering approaches. **Verified:** https://learn.pocketsmith.com/article/1282-managing-savings-in-pocketsmith-overview
- Dedicated goal UI: **Unavailable.**

### Dashboards, analytics, reports
- Custom dashboards: 2 on Free, 6 on Foundation, 18 on Flourish, unlimited on Fortune. **Verified:** plans page.
- Net Worth page with date controls (Jan 2026).
- Income & Expense report with comparison periods (16 Sep 2026); the Cashflows page was deprecated.
- Bill reminder widget, Feeds widget.

**Verified:** news page.

### UX and navigation
- **Web-first.** Mobile is the "PocketSmith Sidekick" companion app, which needs a web account. **Verified:** https://apps.apple.com/us/app/pocketsmith/id1159515083
- iOS rating: 3.1/5 from 53 ratings. **Verified** (App Store, fetched 2026-12-14).
- Mobile budget screen gained a date range selector and rollups (11 Oct 2026). **Verified:** news.
- Complaints:
  - The mobile app is limited compared with desktop. **Reported:** https://www.modestmoney.com/pocketsmith-complaints-and-negative-ratings and App Store reviews.
  - Mobile was days behind on feeds. The developer said feeds sync on web login but not in mobile apps at the time. **Reported:** App Store review responses (date unknown; may be stale).

### Automation and recurring transactions
- Recurring budgets and bills on the calendar; overdue bill flags (7 Oct 2026); category rules. **Verified:** news and calendar docs.
- Bank feeds. **Verified.**

### AI features
- **Categorize with AI** (19 Oct 2026): suggests categories and rules that the user confirms. **Verified:** https://www.pocketsmith.com/news/
- **Official MCP server** (1 Apr 2026; listed in Claude and ChatGPT directories, 25 Aug 2026): read-only or full access. **Verified:** https://www.pocketsmith.com/news/2026-04-01-pocketsmith-mcp-server-connect-ai-tools-to-pocketsmith/
- "AI Tasks" beta (May 2024). **Verified:** https://www.pocketsmith.com/news/2024-05-27-ai-tasks-in-beta/

### Pricing (seen 2026-12-14, USD)
**Verified:** https://my.pocketsmith.com/plans

| Plan | Monthly | Annual (per month) | Forecast | Bank feeds | Dashboards |
|---|---|---|---|---|---|
| Free | not listed (free) | n/a | 6 months | page ambiguous | 2 (2 accounts, 12 budgets) |
| Foundation | US$14.95 | US$9.99 | 10 years | 6, one country | 6 |
| Flourish | US$24.95 | US$16.66 | 30 years | 18, all countries | 18 |
| Fortune | US$39.95 | US$26.66 | 60 years | unlimited | unlimited |

- Annual billing saves 33%.
- Whether the Free plan includes automatic bank feeds is unclear. The page lists "manual imports" for Free. **Unverified.**

### Offline and mobile experience
- Web app plus companion iOS/Android apps. **Verified** (App Store listing).
- Offline capability: **Unavailable.** It is likely online-only because it is a web service. **Assumption.**

### Multi-currency
- Base currency plus per-account currencies, with daily exchange rates and automatic conversion. **Verified:** https://learn.pocketsmith.com/article/122-multi-currency-beta-features-in-pocketsmith
- Example in the docs: a user keeps offline (manual) accounts per currency and imports monthly. **Verified:** https://pocketsmith.com/blog/the-five-best-pocketsmith-features-for-travellers

### Privacy and security
- Read-only feeds; credentials held by Yodlee or Akahu, not PocketSmith.
- Encrypted in transit and at rest at device level. PocketSmith says it deliberately does **not** use field-level encryption.
- 2FA for all users.
- "Under no circumstances will PocketSmith sell your personal information."

**Verified:** https://pocketsmith.com/security , https://learn.pocketsmith.com/article/499-security , https://pocketsmith.com/legal/privacy-policy

### Limitations and complaints
- **Bank-feed reliability:** missing or disappearing transactions, and slow fixes ("up to 1 month" for the data provider). **Reported:** https://uk.trustpilot.com/review/pocketsmith.com
- PocketSmith itself lists feeds with "persistent issues". **Verified:** https://learn.pocketsmith.com/article/700-bank-feeds-with-persistent-issues
- **Mobile is limited** and web-dependent. **Reported** (above).
- **Complexity:** scenarios live under Settings > Organize accounts & scenarios, and the forecast depends on correctly modelled budgets (gaps flag mismatches). **Verified** (docs). Users find it complex. **Reported:** https://www.techradar.com/pro/software-services/pocketsmith-review (not fully read; treat as a pointer).

---

## 4. Feature matrices

Legend: **Available / Partial / Not available / Unverified**, each with its source. "Not available" means the vendor's own docs or listing show it is absent. Where the feature is merely not mentioned, I use "Unverified".

### 4a. MyPesa Guard

| Feature | Status | Source / note |
|---|---|---|
| Budgets | Available (Advertised) | Play listing: "monthly plan … budgets per category" |
| Flexible budget periods | Unverified | Only monthly is mentioned (Play listing, website) |
| Multiple income sources | Available (Advertised) | "salary, business and side income" (Play) |
| Expense tracking | Available (Advertised) | Play: cash / MoMo / bank / card |
| Planned vs actual | Partial (Advertised) | Budget warnings and a daily spending figure (website); no explicit plan-vs-actual report |
| Recurring transactions | Unverified | Only reminders are mentioned |
| Cash-flow forecast | Unverified | Not mentioned |
| Best/realistic/worst scenarios | Unverified | Not mentioned |
| What-if simulation | Unverified | Not mentioned |
| Scenario comparison | Unverified | Not mentioned |
| Debt payoff planning | Partial (Advertised) | Loan tracking (owe / owed, SACCO) on the website; no payoff plan mentioned |
| Savings goals | Available (Advertised) | Website |
| Dashboards | Partial (Advertised) | Insights, six-month view, widget (Play, website) |
| Reports / export | Partial (Advertised) | CSV export (Play); weekly summaries |
| AI features | Unverified | "mentor" insights are not described as AI |
| Offline use | Available (Advertised) | "Works offline and backs up when you're back online" (Play) |
| Mobile app | Available (Verified) | Android on Play; web/PWA for iPhone (website) |
| Multi-currency | Partial (Advertised) | One country and currency chosen (Play); several currencies at once is unverified |
| Cash and mobile-money support | Available (Advertised / Verified) | MTN MoMo and Airtel SMS capture (privacy policy) |
| Bank sync | Unverified (likely Not available) | Not mentioned; manual and SMS only (Assumption) |
| Data export / backup | Available (Verified) | CSV export; optional Supabase backup (privacy policy) |

### 4b. YNAB

| Feature | Status | Source / note |
|---|---|---|
| Budgets | Available (Verified) | Zero-based plan (features page, support) |
| Flexible budget periods | Partial (Verified) | Monthly plan; weekly, yearly and custom targets (targets article) |
| Multiple income sources | Available (Assumption) | Any inflow goes to Ready to Assign; no income-planning feature found |
| Expense tracking | Available (Verified) | Manual, Direct Import, file import |
| Planned vs actual | Available (Verified) | Assigned vs activity vs available; target "needed" (targets article) |
| Recurring transactions | Available (Verified) | Scheduled transactions guide |
| Cash-flow forecast | Unverified (not found) | Absent from features page and release notes |
| Best/realistic/worst scenarios | Unverified (not found) | Not in docs |
| What-if simulation | Partial | Plan Reset "sandbox" (Advertised); Loan Planner extra-payment simulator (Advertised) |
| Scenario comparison | Unverified (not found) | Not in docs |
| Debt payoff planning | Available (Verified) | Loan accounts, payoff calculator, Loan Planner |
| Savings goals | Available (Verified) | Targets |
| Dashboards | Partial (Advertised) | Reports exist; no customisable dashboard found |
| Reports / export | Available (Verified) | Spending and net worth reports; CSV/TSV export, web only |
| AI features | Partial (Verified) | External MCP server only (Nov 2026) |
| Offline use | Unverified | No official documentation |
| Mobile app | Available (Advertised) | iOS, Android, iPad, Watch |
| Multi-currency | Partial (Verified) | One currency per plan; separate plans recommended |
| Cash and mobile-money support | Partial (Assumption) | Cash can be a manual account; no MoMo or SMS support |
| Bank sync | Available in US/CA/UK/EU (Verified) | Plaid / MX; no African coverage found |
| Data export / backup | Available (Verified) | CSV/TSV export (web) |

### 4c. PocketSmith

| Feature | Status | Source / note |
|---|---|---|
| Budgets | Available (Verified) | Budgets on calendar (calendar docs) |
| Flexible budget periods | Available (Advertised) | Daily, weekly, monthly; start/end dates; rollover (budgets-and-planning page) |
| Multiple income sources | Available (Assumption) | Income budgets per category on the calendar |
| Expense tracking | Available (Verified) | Feeds, imports, manual |
| Planned vs actual | Available (Verified) | Hover budget vs actual; "Show actuals in history" (calendar docs) |
| Recurring transactions | Available (Verified) | Recurring budgets and bills; overdue flags (news) |
| Cash-flow forecast | Available (Verified) | Daily then weekly forecast; 6 months to 60 years by plan |
| Best/realistic/worst scenarios | Partial (Assumption) | Generic secondary scenarios could model these; no labelled cases |
| What-if simulation | Available (Verified) | Secondary scenarios (scenario article) |
| Scenario comparison | Partial (Verified) | Toggle overlay on the forecast graph; no side-by-side view |
| Debt payoff planning | Partial (Reported / Advertised) | Liability accounts, interest, transfer budgets; no payoff strategy tool |
| Savings goals | Partial (Verified) | Done via budgets and accounts; no dedicated goals feature |
| Dashboards | Available (Verified) | Custom dashboards, count by plan |
| Reports / export | Available (Verified) | Income & Expense, Net Worth; CSV/XLSX export |
| AI features | Available (Verified) | AI categorisation (Oct 2026); MCP server (Apr 2026) |
| Offline use | Unverified | Not documented; likely online-only (Assumption) |
| Mobile app | Partial (Verified / Reported) | Companion app; limited vs web; 3.1★ iOS |
| Multi-currency | Available (Verified) | Base and per-account currency; daily rates |
| Cash and mobile-money support | Partial (Assumption) | Manual accounts possible; no MoMo or SMS support |
| Bank sync | Available in supported countries (Verified) | Yodlee, Salt Edge, Akahu; Uganda coverage unverified |
| Data export / backup | Available (Verified) | Export CSV/XLSX; backup feature; category backup (Mar 2026) |

---

## 5. What each does especially well

- **MyPesa Guard**
  - It speaks the Ugandan user's language: "salary that has to stretch", "where every shilling goes", SACCO and friend loans, MoMo charges.
  - On-device, opt-in **SMS capture with one-tap confirmation**, not silent auto-import.
  - Strong privacy posture: guest mode, no ads, analytics opt-out, data download (**Verified** in privacy policy).
  - Offline-first framing (**Advertised**).
- **YNAB**
  - A clear, opinionated method (give every unit of money a job).
  - Very expressive **target types** (refill vs set aside vs have-balance-by-date).
  - A focused **loan payoff simulator** showing time and interest saved.
  - Well-documented help centre.
- **PocketSmith**
  - The best-in-class reference for **calendar-driven daily balance forecasting**.
  - **Toggleable what-if scenarios** layered on a primary plan, where you budget only the delta.
  - "Actuals vs historic forecast" as a forecast-accuracy check.
  - Per-budget periods (daily, weekly, monthly).

## 6. Unnecessary complexity (relative to FinanceBuddy's users)

- **PocketSmith:**
  - Scenarios are attached to *accounts* and managed under Settings > Organize accounts & scenarios.
  - Primary/secondary/parked scenarios, scenario-balance accounts and 60-year horizons add concepts that a UGX cash and MoMo user does not need.
  - Forecasts depend on fully modelled budgets.
  - **Assumption** based on the documented model.
- **YNAB:**
  - Zero-based "assign only money you have" plus credit-card category mechanics form a steep method; the learning curve is widely **Reported**.
  - Monthly "plan" assignment fits poorly with irregular daily income. **Assumption.**
- **Both YNAB and PocketSmith:**
  - Their value leans on bank sync, which is irrelevant in Uganda, where cash and MoMo dominate. **Assumption** based on no African coverage found.
  - USD subscriptions of US$10–40/month are out of scale for the target market. **Assumption.**
- **MyPesa Guard:** streaks, Money IQ lessons and referral "Founding Member" mechanics are engagement features. Their value is unproven, with 100+ installs and no reviews. **Assumption.**

## 7. Gaps and opportunities for FinanceBuddy

These are only where FinanceBuddy's stated philosophy (Plan → Simulate → Track → Analyse → Improve) and its market create a real need. Competitor parity is not a reason by itself.

1. **Item-based daily cost planning is unaddressed by all three.**
   - None documents building a budget from *daily item lists* (taxi 2,000 + lunch 4,000 = UGX 14,000/day) and projecting to week, month and year.
   - PocketSmith has daily-period budgets (Advertised), but not item composition.
   - This is FinanceBuddy's clearest differentiator. **Assumption** (absence in reviewed sources).
2. **Named best/realistic/worst scenarios with a side-by-side comparison are a gap everywhere.**
   - PocketSmith offers only toggle overlays.
   - YNAB has no scenarios.
   - MyPesa Guard has none mentioned.
   - A simple 3-column comparison (monthly cost, surplus/deficit, months to goal) is a genuine opening.
3. **"Approve scenario → proposed budget" is undocumented in all three.**
   - PocketSmith requires manually moving budgets between scenarios.
   - An explicit promote step would close the Simulate→Plan loop.
4. **Offline what-if is unoccupied ground.**
   - MyPesa Guard is offline-first but has no simulation.
   - PocketSmith simulates but appears online/web-dependent (Assumption).
   - FinanceBuddy can do both on-device (Room).
5. **Irregular income.**
   - YNAB's model assigns only money already held.
   - PocketSmith forecasts from scheduled budgets.
   - Scenario ranges on *income* (low, typical and high earning months) map to FinanceBuddy's worst/realistic/best idea.
6. **Forecast-accuracy feedback (Analyse → Improve).**
   - PocketSmith's "actuals vs historic forecast" idea is worth borrowing in a lightweight form: "your realistic scenario said UGX 420k; you spent 465k".
   - It reinforces the Improve step without heavy UI.
7. **Informal debt.**
   - MyPesa Guard's SACCO and friend loans framing reflects the local reality.
   - YNAB's loan planner shows the value of "extra payment → time/interest saved".
   - A what-if such as "add new loan" in FinanceBuddy's planner can borrow that output without a full amortisation suite.
8. **Things *not* to copy:**
   - Bank sync (low relevance).
   - Multi-decade forecasts.
   - Per-account scenario plumbing.
   - Zero-based assignment dogma.
   - External AI/MCP integrations: low priority for an offline-first app.
9. **Watch MyPesa Guard.**
   - It is a same-market (Kampala) competitor shipping actively (updated 7 Dec 2026) with MoMo SMS capture.
   - If FinanceBuddy adds SMS parsing later, MyPesa Guard's privacy-preserving pattern is a sensible bar to meet: on-device, opt-in, a prompt rather than silent auto-import.
   - Its Data safety / privacy-policy mismatch shows that accurate Play declarations are a cheap trust win.

---

### Staleness notes
- All prices and plan limits were seen on 2026-12-14 and may change. YNAB showed an Australian-locale page that still displayed USD.
- Some PocketSmith App Store complaints are undated; the mobile sync complaint may predate recent mobile updates.
- YNAB price-history complaints come partly from competitor blogs.

---

# Appendix B: Research report (Agent 1b): Monarch Money, ProjectionLab, Quicken Simplifi


**Agent:** 1b (Product Research & Competitive Intelligence) for FinanceBuddy
**Research date:** 2026-12-14
**Method:** Desk research only (official sites, help centres, blogs, pricing pages, third-party reviews, community forums). **None of these apps was installed or tested.** Nothing below is based on hands-on use.

## Evidence tags

| Tag | Meaning |
|---|---|
| **Verified** | Stated in official docs or help centre (URL given) |
| **Advertised** | Stated only on marketing pages, product pages or the vendor's own blog (URL given) |
| **Reported** | Third-party review, forum or user complaint (URL given) |
| **Assumption** | My inference, not stated by any source |
| **Unavailable** | Looked for it and found no reliable information |

**Access caveats:**
- Monarch's help centre (help.monarch.com) returned HTTP 403 to automated fetching. Monarch claims tagged Verified rely on help-centre text that appeared in search-result snippets, plus Monarch blog and marketing pages. Treat those as somewhat weaker than a full read of the article.
- Quicken's AI page (quicken.com/products/simplifi-ai-assist/) also returned 403.
- Prices and features change often. Everything here is as seen on or around 2026-12-14.

---

## 1. Monarch Money (monarch.com; formerly monarchmoney.com)

### Positioning and target audience
- An all-in-one, account-aggregating money app ("The modern way to manage money", "home base for money clarity"). It targets US individuals and couples, offers partner and advisor collaboration at no extra cost, and appeals to people with many linked accounts. **Advertised** (https://www.monarch.com/).
- Widely positioned as a Mint replacement. **Reported** (https://checkthat.ai/brands/monarch/reviews, https://unstar.app/blog/ynab-vs-rocket-money-vs-monarch-budgeting-apps-ranked-2026).
- The new "Plus" tier (April 2026) targets "optimizers" and people with more complex finances: business owners, investors and long-range planners. **Advertised** (https://www.monarch.com/blog/monarch-plus).

### Main features
Account aggregation (13,000+ institutions through several data providers), transactions list with "mark as reviewed", budgets, cash flow, goals, recurring/bill calendar, reports, net worth, investments and collaboration. **Advertised** (https://www.monarch.com/).

### Budget creation and management
- Two modes, both built on cash flow rather than account balances. **Verified** (help-centre snippets, https://help.monarch.com/hc/en-us/articles/360048883631-Creating-Your-Budget-in-Monarch):
  - **Category budgeting:** each category has a budget, shown as planned vs actual per category.
  - **Flex budgeting (the default):** expenses are grouped into **Fixed**, **Non-monthly** and **Flex** buckets, and you manage mainly the single Flex number. Monarch blog: "simplify your spending with just one number" (https://www.monarch.com/flex-budgeting-simplify-your-spending-with-just-one-number). **Advertised**.
- Transfers and credit-card payments are excluded from budgets and cash flow. **Verified** (same help article).
- Budget period appears to be monthly. No weekly or daily budget period was documented. **Assumption** (no source states that other periods exist).

### Income and expense tracking
- Automatic import and AI categorization of transactions. **Verified** (https://help.monarch.com/hc/en-us/articles/37526856682260-AI-in-Monarch).
- Cash can be tracked with a **manual cash account** (which keeps a running cash balance) or with manual transactions recorded against another account. **Verified** (https://help.monarch.com/hc/en-us/articles/22598842495124-Managing-Cash-Transactions, https://help.monarch.com/hc/en-us/articles/360058187072).
- CSV import of transactions and balances. **Verified** (https://help.monarch.com/hc/en-us/articles/41843105489300-Importing-Balances-and-Transactions-Manually).
- Plus tier: business/LLC/rental income and expenses kept separate from personal, with P&L reports and a Schedule C export. **Advertised** (https://www.monarch.com/blog/monarch-plus).

### Forecasting
- **Core:** a cash-flow projection a few months ahead, based on recurring bills and income. **Reported** (https://www.thepennyhoarder.com/budgeting/monarch-money-review/, via search summary). The help centre also lists a "Budget Forecast" article, but its contents were not readable. **Unavailable** (detail).
- **Plus, Forecasting (launched 13 April 2026)**. **Advertised** (https://www.monarch.com/blog/forecasting); help-centre article confirms it is a Plus feature (https://help.monarch.com/hc/en-us/articles/48344305092244-Forecasting-in-Monarch, **Verified** via snippet):
  - The baseline is the last 12 complete months of actual income and expenses, annualized.
  - Projects net worth over decades. The default end of plan is age 90.
  - Default assumptions are editable: inflation 3%; savings 3%; investments 7%; real estate 3%; vehicles −15%; tax rates; withdrawal order.
  - **Life events** with preset defaults: Retirement, Social Security, Buy a Home (20% down, 30-year loan at 6.5%), Have a Kid ($18k/yr for 13 years plus $4.5k upfront), Career Break (income reduced by a %), and Other (one-off or recurring income or expense).
  - "Click and drag any assumption or variable and see the forecast update immediately."
  - Must be set up on desktop web. **Advertised** (https://www.monarch.com/blog/monarch-plus).

### Best/realistic/worst scenarios
- No named best/realistic/worst presets were found.
- The launch post says Monarch **does not currently provide statistical probabilities or success rates** and prefers "directionally correct" results. **Advertised** (https://www.monarch.com/blog/forecasting, April 2026).
- The help article's table of contents lists a section called "Scenarios and Chance of Success", so this may have shipped after April 2026. Its contents could not be read. **Unavailable** (current state). This may be stale either way.

### What-if simulation
- You can add or move life events and change assumptions, and the projection updates instantly ("see how one decision flows through everything else"). **Advertised** (https://www.monarch.com/blog/monarch-plus).
- In April 2026 Monarch said full scenario comparison had "not released yet" and was a near-term focus. **Advertised** (https://www.monarch.com/blog/forecasting). Whether side-by-side comparison exists today: **Unavailable**.

### Debt management and payoff planning
- **Pay Down Goals:** track debt, with metrics such as total principal and projected interest. **Verified** (https://help.monarch.com/hc/en-us/articles/44373293932052-Using-Pay-Down-Goals, snippet).
- Snowball/avalanche choice and extra recurring or one-time payments. **Reported** (third-party review, via search summary; not confirmed on an official page).
- Free public debt payoff calculator. **Advertised** (https://www.monarch.com/calculators/debt-payoff-calculator).

### Savings goals
Savings goals with targets (home, vacation, emergency fund), progress tracking, and cash flow directed toward them. A "Goals 3.0" help article was updated 20 May 2026. **Advertised** (https://www.monarch.com/), **Verified** (title and date only, https://help.monarch.com/hc/en-us/sections/32460997327124-Budget-Goals).

### Dashboards, analytics, reports and visualisations
- Customizable charts for spending trends, income and net worth over time. **Advertised** (https://www.monarch.com/).
- Sankey-style cash-flow report: **Unavailable** (not confirmed in sources read).
- Plus tier: Morningstar-powered fund analysis and gains/losses. **Advertised** (https://www.monarch.com/blog/monarch-plus).

### UX and navigation
- Web, iOS and Android, synced across devices. **Advertised** (https://www.monarch.com/).
- The Android app is said to lag iOS in polish. **Reported** (https://unstar.app/blog/ynab-vs-rocket-money-vs-monarch-budgeting-apps-ranked-2026). Methodology unclear, so this is low confidence.

### Automation and recurring transactions
Automatic detection of recurring charges and subscriptions, plus a bill calendar. **Advertised** (https://www.monarch.com/) and **Verified** (AI detects recurring charges: https://help.monarch.com/hc/en-us/articles/37526856682260-AI-in-Monarch).

### AI features
- AI Assistant (optional; asks about spending, cash flow and net worth; cannot move money and asks before changing anything), AI Insights, a Weekly Recap, and non-optional AI categorization, merchant clean-up and recurring detection. **Verified** (https://help.monarch.com/hc/en-us/articles/16116906962452-About-Monarch-s-AI-Features, https://help.monarch.com/hc/en-us/articles/37526856682260-AI-in-Monarch).
- **Inconsistency on data training:**
  - The help centre says Monarch may use de-identified conversations to train models "that only Monarch can use". **Verified** (snippet).
  - The security page says data is not used for training under its enterprise agreements with LLM providers. **Advertised** (https://www.monarch.com/security).
  - These two statements may be reconcilable (third-party vs first-party models), but the wording differs.

### Pricing and monetisation (seen 2026-12-14, USD implied by "$")
Source: **Advertised** (https://www.monarch.com/pricing).

| Tier | Price | Notes |
|---|---|---|
| **Core** | US$14.99/month or US$99.99/year | Code WELCOME gives 30% off the first year of annual Core |
| **Plus** | US$199.99/year | Monthly price not shown; launch post said $199/yr and included a limited-time free will via Trust & Will |

- 7-day free trial and a money-back guarantee.
- No free tier, and no ads.
- Price is a frequent complaint. **Reported** (https://unstar.app/blog/ynab-vs-rocket-money-vs-monarch-budgeting-apps-ranked-2026).

### Offline and mobile experience
- Mobile apps exist. **Advertised**.
- No offline mode was found in any documentation. **Unavailable**. Cloud-synced aggregator design suggests offline use is not a goal. **Assumption**.

### Multi-currency
- Help article "International Accounts and Currency" exists but its contents could not be read. **Unavailable** (official detail).
- Third parties say Monarch does not convert currencies and that mixing currencies makes totals misleading. **Reported** (https://waypointbudget.com/blog/monarch-money-multiple-currencies, a competitor's blog, so low confidence).

### Privacy and security
- Encryption at rest and in transit, 2FA, OTP for new devices, read-only access ("can't access your money, ever"), no bank credentials stored, connections through third-party aggregators. **Advertised** (https://www.monarch.com/security).
- "Ad-free / privacy-first". **Advertised**. A "Do Not Sell or Share" opt-out link is present. **Advertised**.

### Data export / backup
- Transactions download as CSV. **Verified** (https://help.monarch.com/hc/en-us/articles/15526600975764).
- Download caps around 10,000 rows per file. **Reported** (https://gist.github.com/idpaterson/89ce0cbc6e578a9398257debd1898555).

### Limitations and complaints
- Bank-connection breakage is the most consistent complaint ("broken connections are a constant headache"). **Reported** (Trustpilot: https://fi.trustpilot.com/review/www.monarchmoney.com; https://checkthat.ai/brands/monarch/reviews).
- Slow support and cancellation friction. **Reported** (Trustpilot, early 2026).
- Price. **Reported** (Unstar, above).
- Designed for US and Canadian institutions. Aggregation is irrelevant for Ugandan mobile money. **Assumption**, based on the US-centric institution list and USD pricing.

---

## 2. ProjectionLab (projectionlab.com)

### Positioning and target audience
- A long-horizon life and financial-planning simulator ("Simulate your financial future and chart a course toward your best life"). It targets FIRE and retirement planners and DIY planners who want more detail than retirement calculators. **Advertised** (https://projectionlab.com/).
- A Pro tier serves financial advisors (client management). **Advertised** (https://projectionlab.com/pricing).
- It is **not a budgeting or transaction tracker**. **Reported** (https://www.boldin.com/retirement/boldin-vs-projectionlab/, a competitor page, so treat with care).

### Main features
Milestones; life-in-years timeline; Monte Carlo "Chance of Success"; historical backtesting; tax estimation; Roth conversions; withdrawal strategies; estate planning; rental income; international tax presets; Sankey cash-flow diagrams; progress tracking against past projections; an "Optimize" feature that tests strategies against an unchanged plan. **Advertised** (https://projectionlab.com/, https://projectionlab.com/pricing).

### Budget creation and management
- No category budget in the monthly envelope sense.
- Plans model income and expense streams over years. Each can change over time by yearly %, a fixed amount in today's money, or % above inflation, and the trajectory can be edited by dragging chart points or editing a table. **Advertised** (blog, March 2022, v2.7.0: https://projectionlab.com/blog/fine-tune-your-plans). This may be stale in detail.
- "Flexible Spending" is a Premium feature. **Advertised** (pricing).

### Income and expense tracking
- Planning-oriented with manual entry. "No link to your accounts" is emphasized. **Advertised** (https://projectionlab.com/) and **Verified** ("No linked accounts required", https://projectionlab.com/security).
- Progress tracking compares actual net worth against the initial projection. **Advertised**.
- Optional sync via "supported third-party integrations" is mentioned by an affiliate reviewer. **Reported** (https://www.financialsamurai.com/projectionlab-review-best-diy-retirement-planning-tool/, affiliate, 2026-09-30).
- No transaction-level expense tracking was found. **Assumption**, consistent with its positioning.

### Forecasting
- The core of the product: year-by-year projection of net worth, cash flow, taxes and account balances over a lifetime. **Advertised**.
- Cash-flow projections are a Premium feature. **Advertised** (pricing).

### Best/realistic/worst scenarios
- **Monte Carlo "Chance of Success"** (available on the free tier):
  - Up to 2,000 trials, depending on data source and sampling method. **Verified** (https://projectionlab.com/help/increase-trials-in-chance-of-success).
  - Results show a range of outcomes, and you can drill into individual trials. **Advertised** (https://projectionlab.com/monte-carlo).
  - A seedable random generator gives reproducible runs. **Advertised** (blog 2023, https://projectionlab.com/blog/monte-carlo-redesign).
  - Help text frames "80% success" carefully: 20% of trials ran short, which is **not** a 20% chance of failure, because people adjust course. **Verified** (https://projectionlab.com/help/plan-vs-chance-of-success).
- **Historical backtesting** runs the plan through real historical sequences. **Advertised** (https://projectionlab.com/monte-carlo).
- Monte Carlo output includes a table of when each conditional milestone was reached, from best case to worst. **Advertised** (blog 2022, https://projectionlab.com/blog/milestones).
- No user-defined "best / realistic / worst" labels. Outcome spread comes from stochastic simulation instead. **Assumption**, based on the absence of such presets in sources.

### What-if simulation (most relevant to FinanceBuddy)
Source for the steps below: **Verified** (help article updated 2 Dec 2026, https://projectionlab.com/help/using-what-if).

- **Plan > Compare > What If** creates a temporary sandbox "without touching your saved plan". You edit freely, then view results on Plan > Overview.
- **Visual encoding:**
  - The baseline is a **dashed line** and the modified version a **solid line**, overlaid on the same chart.
  - Milestone icons are shown in full colour if they are affected and greyed out if unchanged. **Verified** via search snippet of the same article.
- **Delta inspection:** pick a year where the lines diverge, then open **Show metrics**. Each row shows the current value, the **difference**, and the comparison value.
- **Explicit exit with three choices:**
  - **Revert changes:** discard the experiment.
  - **Keep changes:** apply it to the current plan.
  - **Save as new plan:** fork the experiment and keep the original intact.
- **Guidance:** the help article recommends changing one thing at a time so each effect is clear.
- **Shared-data warning:** some data (net-worth balances, household details) is shared across plans, so the app warns you before saving those.
- Chance-of-Success results run inside a What-If are kept only if you choose "Keep changes". A forked plan needs its own run.

### Scenario comparison
- **Compare two saved plans:** open plan A, choose Plan > Compare, and pick plan B. The opened plan is drawn solid and the other dashed. Edits to the opened plan save normally. End with "Done comparing". **Verified** (same help article).
- Compare mode v4.2.0 (Dec 2024) adds overlay of multiple what-ifs on the baseline, year-by-year differences in cash flow, savings and net worth, 25+ built-in plots, and click-to-edit events on the chart. **Advertised** (https://projectionlab.com/blog/compare-mode-upgrades).
- "What-If Scenarios", "Compare Mode" and "Multiple Plans" are **Premium-only**. **Advertised** (https://projectionlab.com/pricing).
- "Optimize" tests strategies against the plan with no strategy applied and applies one with one click. **Advertised** (https://projectionlab.com/).

### Milestones (key pattern)
- Milestones are life stages with criteria, such as FI, CoastFIRE or a custom stage. Conditional criteria are tied to simulation results, for example "liquid net worth ≥ X × annual expenses". **Advertised** (blog Feb 2022, https://projectionlab.com/blog/milestones).
- Since v2.7.0, criteria can be combined with logical operators, using metrics such as debt balances, savings rate and passive income. **Advertised** (https://projectionlab.com/blog/fine-tune-your-plans).
- **Plan elements bind their start or end to a milestone.** Moving the milestone updates every bound element. **Verified** (help snippet at https://projectionlab.com/help/using-what-if) and **Advertised** (blog).

### Debt management and payoff planning
- No dedicated debt module was found.
- **Cash-flow priorities ("Flows")** rank where surplus income goes: emergency fund, retirement contributions, extra debt payments and so on. Flows can be set to "maximize contribution" or marked "Always Fund". **Verified** (https://projectionlab.com/help/cash-flow-priorities, https://projectionlab.com/help/mandatory-goals).
- **Early loan payoff:** the "Extra Financed Asset Payments" flow can be a fixed amount, a % of remaining income, or a % of remaining balance. **Verified** (https://cdn.projectionlab.com/help/early-loan-pay-off).

### Savings goals
Goals are modelled as milestones and prioritized flows (home purchase, travel, emergency fund). **Advertised** and **Verified** (see above).

### Dashboards, analytics, reports and visualisations
- Life-in-years timeline, Sankey cash-flow diagrams, 25+ plots and tax analytics. **Advertised**.
- "Downloadable Reports" (Premium). **Advertised** (pricing). Format: **Unavailable**.

### UX and navigation
- Rich, chart-centric web app.
- Users and reviewers mention a learning curve and many inputs:
  - "more to learn than with a basic retirement calculator" (https://www.financialsamurai.com/projectionlab-review-best-diy-retirement-planning-tool/, affiliate).
  - "many inputs can make setup and forecasts feel complex" (https://www.producthunt.com/products/projectionlab/reviews).
  - "Manual setup takes time" (https://www.makingsenseofcents.com/2025/07/projectionlab-review.html).
  - All three: **Reported**.

### Automation and recurring transactions
Not applicable in the transaction sense. Recurring income and expenses are modelled as streams in the plan. **Assumption**.

### AI features
No AI features were found in any source. **Unavailable**.

### Pricing and monetisation (seen 2026-12-14, "$" shown, USD assumed)
Source: **Advertised** (https://projectionlab.com/pricing).

| Tier | Price | Includes |
|---|---|---|
| **Basic** | Free | Forecasting, Monte Carlo, backtesting, flexible modelling |
| **Premium** | US$129/year | Free trial; adds cash-flow projections, what-if, compare mode, multiple plans, reports, tax tools, international planning |
| **Pro** | US$549/year | Advisor tier; 10 client seats, extra clients at $2/month each |

- The home page mentions monthly, annual or lifetime options, but the pricing page showed only annual prices. **Advertised**. Lifetime price: **Unavailable**.
- The display currency is user-selectable. **Advertised** (https://projectionlab.com/).
- Positioning: "You are not the product". **Advertised**.

### Offline and mobile experience
- No native mobile app was found. One directory lists the platform as "Online" only. **Reported** (https://alternativeto.net/software/projectionlab/about/, thin source).
- No offline mode was found. **Unavailable**.
- Cloud-hosted on Google Cloud / Firebase. **Verified** (https://projectionlab.com/security).

### Privacy and security
Source: **Verified** (https://projectionlab.com/security, self-reported).
- TLS in transit, AES-256 at rest (Firestore), daily backups with tested restore.
- No linked accounts required, and no account numbers requested.
- "We never sell your data". Payments are handled by Paddle.

### Data export / backup
"Export your planning data for portability". **Verified** (https://projectionlab.com/security). Format: **Unavailable**.

### Limitations and complaints
- Learning curve and manual setup. **Reported** (above).
- Key comparison features are paywalled (Premium). **Advertised** (pricing).
- Older reviews mention email-only support and an immature product. **Reported** (via search summary of older reviews; likely stale).
- Monte Carlo is criticized by some commenters as a method. **Reported** (an opinion in Financial Samurai comments, low weight).

---

## 3. Quicken Simplifi (quicken.com/products/simplifi)

### Positioning and target audience
- Cloud budgeting app for "predictive budgeting and proactive money management". It shows "where your money stands and what each choice could change". **Advertised** (https://www.quicken.com/products/simplifi/).
- **"Not designed to function outside the U.S. and Canada."** **Advertised** (pricing pages: https://www.quicken.com/compare/simplifi-plans/).
- Supports USD and CAD only, and only one currency at a time. **Verified** (https://support.simplifi.quicken.com/en/articles/3828353-what-currencies-does-quicken-simplifi-support).

### Main features
Spending Plan; Projected Cash Flow; Savings Goals; Watchlists; recurring bills and subscriptions detection; reports; net worth and investments (TWR/MWR returns); Retirement Planner; Quicken AI; sharing with one other person; 14,000+ institutions. **Advertised** (https://www.quicken.com/products/simplifi/, https://www.quicken.com/compare/simplifi-plans/).

### Budget creation and management (Spending Plan)
Source: **Verified** (https://support.simplifi.quicken.com/en/articles/4212702-understanding-your-spending-plan, dated 11 June 2026), unless tagged otherwise.

- **Structure:** Income → Bills (recurring bills and subscriptions) → Planned Spend (variable or one-time) → Other Spend (real-time) → Goals → **Left This Month**.
- The core formula is income − bills − subscriptions − savings − planned spending = "safe to spend". **Advertised** (https://www.quicken.com/products/simplifi/).
- **"Available"** shows the amount left this month plus a **daily average**, updated in real time.
- Uses current-month transactions, not account balances. You can plan **up to 12 months ahead**.
- Each top-level category can appear only once in Planned Spend.
- "Release Unspent Funds" and **Auto-Release** return unused funds at month-end. Rollover-enabled categories are exempt from Auto-Release.
- Supports budgeting styles such as zero-based, envelope and 50-30-20. **Advertised** (product page).
- Budget period is monthly. **Assumption**, based on "Left This Month" and month-end auto-release.

### Income and expense tracking
- Recurring income series (paychecks) plus other deposits. You can set a custom income amount for the month.
- **Irregular income:** non-recurring income is **excluded by default** and must be manually included for the month.
- Transactions linked to recurring reminders count under Bills or Income to avoid double-counting.
- All three points above: **Verified** (same article, and https://support.simplifi.quicken.com/en/articles/14893966-how-to-set-up-a-spending-plan via snippet).
- Manual CSV import of transactions. **Verified** (https://support.simplifi.quicken.com/en/articles/4413430-how-to-manually-import-transactions-in-quicken-simplifi).

### Forecasting (Projected Cash Flow)
- **Inputs:** recurring income reminders, recurring bill and subscription reminders, expected refunds and future-dated transactions, starting from the current balance. **Verified** (https://support.simplifi.quicken.com/en/articles/3357429-using-projected-cash-flow).
- **Planned Spend and Savings Goals are NOT included.** **Verified** (same article).
  - This contradicts the marketing page, which says projections include planned spending (https://www.quicken.com/features/projected-cashflow).
  - Users have upvoted a request to add Planned Spending to projections. **Reported** (https://community.simplifimoney.com/discussion/comment/7841).
- **Horizon:** up to 12 months. **Advertised**. Help calls it a "customizable period". **Verified**.
- Combined multi-account chart, with selectable accounts. **Verified**.
- Low-balance alerts (for example, below $1,000). **Advertised** (https://www.quicken.com/features/projected-cashflow).
- Users report projections repeat recent recurring amounts as fixed values, and that projections don't refresh after editing a future transaction until you leave and return to the screen. **Reported** (https://community.simplifimoney.com/discussion/16086/editing-a-future-transaction-on-mobile-doesnt-update-cash-flow-right-away-edited, https://community.simplifimoney.com/discussion/3118/merged-too-limited-on-scheduled-transactions).

### Best/realistic/worst scenarios
None found. **Unavailable**.

### What-if simulation
- Marketing mentions "what-if" in general terms. The concrete example is the **Retirement Planner**: try a bigger contribution or a different retirement age and see the effect before committing. **Advertised** (https://www.quicken.com/products/simplifi/).
- No help article describes hypothetical or sandbox transactions in Projected Cash Flow. **Unavailable**.
- Third-party guidance suggests building alternative scenarios in a separate manual forecast. **Reported** (https://macaron.im/playbook/reviews/quicken-simplifi-review, low weight).

### Scenario comparison
None found. **Unavailable**.

### Debt management and payoff planning
- Tracks loan and credit-card balances. Savings Goals can be pointed at debt payoff. **Advertised** (Quicken blog, https://quicken.com/blog/best-personal-finance-software-for-monthly-budget-creation-and-debt-reduction-in-2026).
- No dedicated debt payoff planner:
  - Users note Quicken Classic's Debt Reduction Planner "is not part of" Simplifi. **Reported** (https://community.simplifimoney.com/discussion/comment/23336/).
  - CBS review: look elsewhere for "debt-payoff calculators". **Reported** (https://www.cbsnews.com/news/quicken-simplifi-product-review).

### Savings goals
Set a target and date to see the required monthly contribution and whether you are on pace. Goals can be included in the Spending Plan. **Advertised** (product page) and **Verified** (Goals section of the Spending Plan, help article above).

### Dashboards, analytics, reports and visualisations
- Spending dashboard; "unlimited customizable reports"; Schedule A/B and Form 1040 reports; Watchlists (category limits); net worth and investment performance; a "Health Score". **Advertised** (https://www.quicken.com/compare/simplifi-plans/). The product page lists Health Score as "coming soon", while the compare page lists it as included, so its status is inconsistent.
- Reports cannot be downloaded directly; only their underlying transactions can be exported. **Reported** (https://tiller.com/how-to-export-simplifi-transactions-to-a-spreadsheet/).

### UX and navigation
- Web plus iOS and Android. Some features are not supported on mobile. **Advertised** (https://www.quicken.com/features/projected-cashflow).
- Reported mobile/web inconsistencies: "reviewed" status not syncing, and data mismatches. **Reported** (https://community.quicken.com/discussion/7943435/reviewed-transactions-not-syncing-mobile-desktop; https://millennialmoney.com/simplifi-review, 2025).

### Automation and recurring transactions
Recurring bills, subscriptions and income are detected automatically, with due dates; transactions are auto-categorized. **Advertised** (product page). Recurring reminders drive both the Spending Plan and Projected Cash Flow. **Verified** (help articles above).

### AI features
"Quicken AI" answers questions about your own accounts (for example, "why did spending change?"). **Advertised** (https://www.quicken.com/products/simplifi/). The AI detail page returned 403, so capabilities, limits and privacy are **Unavailable**.

### Pricing and monetisation (seen 2026-12-14, USD implied)
- **Simplifi:** list price **US$6.99/month, billed annually** (about US$83.88/year). First-year promo **US$3.99/month billed annually** for direct orders placed by 21 Dec 2026. **Advertised** (https://www.quicken.com/products/simplifi/, https://www.quicken.com/compare/simplifi-plans/). Some page labels were ambiguous, and older reviews quote $2.99 and $5.99 promos, which are stale.
- **Business & Personal:** US$4.99/month billed annually (struck-through $8.99). **Advertised**.
- No free tier, no free trial shown, and a 30-day refund window. Billing is annual and charged up front, renewing at the then-current price. **Advertised**.

### Offline and mobile experience
- Mobile apps exist. **Advertised**.
- No offline mode is documented. **Unavailable**.
- Quicken Classic, a separate desktop product, stores data locally. **Advertised** (product page). Simplifi itself is cloud-only. **Assumption**.

### Multi-currency
USD or CAD only, one currency at a time. Mixing them causes balance discrepancies, and there is no exchange-rate handling. **Verified** (https://support.simplifi.quicken.com/en/articles/3828353-what-currencies-does-quicken-simplifi-support).

### Privacy and security
- Product pages do not describe security measures; they only link to the privacy policy and CCPA page. **Advertised** (absence noted).
- You can share with a partner or advisor without sharing login credentials. **Advertised** (compare page).

### Data export / backup
- CSV export of transactions, from **web only**, with no date-range filter. **Verified** (https://support.simplifi.quicken.com/en/articles/3404263-how-to-export-transactions) and **Reported** (Tiller).
- Users report missing fields (notes, transfers) and problems with split transactions. **Reported** (https://community.simplifimoney.com/discussion/comment/39948, https://community.simplifimoney.com/discussion/comment/52922).

### Limitations and complaints
- Bank-sync reliability with specific institutions. **Reported** (App Store reviews via https://justuseapp.com/en/app/1449777194/simplifi-money-management/reviews; https://community.quicken.com/discussion/7959657/sub-par-syncing-yet-full-and-increasing-annual-subscription-payments-are-demanded-from-me).
- Mobile and web data mismatch. **Reported**.
- Planned Spend is excluded from cash-flow projections. **Verified**, and it is a recurring user request (**Reported**).
- No debt planner. **Reported**.
- US/Canada and USD/CAD only. **Verified**.
- Android rating evidence conflicts (about 4.5 vs 2.7 stars across sources). **Reported**, unreliable.

---

## 4. Feature matrices

Values: **Available / Partial / Not available / Unverified**. Each value carries its evidence tag and source.

### 4.1 Monarch Money

| Feature | Value | Evidence / source |
|---|---|---|
| Budgets | Available | Verified: help, Creating Your Budget (category and flex) |
| Flexible budget periods | Unverified | No weekly/daily/custom period found; monthly assumed |
| Multiple income sources | Available | Advertised: Plus pricing ("track multiple income sources like a small business"); Core tracks all linked income (Assumption) |
| Expense tracking | Available | Advertised: monarch.com; Verified: AI categorization help |
| Planned vs actual | Available | Verified: category budget shows planned vs actual (help snippet) |
| Recurring transactions | Available | Verified: AI in Monarch (recurring detection); Advertised: bill calendar |
| Cash-flow forecast | Partial (Core) / Available (Plus) | Reported: Core short-range projection (Penny Hoarder); Advertised: Plus Forecasting (blog/forecasting) |
| Best/realistic/worst scenarios | Not available (as of Apr 2026) / Unverified now | Advertised: "does not currently provide… success rates" (blog/forecasting); help ToC hints at "Chance of Success" |
| What-if simulation | Available (Plus) | Advertised: drag assumptions, add life events (blog/monarch-plus, blog/forecasting) |
| Scenario comparison | Unverified | Advertised Apr 2026: "not released yet"; current status unknown |
| Debt payoff planning | Partial | Verified: Pay Down Goals; Reported: snowball/avalanche |
| Savings goals | Available | Advertised: monarch.com; Verified: Goals help section |
| Dashboards | Available | Advertised: monarch.com |
| Reports/export | Available | Advertised: custom charts; Verified: CSV transaction download |
| AI features | Available | Verified: AI Assistant, Insights, Weekly Recap help |
| Offline use | Not available (presumed) / Unverified | Nothing documented; cloud aggregator (Assumption) |
| Mobile app | Available | Advertised: iOS/Android (monarch.com) |
| Multi-currency | Partial / Unverified | Help article exists but unread; Reported: no conversion (competitor blog) |
| Cash and mobile-money support | Partial (cash only) | Verified: manual cash account; mobile money not supported (Assumption) |
| Bank sync | Available (US/CA focus) | Advertised: 13,000+ institutions |
| Data export/backup | Partial | Verified: CSV transactions; Reported: row caps; full backup Unverified |

### 4.2 ProjectionLab

| Feature | Value | Evidence / source |
|---|---|---|
| Budgets | Not available (as monthly category budget) | Assumption + Reported (Boldin comparison); plan expense streams instead |
| Flexible budget periods | Partial | Advertised: yearly-resolution streams changing over time (blog fine-tune) |
| Multiple income sources | Available | Advertised: income streams, rental income (home page) |
| Expense tracking | Not available (transaction level) | Assumption, consistent with "no link to your accounts" positioning |
| Planned vs actual | Partial | Advertised: progress tracking vs initial projections (net-worth level) |
| Recurring transactions | Not available (as transactions) | Assumption; recurring streams modelled in plan |
| Cash-flow forecast | Available (Premium) | Advertised: pricing "Cash-Flow Projections" |
| Best/realistic/worst scenarios | Available (probabilistic) | Verified: Chance of Success help; Advertised: backtesting; milestone best-to-worst table |
| What-if simulation | Available (Premium) | Verified: help/using-what-if |
| Scenario comparison | Available (Premium) | Verified: help/using-what-if; Advertised: compare-mode blog |
| Debt payoff planning | Partial | Verified: cash-flow priorities, early loan payoff help |
| Savings goals | Available | Verified: flows / mandatory goals help; Advertised: milestones |
| Dashboards | Available | Advertised: charts, Sankey, 25+ plots |
| Reports/export | Available (Premium reports) | Advertised: "Downloadable Reports" (pricing) |
| AI features | Not available / Unverified | Nothing found |
| Offline use | Not available / Unverified | Cloud-hosted (Verified, security page); no offline mention |
| Mobile app | Unverified (likely web only) | Reported: AlternativeTo lists "Online" only |
| Multi-currency | Partial | Advertised: selectable display currency, international presets |
| Cash and mobile-money support | Not applicable / Not available | Planner, not a tracker (Assumption) |
| Bank sync | Not available by default (optional integrations) | Verified: "No linked accounts required"; Reported: third-party integrations |
| Data export/backup | Available | Verified: export for portability; daily backups (security page) |

### 4.3 Quicken Simplifi

| Feature | Value | Evidence / source |
|---|---|---|
| Budgets | Available | Verified: Spending Plan help |
| Flexible budget periods | Not available (monthly) / Partial (12 months ahead) | Verified: current month plus plan up to 12 months ahead |
| Multiple income sources | Available | Verified: recurring income series plus other deposits |
| Expense tracking | Available | Advertised: auto-categorization; Verified: CSV import |
| Planned vs actual | Available | Verified: Planned Spend vs Other Spend / Available |
| Recurring transactions | Available | Verified: recurring reminders; Advertised: auto-detection |
| Cash-flow forecast | Available (limited) | Verified: Projected Cash Flow, which excludes Planned Spend and Goals |
| Best/realistic/worst scenarios | Not available | Nothing found (Unavailable) |
| What-if simulation | Partial (retirement planner only) | Advertised: product page |
| Scenario comparison | Not available | Nothing found |
| Debt payoff planning | Not available | Reported: community and CBS |
| Savings goals | Available | Advertised and Verified (Goals in Spending Plan) |
| Dashboards | Available | Advertised |
| Reports/export | Partial | Advertised: custom reports; Verified: CSV transactions, web only; Reported: reports not downloadable |
| AI features | Available | Advertised: Quicken AI (details unavailable) |
| Offline use | Not available / Unverified | Nothing documented |
| Mobile app | Available | Advertised (some features web-only) |
| Multi-currency | Not available (USD or CAD, one at a time) | Verified: currencies help |
| Cash and mobile-money support | Partial (manual/cash) / Not available (mobile money) | Assumption; product limited to US/CA institutions (Advertised) |
| Bank sync | Available (US/CA only) | Advertised: 14,000+ institutions |
| Data export/backup | Partial | Verified: CSV only, web only |

---

## 5. What each does especially well (especially scenario/what-if UX patterns worth learning from)

### ProjectionLab: the strongest scenario UX of the three
1. **A temporary sandbox over a protected baseline.** "What If" lets you experiment "without touching your saved plan" (Verified). This is close to FinanceBuddy's "approved scenario → proposed budget" idea.
2. **An explicit three-way exit: Revert / Keep / Save as new.** The user always knows the experiment's fate, and the original is never silently overwritten (Verified). This maps directly to "discard what-if / apply to this scenario / save as a new scenario".
3. **Overlay with consistent encoding:** baseline dashed, experiment solid, on the same axes (Verified). This is cheap to implement and easy to read on a phone-sized chart.
4. **Delta-first metrics:** pick a period, then see current / **difference** / baseline per row (Verified). For FinanceBuddy that becomes a row like "Monthly total: 420,000 → 620,000 (+200,000)" after adding rent.
5. **"Change one thing at a time" guidance** in the help text (Verified). This is good teaching UX for less-experienced users.
6. **Milestone binding:** plan elements attach to milestones, so moving one milestone re-times everything bound to it (Verified/Advertised). A lightweight analogue would be "loan starts when salary changes" or "rent starts in March".
7. **Honest framing of probability:** an 80% success rate is "not a 20% chance of failure" (Verified). This is useful wording if FinanceBuddy ever shows ranges.
8. **Warns when an edit touches shared data** across plans (Verified). This is relevant if FinanceBuddy scenarios share base data such as income sources.

### Monarch: approachable what-if built on real data
1. **Seed the forecast from actuals:** the baseline is the last 12 months of real income and expenses (Advertised/Verified). FinanceBuddy could likewise seed the "realistic" scenario from tracked averages once enough data exists.
2. **Life-event templates with visible, editable defaults** (buy a home, have a kid, career break, one-off or recurring event) (Advertised). The pattern to borrow is "a preset event with transparent assumptions the user can change". The US-specific numbers themselves are not useful.
3. **Drag-to-adjust with instant recompute** (Advertised).
4. **Flex budgeting:** collapsing variable spending into one "Flex" number and separating Fixed and Non-monthly costs (Verified). This suits irregular-income users who cannot manage 30 categories.
5. **Deliberately "directionally correct"** rather than falsely precise (Advertised). This is a defensible stance for a simple tool.

### Simplifi: clear "safe to spend" framing
1. **Income − bills − savings − planned = available, with a daily figure** (Verified). This is conceptually close to FinanceBuddy's daily item lists, in reverse: Simplifi derives a daily allowance from the month, while FinanceBuddy builds the month up from daily items. Showing both directions could be powerful.
2. **Planned one-off expenses** within the monthly plan, and **Auto-Release** of unspent planned funds at month-end (Verified).
3. **Low-balance projection alerts**, which warn about a shortfall weeks ahead (Advertised).
4. **Explicit handling of irregular income:** non-recurring income is excluded until the user opts it in (Verified). This is a conservative default that protects against over-budgeting. FinanceBuddy users with irregular income face exactly this choice.

---

## 6. Unnecessary complexity (for FinanceBuddy's audience)

- **ProjectionLab's tax machinery** (Roth conversions, ACA subsidies, capital-gains harvesting, withdrawal ordering, estate planning). This is US-retirement-specific and irrelevant to daily or monthly UGX planning.
- **Monte Carlo with up to 2,000 trials, data-source and sampling settings, and seeds.** Powerful, but it needs return distributions and statistical literacy. Three explicit user-defined cases (best/realistic/worst) are more transparent for short-horizon cash budgets. **Assumption**, based on target audience.
- **Decades-long horizons** with an age-90 end of plan (Monarch, ProjectionLab). FinanceBuddy's week/month/year projections match the volatility of irregular income better. **Assumption**.
- **Logical-operator milestone criteria** (ProjectionLab). Expressive, but this is the kind of input density reviewers flag as complex (Reported).
- **Account aggregation and investment analytics** (Monarch, Simplifi). These require bank APIs that do not cover Ugandan mobile money. They also create the sync failures that dominate complaints (Reported).
- **Multiple overlapping planning surfaces** in Simplifi. The Spending Plan includes Planned Spend, but Projected Cash Flow excludes it (Verified). Two forecasts that disagree is a confusing pattern to avoid.

---

## 7. Gaps and opportunities for FinanceBuddy

These follow from evidence above, not from "competitors have it".

1. **Short-horizon scenario planning for everyday budgets is an underserved middle ground.**
   - ProjectionLab has excellent scenario UX, but only for long-term net-worth and retirement planning, and the key features are behind US$129/yr.
   - Monarch's what-if is also long-horizon and behind its US$199.99/yr Plus tier. Side-by-side comparison was "not released yet" as of April 2026.
   - Simplifi has no scenario comparison and no best/worst cases (Unavailable).
   - None was found that projects a **daily item list** (taxi + lunch…) to week, month and year and lets you compare alternatives. That is FinanceBuddy's differentiator and appears uncontested among these three.
2. **Offline-first is absent from all three.** All are cloud-hosted, and no offline mode is documented (Unavailable or Assumption). Simplifi's cash-flow screen reportedly fails to refresh after edits (Reported). A local Room database with instant recompute can be faster and more reliable for users on unreliable connectivity.
3. **Currency and market fit:**
   - Simplifi supports USD/CAD only (Verified) and is "not designed to function outside the U.S. and Canada" (Advertised).
   - Monarch's multi-currency support is weak or unclear.
   - None supports mobile money (Assumption).
   - A UGX-first app with cash and mobile-money "accounts" (and possibly fee-aware entries) addresses a gap these products do not target.
4. **Irregular income as a first-class concept.** Simplifi treats non-recurring income as excluded by default; Monarch averages the last 12 months. Neither offers explicit **low/expected/high income** scenarios. FinanceBuddy's best/realistic/worst structure can carry this directly, especially by attaching income variability to the scenario rather than only expense changes.
5. **Turn an approved scenario into a budget.** ProjectionLab's "Keep / Save as new" ends at the plan; none of the three turns a chosen scenario into a **budget you then track planned-vs-actual against**. FinanceBuddy's Plan → Simulate → Track loop would close that gap. This is an observation from documented flows, not a claim that it was tested.
6. **One consistent engine.** Avoid Simplifi's inconsistency, where planned spending counts in the budget but not in the forecast. Every FinanceBuddy view should derive from the same scenario data.
7. **Pricing headroom.** All three charge roughly US$84–200 per year. That price level is unlikely to work in Uganda. **Assumption**: no local willingness-to-pay data was gathered. A useful free offline core is a credible position.
8. **Things not to copy:**
   - Bank aggregation: not feasible locally, and the top complaint source.
   - Decades-long Monte Carlo and tax optimization: wrong horizon and audience.
   - AI chat assistants: they need connectivity, and Monarch's own data-training statements are inconsistent.
   - Each could be revisited later, but none is required to deliver the Scenario Planner value.

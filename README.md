# FinanceBuddy

Offline personal finance management for Android, implemented in Java with XML ViewBinding, Material components, MVVM, Room and WorkManager. No account is required. The app starts empty; all financial values come from your records. The app requests no internet permission and makes no network connections.

The money-themed welcome screen opens the dashboard after 2.8 seconds or when you tap “Let’s get started.” Its photo is by [Townsend Walton on Unsplash](https://unsplash.com/photos/coins-falling-into-a-piggy-bank-on-a-black-background-yrc-9m995-0), used under the [Unsplash License](https://unsplash.com/license), and is bundled with the app.

## Development

Open this directory in Android Studio with Android SDK 36.1 and JDK 21 available. Dependency resolution initially requires the artifacts declared in app/build.gradle.kts; normal app operation is offline.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest
# With a connected emulator or device:
.\gradlew.bat :app:connectedDebugAndroidTest
```

Install `app/build/outputs/apk/debug/app-debug.apk` after a successful build. Android 7.0 (API 24) or later is required. Java time APIs are desugared for older supported devices.

## Using the app

- Open **More → Scenario Planner** to build best-case, realistic and worst-case expense plans, compare schedules, record confirmed actuals and propose budgets. See [Scenario Planner](SCENARIO_PLANNER.md) for schedule rules, history and comparisons.
- Use **Start daily checklist** from a scenario to track outcomes without changing the template. Reopen saved days from **Daily spending sessions** and compare weeks/months with **Weekly / monthly reconciliation**. See [Daily Tracker](DAILY_TRACKER.md) for payment linking, corrections and summary rules.
- Create independent budgets and fixed or percentage categories from Budgets. Archive old plans to keep history, or duplicate plans without copying transactions.
- Use the floating add button to record income or expenses. Activity supports period/currency filters and search; tapping a transaction opens edit/delete actions. Allocate income across budgets records portions of one total atomically.
- Goals stores targets, contributions and withdrawals. More opens debts, strategy ordering, reports, schedules and settings.
- More exports selected-period financial records and summaries to CSV/PDF through Android's document picker (negative amounts stay numeric). JSON backup (format 4) includes all records; restore replaces local data after confirmation, accepts backups from older app versions, and warns if any goal or debt balance does not match its payment history. Backups larger than 20 MB are refused at export because restore could not read them.
- Wallets live under More → Wallets & transfers: Cash, Mobile money, Bank and SACCO, each with an opening balance. "Move money" records a transfer between wallets, which is not income or spending; its fee is an expense. Add your provider's fee bands to have the fee filled in.
- Mistakes are voided, not deleted: a voided expense or income keeps its reason, appears under Activity → Voided entries and counts in no total.
- Configure recurring income/expenses and individual reminders under schedules. Android background execution is approximate; the app also checks schedules when opened. Dates are computed from each schedule's first date (its anchor), so a schedule on the 31st records on 28/29 February and returns to the 31st in March. If a linked budget ends, the schedule stops and is marked **Needs attention** with a notification, never silently. Entries missed for more than 31 days (long absence or an older backup restored) are not recorded automatically: Schedules shows how many and their total, with **Record missed entries** or **Skip to today**.
- Optional app lock uses the device PIN/password/pattern. While it is on, screenshots and the Recents thumbnail are blocked. Rotation and trips of up to 60 seconds to the file picker do not ask again; a new app process always starts locked. Financial records remain in the app's private database; automatic cloud backup and device transfer are excluded. Exported files are unencrypted and go to your chosen location. Categories used by any expense or schedule cannot be deleted, and debt/savings payment history cannot be edited or deleted, so past reports never change.

## Accounting conventions

Money uses currency-specific integer minor units; decimal input beyond currency precision is rejected. Totals never mix currencies. Planned budget income is separate from actual income. Dashboard available cash is actual income minus expenses, net savings transfers and debt payments in the selected period. Savings withdrawals reverse savings transfers. Total savings and debt balances are all-time values and labelled accordingly.

Debt interest is metadata for ordering and illustrative estimates; the app does not automatically accrue interest. Registering a debt creates its original outstanding balance. Savings estimates assume the planned monthly contribution. Recurring entries record user-authorized plans, not bank-confirmed transactions; review your ledger regularly.

See IMPLEMENTATION_PLAN.md, ARCHITECTURE.md, DATABASE_SCHEMA.md, AGENT_TASKS.md and TESTING_REPORT.md for implementation and verification status.

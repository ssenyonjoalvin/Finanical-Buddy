# Testing report

Date: 2026-12-15. Status: Phases 0–3 complete and verified on a device (Gate 2 and Gate 3 recorded below). Not yet release-certified; see "Not covered" below.
The previous report (2026-11-03) recorded a blocked offline build and no executed device tests. It is superseded by this one.

## Environment
- Build: Gradle wrapper with Android Studio's bundled JDK (`JAVA_HOME=<Android Studio>/jbr`), compileSdk 36.1.
- Device: Pixel 3a, Android 12 (API 31), over wireless ADB. The device holds no personal data.

## Executed evidence (all green)

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:connectedDebugAndroidTest
```

| Suite | Type | Tests | Result |
|---|---|---|---|
| FinanceMathTest | JVM unit | 10 (1 new: D11) | pass |
| BudgetCalculationsTest | JVM unit | 5 | pass |
| FinancialAnalyticsTest | JVM unit | 5 | pass |
| ScenarioCalculationsTest | JVM unit | 20 (14 original unchanged + 6 regressions) | pass |
| ScenarioEngineTest (new) | JVM unit | 9 | pass |
| WindowsTest (new) | JVM unit | 6 | pass |
| DailyReconciliationTest | JVM unit | 16 | pass |
| RecurrenceEngineTest (new) | JVM unit | 16 | pass |
| WalletMathTest (Phase 2) | JVM unit | 3 | pass |
| **Unit total** | | **90** | **90 / 90** |
| FinanceDatabaseTest | Device, Room in-memory | 17 (7 new) | pass |
| RecurrenceDatabaseTest | Device, Room in-memory | 8 (3 new, 2 updated) | pass |
| MigrationTest | Device, MigrationTestHelper | 10 (4 new: 4→5, 1→5, 2→5, orphan rollback) | pass |
| WalletRepositoryTest (Phase 2) | Device, Room in-memory | 10 | pass |
| ScenarioRepositoryTest | Device, Room in-memory | 7 | pass |
| DailyScenarioRepositoryTest | Device, Room in-memory | 12 (1 new: D12) | pass |
| NavigationSmokeTest | Device, Espresso, in-memory DB | 3 (2 new) | pass |
| ScenarioScreenDeviceTest (Gate 1) | Device, Espresso, in-memory DB | 1 | pass |
| WalletScreenDeviceTest (Phase 2) | Device, Espresso, in-memory DB | 1 | pass |
| **Device total** | | **69** | **69 / 69** |

Manual device check:
- The installed APK declares no `INTERNET` permission (`dumpsys package`).
- The splash screen shows the bundled photo and the dashboard opens.

## What Phase 3 tests prove
- Unit tests: 141 pass.
- Instrumentation: 88 pass on the Pixel 3a. One is skipped: the Gate 2 check, which runs only with `-e gate2 true`.
- The v6 upgrade, from v5 and also from v1 and v2:
  - turns a plan's fixed income into one income line, giving the same "income left";
  - counts old debt payments as principal;
  - can be run twice with the same result.
- Real upgrade on the phone: a copied v5 database opened by the v6 app gives user_version 6, an empty `foreign_key_check`, and integrity ok. 414 values are identical across 24 tables. The only change is the recurring row's `updatedAt`, which the startup scheduler touches.
- Income ranges: case pairing, monthly pay-day clamping, weekly, daily wages, and no income before the plan starts.
- Loans:
  - reducing, flat and fixed-fee schedules, and the true yearly cost;
  - interest is paid before principal;
  - a payment that covers only interest is accepted, and paying more than is owed is refused.
- What-if:
  - the base plan is unchanged after any what-if, and Discard writes nothing;
  - changes apply in order, and a change to a removed item is reported;
  - scaling rounds half-up;
  - lunch 8,000 → 5,000 over 22 days gives −66,000;
  - a one-off purchase changes only its month;
  - a saved variant follows its base plan;
  - Apply to base writes exactly one new revision.
- Comparison: never mixes currencies; uses the same dates for every column; deltas measured against the chosen plan; the CSV keeps negative numbers numeric.
- Cash flow and affordability:
  - day-by-day totals equal the projection for every case;
  - spec §8 example: 273,000 free, 227,000 short;
  - Yes, but… shows the dip date and depth; the earliest safe date is the first that works.
- Budget links: plan payments join the plan's budget, earlier ones on creation (audited). Planned vs actual per category with days over.
- Gate 3, in the app on the phone (checked by hand):
  - rent 200k (left 386,000 → 186,000);
  - transport 10k → 14k (+92,000);
  - salary 600k (worst case −52,000);
  - a SACCO loan (installments from January);
  - can I afford 500,000 (Yes, 865,500 free) and 1,000,000 (Not yet, 134,500 short, from 25 December);
  - the comparison.
  It found and fixed income counted before the plan started, and tables cut off at the screen edge.

## What Phase 2 tests prove
- The 4→5 upgrade (also from v1 and v2) creates the right wallets and links every row. Totals per currency are unchanged. An orphan row rolls back the whole upgrade and leaves the version-4 data untouched.
- A void needs a reason, removes the row from totals, keeps it in history, writes an audit entry, and cannot be edited afterwards. A checklist-owned payment can only change through the checklist.
- A transfer and its fee are atomic and idempotent by reference. The fee belongs to the sending wallet. Voiding the transfer restores both balances. A transfer to an archived or deleted wallet writes nothing.
- A wallet in use is archived, not deleted. Archived wallets take no new entries. Wallet and row currencies must match.
- A format-5 backup round trip keeps balances, voided rows, sources and the audit log. A format-4 backup restores with wallets exactly like the migration.
- On screen, the Wallets list shows balances. A transfer entered through the form moves both balances, and the available total falls by the fee only.

## What Phase 1 tests prove
- **Spec §3.2 worked example** (Mon–Fri, 14,000 UGX a day): day 14,000; ISO week 70,000; Jan 2027 21 days = 294,000; Feb 20 = 280,000; year 261 = 3,654,000; average month 304,500. Checked in the engine and **on screen on the device** (Gate 1), including best/worst and category rows.
- **D9:** projections follow the as-of month (whole calendar month for spending and income), not the plan's start month.
- **D10:** a weekly item is counted once in any 7-day window.
- **D17:** the monthly day limit changes daily items only; plans of any age project with no five-year limit.
- **Comparison (acceptance 4):** Lunch 8,000 → 5,000 on a 22-day month gives −66,000 overall and for Food. Different currencies or windows are refused.
- **Proposed budget:** category allocations sum to the engine total.
- **D12:** the daily checklist copies only items planned for that date; a Saturday in a Mon–Fri plan and dates before the start are refused and leave nothing behind.
- **D11:** rent recorded on the 1st counts once in the month-end forecast (700,000 instead of −442,857 in the test case).
- **Performance:** 100 items × next 12 months computes well under 300 ms (JVM).

## What Phase 0 tests prove

- **Migrations.** 1→2, 2→3, 1→3, 3→4 and 1→4 with every v1 table seeded (UGX and USD, archived budget, uncategorised expense, signed savings, debt payment, 31st-of-month schedule).
  - Row counts and per-currency sums are unchanged.
  - `PRAGMA foreign_key_check` is empty.
  - Room opens the migrated file.
  - A schedule that had drifted (31 Jan → 28 Feb → 28 Mar) recovers its anchor, and its next date moves to 30 Apr; a user-edited date (5th) is kept.
- **Recurrence.**
  - Monthly on the 31st gives 28 Feb, then 31 Mar, then 30 Apr. Leap days return in leap years.
  - An ended budget marks the schedule NEEDS_ATTENTION and names it for a notification.
  - One broken schedule does not block the others.
  - Missed entries older than 31 days wait for review (CATCH_UP). Approving them posts all of them (368 across several passes); skipping posts nothing and continues on the anchored day.
  - Entries missed within 31 days still post automatically.
- **History protection.**
  - A category used by an expense cannot be deleted; an unused one can.
  - Goal and debt edit forms opened before a contribution or repayment no longer overwrite the balance.
  - The balance-vs-history check detects an inconsistent balance.
- **Backups.**
  - Compact output.
  - A missing required field is rejected and existing data is untouched.
  - A field introduced after the backup's format may be absent, and gets its default.
- **App lock.** `FLAG_SECURE` is set when the lock is on and absent when it is off.
- **Test isolation.** UI tests run on an in-memory database (`FinanceRepository.useInMemoryDatabaseForTesting`).

## Known flakiness
- Device UI tests stall if another app's lock screen appears over the test, which is what happened on 2026-12-14: WhatsApp's fingerprint prompt opened during the run. Don't use the phone while device tests run.

## Not covered / remaining
- **App lock, manual flows.** Credential prompt, 60-second grace period after the file picker, Recents thumbnail with the lock on. These need a manual check on a device with a screen lock.
- **Notifications.** The "Needs attention" notification needs a manual check (POST_NOTIFICATIONS on API 33+).
- **Export size guard.** The 20 MB limit is not exercised by a test.
- **Wider device coverage.** No accessibility audit, large-dataset profiling, multi-API matrix (API 24/34/36) or release signing yet.
- **Planned work.** Scenario projection defects (D9–D12, D17) are Phase 1 in docs/strategy/IMPLEMENTATION_PLAN.md.

# Testing report

Date: 2026-12-14. Status: Phase 0 (hardening) complete and verified on a device. Not yet release-certified; see "Not covered" below.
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
| FinanceMathTest | JVM unit | 9 | pass |
| BudgetCalculationsTest | JVM unit | 5 | pass |
| FinancialAnalyticsTest | JVM unit | 5 | pass |
| ScenarioCalculationsTest | JVM unit | 14 | pass |
| DailyReconciliationTest | JVM unit | 16 | pass |
| RecurrenceEngineTest (new) | JVM unit | 16 | pass |
| **Unit total** | | **65** | **65 / 65** |
| FinanceDatabaseTest | Device, Room in-memory | 17 (7 new) | pass |
| RecurrenceDatabaseTest | Device, Room in-memory | 8 (3 new, 2 updated) | pass |
| MigrationTest (new) | Device, MigrationTestHelper | 6 | pass |
| ScenarioRepositoryTest | Device, Room in-memory | 7 | pass |
| DailyScenarioRepositoryTest | Device, Room in-memory | 11 | pass |
| NavigationSmokeTest | Device, Espresso, in-memory DB | 3 (2 new) | pass |
| **Device total** | | **52** | **52 / 52** |

Manual device check:
- The installed APK declares no `INTERNET` permission (`dumpsys package`).
- The splash screen shows the bundled photo and the dashboard opens.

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
- One run on 2026-12-14 hung inside an Espresso launch over wireless ADB. It did not reproduce in four later runs. Run device tests with the screen awake and unlocked.

## Not covered / remaining
- **App lock, manual flows.** Credential prompt, 60-second grace period after the file picker, Recents thumbnail with the lock on. These need a manual check on a device with a screen lock.
- **Notifications.** The "Needs attention" notification needs a manual check (POST_NOTIFICATIONS on API 33+).
- **Export size guard.** The 20 MB limit is not exercised by a test.
- **Wider device coverage.** No accessibility audit, large-dataset profiling, multi-API matrix (API 24/34/36) or release signing yet.
- **Planned work.** Scenario projection defects (D9–D12, D17) are Phase 1 in docs/strategy/IMPLEMENTATION_PLAN.md.

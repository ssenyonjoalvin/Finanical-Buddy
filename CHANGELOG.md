# Changelog

## Phase 0 hardening — 2026-12-14
- Schema v4: recurrence `anchorDate`. Monthly/yearly entries no longer drift (31st → 28th); already drifted schedules are repaired by the migration.
- Recurring schedules are never silently disabled: NEEDS_ATTENTION status plus a notification. A broken schedule no longer blocks the others, and the worker stops retrying after 3 attempts.
- Entries missed for more than 31 days wait for review ("Record missed entries" / "Skip to today") instead of being posted automatically.
- App lock: screenshots and Recents thumbnail blocked (FLAG_SECURE). No re-prompt on rotation or within 60 s of a file-picker trip.
- Removed the INTERNET permission; the splash photo is bundled.
- Categories in use can no longer be deleted. Debt and savings payment history is append-only. Goal and debt edits cannot overwrite balances. Balance-vs-history check after restore.
- Backup format 4: compact, tolerant of fields added later, refuses exports that restore could not read (over 20 MB).
- CSV keeps negative amounts numeric. Report text is no longer stored in the saved-state Bundle.
- Tests: room-testing migration tests, RecurrenceEngineTest, an in-memory database for UI tests. 65 unit and 52 device tests pass.

## 1.0 development � 2026-11-03
- Replaced Compose starter with Java/XML ViewBinding Material navigation and offline MVVM/Room architecture.
- Added independent budgets, fixed/percentage categories, validation, archive/restore, atomic plan duplication and comparisons.
- Added income/expense management, search/filters, payment methods and atomic income allocation across budgets.
- Added actual-data dashboard, charts, financial insights and CSV/PDF export.
- Added atomic debt repayments and savings contributions/withdrawals with history and estimates.
- Added idempotent recurring income/expenses, configurable local notifications, backup/restore and optional device-credential app lock.
- Added 19 passing pure-domain tests and 16 Android tests awaiting execution.
- Release validation incomplete: Android build blocked by unavailable offline dependencies; see TESTING_REPORT.md.

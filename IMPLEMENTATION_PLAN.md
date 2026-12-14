# Implementation plan

Inspected original Compose starter before edits. Rebuilt toward requested Java/XML stack. Financial domain tests run; Android build/device acceptance is not complete.

| Phase | Implementation | Verification |
|---|---|---|
| 1 Setup / persistence | Java/XML ViewBinding shell, Material navigation, LiveData ViewModel, normalized Room schema and repository | XML, manual source and Room processor checks; APK pending |
| 2 Budgets | Independent plans; category CRUD; fixed/percentage limits; allocation guards; atomic duplication; archive/restore; comparison | 5 domain tests passed; device flows pending |
| 3 Transactions | Income/expense CRUD, period/currency filters, search, payment methods; atomic income split across budgets | DB validation/rollback tests authored; device persistence pending |
| 4 Dashboard | Actual-data cash flow, income/expense bars, category distribution, utilization, all-time balances, filters | Domain totals/date/currency tests passed; rendered UI pending |
| 5 Debts | Original balance, terms, partial/full repayments, history, snowball/avalanche/custom priority, payoff estimates | Domain tests passed; atomic DB tests authored |
| 6 Goals | Targets, priority, contributions/withdrawals, history and planned completion estimate | Domain tests passed; DB tests authored |
| 7 Reports / insights | Combined CSV/PDF report, period ledgers, cash flow and budget comparison; spending trend / utilization / savings rate / pace insights | Analytics tests passed; actual exported files need device review |
| 8 Reminders / security | Recurring income/expenses; due notifications; daily review toggle; JSON backup/restore; OS credential lock; excluded automatic cloud backup | DB and recurrence tests authored; scheduling/credentials/pickers pending device testing |
| 9 Release | Independent architectural/QA reviews; integration fixes; test suites and documentation | NOT COMPLETE: Gradle offline dependencies unavailable; no APK or release certification |

## Central checklist
- [x] Inspect starter and existing configuration.
- [x] Define shared entity / DAO / repository contracts before parallel implementation.
- [x] Delegate all seven specialized roles and preserve file ownership.
- [x] Review contributions and fix identified currency, atomicity and mutable-edit defects.
- [x] Execute financial, budget and analytics JUnit suites (19 passing).
- [x] Parse XML and perform manual Java source compilation diagnostics.
- [ ] Resolve missing Android build dependencies in a network-enabled environment.
- [x] Generate/review Room schema JSON through manual annotation processing.
- [ ] Build debug/test APKs.
- [ ] Execute database, recurrence and UI instrumentation suites.
- [ ] Validate accessibility, layouts, rotation, exported files, app lock and WorkManager on devices.
- [ ] Profile large datasets and finish release signing / optimization.

Implemented is not equivalent to acceptance-tested. See TESTING_REPORT.md for evidence and limitations.



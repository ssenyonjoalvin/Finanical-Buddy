# Agent tasks: competitive benchmarking and improvement programme

**Date:** 2026-12-14.
The root `AGENT_TASKS.md` records the earlier build-out (2026-11-03) and is intentionally left unchanged.

## 1. How delegation was actually run (research and audit phase)

The environment supports sub-agent delegation. Work was split so that no two agents edited the same file. Audit agents were **read-only** on the project and wrote only to separate scratch reports. The lead integrated those reports into `docs/strategy/`.

| Role | Run as | Scope executed | Output |
|---|---|---|---|
| Agent 1: Product Research & Competitive Intelligence | Two parallel agents (1a, 1b) | 1a: MyPesa Guard (identity verified), YNAB, PocketSmith. 1b: Monarch, ProjectionLab, Simplifi. Web desk research with evidence tags; no app testing | COMPETITOR_BENCHMARK.md Appendices A and B |
| Agent 2: Product Architect | Combined agent with 3 and 6 | Architecture, layering, threading, security, contracts | EXISTING_APPLICATION_AUDIT.md Appendix A §A |
| Agent 3: UI/UX Specialist | Combined agent with 2 and 6 | Screens, flows, a11y, Finora reference comparison, Scenario Planner wireframes | Appendix A §B |
| Agent 4: Financial Logic Specialist | Combined agent with 5 | Every calculation verified, counter-examples, scenario calculation model | Appendix B Part A |
| Agent 5: Database Specialist | Combined agent with 4 | Schema v1–3, migrations (python verifier run), backup, v4 proposal | Appendix B Part B |
| Agent 6: QA Engineer | Combined agent with 2 and 3 | Test inventory, gaps, acceptance criteria, strategy | Appendix A §C |
| Lead / Project Manager | Main session | Ran the build, 49 unit tests and 34 instrumented tests on a device; spot-checked key defects in code; resolved conflicts (Architecture plan §7); prioritised; wrote the Benchmark/Audit summaries, Gap analysis, Roadmap, Spec, Architecture plan, this file and the Implementation plan | All of docs/strategy |

Roles were combined (2+3+6 and 4+5) because they read the same source files. This reduced duplicate reading, and each role still has its own section and conclusions.

## 2. Implementation-phase assignments (once approved)

**Ownership rule:** one owner per path. Shared contracts (Architecture plan §3) are frozen at the start of each phase, and changes need lead approval.

| Agent | Owns (paths) | Phase tasks | Depends on | Deliverables |
|---|---|---|---|---|
| **Lead** | `app/build.gradle.kts`, `FinanceDatabase.java` (version + migration registration), `docs/` | Freeze contracts; approve schema; review every merge; run all gates; update README/TESTING_REPORT/DATABASE_SCHEMA | — | Integration, verified test evidence |
| **A2 Architect** | `domain/time`, `domain/money`, `data/usecase`, `ui/common`, `platform/AppLockController` | Ph0: Clock seam, test-DB seam, AppLockController (R0.4), INTERNET removal (R1.11). Ph2: LedgerWriter write path (R1.12). Ph4: MainActivity split U1–U5 (R2.1) | Lead contracts | PRs with unit/Espresso tests |
| **A4 Financial logic** | `domain/recurrence`, `domain/scenario`, `domain/cashflow`, `domain/debt` | Ph0: RecurrenceEngine with anchors (R0.1 logic). Ph1: windows (R1.1), ScenarioEngine (R1.3), forecast fix (R1.10). Ph3: deltas/what-if (R1.4), compare (R1.5), amortisation (R1.7), timeline + affordability (R1.8) | A2 `Clock`/`Money` | Pure Java + JVM tests (spec §12 cases) |
| **A5 Database** | `data/entity`, `data/dao`, `data/backup`, `data/mapper`, migration classes, `tools/verify_scenario_schema.py` | Ph0: room-testing + migration tests (R0.6), backup format 4 (R0.5), category archive and balance recompute (R0.2, R0.3). Ph2: schema v4 + backfill + tests (R1.9). Ph3: repositories for income sources, deltas, debt schedules, budget link (R1.6, R1.13) | Lead approval of v4 SQL | Migration tests 1→4, golden backups |
| **A3 UI/UX** | `ui/home`, `ui/scenario`, `ui/daily`, `res/` | Ph1: daily checklist applicability UI (R1.2). Ph3: interim what-if sheet on the existing screen. Ph4: Scenario Planner S1–S8 (R2.3), quick-add (R2.2), Home (R2.4), a11y/i18n (R2.7) | A2 ui/common + Fragments; A4 engine | Screens + Espresso/a11y tests + screenshots |
| **A6 QA** | `app/src/androidTest/**`, `app/src/test/**` fixtures, golden files | Every phase: acceptance tests written **before** implementation from spec §12 and Audit §C4–C5; regression suite; device checklist; report results to the lead | Spec + contracts | Test plans, results in TESTING_REPORT |
| **A1 Research** | `docs/strategy/COMPETITOR_BENCHMARK.md` | On demand: Play policy check for SMS (R3.1); MoMo/Airtel statement formats (R3.2); refresh pricing before launch | — | Research notes |

## 3. Coordination protocol

1. **Before coding each phase:** the lead publishes the frozen interfaces and the test list. A6 writes the failing tests first.
2. **Ownership:**
   - Agents edit only their paths.
   - A change in someone else's path is requested from the owner, through the lead.
   - `FinanceDatabase.java` and the Gradle files belong to the lead only.
3. **Hand-off:** every agent reports the files changed, tests added, test command output, open risks and anything not verified. "Done" requires green gates (Architecture plan §9).
4. **Conflicts:** the lead decides and records the decision in Architecture plan §7.
5. **No agent creates actual transactions from estimates, deletes history, or adds a network dependency** without explicit lead and user approval.

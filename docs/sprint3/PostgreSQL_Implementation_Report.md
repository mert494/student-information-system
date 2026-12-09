# Issue #55 — P1/P2 local implementation report

Snapshot: **8 December 2026, Europe/Istanbul**; Docker validation update: **10 December 2026**. Status: **IMPLEMENTED; local Docker/JDK 21 validation PASS (Barış); published as Draft PR for review; hosted CI PENDING**. This report supersedes the older foundation documents' database-absent statements only for this branch. It does not change PR #69 or record product/G1 acceptance.

## Authorization and provenance

- [Implementation Issue #55](https://github.com/mert494/student-information-system/issues/55).
- [Arda's D1–D4 approval, 6 December](https://github.com/mert494/student-information-system/issues/52#issuecomment-7464038276).
- [Barış's P0 container evidence](https://github.com/mert494/student-information-system/issues/55#issuecomment-7426528390) and [JDK 25 JDBC/Flyway feasibility](https://github.com/mert494/student-information-system/issues/52#issuecomment-7443888873) were read as prior evidence, not rerun or attributed to this implementation.
- [Foundation PR #69](https://github.com/mert494/student-information-system/pull/69) HEAD verified as `27befc73f8f835705d6e6c41184e4a35df51035c`; named #55 branch did not exist locally or in fetched remote refs before creation.
- Worktree: isolated #55 checkout; machine-specific location omitted from this transfer.
- Branch: `feature/55-datasource-migration-baseline`, created from that exact SHA. Mert's original preparation stayed uncommitted; it was transferred to Barış as a verified source package and patch.
- Implementation commit (Barış's account): `fdd7b98b8b2e73cd4c0ce5982142d7fb35c4de12`, parent `27befc73f8f835705d6e6c41184e4a35df51035c`, tree `09aca5f3dc5b863473a1de9ba39883bd4d440ac2` — byte-identical to the tree validated below. This documentation update is a separate docs-only commit on top of it.
- Mert withheld push/PR until Docker validation and forbade Docker/WSL installation and unknown remote Docker use. After the evidence below, Mert authorized this branch, the two scoped commits, a normal non-force push and a Draft PR targeting `feature/sprint3-mvp-ci-foundation`. No merge, Ready-for-review, Issue closure, workflow/ruleset/settings change or database deletion occurred.
- Original dirty checkout preserved. Existing `main`, `develop`, PR #69 and foundation branch refs were not updated by this work; fetches refreshed remote-tracking observations only.

## Implementation and boundaries

| Decision | Local implementation | Verification boundary |
| --- | --- | --- |
| D1 | `compose.yaml` pins `postgres:18.7@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328`; loopback binding, healthcheck, named volume and `/var/lib/postgresql` mount retained. | Image digest, server 18.7, loopback-only port and PG18 data directory VERIFIED in Docker (see lifecycle table). |
| D2 | Boot-managed `spring-boot-starter-data-jpa`; PostgreSQL profile uses Hibernate `ddl-auto=validate`, disables open-in-view and SQL logging. | EntityManagerFactory, committed JPA transaction and missing-column rejection VERIFIED against PostgreSQL 18.7. |
| D3 | Boot-managed `spring-boot-starter-flyway` and PostgreSQL support module; `db/migration/V1__technical_baseline.sql`; automatic SQL init disabled, clean disabled, no baseline-on-migrate or connection retries. | V1 applied exactly once, not re-applied after app/DB restart, re-applied on a fresh volume: VERIFIED. Do not edit V1 once published/applied; add a new version. |
| D4 | Explicit `postgres` profile binds only `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` with no credential fallback. Hikari/JDBC connection timeouts bound startup attempts. Dummy `.env.example` only. | Environment binding, unavailable-DB fail-fast and no-password-in-logs VERIFIED. |

The V1 fixture is confined to `sis_technical.schema_info`, with a singleton technical marker and creation timestamp. This supports migration/persistence evidence without defining Student, Course, CourseOffering, Enrollment, Grade or authorization tables. There is **no production entity/repository/fixture endpoint**. Test-only `com.example.sisfixture.SchemaInfo` maps the fixture to exercise a real JPA transaction; a separate intentionally invalid test mapping proves schema validation when PostgreSQL is available. These classes are absent from the packaged application.

No-profile startup uses `application-default.properties` to exclude datasource, Hibernate and Flyway auto-configuration. Selecting `postgres` does not load those default exclusions. The process-only `GET /health` contract stays unchanged; no actuator dependency or database HTTP diagnostics are added. Frontend-only development remains `cd frontend && npm run dev`, with a failed connection state while the backend is stopped. There is no new product API or OpenAPI approval claim.

Resolved versions: Spring Boot 4.2.0, Hibernate 7.4.15.Final, Flyway 12.11.0, pgjdbc 42.7.14, HikariCP 7.1.0, Maven 3.9.16, JaCoCo 0.8.16. All added dependency versions and the Failsafe version are managed by the existing Boot parent; no overrides added. [Spring Boot's module migration guide](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide) informed the starter/module selection; the resolved local artifacts are the implementation evidence.

## Existing foundation unit tests

**VERIFIED:** original `HealthControllerTest` (1) and `HealthServiceTest` (3) passed unchanged on Oracle JDK **21.0.1+12-LTS-29**, release target 21. No failures, errors or skips. This is the installed JDK 21 patch, not a claim of latest-patch validation. Existing Mockito self-attachment warnings remain non-failing and unchanged.

## New technical tests without Docker

**VERIFIED:** 2 new tests, 0 failures/errors/skips:

- `FoundationProfileTest`: starts a real HTTP server with DB dependencies present, proves no datasource/EntityManagerFactory/Flyway beans in the default profile, checks the exact three-field `/health` response and 404 for `/actuator/health` without JDBC/password/stack-trace diagnostics.
- `PostgresConfigurationTest`: binds simulated environment variables through Spring's configuration loader into Boot datasource/Hibernate/Flyway properties; checks `validate`, migration ownership and absence of default-profile exclusions. It opens no connection and does **not** prove PostgreSQL or JPA runtime behavior.

## Maven clean verify and coverage

**VERIFIED:** repository Wrapper `clean verify`, 6 total backend tests (4 existing + 2 new), 0 failures/errors/skips. JaCoCo: **11/13 lines = 84.6154%**, existing minimum **50%** unchanged, all 4 handwritten production classes included. Integration execution is excluded from this unit metric: opt-in Failsafe uses its own explicit JVM arguments without the unit JaCoCo agent. No production coverage exclusion or assertion suppression was added.

Actual Windows command, executed from `backend` after selecting the worktree's ASCII short path for the existing JDK/agent path limitation:

```powershell
# JAVA_HOME selected the installed JDK 21; machine-specific installation path omitted.
# $taskAsciiRoot is this worktree's existing Windows ShortPath, obtained with
# (New-Object -ComObject Scripting.FileSystemObject).GetFolder($worktree).ShortPath
$env:MAVEN_USER_HOME = Join-Path $taskAsciiRoot '_local/maven-user-home'
.\mvnw.cmd --settings ../_local/maven-settings.xml -B -ntp '-Dstyle.color=never' "-Dunit.coverage.data-file=$taskAsciiRoot/backend/target/jacoco-unit.exec" clean verify
```

Local-only Maven settings point to this worktree's `_local/m2` cache. Existing cached artifacts were copied; no repository settings or dependency versions were changed. Evidence paths relative to worktree: `_local/maven-clean-verify.log`, `_local/dependencies.log`, `backend/target/surefire-reports/`, `backend/target/site/jacoco/{index.html,jacoco.xml}`. These generated files are intentionally ignored.

## Python coverage/report checks

**VERIFIED:** Python **3.13.14**, 7 existing coverage-tool tests; backend report validator confirms 6 executed tests and 11/13 lines at unchanged 50% minimum. Commands from root (the installed Windows Python executable was selected explicitly):

```bash
python -B -m unittest discover -s scripts/tests -v
python scripts/verify_coverage.py backend --coverage backend/target/site/jacoco/jacoco.xml --tests backend/target/surefire-reports
```

Evidence: `_local/coverage-tool-tests.log`, `_local/backend-coverage-gate.log`. No frontend source/configuration changed; frontend build/tests were not rerun. No claim is made for current frontend results.

## Local PostgreSQL integration and lifecycle

`PostgresPersistenceIT` has **2 tests** behind explicit Maven profile `postgres-it`. It requires an externally supplied disposable PostgreSQL 18.7 database and the three datasource environment variables. No H2 replacement, Testcontainers dependency or CI service was introduced. Normal unit `clean verify` does not run these tests.

**Executed by Barış — PASS.** Run start 2026-12-08T21:21:23Z (9 December 2026, 00:21 Europe/Istanbul) on WSL2 Ubuntu 24.04, Docker Engine 29.1.3, Compose 2.40.3, local Unix-socket context. JDK: Eclipse Temurin **21.0.13.1+2-LTS** (`eclipse-temurin:21-jdk@sha256:c861c938f5ca89b5f2c22ac53d1dc270a1b029bace4fbccb6aa7966d569656d0`, plus `unzip` so the Wrapper resolves its pinned `.zip` distribution); Maven Wrapper 3.9.16. Commands: the five runbook blocks via the package runner `ISSUE55_VALIDATE.sh`, from a detached worktree at `27befc73` containing the 15 package files. Disposable projects `sis55-20261208212123-913` and `sis55-20261208212123-913-fresh`; both volumes retained for review.

| Scenario | Command/check | Expected behavior | Actual/evidence | Result |
| --- | --- | --- | --- | --- |
| Backend unit checks | `./mvnw clean verify`; coverage-tool tests; coverage gate | 6 tests pass; gate ≥50%. | 6 tests, 0 failures/errors/skips; JaCoCo 11/13 = 84.6154%; 7 coverage-tool tests OK. `clean-verify.log`, `coverage-tool-tests.log`, `backend-coverage-gate.log`. | PASS |
| Clean database startup | Unique-project `docker compose up -d --wait postgres` | Healthy PostgreSQL 18.7, approved digest and PG18 volume path. | Healthy; image `postgres@sha256:64c8b0d3…9328`; server `18.7 (Debian 18.7-1.pgdg13+5)`; `127.0.0.1`-only port; data directory `/var/lib/postgresql/18/docker`. `image-digests.log`, `server-version.log`. | PASS |
| Datasource initialization | `java -jar ... --spring.profiles.active=postgres` | Backend connects using environment. | Started in 2.658 s; `/health` → `{"status":"UP","service":"sis-foundation","uptimeSeconds":3}`; `/actuator/health` → 404. `clean-start.log`, `clean-start-health.json`, `clean-start-diagnostics.json`. | PASS |
| V1 applied exactly once | History SQL and clean-start log | One successful version 1. | `Successfully applied 1 migration … now at version v1`; history row `1\|1\|1542557277\|…\|t`. `flyway-history-before-restart.txt`. | PASS |
| Application with JPA | `./mvnw -Ppostgres-it verify` | EntityManagerFactory and committed JPA transaction. | `Initialized JPA EntityManagerFactory`; Failsafe `jpaWritesCommitAndSurviveACompleteApplicationRestart` passed. `jpa-it.log`, `failsafe-reports/`. | PASS |
| Hibernate validation | Correct + intentionally missing-column mappings | Correct mapping starts; drift fails without DDL. | `hibernateRejectsAMappingWithAMissingColumnWithoutCreatingIt` passed (expected ERROR log is part of the negative case). Failsafe 2 tests, 0 failures/errors/skips. | PASS |
| Application restart | Stop/start app, compare history | No migration needed; same history/checksum/timestamp. | `Schema "public" is up to date. No migration necessary`; history identical. `app-restart.log`. | PASS |
| Container restart/volume | `down` without `-v`, then `up --wait` | Existing named volume retained. | Same volume `sis55-20261208212123-913_candidate_postgres`; `No migration necessary`. `database-restart.log`, `kept-volume.json`. | PASS |
| Persistence survives restart | Compare JPA marker and `created_at` | Exact pre-restart values retained. | `jpa-0c8e8582-af2b-438a-a84f-2de075e0f21e\|2026-12-08 21:23:38.731063+00` unchanged after app and DB restart. `jpa-row-before-restart.txt`. | PASS |
| Fresh-volume initialization | Second unique Compose project | V1 applied with original marker and new timestamp. | `Successfully applied 1 migration`; `issue-55-technical-baseline\|2026-12-08 21:24:20.476925+00`. `fresh-volume.log`, `fresh-volume-row.txt`. | PASS |
| Unavailable DB fail-fast | Stopped DB, bounded Java subprocess | Nonzero exit within 30 seconds; connection error. | Exit 1 after 2.72 s; `java.net.ConnectException: Connection refused`; application never started. `database-unavailable.log`. | PASS |
| No password in DB logs | Controlled-input scan of evidence | No dummy password in logs/HTTP results. | `Controlled-input log scan: no password found`. | PASS |
| Foundation with PostgreSQL | `/health` in postgres runtime + baseline tests | Same process-health contract after successful DB startup. | Same three-field `/health` body after clean start, app restart, DB restart and fresh volume; actuator 404. | PASS |

Evidence (90 files, not committed) is retained locally by Barış in `v55-postgres-validation-20261208T212123Z/` with `SHA256SUMS` and `EVIDENCE-SHA256SUMS` (SHA-256 `9490df0d8cc80a6cba75834f39a480c162573f39a108372e72ac094a905cb7be`); machine-specific location omitted. The runner's `SHA256SUMS` line for `commands.log` does not match because that log is appended after the sums are written; this is expected and does not affect other entries.

**Line endings.** The transferred package delivered `README.md`, `compose.yaml`, `backend/pom.xml` and `docs/sprint3/Candidate_Foundation.md` with CRLF line endings while the base blobs are LF and `.gitattributes` sets `text=auto`. Validation ran on, and the implementation commit contains, these four files with CR bytes removed and no other change; all 15 files otherwise match the package SHA-256 manifest. Committed tree `09aca5f3…` (+652/−12) versus raw-byte tree `76853bc666e560246a7a0c2514cf47a5a6ebb47a` (+922/−282); Mert approved the LF tree. Accordingly, the runner's `ISSUE55_APPLY.py --verify-only` preflight was replaced by an equivalent line-ending-insensitive manifest check (15-line diff retained as `runner-modification.diff`).

## Hosted GitHub Actions

**PENDING — not PASS:** the Draft PR targets `feature/sprint3-mvp-ci-foundation`. The existing workflow remains unchanged and filters PR base branches to `main`/`develop`, so no hosted run is expected for this PR and none is claimed. PR #69's old successful CI does not validate this change. Do not retarget the PR or edit triggers to manufacture a run.

Smallest future proposal, **not applied**: separately authorize adding the foundation base to the existing `pull_request.branches` filter to run current backend/frontend unit checks. That does not provide DB integration; D5 and any PostgreSQL CI job still need a separate #54/#64 decision. Arda's DB-backed JPA/CI implementation-verification requirement remains outstanding.

## Static verification and remaining publication gate

The final static evidence is `_local/static-validation.log`: POM parsing/managed versions and unchanged coverage configuration, expected profile settings, migration naming/technical scope, packaged test-fixture exclusion, changed Markdown relative links/tables, runbook shell/Python syntax, scoped whitespace and dummy-only secret review. This is not SQL execution or Compose runtime validation. The source manifest `_local/source-sha256.json` identifies all prepared changes; logs and generated files are not staged.

The Docker/JPA/lifecycle/persistence/fail-fast evidence above unblocked the authorized commit and Draft PR publication. Remaining gates: independent review of the Draft PR, hosted CI (PENDING), D5 (open) and the dependency on #69. Do not mark Ready, merge, release or close #55 without separate decisions.

## Verified handoff preparation

The later transfer review changed only this report and the validation runbook for portability and safe execution. All Java, SQL, POM, profile, Compose and example-environment bytes remain identical to the initially prepared ZIP. That transfer-review change claimed no new build/database test. The old ZIP is superseded by the verified transfer ZIP identified by its separately supplied SHA-256. The package includes source manifests, a helper that applies only to a pristine separate detached worktree at the exact base, and a runner generated from the runbook. Metadata stays outside repository source. Barış verified the ZIP and the later patch handoff against their supplied SHA-256 values; both carry the same 15 source files. The PostgreSQL/JPA/migration/restart/fail-fast results recorded above come from Barış's independent execution of that content, with the line-ending normalization described in the lifecycle section.

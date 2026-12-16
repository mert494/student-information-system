# student-information-system
BM321 Software Engineering - Student Information System

## Sprint 4 container implementation — S4-03-A

Issue [#65](https://github.com/mert494/student-information-system/issues/65).
The isolated S4-03-A change adds backend/frontend image builds and a full-stack
Compose candidate. Build and configuration validation are authorized; service
startup, provisioning and runtime acceptance await S4-03-B confirmations from
Arda and Barış. Follow [the build and review runbook](docs/sprint4/S4-03_RUNTIME.md).
The API, authentication behavior, V1–V6 and existing CI caches remain unchanged.

## Current December14 MVP review entry

PR75 publishes the persistent authenticated MVP at commit5478b533853cfaf9e91d37cf3ec4b71173755741. The local contract successor follows [Arda's review](https://github.com/mert494/student-information-system/pull/75#pullrequestreview-6304236739), without changing product behavior or V1–V6. See [submission/install/operator/demo readiness](docs/sprint3/Sprint3_Submission_Readiness.md), [actual OpenAPI](api/openapi.yaml) and [contract reconciliation](docs/sprint3/Runtime_Contract_Reconciliation.md). This is review preparation, not final approval or an uploaded submission.

The scaffold descriptions below are historical PR69/PR73 notes, not the current MVP feature inventory or hosted CI status. Current source/evidence identity is recorded in the provisional submission manifest.

## Repository documentation

- [Contributions](CONTRIBUTIONS.md)
- [Sprint 2 SRS draft](docs/sprint2/SRS_Draft.md)
- [Sprint 2 architecture](docs/sprint2/Architecture_Decisions_and_Contract_Mapping.md)
- [Provisional OpenAPI](api/openapi.yaml)

## Sprint 3 candidate foundation

**Draft technical scaffold; architecture and product approval pending. Related Issues: [#53 — S3-02 scaffold/test harness](https://github.com/mert494/student-information-system/issues/53) and [#54 — S3-03 CI/coverage](https://github.com/mert494/student-information-system/issues/54).**

This candidate contains a Java 21/Spring Boot process-health endpoint, a React/TypeScript connection screen, unit tests and a GitHub Actions workflow in Draft PR #69. It is **not a working SIS MVP**. Authentication, Students, Courses, registrations, grades and product database mappings are not implemented. The separate [#55 technical PostgreSQL/JPA/Flyway preparation](docs/sprint3/PostgreSQL_Implementation_Report.md) is published as a Draft PR for review; its local Docker/JDK 21 database runtime validation passed and hosted CI is pending. Sprint 2 source and its OpenAPI contract are unchanged.

The explicitly authorized scope is an isolated scaffold while Arda and Nurefşan review the stack and product scope. Nothing here records their approval. See [decision/integration notes](docs/sprint3/Candidate_Foundation.md), [measured test report](docs/sprint3/Test_Report.md), [file inventory](docs/sprint3/File_Inventory.md) and [historical PR preparation](docs/sprint3/Proposed_Initial_PR.md).

### Candidate tool versions

| Tool | Candidate version |
| --- | --- |
| Java | 21 |
| Spring Boot | 4.2.0 |
| Maven / Wrapper | 3.9.16 / 3.3.4 only-script distribution |
| Backend tests | Spring Boot managed `spring-boot-starter-test`; JaCoCo 0.8.16 |
| Node / npm | Tested with 24.13.1 / 11.8.0; Node 24.x required |
| React / TypeScript | 19.3.1 / 7.0.2 |
| Vite / Vitest | 8.3.8 / 5.1.2; V8 provider 5.1.2 |
| DOM test environment | happy-dom 21.0.4, compatible with the available Node version |
| PostgreSQL (#55 D1) | 18.7, approved digest pinned; local Docker runtime validation PASS |

Versions were checked against official release metadata and registry engine/peer requirements. The POM uses Spring Boot managed test dependencies through `spring-boot-starter-test`, with no project-level JUnit version override. Resolved versions and historical changes are recorded in the [technical report](docs/sprint3/Test_Report.md#backend-test-dependency-configuration). Maven distribution SHA-256 is pinned and the bootstrap archive was checked against its published SHA-512.

### Verify on Windows

Prerequisites: JDK 21, Node 24.x/npm and Python 3. Open PowerShell at the checkout root and pass your JDK 21 installation path:

~~~powershell
.\scripts\verify-local.ps1 -JavaHome $env:JAVA_HOME
~~~

The verifier runs Maven clean/verify, locked frontend installation, production build, frontend unit tests, coverage-tool tests and separate report checks. Logs and caches stay under `_local`; process environment changes are restored on exit. Use a supported JDK 21 patch. Machine-specific historical troubleshooting is preserved in the [Sprint 3 technical report](docs/sprint3/Test_Report.md#windows-troubleshooting-historical-environment).

### Standard build commands on Linux/macOS

Prerequisites: JDK 21, Node 24.x/npm, Python 3, and network access for the first dependency download. Run these commands from the checkout root; platform-specific validation evidence is recorded in the [technical report](docs/sprint3/Test_Report.md).

~~~bash
cd backend
./mvnw -B -ntp clean verify
cd ../frontend
npm ci --no-fund --no-audit
npm run build
npm run test:coverage
cd ..
python3 -B -m unittest discover -s scripts/tests -v
python3 scripts/verify_coverage.py backend --coverage backend/target/site/jacoco/jacoco.xml --tests backend/target/surefire-reports
python3 scripts/verify_coverage.py frontend --coverage frontend/coverage/unit/coverage-summary.json --tests frontend/reports/unit-junit.xml
~~~

### Run the candidate locally

After the verified package build, in terminal 1:

~~~powershell
# Set JAVA_HOME to your JDK 21 installation before starting this terminal.
& "$env:JAVA_HOME\bin\java.exe" -jar .\backend\target\sis-foundation-0.0.1-SNAPSHOT.jar
~~~

In terminal 2, from this candidate directory:

~~~powershell
cd frontend
npm.cmd run dev
~~~

Open [the local frontend](http://127.0.0.1:5173). Query [backend health](http://127.0.0.1:8080/health):

~~~powershell
Invoke-RestMethod 'http://127.0.0.1:8080/health'
~~~

Expected shape: `{"status":"UP","service":"sis-foundation","uptimeSeconds":12}`; uptime varies. This checks the **process only**, not PostgreSQL or any FR-01–FR-07 feature. Both servers bind to loopback. Stop each with Ctrl+C.

The browser requests `/api/health` on the Vite origin. The dev proxy forwards to `http://127.0.0.1:8080/health`; no broad backend CORS configuration is added. The frontend has loading, validated-success, failure, retry and five-second timeout behavior.

To override the backend port, set `SERVER_PORT` in terminal 1 and `VITE_BACKEND_URL` in terminal 2 before starting Vite. [Frontend configuration example](frontend/.env.example) contains only a public proxy target. Never put secrets in `VITE_` variables. The built frontend needs a separately approved hosting/reverse-proxy arrangement; `vite preview` alone does not provide this backend proxy.

### PostgreSQL profile — Issue #55 local preparation

[Arda approved D1–D4](https://github.com/mert494/student-information-system/issues/52#issuecomment-7464038276). The local preparation adds Spring Data JPA/Hibernate, Flyway and a PostgreSQL driver with Boot-managed versions. The explicit `postgres` profile requires `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`; `.env.example` contains dummy values only. Spring does not automatically load this file. Export its datasource variables into the backend process before starting it:

~~~powershell
$env:SPRING_PROFILES_ACTIVE = 'postgres'
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://127.0.0.1:5432/sis_candidate'
$env:SPRING_DATASOURCE_USERNAME = 'sis_local'
# Supply a local-only password through the process environment; never commit it.
& "$env:JAVA_HOME\bin\java.exe" -jar .\backend\target\sis-foundation-0.0.1-SNAPSHOT.jar
~~~

The database must already be running with matching local credentials. The [runbook for Barış](docs/sprint3/PostgreSQL_Validation_Runbook.md) provides complete isolated Docker/JDK 21 commands, two disposable volumes and expected checks. Barış executed it on 9 December 2026 (Europe/Istanbul) with Temurin JDK 21.0.13.1 and PostgreSQL 18.7: **migration lifecycle, JPA runtime, Hibernate validation, persistence/restart and fail-fast all PASS locally**. Hosted CI for the Draft PR is **PENDING**, not PASS, because the workflow does not trigger for its base branch. See the [implementation report](docs/sprint3/PostgreSQL_Implementation_Report.md#local-postgresql-integration-and-lifecycle) for per-scenario results and evidence.

Flyway owns schema creation; Hibernate uses `ddl-auto=validate`. V1 creates only a technical marker in `sis_technical`, without product tables. Never edit an applied/published migration; add a new version. No database health details are exposed over HTTP, and `/health` remains process-only.

Without an active profile the default configuration starts the original process-health backend without a database. Frontend-only development remains possible with `cd frontend; npm.cmd run dev` and no PostgreSQL/backend process; the connection screen reports backend unavailability until it starts. Never put secrets in `VITE_` variables or commit a real `.env`. D5 and product-schema approval remain separate.

### Coverage and CI

Backend JaCoCo gates bundle **line coverage ≥50%** at Maven verify. Frontend V8 independently gates **line coverage ≥50%**. Formula per component: covered executable lines / total executable lines. No combined percentage is calculated.

Backend includes every handwritten production class, including the uncovered application entry/configuration. Frontend explicitly includes all `src/**/*.ts(x)`, including its uncovered bootstrap. Only test files/setup and type declarations are excluded; CSS/assets are not executable TS. No handwritten production package is excluded and no generated API code exists. JaCoCo's own compiler-generated-record filtering is normal tool behavior.

Report formats and recorded local results are described in the tracked [integration validation report](docs/sprint3/Test_Report.md#measured-denominator). Reproduce them with the verification commands above. Generated local paths are `backend/target/site/jacoco/index.html` (backend HTML), `backend/target/site/jacoco/jacoco.xml` (backend XML), `frontend/coverage/unit/index.html` (frontend HTML) and `frontend/coverage/unit/coverage-summary.json` (frontend JSON). These ignored outputs are absent from a clean checkout and must not be added to Git to make links work. Coverage describes this tiny scaffold and must not be represented as future MVP coverage.

The [workflow](.github/workflows/ci.yml) handles PRs to develop/main and pushes to both branches, uses a read-only repository token and pinned actions, fails on builds/tests/gates and retains diagnostics for 30 days. It rejects missing reports, zero executed tests and empty denominators. No database integration job is claimed. PR runs may cancel older runs for the same PR; each branch push has its own concurrency group and cannot displace another push run.

Revision-specific hosted results and remaining failure/artifact checks are recorded in the [CI evidence history](docs/sprint3/Test_Report.md#publication-and-hosted-ci-history). A passing run establishes behavior for its recorded revision; local or static checks do not replace hosted negative evidence.

### Integration boundary

Do not copy `_local`, node_modules, target, dist, coverage, reports, logs, downloaded tools or local caches into Git. The inventory identifies exact source candidates. Preserve the repository identity, legacy documents and existing ignore rules when preparing further changes.

Arda must approve stack, package/health-contract/proxy choices and CI tooling; Nurefşan must accept scope and confirm the feature decisions before real MVP work. Preserve JWT `sid`/server revocation, Registration→Student/CourseOffering, unique pair, Grade→Registration, separate Instructor GET and inactive-login/enrollment behavior when those features are implemented.

Publication history, reviewed revisions and pending acceptance decisions are recorded in the [Sprint 3 technical report](docs/sprint3/Test_Report.md#publication-and-hosted-ci-history). Build success does not establish architecture/product approval or completion of Issues #53 and #54.

Follow the repository working rules for Git operations, publication, review, merge, settings and releases; obtain the applicable separate authorization.

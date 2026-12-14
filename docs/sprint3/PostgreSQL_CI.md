# AD-CI-01 PostgreSQL CI

Related: [#52 AD-CI-01](https://github.com/mert494/student-information-system/issues/52#issuecomment-7601530763), [#54 CI](https://github.com/mert494/student-information-system/issues/54), [#55 foundation](https://github.com/mert494/student-information-system/issues/55).

Arda (`ardaberkkara1`) recorded AD-CI-01 on 2026-12-10 21:45:33 UTC (December 11 00:45:33 Europe/Istanbul). It selects a GitHub Actions PostgreSQL18.7 service container, pinned digest, ephemeral credentials from environment, pg_isready, postgres-it / Spring postgres / Failsafe integration-test+verify, mandatory reports, 30-day artifacts and a required aggregate PostgreSQL result. It explicitly leaves workflow implementation and hosted validation to implementation work. This is not a merge/release/feature approval.

## Dependency and scope

The local implementation base is PR73 commit `0a085bd2fea92d82cbf9c72a89920e5507435f95`, not develop. The current stack is PR69 (`feature/sprint3-mvp-ci-foundation`) -> PR73 (`feature/55-datasource-migration-baseline`) -> proposed CI PR. On audit, remote `feature/ci-postgres-integration` equals develop (`5aca26068e2b640f96041f630463d82b73041a4e`) and has neither a backend nor a workflow. It is preserved; do not overwrite/retarget it without separate authorization.

This change is CI-only. Backend/frontend unit jobs and coverage gates are unchanged, as are POM, SQL migrations, APIs and product behavior. Existing candidate CI files overlap `.github/workflows/ci.yml` and `scripts/run_postgres_ci.py`; adaptation is verified only in a disposable combined-source copy. Original combined source, handoff A/B and all prior evidence remain unchanged. Publishing the eventual combined backend must reconcile these two CI files against the reviewed CI change rather than replace it with the older handoff versions.

## Explicit inventory

`scripts/postgres_ci_inventory.json` permits exactly two snapshots. The preflight checks actual POM Failsafe profiles, includes, required goals, failIfNoTests, skip/ignore flags, integration source presence and migration filenames. Unknown/intermediate/partial snapshots fail; there is no arbitrary subset or zero-suite fallback. Updating the inventory requires review when backend scopes change.

| Profile | Foundation V1 | Combined V1-V6 |
|---|---:|---:|
| postgres-it | 2 | 2 |
| student-persistence-it | absent | 12 |
| course-persistence-it | absent | 12 |
| application-persistence-it | absent | 38 |
| enrollment-persistence-it | absent | 21 |
| authentication-persistence-it | absent | 14 |
| http-persistence-it | absent | 19 |
| Total | 2 | 118 |

The complete reference source tree is `0a18070b3e684a84c02034615b2cd77979990d02`. It is a local candidate, not a published commit. Its source verifies the seven profiles and twelve integration classes. Do not claim 118 executed tests on the foundation branch.

## Jobs and credentials

`Backend unit` and `Frontend unit` run independently. `PostgreSQL inventory` emits a validated matrix; each `PostgreSQL integration (profile)` job gets its own service container. Matrix fail-fast=false lets other profiles finish after a failure. `CI result` always runs and requires backend/frontend/inventory/postgres all equal success, including failure/cancellation/skip rejection. Python tooling checks remain required.

The workflow uses ubuntu-24.04, Java21 and the approved image `postgres:18.7@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328`. Existing action revisions remain pinned and token permissions remain contents:read with checkout persist-credentials:false. No pull_request_target or privileged workaround is added. Pull-request events cover all base branches, including stack bases and edits/retargeting. Push triggers remain restricted to develop/main; no branch-protection setting is changed.

An authorized maintainer must configure dedicated disposable-service credentials in `SIS_CI_POSTGRES_USER` and `SIS_CI_POSTGRES_PASSWORD`; never use production credentials. This work does not create/read/change secrets or repository settings. Fork PRs without secrets fail closed and require separately authorized infrastructure handling; secrets are never exposed via a privileged fork workflow.

## Execution and evidence

After pg_isready container health, the runner requires a bounded authenticated TCP SELECT confirming version18.7, primary state and UTF8. It accepts only loopback PostgreSQL with an explicit port. It creates new random database names, never resets or drops a database. Application tests get two databases, auth gets three and HTTP gets three; each other profile gets one. The full candidate uses twelve isolated empty databases. Credentials/signing material enter through environment and are sanitized from diagnostics; HTTP signing material is random per job.

Integration fixtures explicitly activate Spring postgres. The runner clears global SPRING_PROFILES_ACTIVE so default-profile Surefire tests remain independent. Maven command is `bash ./mvnw -B -ntp -P<profile> -DskipTests=false -DskipITs=false -Dmaven.test.skip=false -Dmaven.test.failure.ignore=false clean verify`; Failsafe integration-test and verify execute through the lifecycle.

XML verification requires every expected fully qualified suite, exact per-class/total counts, actual testcase agreement and zero failures/errors/skips. Missing/empty/malformed/foreign/duplicate/stale reports, hidden failing/skipped cases and flaky retry records fail. A nonzero Maven exit fails even if XML otherwise looks valid. Sanitized logs, Surefire/Failsafe XML, migration diagnostics, result.json and SHA256SUMS go to a new `ci-postgres-artifacts/` directory and are uploaded with if:always() / 30-day retention on success and failure. Existing evidence is never overwritten.

Local checks from repository root:

```bash
python3 -B scripts/run_postgres_ci.py --print-matrix
python3 -B -m unittest discover -s scripts/tests -v
python3 -B -m unittest discover -s tests -p test_sprint2_submission.py -v
actionlint -shellcheck= -pyflakes= .github/workflows/ci.yml
```

For an already provisioned, explicitly disposable local service only, set PGHOST=127.0.0.1, PGPORT, PGDATABASE=postgres and dedicated PGUSER/PGPASSWORD externally, then run `python3 -B scripts/run_postgres_ci.py --profile postgres-it --confirm-disposable CREATE_NEW_ONLY`. CI supplies these values. Only use an applicable profile printed by the reviewed inventory. Never invoke this against a developer/production database.

Local fixture tests prove validation and orchestration behavior with controlled subprocess results, not PostgreSQL or hosted execution. Docker/PostgreSQL and hosted CI remain NOT RUN until actually executed. Mert must separately authorize commit/push/Draft PR. Ahmet's hosted-negative evidence and Baris's independent PostgreSQL evidence remain acceptance work.

The AD-ENROLL-01 TIMESTAMP versus candidate V4 TIMESTAMPTZ question remains an Arda decision. This CI work neither resolves it nor changes V1-V6; any discovered database mismatch must remain a failure with evidence.

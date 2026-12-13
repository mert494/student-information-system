# Sprint 3 submission readiness - documentation successor

Refs [Issue #52](https://github.com/mert494/student-information-system/issues/52), #64-#67 and PRs #68-#75. This is a review candidate, not a final release or a submitted assignment. The contract successor is already published. This documentation-only successor records subsequent owner decisions; it is not yet committed or published.

## Verified published baseline and identity boundary

The tested published baseline is commit `16c0e6645b45b072dd8080225caaf70a0734ca2e`, tree `8c1afe44f35c273eb9b7e719b41d51e1ea1d91d5`. These identifiers describe the baseline, not the containing documentation successor. Its proposed tree, later commit and exact release identity belong in external evidence manifests and PR acceptance records. A later commit requires its own hosted checks and appropriate owner delta acceptance; do not transfer evidence automatically or repeatedly edit this document to embed its own SHA.

| Baseline evidence | Actual result and boundary |
| --- | --- |
| [Hosted run 49105177954](https://github.com/mert494/student-information-system/actions/runs/49105177954) | Attempt 3: all 12 jobs, including aggregate, PASS on the published baseline. Attempts 1-2 dependency-resolution failures remain historical evidence. |
| Backend unit tests | 532 PASS; JaCoCo line coverage 961/1137 = 84.5207%. |
| Frontend unit tests | 105 PASS; line coverage 385/402 = 95.7711%. |
| Separate controls | Five OpenAPI contract controls PASS; five health HTTP checks and one report guard PASS. These are not added to unit or PostgreSQL counts. |
| PostgreSQL | Eight profiles, 126/126 PASS; zero failures, errors or skips. V1-V6 checksums unchanged. |
| [Barış successor acceptance](https://github.com/mert494/student-information-system/pull/75#issuecomment-7672070957) | Explicit independent acceptance of the exact published baseline after a fresh 126-test rerun, 14-database restart comparison and five separate contract checks in each build. Database scope only, not merge/API/browser approval. |

The successor archive `successor-16c0e664-postgres-validation-20261213T121307Z.zip` has contributor-reported SHA-256 `a6a3459995822ed2edda74b7b290bf3d4cdd636e0393ad316786c9102d36a845`. Its bytes were unavailable locally at this documentation preparation: archive inspection is pending. The original verified C evidence and its earlier acceptance remain intact. Independent A/B runs remain NOT RUN. Verify any newly supplied archive before claiming its contents inspected.

## Approved MVP scope and acceptance

FR-01 through FR-05 cover real login/logout, live roles/ownership, ADMIN Student/Course create/list/read/PATCH, controlled references and CourseOfferings, Student self-enrollment, ADMIN on-behalf enrollment and own-enrollment reads with capacity, duplicate, transaction and persistence protections. Deactivation preserves historical records; no physical deletion workflow is implied.

[AD-F10-01: Arda approval](https://github.com/mert494/student-information-system/pull/75#issuecomment-7674151666) and [Nurefşan's PO approval](https://github.com/mert494/student-information-system/pull/75#issuecomment-7671699563) jointly approve F-10 as an MVP scope limitation:

- In scope: controlled operator provisioning of Instructor reference records and ADMIN assignment of existing references to CourseOfferings.
- Deferred: INSTRUCTOR account provisioning, Instructor login/user access workflows and Instructor access to assigned CourseOfferings. Grade Entry and other Instructor-specific operations remain deferred.
- No implemented Instructor account workflow is claimed. Existing authentication, roles and authorization must remain unchanged; no permission relaxation or workaround is approved.

[Cancellation is PO-deferred](https://github.com/mert494/student-information-system/issues/52#issuecomment-7623534204). Grades, prerequisites and advisor workflows remain deferred; Section is outside MVP under [Arda's contract disposition](https://github.com/mert494/student-information-system/pull/75#pullrequestreview-6304236739). That disposition approves wire names, Section exclusion, Instant and the four-field Error model, but still requires the final reconciled OpenAPI approval pass.

[Ahmet's recorded independent QA](https://github.com/mert494/student-information-system/pull/75#issuecomment-7671094823) is Conditional ACCEPT on the original tested commit: 55 PASS, 4 PARTIAL, 2 FAIL, 0 BLOCKED, 2 DEFERRED. Mert reports Ahmet's successor regression checks with no new blocking finding; final successor QA acceptance remains pending. Native Chrome remains NOT RUN unless actual new evidence is recorded. Retain F-06 through F-11: F-10 now has both scope approvals, not an implementation fix; the other findings must not be hidden or relabeled PASS.

Ahmet owns the PR #68 QA documents. Coordinate the F-10 scenario/disposition update through his review; do not edit his branch. Historical SRS and QA scope remains visible, with later PO/architecture decisions referenced rather than rewritten as if always present.

## Installation, runtime and controlled provisioning

Prerequisites: JDK 21, Node 24/npm, Python 3, Git and Docker/Compose. Use PostgreSQL 18.7 at approved digest `sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328`. Dependency caches and credentials are not shipped.

From `backend`, run `./mvnw -B -ntp clean verify` (Windows: `mvnw.cmd`). From `frontend`, separately run `npm ci --no-fund --no-audit`, `npm run build` and `npm run test:coverage`. Test-skip packaging is not validation evidence. The external package runbook provides the existing 126-test runner with explicit `CREATE_NEW_ONLY`, isolated databases, authenticated TCP readiness and retained resources; do not reset shared databases.

Start PostgreSQL before Spring. Export private datasource values and `SIS_AUTH_JWT_SECRET_BASE64` through process environment; set `SPRING_PROFILES_ACTIVE=postgres` and `SIS_AUTH_ENABLED=true`. Never put secrets in VITE variables, arguments, logs, Git or evidence. Flyway validates/applies V1-V6; Hibernate validates mappings. Default authentication-disabled mode exposes only process health and denies business routes.

Start the built JAR and the frontend dev server with `VITE_BACKEND_URL` matching the chosen loopback backend. Check direct `/health`, proxied `/api/health` and anonymous business-route rejection. Vite preview alone is not an API reverse proxy. No public deployment URL is verified; this MVP is locally executable.

Run trusted operator commands separately, entering credentials privately:

```bash
java -jar backend/target/sis-foundation-0.0.1-SNAPSHOT.jar --operator=bootstrap
java -jar backend/target/sis-foundation-0.0.1-SNAPSHOT.jar --operator=department
java -jar backend/target/sis-foundation-0.0.1-SNAPSHOT.jar --operator=term
java -jar backend/target/sis-foundation-0.0.1-SNAPSHOT.jar --operator=instructor
java -jar backend/target/sis-foundation-0.0.1-SNAPSHOT.jar --operator=student
```

Bootstrap is only for a NEW isolated database without an ADMIN. Never reset an existing password with SQL. Later commands authenticate a real ADMIN, recheck live authorization transactionally and revoke the temporary Session. Instructor provisioning creates a reference, not an INSTRUCTOR Account. No public signup/bootstrap or default credentials exist.

## Persistent demo

Follow [December14_Demo.md](December14_Demo.md). Offering #2 was created through the real ADMIN UI and verified ACTIVE, capacity 2, zero enrollments; this is a recorded snapshot subject to current runtime verification. Its window is `2026-12-11T00:00:00+03:00` through `2026-12-15T00:00:00+03:00` (exclusive). Preserve Offering #1 and all history. Do not consume seats during preparation.

ADMIN demonstrates Student/Course operations and enrolls the separate synthetic Student DEMO-UI-002. After logout, demo_student self-enrolls and reads only own records. Verify duplicate/unauthorized rejection, session revocation and restart persistence. If rehearsal consumed seats, create another NEW Offering through the authorized UI using actual lookup references; do not delete, cancel or reset history. In-app-browser observations do not substitute for native Chrome or independent QA.

## Contributors and approval boundaries

| Contributor | Actual contribution evidence | Remaining boundary |
| --- | --- | --- |
| Mert / mert494 | PR #69/#70/#71/#74/#75; implementation, integration, CI, runtime and delivery preparation, Codex-assisted | Author execution is not independent acceptance. |
| Barış / baryyss-001 | PR #73 foundation; independent original and successor DB acceptance | A later documentation commit still needs a bounded delta disposition; new archive bytes must be inspected separately. |
| Arda / ardaberkkara1 | Issue #52 decisions, PR #75 contract disposition and AD-F10-01 | Final OpenAPI/documentation successor approval pending. |
| Azra / azrayy | PR #72 auth/navigation; original authors and -x provenance retained | No optional unpublished changes integrated. |
| Ahmet / ahmetserdar41 | PR #68 strategy, independent P1 QA and reported successor regression | Final successor decision/native Chrome evidence pending. |
| Nurefşan / nsnkcc | Issue #52 P1/role decisions, cancellation deferral and F-10 approval | Final submitted-version product acceptance remains separate. |

Role/process evidence must remain honest: RACI assignments include team-reported approvals; stand-up/retrospective and formal impediment tables contain placeholders; live board administration and peer assessments are not independently verified. Do not fabricate missing historical events or contribution records.

## Official submission requirements and remaining release steps

Submit through the designated Microsoft Teams BM321 Sprint 3 assignment on December 14, 2026. Exact closing time remains unverified. Mandatory filename, file format and size limit are unspecified; PDF/ZIP names are team proposals, not instructor requirements. Earlier 23:59 references were team planning assumptions.

Sprint 3 (Week 8, 25%) requires the first working MVP, automated GitHub Actions and at least 50% unit-test coverage, team/repository/role information, release/tag identification, linked technical evidence and preserved history/individual attribution. Both measured unit coverage results exceed 50%. Week 10 one-command Docker, SonarQube/debt reporting and live defense are not new Sprint 3 blockers; existing integration/runtime evidence is supplementary.

The previous contract-publication plan has been completed and is superseded. This documentation-only delta must receive separate stage/commit/non-force-push authorization. After publication, verify hosted CI for the NEW commit and obtain appropriate delta acceptance from Arda, Barış and Ahmet. Do not represent the baseline results above as execution on a later commit.

The external integration plan remains prepared, not executed: #69 -> #73 -> #74 -> #75; #70/#71/#72 are already represented with original-author -x provenance and must not be duplicated. PR #68 QA is independent and requires owner review/conflict checks. Retargeting, Ready-for-Review, merging, tag/release creation and Teams upload each remain unauthorized until separately approved. Record the accepted integrated commit/tree and subsequent CI in external release manifests. No final tag, release or submission receipt exists for this candidate.

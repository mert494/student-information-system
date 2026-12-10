# Sprint 3 QA Acceptance Report

**Version:** Skeleton 0.1, 2026-12-11. Not a final report: most stages have nothing to test yet.
**Author:** Ahmet (`ahmetserdar41`), independent QA
**Related Issues:** [#64](https://github.com/mert494/student-information-system/issues/64) (S3-13), [#52](https://github.com/mert494/student-information-system/issues/52) (decisions), [#54](https://github.com/mert494/student-information-system/issues/54) (CI negatives), [#55](https://github.com/mert494/student-information-system/issues/55) (PostgreSQL)
**Test design:** [Sprint3_Test_Strategy_and_Matrix.md](Sprint3_Test_Strategy_and_Matrix.md), Draft 0.6 (112 cases: 91 Ready, 8 Blocked, 13 Deferred)

## 1. Rules for this report

- **PASS** only when QA ran the test, or saw a hosted CI run for it, on a named commit SHA.
- **PASS (author evidence)** when only the PR author ran it locally. It does not count for acceptance.
- **NOT RUN** when the code exists but the test was not run.
- **BLOCKED** when the code, endpoint, environment or decision needed for the test does not exist.
- **DEFERRED** when the Product Owner moved the feature out of the 14 December MVP.
- Findings are graded:
  - **BLOCKER:** a security hole, data loss or a P1 acceptance criterion that fails; stops the release;
  - **MAJOR:** wrong behaviour or a missing required check; must be fixed or explicitly accepted by Mert/Arda before release;
  - **MINOR:** small defect, wording or evidence gap; can be tracked.

## 2. Release candidate under test

| Item | Value |
| --- | --- |
| Combined backend PR | [TODO] (not published as of 2026-12-11) |
| Release-candidate SHA | [TODO] |
| Hosted CI run (unit + PostgreSQL integration, AD-CI-01) | [TODO] |
| Demo environment start commands (S3-14) | [TODO] |

## 3. Results by P1 area

| Area | Matrix cases | Status (2026-12-11) | Evidence |
| --- | --- | --- | --- |
| Authentication (FR-01) | T-01-01…15, AT-01 | BLOCKED: no auth endpoint or PR | — |
| Authorization (FR-02) | T-02-01…11, AT-05, AT-10 | BLOCKED: no security filter or PR | — |
| Student CRUD (FR-03) | T-03-01…12, AT-07 | BLOCKED: no HTTP candidate | — |
| Course CRUD (FR-04) | T-04-01…10, AT-02 | BLOCKED: no HTTP candidate | — |
| CourseOffering | T-OF-01…08, T-05-12/13, AT-09 | BLOCKED: no code | — |
| Enrollment (FR-05) | T-05-01…19, AT-03, AT-08 | BLOCKED: no code | — |
| Database foundation (#55, PR #73) | T-X-05 | PASS (author evidence) for V1 at tree `09aca5f`; QA re-run NOT RUN (no Docker on the QA machine); hosted BLOCKED (AD-CI-01 workflow not implemented) | PR #73 review |
| CI negatives (#54) | N1–N7, CI-INT | BLOCKED: hosted negative runs not authorized yet | #54 evaluation |
| Auth UI accessibility (PR #72) | §11 checklist | PASS on `af9131d` (manual keyboard, NVDA 2026.3.2, 200% zoom, 320 px) | PR #72 approval |
| Grades (FR-06/07), advisor approval, prerequisites | T-06, T-07, AT-04, T-05-06 | DEFERRED (PO-SCOPE, 2026-12-09) | — |
| End-to-end run (§16) | AT-01…10 | BLOCKED | — |

## 4. Open QA findings

| ID | Grade | PR / area | Finding | Status |
| --- | --- | --- | --- | --- |
| F-01 | MINOR | PR #73 | `--spring.profiles.active=dev` fails to start: DataSource URL not specified | Open; no reply as of 2026-12-11 |
| F-02 | MINOR | PR #73 | Integration test evidence (90 files) exists only on the author's machine; no hosted run on the head SHA | Open |
| F-03 | MINOR | PR #72 | `aria-invalid` stays set while the user retypes; password placeholder looks like an entered password | Open (non-blocking, noted in approval) |
| F-04 | MAJOR | #54 | No hosted negative CI evidence; blocks #54 closure and QA exit | Open |

No BLOCKER and no critical security finding so far. The backend security code does not exist yet, so this says nothing about its safety.

## 5. Checks for the combined backend PR (to run when it is published)

- Diff matches AD-STU, AD-COURSE-01, AD-ENROLL-01, AD-TERM-01, AD-AUTH-02…06 and AD-API-01; V1 not edited; migrations V2–V4 in order.
- No secret, JWT key, real password or `.env` in the diff or logs (T-01-15).
- Hosted CI green on the exact head SHA, with the PostgreSQL integration job required and not skipped (AD-CI-01).
- Unit coverage ≥ 50% from the JaCoCo report; test counts match the PR text.
- Matrix cases T-01…T-05, T-OF, T-X-08/09 run by QA against the built backend; every result recorded with the SHA.
- Error bodies leak nothing internal (T-X-08).

## 6. Decision

**QA acceptance: NOT GIVEN.** The P1 backend features are not implemented in any PR. This section is completed only after §3 is filled for a release-candidate SHA.

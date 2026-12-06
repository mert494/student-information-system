# Sprint 3 Test Strategy and Test Matrix

**Version:** Draft 0.5, 2026-12-06 (category A preparation: test design only; no test code written for the SIS features). Changes are listed in §13.
**Owner (suggested):** Ahmet (`ahmetserdar41`), QA / Testing; assignment pending Mert's confirmation
**Related Issues:** [#64](https://github.com/mert494/student-information-system/issues/64) (S3-13), [#67](https://github.com/mert494/student-information-system/issues/67) (S3-16); depends on [#52](https://github.com/mert494/student-information-system/issues/52) (S3-01), [#53](https://github.com/mert494/student-information-system/issues/53) (S3-02), [#54](https://github.com/mert494/student-information-system/issues/54) (S3-03)
**Status:** Draft for team review. Not approved by Arda (technical) or Nurefşan (product). Expected results that depend on an open decision are marked **Blocked** and are not guessed.

## 1. Purpose and sources

This document defines how the Sprint 3 MVP will be tested and which tests prove each requirement. It is written before the code so that features can be built against known checks.

Sources, all at Sprint 2 release `sprint-2` / `main` `409049b`:

| Source | Used for |
| --- | --- |
| [SRS Draft 0.3](https://github.com/mert494/student-information-system/blob/409049b69f25596968ae2ba678abd2afbfdd798e/docs/sprint2/SRS_Draft.md) | FR-01–FR-07 acceptance criteria, BR-01–BR-09, PD-01–PD-04, OQ-01–OQ-13 |
| [NFR and Quality Measures Draft 0.8.4](https://github.com/mert494/student-information-system/blob/409049b69f25596968ae2ba678abd2afbfdd798e/docs/sprint2/NFR_Quality_Measures.md) | NFR IDs and planned verification methods; targets are still Proposed/Open |
| [OpenAPI draft](https://github.com/mert494/student-information-system/blob/409049b69f25596968ae2ba678abd2afbfdd798e/api/openapi.yaml) | The 12 operations; contract gaps (for example `courseId` vs `courseOfferingId`) stay open until Arda reconciles them in S3-01 |
| [#33 Product Owner decision](https://github.com/mert494/student-information-system/issues/33#issuecomment-7113667894) | Inactive students are not blocked at login; enrollment is rejected with 409 and creates no registration |

## 2. Test levels

| Level | What it proves | Tooling (proposal, pending G1) | Counts toward the 50% unit coverage? |
| --- | --- | --- | --- |
| Unit | Business rules and validation in isolation (services, validators, UI components) | Backend: `spring-boot-starter-test` (resolves JUnit Jupiter 6.1.3), Mockito, JaCoCo 0.8.16. Frontend: Vitest 5.1.2, Testing Library, happy-dom, V8 coverage. These are the PR #69 candidate versions, not approved choices. | **Yes**, the only level that counts |
| HTTP contract (MVC slice) | Routing, status codes, headers and JSON shape with the real controller and a mocked service | MockMvc standalone, run in Surefire's `integration-test` phase with its own report guard (PR #71 candidate) | No; separate HTTP coverage figure, no threshold |
| Integration (database) | Constraints, transactions and rollback on a real PostgreSQL | Spring Boot Test + Testcontainers, or a CI PostgreSQL service | No; reported separately |
| API / security / contract | HTTP status, body and authorization per role; responses match OpenAPI | Spring MockMvc or REST-assured; an OpenAPI response validator | No; reported separately |
| UI accessibility | Keyboard, focus, labels, errors, contrast on the built UI | axe-core (automated, see §11) plus a manual checklist and screen reader | No |
| End-to-end acceptance | A complete MVP flow through the built UI, real API and PostgreSQL | Browser automation (tool pending G1) plus a scripted manual run (§12) | No |
| Usability | First-time users complete the core flows | Moderated sessions, ≥5 testers per core flow (#67) | No |

Performance tests (NFR-PERF-01/02) run only after the workload and targets in OQ-10 are approved.

## 3. Coverage rules

These rules make sure that the "at least 50% unit test coverage" requirement is measured honestly.

1. **Only real application source counts.** The measured set is backend `src/main` and frontend `src`.
   - Excluded: test files, generated code, build configuration, the Sprint 2 submission checker (`tools/`), and CI or gate scripts.
   - Every exclusion is listed in the build configuration and in the PR, with a reason.
2. **Unit coverage only.** Integration, API and UI test runs are reported separately and are never merged into the unit figure.
3. **Per component and visible.** Backend (JaCoCo) and frontend (Vitest coverage) each publish:
   - covered and total lines and branches;
   - the percentage;
   - the list of exclusions.
   - The reports are uploaded as CI artifacts.
4. **Threshold enforced by CI.** A drop below the agreed threshold (≥50% unless the team agrees a higher one) fails the build.
   - PR #69 gates **line** coverage per component, as #54 requires. Branch coverage is reported but not gated.
   - The metric is still subject to G1.
5. **Scaffold is not MVP.** Scaffold coverage is not evidence for the MVP. Coverage is re-measured once real SIS features exist.
   - PR #69 at `27f7d6e`: backend 9/13 lines (69.23%), frontend 28/31 (90.32%). Hosted run 46180923857, confirmed locally on 2026-11-29.
6. **Entry points stay in the denominator.** Bootstrap files (`SisFoundationApplication`, `main.tsx`, preview entries) are counted, even though unit tests do not start them.
7. **Development-only review pages are reported separately.** Synthetic preview pages (for example `frontend/src/dev/` in PR #70) stay in the gated figure, because they are handwritten source. The PR also reports the product-only figure, so preview code cannot raise the product number unnoticed.

## 4. CI failure exercises

The hosted plan is Barış's N1–N7 on [#54](https://github.com/mert494/student-information-system/issues/54#issuecomment-7244709340). This document uses those IDs instead of its own.

**Local and hosted results are reported separately.** A local run shows that the tools fail closed on one machine. Only a hosted GitHub Actions run, with its URL and head SHA, satisfies #54. A local result never replaces a hosted one.

| ID | Exercise | Expected hosted result | Status (2026-12-06) |
| --- | --- | --- | --- |
| N1 | Backend assertion broken | `Backend unit` red at the Maven step; `CI result` red | Hosted: pending authorization; Barış's patch kit is dry-run at `27befc7`. Local: Mert's table at `11d6291` (rows A); rerun at `27befc7` requested |
| N2 | Frontend assertion broken | `Frontend unit` red at the test step; `CI result` red | Hosted: pending. Local: Mert's table (rows B), still valid at `27befc7` (frontend gate unchanged) |
| N3 | Untested backend code drops lines below 50% | JaCoCo `check` fails | Same as N1 (rows C-backend) |
| N4 | Untested frontend code drops lines below 50% | Vitest threshold fails | Same as N2 (rows C-frontend) |
| N5 | Expected report missing while tests pass | `verify_coverage.py` fails | Hosted: pending. Local: Mert's table (rows D), still valid at `27befc7` (validator logic unchanged) |
| N6 | Run cancelled during a component job | `CI result` red | Hosted only |
| N7 | Everything reverted | Green; diff to the base is empty | Positive runs exist: 46047276557, 46180923857 |
| CI-INT | An integration test fails against PostgreSQL | Red, reported separately from unit results | Not possible yet: no database integration (S3-04/#55) |

Mert's LOCAL table is on [#54](https://github.com/mert494/student-information-system/issues/54#issuecomment-7443976943); the QA evaluation is [here](https://github.com/mert494/student-information-system/issues/54#issuecomment-7449134375). It is local evidence at `11d6291`, so it does not close any hosted row.

For every run, record:
- the run URL and head SHA;
- the failing job and step;
- the artifact name and digest;
- the expected and actual result.

## 5. Test environment and data

- **Synthetic data only (NFR-PRIV-01):** one account per role (Student A, Student B, Instructor assigned, Instructor not assigned, Student Affairs Staff, Administrator), plus an inactive student.
- **Fixtures** come from the S3-04 demo seed (#55). Test-only passwords are never real passwords and are never committed as real secrets.
- **Token states for security tests:** none, valid, expired, forged signature, and revoked after logout.
- **Every result records** the commit SHA, tool versions and the CI run link.

## 6. Test matrix

Status values:
- **Ready**: the expected result is fixed by an approved requirement.
- **Blocked**: the result depends on an open decision, named in the last column.
- **Deferred**: excluded from the Sprint 3 MVP by a Product Owner decision. Not run and not counted as failed.

A product rule fixes the expected behaviour. Where only a technical detail is still open (exact error `code`, request schema, response status chosen by Arda), the case is Ready and the open detail is named in brackets. Technical decisions (role matrix, error schema, API contract) stay Blocked until Arda confirms them; a Product Owner decision is not treated as technical approval.

IDs are stable; new cases are added, never renumbered.

### FR-01 — Authenticate user (PB-01)

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-01-01 | API | Valid credentials | Login succeeds; a token with a `sid` claim is issued | FR-01, PD-01 | Ready (response body mapping: OQ-02) |
| T-01-02 | API | Wrong password for an existing account | Rejected | FR-01 | Ready (status code/schema: OQ-08) |
| T-01-03 | API | Unknown account vs wrong password | Same status, same `code`, same `message` | NFR-SEC-03 | Ready (exact code: OQ-08) |
| T-01-04 | API | Protected call after logout with the old token | 401; session revoked server-side | PD-01, NFR-SEC-01 | Ready |
| T-01-05 | API | Expired and forged tokens | 401 | NFR-SEC-01 | Blocked: expiry policy (OQ-02) |
| T-01-06 | Unit | Password storage | Only an adaptive hash with a per-credential salt is stored; the password is never logged or returned | NFR-SEC-04 | Blocked: algorithm/cost (OQ-02) |
| T-01-07 | API | Inactive student logs in | Login is **not** blocked | #33 decision | Ready |
| T-01-08 | API | Repeated failed logins | Attempts are limited | NFR-SEC-06 | Blocked: lockout/rate limit (OQ-02) |
| T-01-09 | API | Token with `alg: none`, or signed with a different key | 401; never treated as a valid user | NFR-SEC-01 | Ready |
| T-01-10 | API | Validly signed token without a `sid`, or with an unknown `sid` | 401 | PD-01, NFR-SEC-01 | Ready |
| T-01-11 | API | Failed login and other error responses | No stack trace, SQL text, password or token echoed in the body or logs | NFR-SEC-03, NFR-PRIV-01 | Ready |
| T-01-12 | API | Same user with two sessions; one logs out | Only the behaviour the approved session policy defines | PD-01 | Blocked: multi-session policy (OQ-02) |

### FR-02 — Enforce role and record authorization (PB-02)

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-02-01 | API | Each of the 11 protected operations without a token | 401 | FR-02, NFR-SEC-01 | Ready |
| T-02-02 | API | Each protected operation for each role (operation × role matrix) | Allowed or 403 exactly as the approved matrix says | FR-02, BR-08, NFR-SEC-01 | Blocked: role matrix (OQ-01) |
| T-02-03 | API | Student A requests Student B's registrations, grades or record directly through the API | 403; no data of B in the body | NFR-SEC-02, BR-07 | Ready |
| T-02-04 | API | 401 and 403 cases side by side | 401 and 403 are distinct outcomes | FR-02 | Ready |
| T-02-05 | API | Role claim edited in the token (Student → Staff) without re-signing | 401; no Staff operation runs | NFR-SEC-01 | Ready |
| T-02-06 | API | Student requests a non-existent ID and another student's existing ID | Same outcome, so record existence is not revealed | NFR-SEC-02 | Blocked: 403/404 policy (OQ-08) |

### FR-03 — Create, list and update student records (PB-03)

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-03-01 | API | Staff creates a valid student: Student Number, First Name, Last Name (stored separately), Email, Status | Created; appears in the list with the same values | FR-03, [#52 PO decision 2026-12-03](https://github.com/mert494/student-information-system/issues/52#issuecomment-7394762239) | Ready (request schema and field lengths: S3-01) |
| T-03-02 | Unit + API | Missing Student Number or Email; Email not in standard format; Status other than Active/Inactive | Rejected; nothing stored | FR-03, BR-09, NFR-DATA-01, #52 | Ready (exact format pattern, lengths and error code: Arda) |
| T-03-03 | Integration | Duplicate student number | Rejected by validation and by the unique constraint; nothing stored | FR-03, NFR-DATA-01 | Ready (error code: OQ-08) |
| T-03-04 | API | Non-staff role creates or updates a student | 403; nothing stored | FR-03, BR-08 | Blocked: role matrix (OQ-01) |
| T-03-05 | API | PATCH with an omitted field, a cleared required field, a changed Student Number and one invalid field among valid ones | Omitted fields unchanged; clearing a required field rejected; Student Number never changes; an invalid update changes nothing (no partial update) | FR-03, [#52 PO 2026-12-05](https://github.com/mert494/student-information-system/issues/52#issuecomment-7443389821) | Ready (null vs omitted, unknown fields, status codes: OQ-12, Arda) |
| T-03-06 | API | PATCH of a non-existent student | 404 | FR-03, OpenAPI `updateStudent` | Ready |
| T-03-07 | Integration | Create or update a student with an email already used by another student | Rejected; nothing stored | FR-03, #52 | Ready (error code: OQ-08) |
| T-03-08 | API | Staff changes a student's email to a new unique valid value | Saved; the new value is returned in the list | FR-03, #52 | Ready (PATCH shape: OQ-12) |
| T-03-09 | Integration | Staff sets a student with registrations to Inactive | The student record and its registrations (and grades, if any) are kept and still readable by authorized users | FR-03, #52 (P1 acceptance, 2026-12-05) | Ready (PATCH shape: OQ-12) |

### FR-04 — Create and update course records (PB-04)

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-04-01 | API | Staff creates a valid course: Code, Name, Credits, Department, Status; Description optional | Created; appears in the course list; also created without Description | FR-04, [#52 PO decision 2026-12-03](https://github.com/mert494/student-information-system/issues/52#issuecomment-7394762239) | Ready (request schema: S3-01) |
| T-04-02 | Integration | Duplicate Course Code anywhere in the catalog, including an inactive course | Rejected; nothing stored | FR-04, NFR-DATA-01, #52 | Ready (error code: OQ-08) |
| T-04-03 | API | Unauthorized role changes a course | 403; nothing stored | FR-04, BR-08 | Blocked: role matrix (OQ-01) |
| T-04-04 | API | PATCH with an omitted field, a cleared required field and one invalid field among valid ones | Omitted fields unchanged; clearing a required field rejected; an invalid update changes nothing (no partial update) | FR-04, [#52 PO 2026-12-05](https://github.com/mert494/student-information-system/issues/52#issuecomment-7443389821) | Ready (null vs omitted, unknown fields, status codes: OQ-13, Arda) |
| T-04-05 | API | Attempt to change the Course Code after creation | Course Code unchanged | FR-04, #52 | Ready (reject vs ignore and status: OQ-13, Arda) |
| T-04-06 | Unit + API | Credits zero, negative or non-numeric; a required field missing | Rejected; nothing stored | FR-04, #52 | Ready (error code: OQ-08) |
| T-04-07 | Unit + API | Course Code 20 and 21 characters; Course Name 150 and 151 characters; Credits 30, 30.01, 2.50 and 2.505 | At the limit accepted; above it rejected; nothing stored when rejected | FR-04, [#52 PO 2026-12-05](https://github.com/mert494/student-information-system/issues/52#issuecomment-7443389821) | Blocked: limits are **proposed** (Code 20, Name 150, Credits ≤30 with ≤2 decimals) until checked against the academic catalog (Nurefşan) |
| T-04-08 | API | A course is deactivated | Its offerings no longer appear as available for new enrollment; existing registrations stay readable | FR-04, FR-05, #52 | Ready (offering lookup: S3-01) |
| T-04-09 | Unit + API | Department missing, or referencing a Department that does not exist | Rejected; nothing stored | FR-04, #52 (2026-12-05) | Ready (Department data model: Arda; error code: OQ-08) |

### FR-05 — Enroll in a course and view enrollments (PB-05)

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-05-01 | API | Eligible student enrolls in an open offering | Exactly one Registration for `(studentId, courseOfferingId)`; visible in own list | FR-05, PD-02 | Blocked: request identifier (`courseId` vs `courseOfferingId`, S3-01) |
| T-05-02 | Integration | Same student enrolls twice in the same offering | Second request rejected with 409; still one Registration | BR-03, PD-03 | Ready (error code: OQ-08) |
| T-05-03 | API | Inactive student enrolls | 409 with a clear message; no Registration created | BR-01, #33 decision | Ready |
| T-05-04 | API | Enrollment one second before the start, exactly at the start, and exactly at the end (Europe/Istanbul) | Before start: rejected; at start: accepted; at end: rejected (start inclusive, end exclusive); nothing created when rejected | BR-02, [#52 PO decision 2026-12-03](https://github.com/mert494/student-information-system/issues/52#issuecomment-7394762239), [2026-12-05](https://github.com/mert494/student-information-system/issues/52#issuecomment-7443389821) | Ready (rejection status: Arda) |
| T-05-05 | API | Active registrations equal the configured capacity, then one more request | 409; nothing created | BR-04, #52 | Ready |
| T-05-06 | API | Prerequisite not met | Not tested in Sprint 3 | BR-05, #52 | Deferred: prerequisites excluded from the Sprint 3 MVP (PO, 2026-12-03) |
| T-05-07 | Integration | Several students request the last seat at the same moment | Active registrations never exceed capacity; exactly one request succeeds, the others get 409 | NFR-DATA-02, #52 | Ready (locking/transaction approach: Arda; test needs real PostgreSQL) |
| T-05-08 | Integration | Same student sends the same request several times at once | At most one Registration | NFR-DATA-02, BR-03 | Ready |
| T-05-09 | API | Student lists registrations | Only their own are returned | FR-05, NFR-SEC-02 | Ready |
| T-05-10 | Integration | A student with a registration becomes Inactive | The registration is not deleted and still counts toward the offering's capacity | BR-04, #52 | Ready |
| T-05-11 | Integration | Change an offering's enrollment start/end in its stored configuration, then enroll inside and outside the new window | The new window is applied with no code change or redeploy (dates are not hardcoded) | BR-02, #52 (2026-12-05) | Ready (which role and operation edits the dates: OQ-01, S3-01) |
| T-05-12 | API | Create or update an offering with capacity 0, negative or non-integer | Rejected; nothing stored | BR-04, #52 (2026-12-05) | Blocked: offering management operation and role (S3-01, OQ-01) |
| T-05-13 | API | Offering with no Instructor assigned when enrollment would open | Enrollment does not open for it; no Registration created | FR-05, #52 (2026-12-05) | Blocked: how the rule is enforced (Arda) |

### FR-06 — Enter or update grades for assigned courses (PB-06)

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-06-01 | API | Assigned instructor saves a valid grade for an enrolled student | Saved; retrievable by an authorized request | FR-06, PD-04 | Blocked: grade scale (OQ-07) |
| T-06-02 | API | Instructor not assigned to the offering | 403; nothing stored | BR-06, NFR-SEC-01 | Ready |
| T-06-03 | Unit + API | Grade out of range | Rejected; nothing stored | FR-06, BR-09 | Blocked: scale and precision (OQ-07) |
| T-06-04 | API | Grade for a student not enrolled in the offering | Rejected; nothing stored | FR-06 | Ready (status code: OQ-08) |
| T-06-05 | Integration | Grade references exactly one Registration | Constraint holds | PD-04 | Ready |

### FR-07 — View own published grades (PB-07)

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-07-01 | API | Student with published grades | Only their own published grades are returned | FR-07, BR-07 | Ready |
| T-07-02 | API | Unpublished grades exist | They are not returned | BR-07 | Blocked: publication trigger (OQ-07) |
| T-07-03 | API | Student requests another student's grades | 403; no data disclosed | NFR-SEC-02 | Ready |
| T-07-04 | UI unit | Successful query with zero results | Shows `No published grades are available.` | FR-07 | Ready |
| T-07-05 | UI unit | Query in progress | Loading state, not the empty message | FR-07, NFR-USE-02 | Ready |
| T-07-06 | UI unit | API failure | Distinct error state, not the empty message | FR-07, NFR-USE-02 | Ready |

### Cross-cutting checks

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-X-01 | Contract | Every implemented response is validated against `api/openapi.yaml` | No mismatch | NFR-MAINT-01 | Blocked: OpenAPI reconciliation (S3-01) |
| T-X-02 | Integration | Any rejected create/update/enrollment/grade request | Database unchanged (row counts and values before = after) | BR-09, NFR-DATA-01 | Ready |
| T-X-03 | Review | Repository and fixtures | No real personal data; no committed secrets or `.env` files | NFR-PRIV-01 | Ready |
| T-X-04 | Integration | Audit records for grade and record changes | As per the approved audit scope | NFR-AUD-01 | Blocked: audit scope (OQ-09) |
| T-X-05 | Integration | Migrations applied to an empty PostgreSQL database, then the app restarts | Schema created once; data kept after restart; a rerun does not fail or duplicate | NFR-DATA-01 | Ready (tool: G1) |
| T-X-06 | Contract | Frontend adapters run against real API responses, not mocks | Each screen maps the real body; a malformed body shows the error state | NFR-MAINT-01, NFR-USE-02 | Blocked: OpenAPI reconciliation (S3-01) |
| T-X-07 | API | DELETE on a Student or Course | Rejected; data unchanged | #52 | Ready (404 or 405: Arda) |

### UI — Course List (PR #70) and shared UI checks

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-UI-01 | UI unit | Course List in loading, empty, error and success states | Each state is distinct; no stale list while loading or failing | NFR-USE-02 | Ready |
| T-UI-02 | Accessibility (automated) | axe-core scan of each state on the built page | 0 violations for WCAG 2.2 A/AA tags | NFR-ACCESS-01 | Ready |
| T-UI-03 | Accessibility (manual) | NVDA + Chrome: switch states and retry | The count, empty message and error are announced once each | NFR-ACCESS-01, NFR-USE-02 | Ready |
| T-UI-04 | Accessibility (manual) | Keyboard only: reach every control, retry, return | Visible focus; focus is never lost to the page body after retry | NFR-ACCESS-01 | Ready |
| T-UI-05 | Accessibility (manual) | 320 CSS px width and 200% zoom | No horizontal scrolling; no clipped or hidden text (WCAG 1.4.10, 1.4.4) | NFR-ACCESS-01 | Ready |
| T-UI-06 | Accessibility (manual) | Text and focus-indicator contrast | Text ≥4.5:1; UI components and focus ≥3:1 | NFR-ACCESS-01 | Ready |
| T-UI-07 | UI integration | Course List fed by the real `GET /courses` adapter | Real fields shown; API errors map to the error state | FR-04 | Blocked: Course fields and lookup (S3-01, OQ-04) |

### End-to-end MVP acceptance

Run through the built UI, real API and PostgreSQL with synthetic accounts (§5). The detailed scripts are in §12.

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| AT-01 | E2E | Each role logs in, then logs out and retries a protected page | Correct landing page per role; after logout, access is denied | FR-01, FR-02 | Blocked: role matrix (OQ-01) |
| AT-02 | E2E | Staff creates a course, which then appears in the Course List | Visible in the list; still there after an app restart | FR-04, #52 | Ready (API contract: S3-01) |
| AT-03 | E2E | Student enrolls in an open offering, then tries again | First attempt listed under own registrations; second gets a clear 409 message | FR-05, BR-03 | Blocked: request identifier (S3-01) |
| AT-04 | E2E | Instructor enters a grade; Student checks before and after publication | Hidden before publication, visible after | FR-06, FR-07 | Blocked: grade scale and publication (OQ-07); P2, deferred together with FR-06/07 if they are cut |
| AT-05 | E2E | Student A edits URLs or IDs to reach Student B's data | Denied; none of B's data shown | NFR-SEC-02 | Ready |
| AT-06 | E2E | Restart the app and database between steps | All created data is still there | NFR-DATA-01, S3-14 | Ready |
| AT-07 | E2E | Staff creates a student, then edits them | Student listed with the entered values; student number cannot be changed | FR-03, #52 | Ready (PATCH product rules 2026-12-05; status codes: Arda) |
| AT-08 | E2E | An Inactive student logs in and tries to enroll | Login succeeds; enrollment shows a clear 409 message; no registration is created | FR-05, BR-01, #33 decision | Ready |

**Matrix summary (Draft 0.5):** 82 cases; 59 Ready, 22 Blocked, 1 Deferred.
- **Draft 0.5 (PO decisions of 2026-12-05 in [#52](https://github.com/mert494/student-information-system/issues/52#issuecomment-7443389821)):**
  - 3 cases moved from Blocked to Ready (PATCH product rules): T-03-05, T-04-04, AT-07.
  - 5 cases added: T-03-09, T-04-09, T-05-11 (Ready); T-05-12, T-05-13 (Blocked).
  - T-04-07 now names the proposed limits and stays Blocked until they are checked against the academic catalog.
- **Draft 0.4 (PO decisions of 2026-12-03 in #52):**
  - 7 cases moved from Blocked to Ready: T-03-01, T-03-02, T-04-01, T-04-02, T-05-04, T-05-07, AT-02.
  - T-05-06 (prerequisites) is Deferred.
  - 8 cases added: T-03-07/08, T-04-05…08, T-05-10, T-X-07. T-04-07 is Blocked.
- **Added from Draft 0.1 to Draft 0.3:** 23 cases.
  - 6 security cases: T-01-09…12 and T-02-05/06;
  - 2 cross-cutting cases: T-X-05/06;
  - 7 UI cases: T-UI-01…07;
  - 8 acceptance cases: AT-01…08 (AT-07/08 added in Draft 0.3).
- **Blocked cases** depend on OQ-01–OQ-09, OQ-12/13 and the S3-01 OpenAPI reconciliation.

## 7. Usability and accessibility (#67)

The detailed protocol will be a separate document. It is outlined here so that the UI work knows what will be checked.

- **Core flows:** Student enrollment (FR-05), Student published grades (FR-07), Instructor grade entry (FR-06), Staff student creation (FR-03).
- **Testers:** ≥5 per core flow, as set by the Product Owner. Records are anonymous.
- **Proposed criteria:** ≥80% task success and enrollment in ≤4 steps. These stay **Proposed** until Nurefşan accepts them.
- **Built-UI accessibility (WCAG 2.2 AA target):**
  - an axe-core scan per screen;
  - manual keyboard-only completion of each flow, with visible focus;
  - every input has a visible label and every error is announced;
  - text contrast;
  - loading, empty, error and unauthorized states shown distinctly (NFR-USE-02).
- **Carry-over from the Sprint 2 static prototype check** ([PR #44 review 6029857255](https://github.com/mert494/student-information-system/pull/44#pullrequestreview-6029857255)):
  - focus-order messages that differ from the screens;
  - the inactive-student message styling;
  - grade-entry header fields.
- No session is run and no participant is contacted until the UI is stable and the protocol is accepted.

## 8. Entry and exit criteria

**Entry (per slice):** for each slice:
- the decision for that slice (G1–G5) is recorded;
- the feature PR is open with unit tests;
- CI is green.

**Exit (release candidate):**
- every Ready case has passed on the release-candidate commit, with its run link;
- Blocked cases are either unblocked and run, or listed with the decision owner;
- unit coverage meets the threshold under the rules in §3;
- blocking defects are fixed and retested, or explicitly dispositioned by the correct owner;
- a non-author has reviewed the test changes (Arda technical, Barış CI).

## 9. Open decisions affecting testing

| Decision | Owner | Cases blocked |
| --- | --- | --- |
| G1: test frameworks, PostgreSQL in CI, coverage metric, E2E and axe tooling | Arda, with Barış | All integration, contract and E2E levels; §3 threshold metric; tool for T-X-05 |
| OQ-01 role/operation matrix | Nurefşan + Arda | T-02-02, T-03-04, T-04-03, T-05-12, AT-01; also which role edits enrollment dates (T-05-11) |
| OQ-02 token expiry, credentials, rate limiting, multi-session | Arda | T-01-05, T-01-06, T-01-08, T-01-12 |
| OQ-03 / OQ-04 student and course fields, uniqueness | Nurefşan | **Decided 2026-12-03** (fields, email, Course Code scope and immutability). Limits **proposed 2026-12-05** (Code 20, Name 150, Credits ≤30 with ≤2 decimals), pending the academic catalog check → T-04-07 |
| OQ-05 / OQ-06 period, prerequisites, concurrency | Nurefşan + Arda | **Product rules decided 2026-12-03.** Prerequisites deferred (T-05-06). 2026-12-05: University Management sets the periods, and dates must be configurable. Still open: the application role that edits them (OQ-01); Arda's locking approach (does not change T-05-07's expected result); how "Instructor assigned before enrollment opens" is enforced (T-05-13) |
| OQ-07 grade scale and publication | Nurefşan + Arda | T-06-01, T-06-03, T-07-02, AT-04 |
| OQ-08 error schema and codes, 403/404 policy | Arda | T-02-06; exact codes in many Ready cases (the status is fixed; the `code` value is not) |
| OQ-09 audit scope | Team | T-X-04 |
| OQ-12 / OQ-13 PATCH policy | Arda + Nurefşan | **Product rules decided 2026-12-05** (immutable keys, omitted fields unchanged, required fields not clearable, no partial update). Still open for Arda: null vs omitted, unknown fields, status codes; no case is Blocked on it any more |
| S3-01 OpenAPI reconciliation (`courseOfferingId`, Course and CourseOffering fields, Term structure) | Arda | T-05-01, T-05-12, T-X-01, T-X-06, T-UI-07, AT-03; request schemas in T-03-01, T-04-01, T-04-08 |

## 10. Boundaries

- This is a design document. No SIS feature test has been written or run, and no feature result is claimed.
- The only results quoted are the scaffold checks in §3 and §11, each with its revision.
- It does not approve any NFR target or decide any open question.
- The tool choices in §2 and §11 are proposals for G1.

## 11. UI accessibility test plan

This applies to every built screen. The Course List (PR #70) is the first one.

**Automated (axe-core)**
- **Unit-level scan:** axe-core on each rendered state in the unit tests. jsdom cannot compute contrast, so this scan reports `color-contrast` as incomplete, not passed.
- **Built-page scan:** axe-core on the built page in a real browser, which also covers contrast.
- The tool and its CI placement are G1 proposals.
- **Local check, 2026-11-29 (not CI, not a browser):**
  - Setup: PR #70 at `cf97468`, axe-core 4.10.3 under jsdom, tags WCAG 2.0/2.1/2.2 A/AA plus best practice.
  - Result: 0 violations in all four Course List states and on the preview page. Contrast was not checked by axe.

**Manual**

| Check | How | Pass condition |
| --- | --- | --- |
| Screen reader | NVDA (latest) + Chrome on Windows; VoiceOver + Safari if available | Headings, list size and states are announced; a state change is announced without moving focus |
| Keyboard | Tab, Shift+Tab, Enter and Space only | Logical order; visible focus; no trap; focus is kept or moved deliberately after actions |
| Responsive / zoom | 320, 768 and 1280 CSS px; browser zoom 200% and 400% | No horizontal scrolling at 320 px; text not clipped |
| Error states | Loading, empty, error, unauthorized (when built), validation errors | Distinct text; an error is announced and explains what to do; no raw server message |
| Contrast | Computed from the CSS or measured in the browser | Text ≥4.5:1 (large text ≥3:1); components and focus ≥3:1 |

**Recording**
- Each result records the UI commit SHA, browser, screen reader and versions, the screen and state, the result, and a screenshot or note.
- A defect goes to Azra with a WCAG reference and is rechecked on the fixed SHA.

## 12. Tests after PostgreSQL and real API integration

**When PostgreSQL arrives (S3-04/#55, with G1):**
- **Run first:**
  - T-X-05 (migrations and restart);
  - the constraint cases T-03-03, T-04-02, T-05-02 and T-06-05;
  - the no-change-on-rejection case T-X-02.
- **Then the concurrency cases** T-05-07 and T-05-08. These need a real database, not a mock.
- **Reporting:** integration results are a separate CI report (CI-INT in §4), never counted as unit coverage.

**When each API slice is real:**
- the API and security cases for that FR (T-01…T-07);
- the contract checks T-X-01 and T-X-06;
- the UI integration case for that screen (for example T-UI-07).

**First end-to-end MVP run (AT-01…AT-06):**
- **Preconditions:**
  - all slices in the flow are merged to `develop`;
  - the demo environment starts from the documented commands (S3-14);
  - the synthetic seed is loaded;
  - CI is green on that SHA.
- **Each script states:** start state, account, steps, expected screen and data, and the database check after the step.
- **Results:**
  - recorded per release-candidate SHA, with screenshots;
  - a failed step is a defect with a reproduction;
  - Blocked cases are listed with their owner rather than skipped silently.

## 13. Change history

**Draft 0.5 (2026-12-06):**
- Applies the Product Owner clarifications of 2026-12-05 ([#52](https://github.com/mert494/student-information-system/issues/52#issuecomment-7443389821)).
- Student and Course PATCH product rules: T-03-05, T-04-04 and AT-07 are now Ready. Null vs omitted, unknown fields and status codes stay with Arda.
- Course limits: T-04-07 names the proposed values and stays Blocked until the academic catalog check.
- New cases:
  - T-03-09: academic history is kept after deactivation;
  - T-04-09: Department is required and must exist;
  - T-05-11: enrollment dates are configurable, not hardcoded;
  - T-05-12: offering capacity must be a positive integer (Blocked);
  - T-05-13: an Instructor must be assigned before enrollment opens (Blocked).
- Enrollment period: University Management sets it; the application role stays with OQ-01 (§9).
- New §17 maps the P1 MVP acceptance criteria to test cases.
- §4 records Mert's local negative evidence at `11d6291` and which rows still apply at `27befc7`.
- The role matrix, error schema and API contract stay Blocked until Arda confirms them.

**Draft 0.4 (2026-12-04):**
- Applies the Product Owner decisions of 2026-12-03 ([#52](https://github.com/mert494/student-information-system/issues/52#issuecomment-7394762239)) and Nurefşan's review request on PR #68.
- Adds the **Deferred** status.
- Student fields and email rules: T-03-01/02 are now Ready; T-03-07/08 are added.
- Course fields: Course Code is unique across the whole catalog, including inactive courses, and cannot be changed. T-04-01/02 are now Ready; T-04-05…08 are added. Maximum lengths and credit precision stay Blocked (T-04-07).
- Enrollment period: start inclusive, end exclusive, Europe/Istanbul as proposed (T-05-04).
- Capacity and concurrency rule (T-05-05, T-05-07). New case T-05-10: an existing registration of a student who becomes Inactive still counts.
- Prerequisites are Deferred (T-05-06).
- DELETE: data must stay unchanged; the exact status is Arda's decision (T-X-07).
- §15.2 step 4 is updated, and §15.4 adds a concurrent-registration scenario.
- The role matrix, error schema, API contract and PATCH policy stay Blocked until Arda confirms them.

**Draft 0.3 (2026-12-02):**
- §2 adds the HTTP contract (MockMvc) level from PR #71.
- AT-04 is marked P2. AT-07 (staff creates a student) and AT-08 (inactive student) are added.
- New §14 gives the P1 test priority order, based on the Product Owner's MVP scope proposal of 2026-11-29.
- New §15 gives detailed scripts for duplicate enrollment, inactive students and record-level authorization.
- New §16 gives the P1 end-to-end acceptance run.
- No Blocked case was moved to Ready. The Product Owner's 29 November rules are still proposals awaiting Arda's review (#52).

**Draft 0.2 (2026-11-29):**
- §2 now names the PR #69 candidate tools and versions (JUnit Jupiter 6.1.3 through `spring-boot-starter-test`, not JUnit 5) and adds an E2E level.
- §3 now gives the line-gate metric, measured scaffold figures, the entry-point rule and the preview-code rule.
- §4 now uses Barış's N1–N7 plan from #54, separates local from hosted evidence, and moves the PostgreSQL exercise to CI-INT.
- Six security cases were added: T-01-09…12 and T-02-05/06.
- Seven UI cases (T-UI) and six acceptance cases (AT) were added.
- New sections: §11 accessibility plan, §12 post-integration tests.

## 14. P1 test priority

**Source:** the Product Owner's [MVP scope proposal of 2026-11-29](https://github.com/mert494/student-information-system/issues/52#issuecomment-7259777231). P1 is FR-01–FR-05; FR-06/07 are P2 and are delivered or deferred together. The order below is a QA proposal. It decides no product rule.

Tests are written in this order as each slice arrives. A slice is not reported as done until its **Critical** cases pass on its PR head.

| Order | Area | Critical (must pass for the slice) | High (before the release candidate) |
| --- | --- | --- | --- |
| 1 | Authentication (FR-01) | T-01-01, T-01-02, T-01-03, T-01-04, T-01-09, T-01-10 | T-01-05, T-01-06, T-01-07, T-01-11 |
| 2 | Authorization (FR-02) | T-02-01, T-02-03, T-02-04, T-02-05 | T-02-02 (once OQ-01 is decided), T-02-06 |
| 3 | Student (FR-03) | T-03-02, T-03-03, T-03-04, T-03-05, T-03-07 | T-03-01, T-03-06, T-03-08, T-03-09 |
| 4 | Course (FR-04) | T-04-02, T-04-03, T-04-04, T-04-05, T-04-06 | T-04-01, T-04-07, T-04-08, T-04-09, T-UI-01…07 |
| 5 | Enrollment (FR-05) | T-05-02, T-05-03, T-05-05, T-05-07, T-05-08, T-05-09 | T-05-01, T-05-04, T-05-10, T-05-11, T-05-12, T-05-13 (T-05-06 Deferred) |
| — | Cross-cutting | T-X-02, T-X-03, T-X-05, T-X-07 | T-X-01, T-X-06 |

**Why this order:**
- Authentication and authorization come first because every other API test needs a token and a role.
- In each area, the Critical cases are the ones where a defect would leak data or corrupt records: wrong user identity, cross-student access, duplicate rows and rejected requests that still write.
- Usability and accessibility (#67) follow the same slices, using the protocol in `Sprint3_Usability_Accessibility_Protocol.md`.

## 15. Detailed scenarios: duplicate enrollment, inactive student, record-level authorization

Every scenario uses the synthetic accounts in §5 and records the API status, the response body and a database check.

### 15.1 Duplicate enrollment (BR-03, PD-03; T-05-02, T-05-08)

| Step | Action | Expected |
| --- | --- | --- |
| 0 | Seed: Active Student A; offering O1 open with ≥2 free seats; no registration for (A, O1) | `count(registrations where student=A and offering=O1) = 0` |
| 1 | A enrolls in O1 | 201 (or the agreed success code); count = 1 |
| 2 | A enrolls in O1 again | 409; count still 1; seat count unchanged |
| 3 | A sends the same request 10 times in parallel (fresh seed) | Exactly one success, the rest 409; count = 1 |
| 4 | Insert a duplicate (A, O1) directly in SQL | The unique constraint rejects it (the database, not only the service, enforces the rule) |
| 5 | UI: the student tries to enroll twice | A clear "already enrolled" message, not a generic error (NFR-USE-02) |

### 15.2 Inactive student (BR-01, #33 decision; T-01-07, T-05-03, AT-08)

| Step | Action | Expected |
| --- | --- | --- |
| 0 | Seed: Student I with status Inactive; offering O1 open with free seats | — |
| 1 | I logs in | Login succeeds (not blocked) |
| 2 | I enrolls in O1 | 409 with a clear message; no registration row; seat count unchanged |
| 3 | Staff sets I to Active; I enrolls in O1 | Success; count = 1 |
| 4 | Staff sets I to Inactive again; I lists own registrations; check O1's active count | The registration is **not** deleted and still counts toward O1's capacity, unless it is formally cancelled or withdrawn (PO, 2026-12-03; T-05-10) |
| 5 | A non-staff role tries to change I's status | 403; status unchanged (also needs OQ-01) |

### 15.3 Record-level authorization (NFR-SEC-02, BR-07; T-02-03, T-02-06, T-05-09, AT-05)

| Step | Action | Expected |
| --- | --- | --- |
| 0 | Seed: Students A and B, each with one registration | — |
| 1 | A lists own registrations | Only A's registration |
| 2 | A requests B's student record, registrations and grades by ID | 403 (or the agreed 403/404 outcome, OQ-08); none of B's data in the body |
| 3 | A sends a request with B's `studentId` in the body or query (for example, enroll B) | Rejected; nothing created for B |
| 4 | A changes the ID in the browser URL | The UI shows the not-allowed state; the network response has no B data |
| 5 | Repeat steps 2–3 as an Instructor not assigned to B's offering | Denied |
| 6 | Repeat with no token and with a revoked token | 401 (not 403) |

### 15.4 Concurrent registration for the last seat (BR-04, NFR-DATA-02; T-05-07, T-05-08)

Needs a real PostgreSQL database; a mocked repository cannot show a race.

| Step | Action | Expected |
| --- | --- | --- |
| 0 | Seed: offering O2 with capacity 3 and 2 active registrations; 10 Active students S1…S10 not enrolled | Active count = 2 |
| 1 | S1…S10 send enrollment requests for O2 at the same moment (parallel threads, released together) | Exactly 1 success; 9 get 409 |
| 2 | Count active registrations for O2 | Exactly 3, never more |
| 3 | Repeat step 1 twenty times on a fresh seed | The same result every time (a flaky pass is a fail) |
| 4 | With O2 full, one existing registered student is set to Inactive; another student enrolls | Still rejected with 409; the Inactive student's registration still counts (T-05-10) |
| 5 | Check the logs and the database for partial rows | No orphan or half-written Registration |

## 16. P1 MVP end-to-end acceptance run

This follows the Product Owner's proposed first flow (#52, §6): login → role check → staff maintains records → an eligible student enrolls → the system checks eligibility, period, capacity and duplicates.

**Preconditions:**
- the P1 slices are merged to `develop`;
- the demo environment starts from the documented commands (S3-14);
- the synthetic seed is loaded;
- CI is green on that SHA.

| # | Step | Account | Expected result | Case |
| --- | --- | --- | --- | --- |
| 1 | Log in as each role, then log out and reuse the old session | All roles | Correct landing page per role; the old session is rejected | AT-01 |
| 2 | Staff creates a student, then edits them | Staff | Listed with the entered values; student number not editable | AT-07 |
| 3 | Staff creates a course | Staff | Listed in the Course List | AT-02 |
| 4 | Student enrolls in an open offering, then tries again | Active Student A | Enrolled once; the second attempt gets 409 with a clear message | AT-03 |
| 5 | Inactive student logs in and tries to enroll | Inactive Student I | Login works; enrollment rejected with 409; nothing created | AT-08 |
| 6 | Student A tries to reach Student B's data | Student A | Denied | AT-05 |
| 7 | Restart the app and the database, then check steps 2–4 | Staff, Student A | All data is still there | AT-06 |

**Recording:**
- per step: pass/fail, a screenshot and the database check;
- one run record per release-candidate SHA;
- Blocked steps are listed with their owner, not skipped.

**P2:** AT-04 (grades) is added to this run only if FR-06/07 are in scope. The Product Owner recommends delivering FR-06 and FR-07 together or deferring them together, after P1 integration (#52, 2026-12-05).

## 17. P1 MVP acceptance criteria traceability

**Source:** the Product Owner's [P1 acceptance criteria of 2026-12-05](https://github.com/mert494/student-information-system/issues/52#issuecomment-7443389821) (§6 there). Each criterion is accepted only when every listed case passes on the release-candidate SHA. A Blocked case keeps its criterion open, with the owner named in §9.

| FR | Acceptance criterion | Cases | Blocked parts |
| --- | --- | --- | --- |
| FR-01 | Log in with valid credentials and log out | T-01-01, T-01-04, AT-01 | AT-01 (OQ-01) |
| FR-01 | Invalid credentials are rejected | T-01-02, T-01-03, T-01-09 | — |
| FR-01 | Protected operations require a valid session | T-02-01, T-01-04, T-01-05, T-01-10 | T-01-05 (OQ-02) |
| FR-02 | Backend authorization is enforced | T-02-02, T-02-04, T-02-05 | T-02-02 (OQ-01) |
| FR-02 | No access to operations or records outside one's permissions | T-02-03, T-02-06, T-05-09, AT-05 | T-02-06 (OQ-08) |
| FR-02 | Unauthorized requests do not modify data | T-03-04, T-04-03, T-X-02 | T-03-04, T-04-03 (OQ-01) |
| FR-03 | Authorized staff create, view and update Students | T-03-01, T-03-05, T-03-08, AT-07 | — |
| FR-03 | Required fields and uniqueness are enforced | T-03-02, T-03-03, T-03-07 | — |
| FR-03 | Student Number cannot be changed | T-03-05, AT-07 | — |
| FR-03 | Inactive Students cannot enroll | T-05-03, AT-08 | — |
| FR-03 | Academic history is kept after deactivation | T-03-09, T-05-10 | — |
| FR-04 | Authorized staff create, view and update Courses | T-04-01, T-04-04, AT-02 | — |
| FR-04 | Required fields and validation rules are enforced | T-04-06, T-04-07, T-04-09 | T-04-07 (limits proposed) |
| FR-04 | Course Code is unique and immutable | T-04-02, T-04-05 | — |
| FR-04 | Inactive Courses are unavailable for new enrollment | T-04-08 | — |
| FR-05 | Active Students enroll in open CourseOfferings | T-05-01, AT-03 | T-05-01, AT-03 (S3-01) |
| FR-05 | Enrollment period and capacity are enforced | T-05-04, T-05-05, T-05-11, T-05-12, T-05-13 | T-05-12 (S3-01, OQ-01), T-05-13 (Arda) |
| FR-05 | Duplicate enrollment is rejected | T-05-02, T-05-08 | — |
| FR-05 | Inactive Students cannot enroll | T-05-03, AT-08 | — |
| FR-05 | Rejected requests create no Registration | T-X-02, T-05-03, T-05-05 | — |
| FR-05 | Concurrent requests cannot exceed capacity | T-05-07 | — |
| FR-05 | Students view their own registrations | T-05-09 | — |

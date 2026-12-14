# Sprint 3 Test Strategy and Test Matrix

**Version:** Draft 0.8, 2026-12-14 (status line updated to the final decisions on `596221b`; matrix content unchanged from Draft 0.7, 2026-12-11). Changes are listed in §13.
**Owner (suggested):** Ahmet (`ahmetserdar41`), QA / Testing; assignment pending Mert's confirmation
**Related Issues:** [#64](https://github.com/mert494/student-information-system/issues/64) (S3-13), [#67](https://github.com/mert494/student-information-system/issues/67) (S3-16); depends on [#52](https://github.com/mert494/student-information-system/issues/52) (S3-01), [#53](https://github.com/mert494/student-information-system/issues/53) (S3-02), [#54](https://github.com/mert494/student-information-system/issues/54) (S3-03)
**Status:** Draft, kept on purpose.
- **What is decided:** the P1 scope this matrix plans was accepted on `596221b` by QA ([final P1 ACCEPT](https://github.com/mert494/student-information-system/pull/75#issuecomment-7682181070)), Arda ([architecture/API-contract APPROVED](https://github.com/mert494/student-information-system/pull/75#pullrequestreview-6333512902)) and Nurefşan ([PO acceptance APPROVED](https://github.com/mert494/student-information-system/pull/75#pullrequestreview-6334365264)), all on 2026-12-14. The decisions the cases rely on are listed in §6.
- **Why it stays Draft:** those approvals accept the MVP at that SHA, not this document as a whole. This document has no separate approval yet (its review path is PR #68). It also still holds 7 Blocked and 14 Deferred cases (grades, advisor approval, prerequisites, cancellation and open technical decisions) that are planned for a later release, and the #54 hosted negative CI runs (§4) are still pending.
- Expected results that depend on an open decision stay **Blocked** and are not guessed.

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
| Integration (database) | Constraints, transactions and rollback on a real PostgreSQL | Maven Failsafe `postgres-it` profile against PostgreSQL 18.7; in CI a GitHub Actions service container (AD-CI-01, decided 2026-12-10; workflow not yet implemented) | No; reported separately |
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
| CI-INT | An integration test fails, is missing or is skipped against the PostgreSQL service container | The integration job is red and the aggregate `CI result` is red; Surefire/Failsafe reports and logs uploaded even on failure, kept 30 days (AD-CI-01) | Not possible yet: the AD-CI-01 workflow is not implemented; PR #73 ITs are local only |

Mert's LOCAL table is on [#54](https://github.com/mert494/student-information-system/issues/54#issuecomment-7443976943); the QA evaluation is [here](https://github.com/mert494/student-information-system/issues/54#issuecomment-7449134375). It is local evidence at `11d6291`, so it does not close any hosted row.

For every run, record:
- the run URL and head SHA;
- the failing job and step;
- the artifact name and digest;
- the expected and actual result.

## 5. Test environment and data

- **Synthetic data only (NFR-PRIV-01):** accounts for the three roles of AD-AUTH-04: ADMIN; INSTRUCTOR assigned to offering O1 and INSTRUCTOR assigned to O2; STUDENT A and STUDENT B. Plus: an Active Account linked to an **Inactive Student**; an **Inactive Account**; an INSTRUCTOR Account with **no linked instructor row**; one active and one inactive Course; offerings that are open, full, not yet open, closed and inactive.
- **Fixtures** come from the S3-04 demo seed (#55). Test-only passwords are never real passwords and are never committed as real secrets.
- **Token states for security tests:** none, valid, expired, forged signature, and revoked after logout.
- **Every result records** the commit SHA, tool versions and the CI run link.

## 6. Test matrix

Status values:
- **Ready**: the expected result is fixed by an approved requirement.
- **Blocked**: the result depends on an open decision, named in the last column.
- **Deferred**: excluded from the Sprint 3 (14 December) MVP by a Product Owner decision. Not run and not counted as failed. Since Draft 0.6 this includes the P2 grade features FR-06/07 ([PO scope 2026-12-09](https://github.com/mert494/student-information-system/issues/52#issuecomment-7567706511)); their cases stay in the matrix for a later release.

A product rule fixes the expected behaviour. Where only a technical detail is still open (exact error `code`, request schema, response status chosen by Arda), the case is Ready and the open detail is named in brackets. Technical decisions (role matrix, error schema, API contract) stay Blocked until Arda confirms them; a Product Owner decision is not treated as technical approval.

IDs are stable; new cases are added, never renumbered.

**Decision references used in the matrix (all on #52).** These are recorded decisions, not implementations. No HTTP endpoint for them exists yet (§18).

| Short name | Decision | Owner, date |
| --- | --- | --- |
| PO-12-08 | [Student, Course, CourseOffering, Enrollment and PATCH rules](https://github.com/mert494/student-information-system/issues/52#issuecomment-7531655385) | Nurefşan, 2026-12-08 |
| PO-SCOPE | [14 December MVP scope; advisor approval and prerequisites deferred](https://github.com/mert494/student-information-system/issues/52#issuecomment-7567706511) | Nurefşan, 2026-12-09 |
| PO-AUTH-03 | [Role- and record-based authorization (approval of AD-AUTH-03)](https://github.com/mert494/student-information-system/issues/52#issuecomment-7600668315) | Nurefşan, 2026-12-10 |
| AD-STU | [Student persistence S1–S4](https://github.com/mert494/student-information-system/issues/52#issuecomment-7568339459) | Arda, 2026-12-10 |
| AD-COURSE-01 | [Course and Department model](https://github.com/mert494/student-information-system/issues/52#issuecomment-7592583203), [technical completions](https://github.com/mert494/student-information-system/issues/52#issuecomment-7594594231) | Arda, 2026-12-10 |
| AD-API-01 | [DTO, PATCH, error contract, JWT and deny-by-default](https://github.com/mert494/student-information-system/issues/52#issuecomment-7596742802) | Arda, 2026-12-10 |
| AD-ENROLL-01 | [CourseOffering/Enrollment model and transaction](https://github.com/mert494/student-information-system/issues/52#issuecomment-7596746442) | Arda, 2026-12-10 |
| AD-TERM-01 | [Term and Instructor reference records](https://github.com/mert494/student-information-system/issues/52#issuecomment-7598263789) | Arda, 2026-12-10 |
| AD-AUTH-02 | [Account, Session and JWT model](https://github.com/mert494/student-information-system/issues/52#issuecomment-7598267150) | Arda, 2026-12-10 |
| AD-AUTH-04 | [One role per Account](https://github.com/mert494/student-information-system/issues/52#issuecomment-7599912237) | Arda, 2026-12-10 |
| AD-AUTH-05 | [Instructor–Account link](https://github.com/mert494/student-information-system/issues/52#issuecomment-7599916111) | Arda, 2026-12-10 |
| AD-AUTH-06 | [Login/logout HTTP JSON contract](https://github.com/mert494/student-information-system/issues/52#issuecomment-7599943977) | Arda, 2026-12-10 |
| AD-CI-01 | [D5: PostgreSQL service container in CI](https://github.com/mert494/student-information-system/issues/52#issuecomment-7601530763) | Arda, 2026-12-10 |
| PO-DEMO | [MVP acceptance criteria, CO-01…CO-12 and demo plan](https://github.com/mert494/student-information-system/issues/52#issuecomment-7603300118) | Nurefşan, 2026-12-10 |
| AD-RUNTIME-01/02 | [Bootstrap, provisioning, lookup, TIMESTAMPTZ](https://github.com/mert494/student-information-system/issues/52#issuecomment-7622780133), [contract reconciliation](https://github.com/mert494/student-information-system/issues/52#issuecomment-7622820052) | Arda, 2026-12-11 |
| PO-CANCEL | [Enrollment cancellation deferred to the next release](https://github.com/mert494/student-information-system/issues/52#issuecomment-7623534204) | Nurefşan, 2026-12-11 |
| AD-RUNTIME-03 | [Implementation authorized; final route/DTO approval pending](https://github.com/mert494/student-information-system/issues/52#issuecomment-7623557376) | Arda, 2026-12-11 |

### FR-01 — Authenticate user (PB-01)

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-01-01 | API | `POST /api/v1/auth/login` with valid credentials | 200; body has `accessToken`, `tokenType: "Bearer"`, `expiresIn: 900` and `account {id, role}`; the JWT carries `sid`; no password or hash in the body | FR-01, AD-AUTH-06, AD-AUTH-02 | Ready |
| T-01-02 | API | Wrong password for an existing account | 401 with the generic error body (`code`, `message`, `details`, `requestId`) | FR-01, AD-AUTH-06, AD-API-01 | Ready (exact `code` value: Arda) |
| T-01-03 | API | Unknown account, wrong password and **inactive Account**, side by side | Same 401 status, same `code`, same `message`; nothing reveals which case it was | NFR-SEC-03, AD-AUTH-06 | Ready (exact `code` value: Arda) |
| T-01-04 | API | `POST /api/v1/auth/logout` with a valid token, then a protected call with the same token | Logout 204 with no body; the session gets `revoked_at`; the next protected call is 401 | PD-01, NFR-SEC-01, AD-AUTH-06 | Ready |
| T-01-05 | API | Token older than 15 minutes; token with a forged signature | 401 for both (access token lifetime 900 s; no refresh token in the MVP) | NFR-SEC-01, AD-AUTH-02 | Ready |
| T-01-06 | Unit + Integration | Password storage | Only an Argon2id hash is stored in `account.password_hash`; the password is never logged or returned | NFR-SEC-04, AD-AUTH-02 | Ready (Argon2id cost parameters: Arda) |
| T-01-07 | API | Active Account linked to an **Inactive Student** logs in | Login succeeds (Inactive Student is not an inactive Account); enrollment is still refused (T-05-03) | #33 decision, AD-API-01, PO-12-08 | Ready |
| T-01-08 | API | Repeated failed logins | Attempts are limited | NFR-SEC-06 | Blocked: lockout/rate limit not decided (AD-API-01 lists password security parameters as open) |
| T-01-09 | API | Token with `alg: none`, or signed with a different key | 401; never treated as a valid user | NFR-SEC-01 | Ready |
| T-01-10 | API | Validly signed token without a `sid`, or with an unknown `sid` | 401 | PD-01, NFR-SEC-01 | Ready |
| T-01-11 | API | Failed login and other error responses | No stack trace, SQL text, password or token echoed in the body or logs | NFR-SEC-03, NFR-PRIV-01 | Ready |
| T-01-12 | API | Same user with two sessions; one logs out | Only the session in that token's `sid` is revoked; the other follows the approved policy | PD-01, AD-AUTH-02 | Blocked: multi-session policy not decided |
| T-01-13 | API | Logout without a token, with a malformed token, and a second logout with an already revoked token | 401 each time; no session changes | AD-AUTH-06 | Ready |
| T-01-14 | Integration | Start the backend with the JWT signing key missing, empty or too short | The application refuses to start; the key never appears in logs | AD-AUTH-02 | Ready (minimum key length: Arda) |
| T-01-16 | Integration | First ADMIN bootstrap through the operator CLI on an empty database; a second and a concurrent attempt | First creates exactly one ADMIN (Argon2id hash); later attempts exit non-zero and change nothing; no HTTP endpoint for it; password not echoed or logged | AD-RUNTIME-01 | Ready |
| T-01-15 | Review + Integration | Repository, configuration and logs | No signing key, real password or token is committed or logged; the key comes from the environment | AD-AUTH-02, NFR-PRIV-01 | Ready |

### FR-02 — Enforce role and record authorization (PB-02)

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-02-01 | API | Each of the 11 protected operations without a token | 401 | FR-02, NFR-SEC-01 | Ready |
| T-02-02 | API | Each protected operation for each role (ADMIN, INSTRUCTOR, STUDENT) | Allowed or 403 exactly as PO-AUTH-03 says: Student/Course/CourseOffering create and update ADMIN only; Enrollment create STUDENT (self) and ADMIN (on behalf); INSTRUCTOR cannot enroll | FR-02, BR-08, PO-AUTH-03, AD-AUTH-04 | Ready (endpoint list: S3-01) |
| T-02-03 | API | Student A requests Student B's registrations, grades or record directly through the API | 403; no data of B in the body | NFR-SEC-02, BR-07 | Ready |
| T-02-04 | API | 401 and 403 cases side by side | 401 and 403 are distinct outcomes | FR-02 | Ready |
| T-02-05 | API | Role claim edited in the token (Student → Staff) without re-signing | 401; no Staff operation runs | NFR-SEC-01 | Ready |
| T-02-06 | API | Student requests a non-existent ID and another student's existing ID | Same outcome, so record existence is not revealed | NFR-SEC-02 | Blocked: 403 vs 404 for records outside one's scope (AD-API-01 defines both codes, not this choice) |
| T-02-07 | API | Instructor A requests Instructor B's CourseOffering, its enrollments, or (P2) its grades | 403; none of B's data in the body | PO-AUTH-03, AD-AUTH-05 | Ready |
| T-02-08 | API | Account with role INSTRUCTOR but no linked `instructor` row; and an Instructor whose Account is deactivated | Instructor operations denied (403, or 401 for the inactive Account); nothing returned | AD-AUTH-05, AD-AUTH-02 | Ready |
| T-02-09 | API | Gain ADMIN: send `role: "ADMIN"` in a login, profile or PATCH body; edit the role claim in a token; call an admin operation as STUDENT and INSTRUCTOR | Role never changes; edited token 401; admin operations 403; unknown `role` field rejected with 400 | AD-AUTH-04, AD-API-01, PO-AUTH-03 | Ready |
| T-02-10 | Integration | Insert an Account with a role other than ADMIN/INSTRUCTOR/STUDENT, or two roles | Rejected by the `CHECK` constraint; one role per Account | AD-AUTH-04 | Ready |
| T-02-12 | API | `GET /api/v1/departments`, `/academic-terms`, `/instructors`, `/course-offerings` without a token, as STUDENT and as ADMIN | 401 without a token; STUDENT sees only offerings open to them and no admin listing; instructor lookup has no account or personal data beyond the need | AD-RUNTIME-01/02 | Ready (exact fields: Arda) |
| T-02-11 | API | Authenticated user calls an operation that is not granted to any role (deny by default), for example an undocumented path or method | Never 200; no data changed | AD-API-01, PO-AUTH-03 | Ready (401/403/404/405 choice: Arda) |

### FR-03 — Create, list and update student records (PB-03)

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-03-01 | API | Staff creates a valid student: Student Number, First Name, Last Name (stored separately), Email, Status | Created; appears in the list with the same values | FR-03, [#52 PO decision 2026-12-03](https://github.com/mert494/student-information-system/issues/52#issuecomment-7394762239) | Ready (request schema and field lengths: S3-01) |
| T-03-02 | Unit + API | Missing or blank Student Number, First Name, Last Name or Email; Email not in a valid format; Status other than ACTIVE/INACTIVE | 400; nothing stored | FR-03, BR-09, NFR-DATA-01, PO-12-08, AD-STU | Ready (exact email pattern and `code`: Arda) |
| T-03-03 | Integration | Duplicate Student Number | 409; rejected by validation and by `UNIQUE(student_number)`; nothing stored | FR-03, NFR-DATA-01, AD-STU | Ready |
| T-03-04 | API | INSTRUCTOR or STUDENT creates or updates a student | 403; nothing stored | FR-03, BR-08, PO-AUTH-03 | Ready |
| T-03-05 | API | PATCH with an omitted field, a required field set to null or blank, a changed Student Number, an unknown field, and one invalid field among valid ones | Omitted fields unchanged; null/blank required field 400; Student Number change rejected; unknown field 400; an invalid update changes nothing (atomic) | FR-03, PO-12-08, AD-API-01 | Ready (status for the immutable-field attempt, 400 or 409: Arda) |
| T-03-06 | API | PATCH of a non-existent student | 404 | FR-03, OpenAPI `updateStudent` | Ready |
| T-03-07 | Integration | Create or update a student with an email already used by another student, including a case variant (`Ali@x.tr` vs `ali@x.tr`) | 409; nothing stored (`UNIQUE(email_normalized)`) | FR-03, PO-12-08, AD-STU | Ready |
| T-03-08 | API | Staff changes a student's email to a new unique valid value | Saved; the new value is returned in the list | FR-03, #52 | Ready (PATCH shape: OQ-12) |
| T-03-09 | Integration | Staff sets a student with registrations to Inactive | The student record and its registrations (and grades, if any) are kept and still readable by authorized users | FR-03, #52 (P1 acceptance, 2026-12-05) | Ready (PATCH shape: OQ-12) |
| T-03-10 | Unit + Integration | Email with surrounding spaces, mixed case, and composed vs decomposed Unicode (`ü` vs `u` + combining diaeresis) | Stored trimmed and NFC-normalized; `email_normalized` is lowercase (`Locale.ROOT`); variants of the same address are duplicates (409) | PO-12-08, AD-STU S3 | Ready |
| T-03-11 | Unit + Integration | Student Number with surrounding spaces, and two numbers that differ only in letter case | Trimmed and NFC-normalized; case is **not** folded, so the two numbers are different students | AD-STU S3 | Ready |
| T-03-12 | Integration | Two parallel creates with the same Student Number or the same normalized email | Exactly one succeeds; the other 409; one row | AD-STU S3, NFR-DATA-02 | Ready |

### FR-04 — Create and update course records (PB-04)

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-04-01 | API | ADMIN creates a valid course: Course Code, Course Name, Local Credit, ECTS Credit, Department, Status | 201; appears in the course list with the same values; Local and ECTS credits are separate fields | FR-04, PO-12-08, AD-COURSE-01, AD-API-01 | Ready (DTO field names: S3-01) |
| T-04-02 | Integration | Duplicate Course Code anywhere in the catalog, including an inactive course and a case/space variant (`SENG321` vs ` seng321 `) | 409; nothing stored (`course_code_normalized` unique) | FR-04, NFR-DATA-01, PO-12-08, AD-COURSE-01 | Ready |
| T-04-03 | API | INSTRUCTOR or STUDENT creates or changes a course | 403; nothing stored | FR-04, BR-08, PO-AUTH-03 | Ready |
| T-04-04 | API | PATCH with an omitted field, a required field set to null, an unknown field and one invalid field among valid ones | Omitted fields unchanged; null required field 400; unknown field 400; an invalid update changes nothing (atomic) | FR-04, PO-12-08, AD-API-01 | Ready |
| T-04-05 | API | Attempt to change the Course Code after creation | Rejected; Course Code unchanged | FR-04, PO-12-08, AD-API-01 | Ready (400 or 409: Arda) |
| T-04-06 | Unit + API | Local Credit or ECTS Credit zero, negative, non-numeric or missing; another required field missing | 400; nothing stored | FR-04, PO-12-08, AD-COURSE-01 | Ready |
| T-04-07 | Integration | Long Course Code/Name (for example 200 characters) and fractional credits (for example 2.505) taken from catalog-like data | Stored and returned without truncation or rounding: no arbitrary length, precision or scale limit (`TEXT`, `NUMERIC`, `BigDecimal`) | FR-04, PO-12-08, AD-COURSE-01 | Ready |
| T-04-08 | API | A course is deactivated | Its offerings no longer appear as available for new enrollment; existing registrations stay readable | FR-04, FR-05, #52 | Ready (offering lookup: S3-01) |
| T-04-09 | Unit + API | Department missing, or `department_id` that does not exist | Rejected; nothing stored (FK to `department(id)`) | FR-04, PO-12-08, AD-COURSE-01 | Ready (400 vs 404/409: Arda) |
| T-04-10 | Integration | Course is deactivated | Row and history kept; no new CourseOffering can be created for it (T-OF-04); existing offerings and enrollments stay readable | PO-12-08, AD-COURSE-01 | Ready |

### CourseOffering — basic management (P1 since 2026-12-09)

PO-SCOPE adds basic CourseOffering management to the 14 December MVP: creation, instructor assignment, capacity and enrollment dates. Term and Instructor reference records are provided by an admin (AD-TERM-01).

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-OF-01 | API | ADMIN creates an offering with Course, Term, Instructor, Capacity, Enrollment Start, Enrollment End and Status | 201; returned with the same values; the IDs reference existing rows | PO-SCOPE, PO-12-08, AD-ENROLL-01 | Ready (DTO field names: S3-01) |
| T-OF-02 | API | INSTRUCTOR or STUDENT creates or updates an offering | 403; nothing stored | PO-AUTH-03 | Ready |
| T-OF-03 | API + Integration | `course_id`, `term_id` or `instructor_id` that does not exist | Rejected; nothing stored (foreign keys) | AD-ENROLL-01, AD-TERM-01 | Ready (400 vs 404/409: Arda) |
| T-OF-04 | API | Offering for an Inactive course | Rejected; nothing stored | PO-12-08 | Ready (409 expected: Arda) |
| T-OF-05 | Unit + API | Enrollment End equal to or earlier than Enrollment Start | 400; nothing stored | PO-12-08, AD-ENROLL-01 | Ready |
| T-OF-06 | API | The same Course offered in two different terms, each with its own capacity, instructor and dates | Both offerings stored and independent | PO-12-08 | Ready |
| T-OF-07 | API + Integration | An offering with enrollments is set to Inactive | No new enrollment (409); existing enrollments kept and readable | PO-12-08, AD-ENROLL-01 | Ready |
| T-OF-08 | Integration | Try to remove a Course, Term, Instructor or Student that an offering or enrollment references | Refused (no `ON DELETE CASCADE`); history unchanged | AD-ENROLL-01, AD-TERM-01, AD-COURSE-01 | Ready |

### FR-05 — Enroll in a course and view enrollments (PB-05)

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-05-01 | API | Active student enrolls in an open, active offering for themselves | 201; exactly one Enrollment for `(student_id, course_offering_id)`; visible in own list | FR-05, PD-02, PO-AUTH-03, AD-ENROLL-01 | Ready (request field name for the offering ID: S3-01) |
| T-05-02 | Integration | Same student enrolls twice in the same offering | Second request rejected with 409; still one Registration | BR-03, PD-03 | Ready (error code: OQ-08) |
| T-05-03 | API | Inactive student enrolls (self), and an ADMIN enrolls an Inactive student | 409 with a clear message in both cases; no Enrollment created | BR-01, #33 decision, PO-12-08, PO-AUTH-03 | Ready |
| T-05-04 | API | Enrollment one second before the start, exactly at the start, and exactly at the end (Europe/Istanbul) | Before start: rejected; at start: accepted; at end: rejected (start inclusive, end exclusive); nothing created when rejected | BR-02, [#52 PO decision 2026-12-03](https://github.com/mert494/student-information-system/issues/52#issuecomment-7394762239), [2026-12-05](https://github.com/mert494/student-information-system/issues/52#issuecomment-7443389821) | Ready (rejection status: Arda) |
| T-05-05 | API | Active registrations equal the configured capacity, then one more request | 409; nothing created | BR-04, #52 | Ready |
| T-05-06 | API | Prerequisite not met | Not tested in Sprint 3 | BR-05, #52 | Deferred: prerequisites excluded from the Sprint 3 MVP (PO, 2026-12-03) |
| T-05-07 | Integration | Several students request the last seat at the same moment | Active enrollments never exceed capacity; exactly one request succeeds, the others get 409 | NFR-DATA-02, PO-12-08, AD-ENROLL-01 | Ready (implementation: `SELECT … FOR UPDATE` on the offering row; needs real PostgreSQL) |
| T-05-08 | Integration | Same student sends the same request several times at once | At most one Registration | NFR-DATA-02, BR-03 | Ready |
| T-05-09 | API | Student lists registrations | Only their own are returned | FR-05, NFR-SEC-02 | Ready |
| T-05-10 | Integration | A student with a registration becomes Inactive | The registration is not deleted and still counts toward the offering's capacity | BR-04, #52 | Ready |
| T-05-11 | Integration | Change an offering's enrollment start/end in its stored configuration, then enroll inside and outside the new window | The new window is applied with no code change or redeploy (dates are not hardcoded) | BR-02, #52 (2026-12-05) | Ready (which role and operation edits the dates: OQ-01, S3-01) |
| T-05-12 | API | Create or update an offering with capacity 0, negative or non-integer | 400; nothing stored | BR-04, PO-12-08, AD-ENROLL-01 | Ready |
| T-05-13 | API + Integration | Create an offering with no Instructor or no Term | Rejected; nothing stored (`instructor_id` and `term_id` are `NOT NULL` foreign keys) | FR-05, PO-12-08, AD-ENROLL-01 | Ready (status: Arda) |
| T-05-14 | API | Student A sends an enrollment request with Student B's ID in the body or path | 403; nothing created for B; the server never trusts the client-provided student ID | PO-AUTH-03 | Ready |
| T-05-15 | API | ADMIN creates an enrollment on behalf of Student A | 201; the Enrollment belongs to Student A, not to the admin Account | PO-AUTH-03 | Ready (request shape: S3-01) |
| T-05-16 | API | ADMIN enrolls a student in a full offering, outside the period, and into an inactive offering | 409 each time; admin actions do not bypass business rules | PO-AUTH-03, PO-12-08 | Ready |
| T-05-17 | API | INSTRUCTOR tries to create an enrollment (for any student) | 403; nothing created | PO-AUTH-03 | Ready |
| T-05-18 | API | Student cancels own enrollment; Student cancels another student's; ADMIN cancels one | Own and admin cancellation allowed; another student's 403; record kept with a cancelled status; seat freed | PO-AUTH-03, PO-DEMO | Deferred: next release (PO-CANCEL, 2026-12-11); not an MVP acceptance requirement |
| T-05-19 | API | Student enrolls in an Inactive offering | 409; nothing created | PO-12-08, AD-ENROLL-01 | Ready |
| T-05-20 | Integration + API | Enrollment exactly at the start instant and exactly at the end instant, given in `Europe/Istanbul` (`+03:00`) | Start accepted, end rejected; API returns ISO-8601 with an offset; result does not depend on the server time zone (`TIMESTAMPTZ`) | AD-RUNTIME-01, AD-ENROLL-01 | Ready |

### FR-06 — Enter or update grades for assigned courses (PB-06)

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-06-01 | API | Assigned instructor saves a valid grade for an enrolled student | Saved; retrievable by an authorized request | FR-06, PD-04 | Deferred: P2, not in the 14 December MVP (PO-SCOPE); grade scale also open (OQ-07) |
| T-06-02 | API | Instructor not assigned to the offering | 403; nothing stored | BR-06, NFR-SEC-01, PO-AUTH-03 | Deferred: P2, not in the 14 December MVP (PO-SCOPE) |
| T-06-03 | Unit + API | Grade out of range | Rejected; nothing stored | FR-06, BR-09 | Deferred: P2, not in the 14 December MVP (PO-SCOPE); scale and precision also open (OQ-07) |
| T-06-04 | API | Grade for a student not enrolled in the offering | Rejected; nothing stored | FR-06 | Deferred: P2, not in the 14 December MVP (PO-SCOPE) |
| T-06-05 | Integration | Grade references exactly one Registration | Constraint holds | PD-04 | Deferred: P2, not in the 14 December MVP (PO-SCOPE) |

### FR-07 — View own published grades (PB-07)

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-07-01 | API | Student with published grades | Only their own published grades are returned | FR-07, BR-07 | Deferred: P2, not in the 14 December MVP (PO-SCOPE) |
| T-07-02 | API | Unpublished grades exist | They are not returned | BR-07 | Deferred: P2, not in the 14 December MVP (PO-SCOPE); publication trigger also open (OQ-07) |
| T-07-03 | API | Student requests another student's grades | 403; no data disclosed | NFR-SEC-02 | Deferred: P2, not in the 14 December MVP (PO-SCOPE) |
| T-07-04 | UI unit | Successful query with zero results | Shows `No published grades are available.` | FR-07 | Deferred: P2, not in the 14 December MVP (PO-SCOPE) |
| T-07-05 | UI unit | Query in progress | Loading state, not the empty message | FR-07, NFR-USE-02 | Deferred: P2, not in the 14 December MVP (PO-SCOPE) |
| T-07-06 | UI unit | API failure | Distinct error state, not the empty message | FR-07, NFR-USE-02 | Deferred: P2, not in the 14 December MVP (PO-SCOPE) |

### Cross-cutting checks

| ID | Level | Scenario | Expected result | Trace | Status / blocking decision |
| --- | --- | --- | --- | --- | --- |
| T-X-01 | Contract | Every implemented response is validated against `api/openapi.yaml` | No mismatch | NFR-MAINT-01 | Blocked: `api/openapi.yaml` not yet updated to the AD-API-01/AD-AUTH-06 decisions (S3-01) |
| T-X-02 | Integration | Any rejected create/update/enrollment/grade request | Database unchanged (row counts and values before = after) | BR-09, NFR-DATA-01 | Ready |
| T-X-03 | Review | Repository and fixtures | No real personal data; no committed secrets or `.env` files | NFR-PRIV-01 | Ready |
| T-X-04 | Integration | Audit records for grade and record changes | As per the approved audit scope | NFR-AUD-01 | Blocked: audit scope (OQ-09) |
| T-X-05 | Integration | Migrations applied to an empty PostgreSQL database, then the app restarts | Schema created once; data kept after restart; a rerun does not fail or duplicate | NFR-DATA-01, AD-CI-01 | Ready (local PASS by Barış for V1 at tree `09aca5f`, PR #73; not yet independently reproduced or hosted) |
| T-X-06 | Contract | Frontend adapters run against real API responses, not mocks | Each screen maps the real body; a malformed body shows the error state | NFR-MAINT-01, NFR-USE-02 | Blocked: OpenAPI reconciliation (S3-01) |
| T-X-07 | API | DELETE on a Student or Course | Rejected; data unchanged | #52 | Ready (404 or 405: Arda) |
| T-X-08 | API | Trigger 400, 401, 403, 404, 409 and an unexpected 500 | Each body has `code`, `message`, `details` and `requestId`; no stack trace, SQL, class name, table/constraint name, token or password | AD-API-01, NFR-SEC-03, NFR-PRIV-01 | Ready (exact `code` values: Arda) |
| T-X-09 | API | Response bodies for Student, Course, Offering, Enrollment and Account | DTOs only: relations as IDs; no entity internals, `password_hash` or session data | AD-API-01 | Ready |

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
| AT-01 | E2E | Each role (ADMIN, INSTRUCTOR, STUDENT) logs in, then logs out and retries a protected page | Correct landing page per role; after logout, access is denied | FR-01, FR-02, PO-AUTH-03 | Ready |
| AT-02 | E2E | Staff creates a course, which then appears in the Course List | Visible in the list; still there after an app restart | FR-04, #52 | Ready (API contract: S3-01) |
| AT-03 | E2E | Student enrolls in an open offering, then tries again | First attempt listed under own enrollments; second gets a clear 409 message | FR-05, BR-03 | Ready (API contract: S3-01) |
| AT-04 | E2E | Instructor enters a grade; Student checks before and after publication | Hidden before publication, visible after | FR-06, FR-07 | Deferred: P2, not in the 14 December MVP (PO-SCOPE) |
| AT-05 | E2E | Student A edits URLs or IDs to reach Student B's data | Denied; none of B's data shown | NFR-SEC-02 | Ready |
| AT-06 | E2E | Restart the app and database between steps | All created data is still there | NFR-DATA-01, S3-14 | Ready |
| AT-07 | E2E | Staff creates a student, then edits them | Student listed with the entered values; student number cannot be changed | FR-03, #52 | Ready (PATCH product rules 2026-12-05; status codes: Arda) |
| AT-08 | E2E | An Inactive student logs in and tries to enroll | Login succeeds; enrollment shows a clear 409 message; no registration is created | FR-05, BR-01, #33 decision | Ready |
| AT-09 | E2E | ADMIN creates a Term/Instructor reference, a CourseOffering for an active course, then a student enrolls in it | Offering listed with its capacity and dates; enrollment succeeds inside the period | PO-SCOPE, AD-TERM-01 | Ready (API contract: S3-01) |
| AT-10 | E2E | ADMIN enrolls Student A on behalf; Student B tries to see A's enrollments; Instructor tries to enroll | A's enrollment visible to A and ADMIN; B denied; Instructor denied | PO-AUTH-03 | Ready |

**Matrix summary (Draft 0.7):** 115 cases; 94 Ready, 7 Blocked, 14 Deferred. Execution results are in §18 and in the acceptance checklist, not in this table.
- **Draft 0.7 (#52 decisions of 2026-12-11):**
  - T-05-18 (cancellation) moved from Blocked to **Deferred** (PO-CANCEL).
  - 3 cases added (Ready): T-01-16 (first ADMIN bootstrap), T-02-12 (lookup and offering discovery authorization), T-05-20 (Europe/Istanbul enrollment boundaries).
- **Draft 0.6 (decisions of 2026-12-08 to 2026-12-10 on #52; see the reference table above):**
  - 11 cases moved from Blocked to Ready: T-01-05, T-01-06, T-02-02, T-03-04, T-04-03, T-04-07, T-05-01, T-05-12, T-05-13, AT-01, AT-03. T-01-08 and T-01-12 are reworded and stay Blocked.
  - 12 cases moved to **Deferred** (4 were Blocked, 8 Ready): FR-06/07 (T-06-01…05, T-07-01…06) and AT-04, because grades are P2 and outside the 14 December MVP.
  - 30 cases added (29 Ready, 1 Blocked): T-01-13…15, T-02-07…11, T-03-10…12, T-04-10, T-OF-01…08 (new CourseOffering section), T-05-14…19, T-X-08/09, AT-09/10. T-05-18 (cancellation) is Blocked.
  - T-04-07 now tests "no arbitrary limit" instead of proposed maximums, as decided by the PO and AD-COURSE-01.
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
- **Blocked cases (7):** T-01-08 (rate limit), T-01-12 (multi-session), T-02-06 (403 vs 404 for hidden records), T-X-01 and T-X-06 (final OpenAPI/route approval, AD-RUNTIME-03), T-X-04 (audit scope), T-UI-07 (real Course API).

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
| G1 / D5: test frameworks and PostgreSQL in CI | Arda, with Barış | **Decided:** D1–D4 (2026-12-06) and AD-CI-01 service container (2026-12-10). Open: implementing the workflow |
| OQ-01 role/operation matrix | Nurefşan + Arda | **Decided:** AD-AUTH-03 approved by the PO on 2026-12-10 (PO-AUTH-03); one role per Account (AD-AUTH-04); Instructor–Account link (AD-AUTH-05) |
| OQ-02 token expiry, credentials, rate limiting, multi-session | Arda | **Decided:** 15-minute access token, no refresh token, Argon2id, key from the environment (AD-AUTH-02). Open: rate limit (T-01-08), multi-session policy (T-01-12), Argon2id parameters, minimum key length |
| OQ-03 / OQ-04 student and course fields, uniqueness | Nurefşan + Arda | **Decided:** fields, normalization and uniqueness (PO-12-08, AD-STU, AD-COURSE-01); no arbitrary length or precision limits. Open: Department fields beyond `name` and their uniqueness |
| OQ-05 / OQ-06 period, prerequisites, concurrency | Nurefşan + Arda | **Decided:** start inclusive, end exclusive; `SELECT … FOR UPDATE` on the offering row (AD-ENROLL-01); prerequisites and advisor approval deferred (PO-SCOPE) |
| OQ-07 grade scale and publication | Nurefşan + Arda | FR-06/07 are Deferred (P2) for the 14 December MVP |
| OQ-08 error schema and codes, 403/404 policy | Arda | **Decided:** body `code`, `message`, `details`, `requestId` and the meaning of 400/401/403/404/409/500 (AD-API-01). Open: exact `code` values; 403 vs 404 for records outside one's scope (T-02-06); several "400 vs 409" and "400 vs 404" choices named in brackets |
| OQ-09 audit scope | Team | T-X-04 |
| OQ-12 / OQ-13 PATCH policy | Arda + Nurefşan | **Decided** (PO-12-08, AD-API-01): omitted unchanged, null/blank required rejected, unknown fields rejected, immutable keys, atomic |
| Enrollment cancellation | Nurefşan | **Decided 2026-12-11:** deferred to the next release (PO-CANCEL); T-05-18 is Deferred |
| S3-01 OpenAPI reconciliation | Arda | **Open:** `api/openapi.yaml` does not yet reflect AD-API-01/AD-AUTH-06/AD-ENROLL-01 (T-X-01, T-X-06, T-UI-07); DTO field names are named in brackets in Ready cases |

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

**When PostgreSQL arrives (S3-04/#55; PR #73 has the datasource and V1, local evidence only):**
- **Run first:**
  - T-X-05 (migrations and restart);
  - the constraint cases T-02-10, T-03-03, T-03-07, T-04-02, T-05-02 and T-OF-08;
  - the no-change-on-rejection case T-X-02.
- **Then the concurrency cases** T-05-07 and T-05-08. These need a real database, not a mock.
- **Reporting:** integration results are a separate CI report (CI-INT in §4), never counted as unit coverage.

**When each API slice is real:**
- the API and security cases for that FR (T-01…T-07);
- the contract checks T-X-01 and T-X-06;
- the UI integration case for that screen (for example T-UI-07).

**First end-to-end MVP run (§16):**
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

**Draft 0.8 (2026-12-14):**
- Status line updated: QA, architecture and PO acceptance of the P1 scope on `596221b` are recorded, with the reason the document stays Draft. No case, count or expected result changed.

**Draft 0.7 (2026-12-11):**
- Enrollment cancellation is out of the 14 December MVP (PO-CANCEL); T-05-18 is Deferred.
- Adds AD-RUNTIME-01…03 cases: T-01-16, T-02-12, T-05-20.
- §18 records the first real runs against PR #75.

**Draft 0.6 (2026-12-11):**
- Applies the #52 decisions of 2026-12-08 to 2026-12-10 (reference table in §6): PO-12-08, PO-SCOPE, PO-AUTH-03 and Arda's AD-STU, AD-COURSE-01, AD-API-01, AD-ENROLL-01, AD-TERM-01, AD-AUTH-02…06 and AD-CI-01.
- New **CourseOffering** section (T-OF-01…08), because basic offering management is now in the 14 December MVP.
- Authentication and authorization: login/logout contract, 15-minute token, revoked sessions, inactive Account vs Inactive Student, one role per Account, Instructor–Account link, admin escalation attempts, deny by default.
- Enrollment: self-only for students, on behalf for ADMIN, never for INSTRUCTOR, business rules apply to ADMIN too; cancellation stays Blocked.
- FR-06/07 and AT-04 are **Deferred** (P2).
- §2/§4 use the AD-CI-01 service container; §5 lists the new synthetic accounts; §9 is rewritten; §14/§16/§17 follow.
- New §18 records which QA stages can run now and which are BLOCKED.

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
| 1 | Authentication (FR-01) | T-01-01, T-01-02, T-01-03, T-01-04, T-01-05, T-01-09, T-01-10, T-01-14 | T-01-06, T-01-07, T-01-11, T-01-13, T-01-15 |
| 2 | Authorization (FR-02) | T-02-01, T-02-02, T-02-03, T-02-04, T-02-05, T-02-07, T-02-09 | T-02-06, T-02-08, T-02-10, T-02-11 |
| 3 | Student (FR-03) | T-03-02, T-03-03, T-03-04, T-03-05, T-03-07 | T-03-01, T-03-06, T-03-08, T-03-09, T-03-10, T-03-11, T-03-12 |
| 4 | Course (FR-04) | T-04-02, T-04-03, T-04-04, T-04-05, T-04-06 | T-04-01, T-04-07, T-04-08, T-04-09, T-04-10, T-UI-01…07 |
| 4b | CourseOffering | T-OF-02, T-OF-03, T-OF-05, T-05-12 | T-OF-01, T-OF-04, T-OF-06, T-OF-07, T-OF-08, T-05-13 |
| 5 | Enrollment (FR-05) | T-05-02, T-05-03, T-05-05, T-05-07, T-05-08, T-05-09, T-05-14, T-05-16, T-05-17 | T-05-01, T-05-04, T-05-10, T-05-11, T-05-15, T-05-18, T-05-19 (T-05-06 Deferred) |
| — | Cross-cutting | T-X-02, T-X-03, T-X-05, T-X-07, T-X-08 | T-X-01, T-X-06, T-X-09 |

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
| 2 | ADMIN creates a student, then edits them | ADMIN | Listed with the entered values; student number not editable | AT-07 |
| 3 | ADMIN creates a course, then a CourseOffering for it | ADMIN | Course in the Course List; offering with capacity and dates | AT-02, AT-09 |
| 4 | Student enrolls in an open offering, then tries again | Active Student A | Enrolled once; the second attempt gets 409 with a clear message | AT-03 |
| 5 | Inactive student logs in and tries to enroll | Inactive Student I | Login works; enrollment rejected with 409; nothing created | AT-08 |
| 6 | Student A tries to reach Student B's data; ADMIN enrolls A on behalf; Instructor tries to enroll | Student A, Student B, ADMIN, INSTRUCTOR | Denied / allowed exactly as PO-AUTH-03 says | AT-05, AT-10 |
| 7 | Restart the app and the database, then check steps 2–4 | ADMIN, Student A | All data is still there | AT-06 |

**Recording:**
- per step: pass/fail, a screenshot and the database check;
- one run record per release-candidate SHA;
- Blocked steps are listed with their owner, not skipped.

**P2:** AT-04 (grades) is Deferred: FR-06/07 are outside the 14 December MVP (PO-SCOPE).

## 17. P1 MVP acceptance criteria traceability

**Source:** the Product Owner's [P1 acceptance criteria of 2026-12-05](https://github.com/mert494/student-information-system/issues/52#issuecomment-7443389821) (§6 there). Each criterion is accepted only when every listed case passes on the release-candidate SHA. A Blocked case keeps its criterion open, with the owner named in §9.

| FR | Acceptance criterion | Cases | Blocked parts |
| --- | --- | --- | --- |
| FR-01 | Log in with valid credentials and log out | T-01-01, T-01-04, T-01-13, AT-01 | — |
| FR-01 | Invalid credentials are rejected | T-01-02, T-01-03, T-01-09 | — |
| FR-01 | Protected operations require a valid session | T-02-01, T-01-04, T-01-05, T-01-10 | — |
| FR-02 | Backend authorization is enforced | T-02-02, T-02-04, T-02-05, T-02-08, T-02-09, T-02-11 | — |
| FR-02 | No access to operations or records outside one's permissions | T-02-03, T-02-06, T-02-07, T-05-09, T-05-14, AT-05, AT-10 | T-02-06 (403 vs 404) |
| FR-02 | Unauthorized requests do not modify data | T-03-04, T-04-03, T-OF-02, T-05-17, T-X-02 | — |
| FR-03 | Authorized staff create, view and update Students | T-03-01, T-03-05, T-03-08, AT-07 | — |
| FR-03 | Required fields and uniqueness are enforced | T-03-02, T-03-03, T-03-07 | — |
| FR-03 | Student Number cannot be changed | T-03-05, AT-07 | — |
| FR-03 | Inactive Students cannot enroll | T-05-03, AT-08 | — |
| FR-03 | Academic history is kept after deactivation | T-03-09, T-05-10 | — |
| FR-04 | Authorized staff create, view and update Courses | T-04-01, T-04-04, AT-02 | — |
| FR-04 | Required fields and validation rules are enforced | T-04-06, T-04-07, T-04-09 | — |
| FR-04 | Course Code is unique and immutable | T-04-02, T-04-05 | — |
| FR-04 | Inactive Courses are unavailable for new offerings and enrollment | T-04-08, T-04-10, T-OF-04 | — |
| Offering | Basic CourseOffering management: creation, instructor, capacity, dates (PO-SCOPE) | T-OF-01…08, T-05-12, T-05-13, AT-09 | — |
| FR-05 | Active Students enroll in open CourseOfferings; ADMIN may enroll on behalf | T-05-01, T-05-15, AT-03, AT-10 | — |
| FR-05 | Enrollment period, capacity and offering status are enforced, also for ADMIN | T-05-04, T-05-05, T-05-11, T-05-16, T-05-19, T-OF-07 | — |
| FR-05 | Duplicate enrollment is rejected | T-05-02, T-05-08 | — |
| FR-05 | Inactive Students cannot enroll | T-05-03, AT-08 | — |
| FR-05 | Rejected requests create no Registration | T-X-02, T-05-03, T-05-05 | — |
| FR-05 | Concurrent requests cannot exceed capacity | T-05-07 | — |
| FR-05 | Students view their own registrations | T-05-09 | — |

## 18. Execution status (2026-12-11)

First independent QA run against the release candidate [PR #75](https://github.com/mert494/student-information-system/pull/75), head `5478b53`, on PostgreSQL 18.7. Row-level results are in [Sprint3_P1_Demo_Acceptance_Checklist.md](Sprint3_P1_Demo_Acceptance_Checklist.md) and findings in [Sprint3_QA_Acceptance_Report.md](Sprint3_QA_Acceptance_Report.md). The case statuses in §9–§12 stay design statuses (Ready, Blocked, Deferred); this section records what ran.

| Stage | Status on `5478b53` |
| --- | --- |
| Matrix and acceptance criteria | **Done**: Draft 0.7 (design only) |
| Hosted CI (AD-CI-01) | **PASS**: run 48839405833, all jobs SUCCESS, including 8 PostgreSQL jobs and the inventory |
| QA local build | **PASS**: backend 532 tests, lines 84.52%; frontend 105 tests, lines 95.77% |
| Re-check on `16c0e66` (2026-12-13) | **PASS**: no production change; hosted run 49105177954 12/12; QA backend `clean verify` incl. 5 `MvpOpenApiContractCheck`, frontend 105; HTTP checks repeated. Native Chrome NOT RUN yet |
| Delta on `596221b` (2026-12-13) | **PASS**: OpenAPI metadata and docs only; hosted run 49149086588 12/12; QA backend `clean verify`, `validate_openapi.py` (+ self-test) and HTTP checks PASS. Native Chrome 2026-12-14: 18 PASS (checklist §8) |
| Authentication (T-01) | **PASS**: T-01-01…05, T-01-07, T-01-15. T-01-16 PASS for sequential runs; concurrent attempt NOT RUN |
| Authorization (T-02) | **PASS**: T-02-01…03, T-02-07, T-02-09, T-02-11, T-02-12. INSTRUCTOR cases ran with database fixture accounts, because no product path creates an INSTRUCTOR Account (report F-10) |
| Student, Course, CourseOffering (T-03, T-04, T-OF) | **PASS**, except PARTIAL T-03-09 (no enrollments on the deactivated student) and T-04-07 (long text NOT RUN) |
| Enrollment (T-05) | **PASS**: T-05-01…05, T-05-07 (5 parallel rounds), T-05-09, T-05-14…17, T-05-19. T-05-20 PARTIAL (exact instants NOT RUN). T-05-18 Deferred |
| Database integration (T-X-02, T-X-05) | **PASS**: empty database migrated V1–V6; data kept after backend and PostgreSQL restarts; rejected requests change nothing |
| Error bodies (T-X-08) | **PASS** for 400, 401, 403, 404, 409; 500 not triggered |
| Hosted negative CI (#54 N1–N7) | Not rechecked in this run |
| UI accessibility | Login (PR #72) APPROVED on `af9131d`. New screens on `5478b53`: PARTIAL, two MINOR findings (F-06, F-09); screen reader NOT RUN |
| End-to-end acceptance (§16, AT-01…10) | **PASS**: AT-02, AT-03, AT-05, AT-06, AT-07, AT-09 (checklist demo D1–D11). **PARTIAL**: AT-01 (INSTRUCTOR checked by HTTP only), AT-08 (inactive student's enrollment attempt by HTTP; the UI does not offer it), AT-10 (this build has no ADMIN enrollment list). AT-04 Deferred. UI steps ran in the in-app browser and again in native Chrome 158 on `596221b` (2026-12-14, checklist §8: 18 PASS) |

# Sprint 3 P1 Demo and Independent Acceptance Checklist

**Version:** Draft 0.3, 2026-12-14 (PO statuses in §6 updated to the final PO acceptance on `596221b`; 0.2, 2026-12-11: first QA run recorded)
**Author:** Ahmet (`ahmetserdar41`), independent QA
**Related Issues:** [#64](https://github.com/mert494/student-information-system/issues/64) (S3-13), [#52](https://github.com/mert494/student-information-system/issues/52)
**Sources:**
- [PO acceptance criteria and demo plan, 2026-12-10](https://github.com/mert494/student-information-system/issues/52#issuecomment-7603300118) (CO-01…CO-12, demo steps 1–11);
- [PO-AUTH-03](https://github.com/mert494/student-information-system/issues/52#issuecomment-7600668315), [AD-AUTH-06](https://github.com/mert494/student-information-system/issues/52#issuecomment-7599943977), [AD-API-01](https://github.com/mert494/student-information-system/issues/52#issuecomment-7596742802);
- [PO-CANCEL, 2026-12-11](https://github.com/mert494/student-information-system/issues/52#issuecomment-7623534204): enrollment cancellation moves to the next release;
- [Sprint3_Test_Strategy_and_Matrix.md](Sprint3_Test_Strategy_and_Matrix.md) Draft 0.8 (case IDs in the last column);
- [Sprint3_QA_Acceptance_Report.md](Sprint3_QA_Acceptance_Report.md) (findings F-xx).

**Out of scope (PO decision):** grades, academic advisor approval, prerequisite workflows and enrollment cancellation.

## 1. How to use this checklist

- Every row starts as **NOT RUN**. A row becomes **PASS** only when QA performs it on the recorded SHA and stores the evidence. A report from the developer ("532 tests PASS") is recorded in §2 as author evidence, not as a PASS of these rows.
- Other results:
  - **FAIL**: with a finding ID and reproduction;
  - **PARTIAL**: part of the row ran and passed, the rest is named as NOT RUN or BLOCKED;
  - **BLOCKED**: resource missing, owner named;
  - **DEFERRED**: moved out of the MVP by the PO.
- Run against **PostgreSQL**, not an in-memory or mocked store. A run without PostgreSQL is recorded as such and does not give acceptance.
- Use synthetic accounts only. Passwords live in the local QA environment, never in this file, screenshots or PR text.
- Evidence per row: UI observation or HTTP status and response body (token redacted), plus the database check where stated. The raw QA logs stay on the QA machine and are summarized in the acceptance report.

## 2. Run record

| Item | Value |
| --- | --- |
| Source under test | [PR #75](https://github.com/mert494/student-information-system/pull/75) head `5478b53`, tree `71db31030fd06ba6bcc0bcea4ef5984cd4d71301` (verified with `git archive`) |
| Hosted CI on this SHA | Run 48839405833: all jobs SUCCESS (backend unit, frontend unit, PostgreSQL inventory, 8 PostgreSQL jobs, CI result) |
| QA local build of this SHA | Backend `mvnw clean verify`: 532 tests, 0 failures, coverage check met. Frontend `npm ci`, build, `test:coverage`: 105 tests, line coverage 95.77% (385/402) |
| PostgreSQL | 18.7 (EnterpriseDB Windows binaries, signature checked), empty database, bound to 127.0.0.1 only; Flyway applied V1–V6 on start |
| Backend start | Built jar, `SPRING_PROFILES_ACTIVE=postgres`, `SIS_AUTH_ENABLED=true`, datasource and JWT secret from local environment variables |
| Frontend start | `npm run dev` (Vite) on 127.0.0.1:5173, proxy `/api/v1` to 127.0.0.1:8080 |
| Account provisioning | Operator CLI (`--operator=bootstrap`, `department`, `term`, `instructor`, `student`) run by Ahmet in a real console. INSTRUCTOR Accounts: no product path exists (F-10); two were inserted directly into the QA database as test fixtures |
| Browser | Chromium 156 (built-in browser of the Claude desktop app), Windows 11. Mert asked for the UI rows to be repeated in native Chrome; the native Chrome re-run was done on 2026-12-14 on `596221b` (§8): Google Chrome 158.0.8127.109 (64-bit), Incognito window, run by Ahmet by hand |
| Re-check on new head | 2026-12-13: PR #75 head `16c0e66` changes only the OpenAPI file, docs, scripts and a contract check; no production code. Hosted run 49105177954 12/12; QA local build PASS; HTTP checks repeated (see report §8). Superseded by `596221b` below |
| Delta on frozen source | 2026-12-13: `596221b` adds only OpenAPI scope metadata and a readiness doc. Hosted run 49149086588 12/12; QA build, OpenAPI validator and HTTP checks PASS (report §9). Native Chrome repeat done on `596221b` (§8) |
| Other tools | OpenJDK 21.0.11, Node.js 24.13.1, Python `urllib` scripts for HTTP checks, `psql` for database checks |
| Author evidence (not QA) | Mert, 2026-12-11: backend 532, frontend 105, PostgreSQL 126/126, health HTTP 5/5 |
| Tester and date | Ahmet, 2026-12-11, 20:00–20:45 UTC |

## 3. Test data (synthetic)

| Key | Record in this run |
| --- | --- |
| ADM | `qa_admin` (created by the bootstrap CLI) |
| INS1 / INS2 | `qa_ins1` → Instructor 1, `qa_ins2` → Instructor 2: database fixtures, see F-10 |
| STU-A / STU-B | `qa_stu_a` → QA-0001, `qa_stu_b` → QA-0002 (student CLI) |
| STU-I | `qa_stu_i` → QA-0003, set Inactive through the ADMIN UI |
| ACC-OFF | `qa_ins2` set to an Inactive Account at the end of the run (database fixture; no product path) |
| CRS-ACT / CRS-INA | QA101 Active, QA102 Inactive (created in the UI) |
| TERM | Academic Term 1 (term CLI) |
| OF-OPEN | Offering 1: QA101, Instructor 1, capacity 2, window 2026-12-01 to 2026-12-31 (+03:00) |
| OF-FULL | Offering 2: capacity 1, one enrollment created by ADM |
| OF-CLOSED / OF-FUTURE | Offering 3 (November window) / Offering 4 (January window) |
| OF-INA | Offering 5 (Inactive) |

## 4. Minimum demo (PO demo steps 1–11)

| # | Account | Action | Expected | Result |
| --- | --- | --- | --- | --- |
| D1 | ADM | Log in | Admin landing page | **PASS**: role "Yönetici", menu with Students, Courses, Offerings, Enrollments |
| D2 | ADM | Create a Student | Appears in the Student list | **PASS**: QA-0004 created (201) and listed |
| D3 | ADM | Create a Course | Appears in the Course list | **PASS**: QA101 created (201) and listed |
| D4–D5 | ADM | Create a CourseOffering with Course, Term, Instructor, Capacity, dates | Offering shown with the entered values | **PASS**: Offering 1 shown with the same values; `+03:00` input stored and shown as UTC (`2026-11-30T21:00:00Z`) |
| D6 | New student's own account | Log in | Student landing page | **PASS with note**: run with STU-A. A student created in the UI (D2) has no Account; Accounts are created only by the operator CLI |
| D7 | Student | View available offerings | The new offering is listed | **PASS**: Offering 1 listed; full, closed, future and inactive offerings are not offered |
| D8 | Student | Enroll in it | Success message | **PASS**: 201, "Kayıt oluşturuldu" |
| D9 | Student | View own enrollments | The enrollment is listed | **PASS**: "Kayıt #2 — Ders açılışı #1" |
| D10 | Student | Enrollment attempt that is not allowed (for another student, or as INS1) | Rejected with a clear message; nothing created | **PASS** (HTTP; the UI offers no such action): STU-A on B's path 403, `studentId` in the body 400, INS1 403; nothing created |
| D11 | Student | Enroll in OF-FULL | Rejected; nothing created | **PASS**: 409 and no row. The message is generic (F-08) |

## 5. Acceptance checklist

### 5.1 Real login and logout

| ID | Account | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- | --- |
| A-01 | ADM, INS1, STU-A | Log in through the UI | Correct landing page per role; `POST /api/v1/auth/login` returns 200 with `accessToken`, `tokenType`, `expiresIn: 900`, `account {id, role}`; no password or hash in the response | T-01-01, AT-01 | **PASS**: ADM and STU-A in the UI; INS1 by HTTP. Body keys exactly `accessToken`, `account`, `expiresIn` (900), `tokenType` (Bearer); JWT claims `sub`, `sid`, `iat`, `exp` (900 s); no role, password or hash |
| A-02 | — | Wrong password; unknown username; ACC-OFF with correct password | All three: same 401 and same generic message; nothing reveals which case | T-01-02, T-01-03 | **PASS** (§7) |
| A-03 | STU-A | Log out, then reuse the old token | Logout 204; old token 401; UI back on the login page | T-01-04, AT-01 | **PASS**: 204; old token 401; second logout 401; UI shows the login page; session row has `revoked_at` |
| A-04 | STU-A | Token older than 15 minutes, or with one changed character | 401 | T-01-05 | **PASS**: expired token 401 (§7); changed signature, edited claim and `alg: none` 401 each |
| A-05 | STU-I | Log in | Login succeeds (Inactive Student ≠ Inactive Account) | T-01-07 | **PASS** |
| A-06 | — | Protected request with no token | 401 | T-02-01 | **PASS** |

### 5.2 Role-based access

| ID | Account | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- | --- |
| R-01 | INS1, STU-A | Create or update a Student, a Course, an Offering (UI and direct HTTP) | 403; nothing stored; admin screens not offered in the UI | T-03-04, T-04-03, T-OF-02, CO-12 | **PASS**: 403 for every call; student menu shows only Home and Enrollments; `#/students` typed directly shows "Bu sayfaya erişiminiz yok" |
| R-02 | STU-A | Read Student B's record and B's enrollments by ID | Denied; none of B's data | T-02-03, T-05-09 | **PASS**: 403 for `/students/2` and `/enrollments/1` |
| R-03 | INS1 | Read I2's offering and its enrollments | 403; none of I2's data | T-02-07 | **PASS**: 403. Note: INS1 also gets 403 on its own offering and on every list (see F-10) |
| R-04 | STU-A | Send `role: "ADMIN"`; call an admin endpoint | Role unchanged; 400 or 403 | T-02-09 | **PASS**: login with `role` 400 `UNKNOWN_FIELD`; PATCH with `role` 400; token with an edited claim 401; admin calls 403 |
| R-05 | Any | 401 and 403 are distinct | Status matches the case | T-02-01, T-02-02 | **PASS** |

### 5.3 Student create / list / update (ADM)

| ID | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- |
| S-01 | Create a valid student, then list and open it | 201; listed and shown with the same values | T-03-01 | **PASS** (UI) |
| S-02 | Missing required field; invalid email | 400; field-level message in the UI; nothing stored | T-03-02 | **PARTIAL**: API 400 (`REQUIRED_FIELD`, `INVALID_VALUE`), nothing stored. UI shows one form-level message; no field is marked (F-06) |
| S-03 | Existing Student Number; existing email in different case | 409; nothing stored | T-03-03, T-03-07 | **PASS**: 409 for both. Note: `qa-0001` is accepted as a new number, as AD-STU says (Student Number is not case-folded) |
| S-04 | Update one field only | Only that field changes | T-03-05 | **PASS**: database shows only `last_name` changed |
| S-05 | Change Student Number; unknown field; one invalid field with valid ones | Rejected; record unchanged | T-03-05 | **PASS**: 400 `IMMUTABLE_FIELD`, 400 `UNKNOWN_FIELD`, 400 with the record unchanged |
| S-06 | Set a student Inactive | Record and enrollments kept | T-03-09 | **PARTIAL**: QA-0003 set Inactive in the UI (PATCH 200), record kept; the student had no enrollments, so "enrollments kept" is NOT RUN |

### 5.4 Course create / list / update (ADM)

| ID | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- |
| C-01 | Create a valid course with Department, Local and ECTS credits | 201; listed with the same values | T-04-01 | **PASS** (UI; `5.5` ECTS kept) |
| C-02 | Credits zero or negative; missing or non-existent Department | Rejected; nothing stored | T-04-06, T-04-09 | **PASS**: 400 each |
| C-03 | Existing Course Code in different case or with spaces | 409; nothing stored | T-04-02 | **PASS**: 409 for duplicate, lower case and spaces |
| C-04 | Update one field; try to change Course Code | Only that field changes; code change rejected | T-04-04, T-04-05 | **PASS**: 200; 400 `IMMUTABLE_FIELD`; code unchanged in the database |

### 5.5 CourseOffering create and read (ADM; PO CO-01…CO-12)

| ID | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- |
| O-01 | Create with active Course, valid Term and Instructor, positive capacity, end after start | 201 | T-OF-01 | **PASS** (UI, five offerings) |
| O-02 | Read the created offering | Same values | T-OF-01 | **PASS** (UI and `GET /course-offerings/1`) |
| O-03 | Capacity 0, negative, non-integer | 400; nothing stored | T-05-12 | **PASS**: 400 each |
| O-04 | Use CRS-INA | Rejected; nothing stored | T-OF-04 | **PASS**: not offered in the UI; API 400 |
| O-05 | End equal to or before start | 400; nothing stored | T-OF-05 | **PASS**: 400. The UI message names the wrong reason (F-08) |
| O-06 | Non-existent Course, Term or Instructor; missing Term or Instructor | Rejected; nothing stored | T-OF-03, T-05-13 | **PASS**: 400 each |

### 5.6 Student self-enrollment

| ID | Account | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- | --- |
| E-01 | STU-A | Enroll in OF-OPEN | 201; enrollment belongs to Student A | T-05-01 | **PASS** (UI) |
| E-02 | STU-A | Enroll in OF-OPEN again | 409; still one enrollment | T-05-02 | **PASS** (UI 409; one row in the database) |
| E-03 | STU-B | Enroll in OF-FULL, OF-CLOSED, OF-FUTURE, OF-INA | 409 each; nothing created | T-05-04, T-05-05, T-05-19 | **PASS** (HTTP; the student UI does not list these offerings). Unknown offering 404 |
| E-04 | STU-I | Enroll in OF-OPEN | 409; nothing created | T-05-03 | **PASS** |
| E-05 | STU-A | Send Student B's ID | 403 or 400; nothing created for B | T-05-14 | **PASS**: B's path 403; `studentId` in the body 400 `UNKNOWN_FIELD` |
| E-06 | INS1 | Try to enroll any student | 403; nothing created | T-05-17 | **PASS** (fixture account, F-10) |

### 5.7 ADMIN enrollment

| ID | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- |
| AE-01 | ADM enrolls Student B | 201; enrollment belongs to Student B | T-05-15 | **PASS** (UI): `studentId` 2, not the admin Account |
| AE-02 | ADM enrolls into OF-FULL, OF-CLOSED, OF-FUTURE, OF-INA; enrolls STU-I's student; duplicate | 409 each | T-05-16, T-05-03 | **PASS** (UI, six cases) |

### 5.8 Student views own enrollments

| ID | Account | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- | --- |
| V-01 | STU-A | Open "my enrollments" | Only Student A's enrollments | T-05-09 | **PASS** (UI and API) |
| V-02 | STU-B | Same, after AE-01 | Shows the admin-created enrollment | T-05-15 | **PASS** (§7) |

### 5.9 Error handling, concurrency and no partial change

| ID | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- |
| X-01 | 400, 401, 403, 404 and 409 | Body has `code`, `message`, `details`, `requestId`; nothing internal | T-X-08 | **PASS**: all bodies generic; no stack trace, SQL, class, table or constraint name, token or password |
| X-02 | Database after each rejected request | Counts and values unchanged | T-X-02 | **PASS**: counts unchanged except the one accepted `qa-0001` student (S-03 note) |
| X-03 | UI shows errors as readable text | Message near the field or at the top of the form | T-UI-03 | **PASS with notes**: readable text with request ID; generic or wrong reason (F-08); old success message stays next to a new error (F-07) |
| X-04 | Restart backend and PostgreSQL | All data still there | T-X-05, AT-06 | **PASS**: both restarted; all records returned; Flyway "up to date" |
| X-05 | Five rounds: 3 parallel enrollments into a capacity-1 offering | Exactly one 201 per round; never over capacity | T-05-07, AD-ENROLL-01 | **PASS**: `[201, 409, 409]` × 5; no offering over capacity |
| X-06 | Logs of backend, Vite and PostgreSQL | No password, JWT secret, token or hash | T-01-15 | **PASS** |

### 5.10 Basic keyboard accessibility and error messages

| ID | Check | Expected | Result |
| --- | --- | --- | --- |
| K-01 | Tab through each form and list | Logical order; visible focus | **PARTIAL**: student Enrollment page PASS (skip link, session, menu, form, list; outline visible). Other screens NOT RUN |
| K-02 | Submit each form with Enter | Works without a mouse | **PARTIAL**: login form PASS; other forms NOT RUN |
| K-03 | Submit an invalid form | Focus or announcement goes to the error; field errors tied to fields | **FAIL (MINOR, F-06)**: focus moves to `<body>`; no `aria-invalid` on Student or Offering fields |
| K-04 | Server error (409, 403) | Shown as text and announced | **PASS**: text in a `role="alert"` or `role="status"` region |
| K-05 | 200% zoom (512 px) and 320 px | No lost content or controls | **FAIL (MINOR, F-09)**: the session bar is 30 px wider than the viewport; "Çıkış Yap" needs horizontal scrolling |

### 5.11 Enrollment cancellation

**DEFERRED** to the next release by the PO ([PO-CANCEL](https://github.com/mert494/student-information-system/issues/52#issuecomment-7623534204), 2026-12-11). Not an MVP acceptance requirement. In this build `DELETE /api/v1/enrollments/{id}` returns 403.

| ID | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- |
| CX-01 | STU-A cancels own enrollment | Status cancelled; seat freed | T-05-18 | DEFERRED |
| CX-02 | STU-A cancels Student B's enrollment | 403 | T-05-18 | DEFERRED |

## 6. Acceptance summary (PO statuses)

QA results are from the run on `5478b53` (§5) and the native Chrome run on `596221b` (§8). PO statuses are from Nurefşan's [final Product Owner acceptance](https://github.com/mert494/student-information-system/pull/75#pullrequestreview-6334365264) on `596221b31d3ae3fe6046d7e8f5ca741c8b807797`, 2026-12-14 (review state APPROVED).

| P1 feature | Rows | QA result | PO status |
| --- | --- | --- | --- |
| Authentication and authorization | A-01…A-06, R-01…R-05 | All PASS | **ACCEPTED** on `596221b`. INSTRUCTOR account provisioning, login and own-offering access are deferred (F-10, accepted MVP scope limitation) |
| Student management | S-01…S-06 | PASS, except PARTIAL S-02 (F-06) and S-06 | **ACCEPTED** on `596221b`; F-06 tracked as MINOR, not fixed |
| Course management | C-01…C-04 | All PASS | **ACCEPTED** on `596221b` |
| CourseOffering management | O-01…O-06 | All PASS | **ACCEPTED** on `596221b` (creation and basic management) |
| Enrollment | E-01…E-06, AE-01/02, V-01/02 | All PASS | **ACCEPTED** on `596221b` (ADMIN enrollment, self-enrollment, capacity, ownership and authorization). Cancellation (CX-01, CX-02) stays DEFERRED (PO-CANCEL) |
| Cross-cutting | X-01…X-06, K-01…K-05 | X PASS; K-03 and K-05 FAIL (MINOR); K-01/K-02 PARTIAL on `5478b53`, keyboard login and 200% zoom PASS in native Chrome on `596221b` (§8) | Covered by the PO acceptance; F-06…F-09, F-11 and F-12 acknowledged as tracked MINOR findings, non-blocking and not fixed |

The PO acceptance is scope-limited to the stated P1 MVP at that exact SHA. It does not authorize merge, release or submission, and a later commit must be checked against `596221b` before the acceptance is carried forward. Grades, advisor approval, prerequisites and enrollment cancellation stay out of scope.

## 7. Late results

Run at 20:38–20:39 UTC, after the token lifetime ended.

| ID | Check | Result |
| --- | --- | --- |
| A-02 | ACC-OFF (`qa_ins2` set Inactive) with the correct password; wrong password; unknown username | **PASS**: 401 for all three; the bodies are identical apart from `requestId` |
| A-04 | STU-B token used 5 s after its `exp` (900 s lifetime) | **PASS**: 401 |
| V-02 | STU-B lists own enrollments after AE-01 | **PASS**: the admin-created enrollment (#1, Offering 2) is listed; only `studentId` 2 rows are returned |
| T-02-12 | `GET /departments`, `/academic-terms`, `/instructors`, `/course-offerings` with no token | **PASS**: 401 each |

## 8. Native Chrome run on `596221b` (2026-12-14)

Google Chrome 158.0.8127.109 (official build, 64-bit), Windows 11 26H2, Incognito window. Run by Ahmet by hand against the backend jar and frontend built from `596221b`, local PostgreSQL 18.7. New records only. Each row was checked in the screen and, where stated, in the database.

| ID | Actor | Step | Result |
| --- | --- | --- | --- |
| N-01 | ADMIN | Log in | **PASS**: "Hesap #2, Yönetici"; full admin menu; focus moves to "Oturum bilgisi" |
| N-02 | ADMIN | Create Student `QA-0010` | **PASS**: "Öğrenci kaydedildi."; listed; one row in the database |
| N-03 | ADMIN | Create `QA-0010` again | **PASS**: rejected with the conflict message (generic text, F-08); still one row |
| N-04 | ADMIN | Create Course `QA110` (3 / 5, Active) | **PASS**: "Ders kaydedildi."; listed; database row correct |
| N-05 | ADMIN | Create Offering for `QA110`, capacity 2, window `2026-12-14T00:00:00+03:00`…`2026-12-20T23:59:00+03:00` | **PASS**: offering #12; stored as `2026-12-13T21:00:00Z`…`2026-12-20T20:59:00Z` |
| N-06 | ADMIN | Enroll `QA-0010` in #12 | **PASS**: "Kayıt oluşturuldu: #10"; database row correct |
| N-07 | ADMIN | Log out; browser Back | **PASS**: "Oturum kapatıldı."; Back to `#/enrollments` shows the login form; session revoked in the database |
| N-08 | STU-A | Log in | **PASS**: "Hesap #3, Öğrenci"; menu shows only Ana sayfa and Kayıt işlemleri |
| N-09 | STU-A | Discovery list | **PASS**: only #12 offered (offerings already joined, closed, future or full are not offered) |
| N-10 | STU-A | Self-enroll in #12 | **PASS**: "Kayıt oluşturuldu: #11"; #12 now 2/2 |
| N-11 | STU-A | Enroll in #12 again | **PASS**: rejected (409 text); no new row. The full #12 stayed in the list until refresh (F-07) |
| N-12 | STU-A | "Kayıtlarım" | **PASS**: only own enrollments (#1, #6, #7, #11, #12 after "Kayıtlarımı yenile") |
| N-13 | STU-A | Log out; browser Back | **PASS**: login form; session revoked in the database |
| N-14 | STU-B | Log in; open `#/students` directly | **PASS**: "Bu sayfaya erişiminiz yok."; no student data |
| N-15 | STU-B | Discovery list after #12 became full | **PASS**: #12 not offered; only #11 (capacity 3, not full) |
| N-16 | STU-B | "Kayıtlarım" | **PASS**: only own enrollments (#1, #2, #8, #10) |
| N-17 | STU-A | Log in with the keyboard only (Tab, typing, Enter) | **PASS**: visible focus ring on each field and the button; logged in; new session in the database |
| N-18 | STU-B | 200% zoom on "Kayıtlarım" (wide window) | **PASS**: "Çıkış Yap" visible, text readable, no horizontal scroll. The 320 px case of F-09 was not repeated |

Not repeated in Chrome (covered by the earlier run and HTTP checks): student and course edit, inactive course hidden from the offering form, invalid offering dates, inactive student. NVDA NOT RUN.

New MINOR finding **F-12**: mixed English text in the Turkish UI ("Course catalog", "4 courses shown", "COURSE CODE" on Dersler; tab title "SIS technical foundation"); offering lists show IDs ("Ders #9 — Dönem #1") instead of course codes.


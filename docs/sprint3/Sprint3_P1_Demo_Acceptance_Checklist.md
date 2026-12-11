# Sprint 3 P1 Demo and Independent Acceptance Checklist

**Version:** Draft 0.1, 2026-12-11
**Author:** Ahmet (`ahmetserdar41`), independent QA
**Related Issues:** [#64](https://github.com/mert494/student-information-system/issues/64) (S3-13), [#52](https://github.com/mert494/student-information-system/issues/52)
**Sources:**
- [PO acceptance criteria and demo plan, 2026-12-10](https://github.com/mert494/student-information-system/issues/52#issuecomment-7603300118) (CO-01…CO-12, demo steps 1–11);
- [PO-AUTH-03](https://github.com/mert494/student-information-system/issues/52#issuecomment-7600668315), [AD-AUTH-06](https://github.com/mert494/student-information-system/issues/52#issuecomment-7599943977), [AD-API-01](https://github.com/mert494/student-information-system/issues/52#issuecomment-7596742802);
- [Sprint3_Test_Strategy_and_Matrix.md](Sprint3_Test_Strategy_and_Matrix.md) Draft 0.6 (case IDs in the last column).

**Out of scope (PO decision):** grades, academic advisor approval and prerequisite workflows.

## 1. How to use this checklist

- Every row starts as **NOT RUN**. A row becomes **PASS** only when QA performs it on the recorded SHA and stores the evidence. A report from the developer ("530 tests PASS") is recorded in §2 as author evidence, not as a PASS of these rows.
- Other results: **FAIL** (with a defect and reproduction), **BLOCKED** (resource missing, owner named).
- Run against **PostgreSQL**, not an in-memory or mocked store. A run without PostgreSQL is recorded as such and does not give acceptance.
- Use synthetic accounts only. Passwords live in the local seed or environment, never in this file, screenshots or PR text.
- Evidence per row: screenshot or HTTP request/response (token redacted), plus the database check where stated.

## 2. Run record

| Item | Value |
| --- | --- |
| Source SHA under test | [TODO] (the combined source `0a18070…` named in PR #74 is not published yet) |
| Backend / frontend start commands | [TODO: from the combined PR README] |
| PostgreSQL version and how it was started | [TODO] (expected 18.7, AD-CI-01) |
| Browser and version | [TODO] |
| Hosted CI run on this SHA (unit + PostgreSQL integration) | [TODO] |
| Author evidence (not QA): backend 530 unit tests, line coverage 91.83%; frontend 104 tests, 95.63% | Reported by Mert on 2026-12-11, local, before publication |
| Tester and date | [TODO] |

## 3. Test data (synthetic)

| Key | Record |
| --- | --- |
| ADM | ADMIN Account |
| INS1 / INS2 | INSTRUCTOR Accounts linked to Instructor records I1 and I2 |
| STU-A / STU-B | STUDENT Accounts linked to Active Students A and B |
| STU-I | STUDENT Account linked to an **Inactive** Student |
| ACC-OFF | An **Inactive Account** (any role) |
| CRS-ACT / CRS-INA | One Active and one Inactive Course |
| TERM | One Academic Term |
| OF-OPEN | Offering of CRS-ACT, instructor I1, capacity 2, enrollment period open now |
| OF-FULL | Offering with capacity 1 and one existing enrollment |
| OF-CLOSED / OF-FUTURE | Offerings whose enrollment period has ended / not started |
| OF-INA | Inactive Offering |

## 4. Minimum demo (PO demo steps 1–11)

This is the flow shown to the PO. Every step must also appear as PASS in §5.

| # | Account | Action | Expected | Result |
| --- | --- | --- | --- | --- |
| D1 | ADM | Log in | Admin landing page | NOT RUN |
| D2 | ADM | Create a Student | Appears in the Student list | NOT RUN |
| D3 | ADM | Create a Course | Appears in the Course list | NOT RUN |
| D4–D5 | ADM | Create a CourseOffering with Course, Term, Instructor, Capacity, dates | Offering shown with the entered values | NOT RUN |
| D6 | New student's own account | Log in | Student landing page | NOT RUN |
| D7 | Student | View available offerings | The new offering is listed | NOT RUN |
| D8 | Student | Enroll in it | Success message | NOT RUN |
| D9 | Student | View own enrollments | The enrollment is listed | NOT RUN |
| D10 | Student | Enrollment attempt that is not allowed (for another student, or as INS1) | Rejected with a clear message; nothing created | NOT RUN |
| D11 | Student | Enroll in OF-FULL | Rejected with a clear "full" message; nothing created | NOT RUN |

## 5. Acceptance checklist

### 5.1 Real login and logout

| ID | Account | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- | --- |
| A-01 | ADM, INS1, STU-A | Log in through the UI | Correct landing page per role; `POST /api/v1/auth/login` returns 200 with `accessToken`, `tokenType`, `expiresIn: 900`, `account {id, role}`; no password or hash in the response | T-01-01, AT-01 | NOT RUN |
| A-02 | — | Wrong password; unknown username; ACC-OFF with correct password | All three: same 401 and same generic message; nothing reveals which case | T-01-02, T-01-03 | NOT RUN |
| A-03 | STU-A | Log out, then reuse the old token on a protected request (browser back or HTTP) | Logout 204; old token 401; UI back on the login page | T-01-04, AT-01 | NOT RUN |
| A-04 | STU-A | Use a token older than 15 minutes, or with one changed character | 401 | T-01-05 | NOT RUN |
| A-05 | STU-I | Log in | Login succeeds (Inactive Student ≠ Inactive Account) | T-01-07 | NOT RUN |
| A-06 | — | Protected request with no token | 401 | T-02-01 | NOT RUN |

### 5.2 Role-based access

| ID | Account | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- | --- |
| R-01 | INS1, STU-A | Create or update a Student, a Course, an Offering (UI and direct HTTP) | 403; nothing stored; admin screens not offered in the UI | T-03-04, T-04-03, T-OF-02, CO-12 | NOT RUN |
| R-02 | STU-A | Read Student B's record and B's enrollments by ID | Denied; none of B's data in the body | T-02-03, T-05-09 | NOT RUN |
| R-03 | INS1 | Read I2's offering and its enrollments | 403; none of I2's data | T-02-07 | NOT RUN |
| R-04 | STU-A | Send `role: "ADMIN"` in a request body; call an admin endpoint | Role unchanged; 400 for the unknown field or 403 for the call | T-02-09 | NOT RUN |
| R-05 | Any | Check that 401 (not logged in / bad token) and 403 (logged in, not allowed) are distinct | Status matches the case | T-02-01, T-02-02 | NOT RUN |

### 5.3 Student create / list / update (ADM)

| ID | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- |
| S-01 | Create a valid student, then list and open it | 201; listed and shown with the same values | T-03-01 | NOT RUN |
| S-02 | Create with a missing required field; with an invalid email | 400; field-level message in the UI; nothing stored | T-03-02 | NOT RUN |
| S-03 | Create with an existing Student Number; with an existing email in different case | 409; clear message; nothing stored | T-03-03, T-03-07 | NOT RUN |
| S-04 | Update one field only | Only that field changes | T-03-05 | NOT RUN |
| S-05 | Try to change Student Number; send an unknown field; send one invalid field with valid ones | Rejected; record unchanged (atomic) | T-03-05 | NOT RUN |
| S-06 | Set a student Inactive | Record and enrollments kept | T-03-09 | NOT RUN |

### 5.4 Course create / list / update (ADM)

| ID | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- |
| C-01 | Create a valid course with Department, Local and ECTS credits, then list and open it | 201; listed with the same values | T-04-01 | NOT RUN |
| C-02 | Credits zero or negative; missing Department or a non-existent one | Rejected; nothing stored | T-04-06, T-04-09 | NOT RUN |
| C-03 | Create with an existing Course Code in different case or with spaces | 409; nothing stored | T-04-02 | NOT RUN |
| C-04 | Update one field; try to change Course Code | Only that field changes; Course Code change rejected | T-04-04, T-04-05 | NOT RUN |

### 5.5 CourseOffering create and read (ADM; PO CO-01…CO-12)

| ID | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- |
| O-01 | Create with active Course, valid Term, valid Instructor, positive capacity, end after start (CO-01…CO-08) | 201; created | T-OF-01 | NOT RUN |
| O-02 | Read the created offering (CO-09) | Same Course, Term, Instructor, capacity and dates | T-OF-01 | NOT RUN |
| O-03 | Capacity 0, negative, non-integer (CO-10) | 400; nothing stored | T-05-12 | NOT RUN |
| O-04 | Use CRS-INA (CO-11) | Rejected; nothing stored | T-OF-04 | NOT RUN |
| O-05 | End date equal to or before start date | 400; nothing stored | T-OF-05 | NOT RUN |
| O-06 | Non-existent Course, Term or Instructor ID; missing Term or Instructor | Rejected; nothing stored | T-OF-03, T-05-13 | NOT RUN |

### 5.6 Student self-enrollment

| ID | Account | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- | --- |
| E-01 | STU-A | Enroll in OF-OPEN | 201; enrollment belongs to Student A | T-05-01 | NOT RUN |
| E-02 | STU-A | Enroll in OF-OPEN again | 409; still one enrollment | T-05-02 | NOT RUN |
| E-03 | STU-A | Enroll in OF-FULL, OF-CLOSED, OF-FUTURE, OF-INA | 409 each; nothing created | T-05-04, T-05-05, T-05-19 | NOT RUN |
| E-04 | STU-I | Enroll in OF-OPEN | 409; nothing created | T-05-03 | NOT RUN |
| E-05 | STU-A | Send Student B's ID in the enrollment request | 403; nothing created for B | T-05-14 | NOT RUN |
| E-06 | INS1 | Try to enroll any student | 403; nothing created | T-05-17 | NOT RUN |

### 5.7 ADMIN enrollment

| ID | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- |
| AE-01 | ADM enrolls Student B in OF-OPEN | 201; enrollment belongs to Student B, not to the admin | T-05-15 | NOT RUN |
| AE-02 | ADM enrolls a student in OF-FULL, OF-CLOSED, OF-INA; enrolls STU-I's student | 409 each; admin does not bypass rules | T-05-16, T-05-03 | NOT RUN |

### 5.8 Student views own enrollments

| ID | Account | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- | --- |
| V-01 | STU-A | Open "my enrollments" | Only Student A's enrollments | T-05-09 | NOT RUN |
| V-02 | STU-B | Same, after AE-01 | Shows the admin-created enrollment | T-05-15 | NOT RUN |

### 5.9 Error handling and no partial change

| ID | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- |
| X-01 | Trigger 400, 401, 403, 404 and 409 once each | Body has `code`, `message`, `details`, `requestId`; no stack trace, SQL, class, table or constraint name, token or password | T-X-08 | NOT RUN |
| X-02 | After each rejected create/update/enrollment above, check the database | Row counts and values unchanged | T-X-02 | NOT RUN |
| X-03 | UI shows each error as a readable message, not raw JSON or a blank screen | Message near the field or at the top of the form | T-UI-03 | NOT RUN |
| X-04 | Restart backend and PostgreSQL, then reopen D2–D9 data | All data still there | T-X-05, AT-06 | NOT RUN |

### 5.10 Basic keyboard accessibility and error messages

Covers the screens changed after PR #72 (Student, Course, Offering, Enrollment). The login page was checked on PR #72 at `af9131d`; recheck it only if changed.

| ID | Check | Expected | Result |
| --- | --- | --- | --- |
| K-01 | Tab through each form and list with the keyboard only | Every control reachable in a logical order; focus always visible | NOT RUN |
| K-02 | Submit each form with Enter; open and close any dialog with Enter/Escape | Works without a mouse; focus returns to a sensible place | NOT RUN |
| K-03 | Submit an invalid form | Focus or announcement goes to the error; each field error is tied to its field (`aria-describedby`, `aria-invalid`) | NOT RUN |
| K-04 | Server error (409, 403) | Message is shown as text and announced (`role="alert"` or a live region) | NOT RUN |
| K-05 | 200% zoom | No lost content or controls | NOT RUN |

### 5.11 Enrollment cancellation (PO recommendation, not in Mert's list)

The PO recommends basic cancellation for the MVP (no physical delete; frees capacity; own enrollment only, before the end date). Run these rows only if cancellation is implemented; otherwise mark **NOT IN BUILD**.

| ID | Action | Expected | Matrix | Result |
| --- | --- | --- | --- | --- |
| CX-01 | STU-A cancels own enrollment before the end date | Status cancelled; row kept; seat freed | T-05-18 | NOT RUN |
| CX-02 | STU-A cancels Student B's enrollment | 403; unchanged | T-05-18 | NOT RUN |

## 6. Acceptance summary (PO statuses)

| P1 feature | Rows | PO status |
| --- | --- | --- |
| Authentication and authorization | A-01…A-06, R-01…R-05 | PENDING |
| Student management | S-01…S-06 | PENDING |
| Course management | C-01…C-04 | PENDING |
| CourseOffering management | O-01…O-06 | PENDING |
| Enrollment | E-01…E-06, AE-01/02, V-01/02 | PENDING |
| Cross-cutting | X-01…X-04, K-01…K-05 | PENDING |

A feature becomes ACCEPTED only when all its rows PASS on PostgreSQL at the recorded SHA and hosted CI is green on that SHA.

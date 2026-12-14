# Sprint 3 QA Acceptance Report

**Version:** 0.7, 2026-12-14. F-04 scope separated from the P1 decision; F-01 status after the #73 review; PO and architecture acceptance recorded (0.6: native Chrome run and final QA decision on `596221b`; 0.5: delta acceptance on `596221b`; 0.4: re-check on `16c0e66`; 0.3: status on `5478b53`; 0.2, 2026-12-11: first independent run).
**Author:** Ahmet (`ahmetserdar41`), independent QA
**Related Issues:** [#64](https://github.com/mert494/student-information-system/issues/64) (S3-13), [#52](https://github.com/mert494/student-information-system/issues/52) (decisions), [#54](https://github.com/mert494/student-information-system/issues/54) (CI negatives), [#55](https://github.com/mert494/student-information-system/issues/55) (PostgreSQL)
**Test design:** [Sprint3_Test_Strategy_and_Matrix.md](Sprint3_Test_Strategy_and_Matrix.md), Draft 0.8 (115 cases: 94 Ready, 7 Blocked, 14 Deferred)
**Row-level results:** [Sprint3_P1_Demo_Acceptance_Checklist.md](Sprint3_P1_Demo_Acceptance_Checklist.md), Draft 0.2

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
| Candidate PR | [PR #75](https://github.com/mert494/student-information-system/pull/75), Draft, base `codex/ci-postgres-integration` (PR #74) |
| Release-candidate SHA | `5478b53`, tree `71db31030fd06ba6bcc0bcea4ef5984cd4d71301` |
| Hosted CI on this SHA (AD-CI-01) | Run 48839405833: **all SUCCESS**: backend unit, frontend unit, PostgreSQL inventory and 8 PostgreSQL jobs (`postgres-it`, student, course, application, enrollment, authentication, http, runtime-persistence-it) |
| QA local build | Backend `clean verify`: 532 tests, 0 failures; JaCoCo lines 961/1137 = 84.52%, branches 424/557 = 76.12%; HTTP contract 5 and guard 1 PASS. Frontend: 105 tests, lines 385/402 = 95.77% |
| QA runtime | PostgreSQL 18.7 on 127.0.0.1; built backend jar with the `postgres` profile and authentication on; Vite dev server; built-in Chromium 156 browser. **Native Chrome re-run of the UI rows: NOT RUN** as of 2026-12-13 (the Chrome automation extension was not connected; the in-app browser is not counted for UI acceptance, per Mert) |
| Author evidence | Mert, 2026-12-11: PostgreSQL 126/126, health HTTP 5/5. Barış, final C package: PostgreSQL 126/126 (reported by Mert, 2026-12-13; QA has not seen that log). The hosted run above is the QA evidence for these |
| SHA re-check, 2026-12-13 | PR #75 head is still `5478b533853cfaf9e91d37cf3ec4b71173755741`; hosted run 48839405833 still 12/12 green |

## 3. Results by P1 area (QA run on `5478b53`, 2026-12-11)

| Area | Matrix cases | Status | Evidence |
| --- | --- | --- | --- |
| Authentication (FR-01) | T-01-01…05, T-01-07, T-01-15, AT-01 | **PASS**, including the 900 s expiry and an Inactive Account. AT-01 PARTIAL: INSTRUCTOR login checked by HTTP only | Checklist A-01…A-06, X-06; bootstrap negatives below |
| First ADMIN bootstrap (AD-RUNTIME) | T-01-16 | **PASS** for sequential runs: first run creates one ADMIN; second run exit 3 with no change; no console exit 2; no HTTP endpoint (401). Concurrent attempt NOT RUN | Database: one ADMIN, Argon2id hash |
| Authorization (FR-02) | T-02-01…03, T-02-07, T-02-09, T-02-11, T-02-12, AT-05, AT-10 | **PASS** (lookups without a token 401). AT-10 PARTIAL: this build has no ADMIN enrollment list ("Genel yönetici kayıt listesi bu sürümde sunulmaz") | Checklist R-01…R-05, E-05, E-06 |
| Student CRUD (FR-03) | T-03-01…05, T-03-07 | **PASS**; UI field errors MINOR (F-06). T-03-09 PARTIAL (student had no enrollments) | Checklist S-01…S-06 |
| Course CRUD (FR-04) | T-04-01…06, T-04-09 | **PASS**. T-04-07 PARTIAL: `3.555` stored without rounding; 200-character code and name NOT RUN | Checklist C-01…C-04 |
| CourseOffering | T-OF-01…05, T-05-12/13, AT-09 | **PASS**. Note: an Inactive course gives 400, while T-OF-04 notes 409 as Arda's expected code | Checklist O-01…O-06 |
| Enrollment window and time zone | T-05-20 | **PARTIAL**: `+03:00` stored as UTC; a time without an offset gives 400; open, closed and future windows behave correctly. The exact start and end instants NOT RUN | Checklist D4–D5, E-03 |
| Enrollment (FR-05) | T-05-01…05, T-05-07, T-05-09, T-05-14…17, T-05-19, AT-03, AT-08 | **PASS**, including 5 parallel rounds on capacity 1. AT-08 enrollment attempt by HTTP (the student UI does not offer the attempt) | Checklist E, AE, V, X-05 |
| Enrollment cancellation | T-05-18 | **DEFERRED** (PO-CANCEL, 2026-12-11) | — |
| Error bodies and no partial change | T-X-02, T-X-08 | **PASS** for 400, 401, 403, 404 and 409; an unexpected 500 was not triggered | Checklist X-01, X-02 |
| Persistence across restarts | T-X-05, AT-06 | **PASS** (backend and PostgreSQL restarted) | Checklist X-04 |
| Accessibility of the new screens | Checklist §5.10 | **PARTIAL**: K-04 PASS; K-03 and K-05 FAIL (MINOR); K-01/K-02 only partly run. Screen reader (NVDA, T-UI-03) NOT RUN on these screens | F-06, F-09 |
| CI inventory (#71 finding) | AD-CI-01 | **PASS (hosted)**: inventory and `postgres-it` jobs green on `5478b53`; QA did not repeat the inventory locally | F-05 |
| CI negatives (#54) | N1–N7 | Not rechecked in this run | F-04 |
| Grades, advisor approval, prerequisites | T-06, T-07, AT-04, T-05-06 | **DEFERRED** (PO-SCOPE) | — |

## 4. QA findings

| ID | Grade | Area | Finding | Status |
| --- | --- | --- | --- | --- |
| F-01 | MINOR | PR #73 | `--spring.profiles.active=dev` fails to start: DataSource URL not specified | Open, **known limitation, not blocking**: `application-default.properties` is unchanged up to `596221b`; every documented run path and test uses only `default` or `postgres`, and the failure is fail-fast at startup. Recorded in the QA [APPROVE of #73](https://github.com/mert494/student-information-system/pull/73#pullrequestreview-6334921671) on `0a085bd`, 2026-12-14 |
| F-02 | MINOR | PR #73 | Integration test evidence existed only on the author's machine | **Closed by #75**: hosted PostgreSQL jobs green |
| F-03 | MINOR | PR #72 | `aria-invalid` stays set while the user retypes; password placeholder looks like an entered password | Not rechecked in detail; `aria-invalid` is set after a failed login on `5478b53` |
| F-04 | MAJOR (CI process evidence, not a product defect) | #54 | No hosted negative CI evidence: the N1–N7 failure exercises (a broken test or a missing report must turn the CI red) have local evidence only | **Open, tracked in #54. Outside the P1 product scope and not blocking the final P1 acceptance** (see §11) |
| F-05 | MAJOR | PR #71 | `postgres-it` Failsafe also ran `HealthControllerHttpIT`; inventory rejected the duplicate suite ([review](https://github.com/mert494/student-information-system/pull/71#pullrequestreview-6298245332)) | **Fixed in #75** per the hosted run; local inventory re-run NOT RUN |
| F-06 | MINOR | UI, Student and Offering forms | After an invalid submit (client or server), focus goes to `<body>`; no field gets `aria-invalid` or `aria-describedby`; only a form-level message | Open |
| F-07 | MINOR | UI messages | An old success message ("Ders kaydedildi.") stays next to a new 409 error; a 409 message stays after "Kayıtlarımı yenile"; the student offering list is not refreshed after enrolling (a full offering is still offered) | Open |
| F-08 | MINOR | UI and API messages | 409 always says "unique fields, activity, capacity and period" and `details` is empty, so the user cannot tell "full" from "closed"; an end-before-start offering shows "Zorunlu alanlar boş bırakılamaz" (required fields empty) | Open; the PO demo only needs "rejected", so not blocking |
| F-09 | MINOR | UI reflow | At 512 px (200% zoom) and 320 px the session bar is 30 px wider than the viewport; "Çıkış Yap" needs horizontal scrolling | Open |
| F-10 | MINOR | Provisioning | No product path creates an INSTRUCTOR Account: the CLI `instructor` command makes only the Instructor reference, and `AccountProvisioningService` has no caller for that role. QA inserted two INSTRUCTOR Accounts into the test database to run R-03 and E-06. An INSTRUCTOR also gets 403 on its own offerings | **Accepted MVP scope limitation** (PO Nurefşan, [comment](https://github.com/mert494/student-information-system/pull/75#issuecomment-7671699563), 2026-12-13): INSTRUCTOR account provisioning, instructor login and access to own offerings are deferred; backend authorization must stay unchanged. architecture approval by Arda ([AD-F10-01](https://github.com/mert494/student-information-system/pull/75#issuecomment-7674151666), 2026-12-13); authorization rules stay unchanged |
| F-12 | MINOR | UI text | Mixed English text in the Turkish UI ("Course catalog", "4 courses shown", "COURSE CODE"; tab title "SIS technical foundation"); offering lists show IDs ("Ders #9 — Dönem #1") instead of course codes | Open (found in the native Chrome run, 2026-12-14) |
| F-11 | MINOR | UI login | The field says "E-posta veya Kullanıcı Adı" with an e-mail placeholder, but e-mail login returns 401; only the username works | Open |

**Security:** no BLOCKER and no critical security finding. Checked: generic 401 for wrong password and unknown user; forged, edited and `alg: none` tokens rejected; logout revokes the session server-side; the token is kept only in tab memory; mass-assignment fields (`role`, `studentId`) rejected; STUDENT and INSTRUCTOR get 403 on admin calls; no secret, token or hash in responses or logs.

**Product question (not a defect):** Student Number is case-sensitive (`qa-0001` and `QA-0001` are two students), as AD-STU says. Nurefşan may want to confirm this rule.

## 5. Environment notes

- The operator CLI reads passwords only from a real console. Pasting into the hidden password prompt stored a different value on the first attempt; typing worked. QA deleted that one unusable ADMIN row from the test database and bootstrapped again. This is a usability note for the operator runbook, not a product defect.
- Test data and the QA database are local and synthetic. They are deleted after the run.

## 6. Decision

**QA recommendation: ACCEPT the P1 scope on `5478b53`, with conditions.**

- Every P1 row in the checklist ran on PostgreSQL at this SHA. Hosted CI is green on the same SHA. No BLOCKER and no critical security finding.
- Conditions:
  1. the UI rows are repeated in native Chrome on the same SHA (the 15-minute expiry check has already passed);
  2. F-10 (no INSTRUCTOR account path): PO accepted it as an MVP scope limitation on 2026-12-13; architecture approval by Arda ([AD-F10-01](https://github.com/mert494/student-information-system/pull/75#issuecomment-7674151666), 2026-12-13); authorization rules stay unchanged;
  3. the MINOR findings F-06…F-11 are tracked as issues or fixed;
  4. the release is built from this SHA or a later SHA that QA re-checks. A merge that changes the tree needs a new hosted run.
- Not run in this pass, and not blocking in QA's view: concurrent bootstrap, the exact start and end instants of the window, 200-character course text, an unexpected 500, and a screen-reader pass on the new screens. They stay open in the matrix.
- Final acceptance per feature is the PO's decision (checklist §6).

## 7. Status summary, 2026-12-13

Checklist rows on `5478b53` (63 rows): **55 PASS, 4 PARTIAL, 2 FAIL, 0 BLOCKED, 2 DEFERRED**.

- PARTIAL: S-02, S-06 (UI field errors, F-06), K-01, K-02 (keyboard and zoom only partly run).
- FAIL: K-03 (focus after an invalid submit, F-06, MINOR) and K-05 (reflow at 320 px, F-09, MINOR).
- DEFERRED: CX-01, CX-02 (enrollment cancellation, T-05-18, PO-CANCEL).
- NOT RUN: the native Chrome repeat of the UI rows; concurrent bootstrap; exact window start and end instants; 200-character course text; an unexpected 500; screen reader (NVDA) on the new screens; local inventory re-run; #54 negatives.

| Area Mert asked about | Status | Note |
| --- | --- | --- |
| Real ADMIN/STUDENT browser flows | **PASS in the in-app browser; native Chrome NOT RUN** | Same flows also PASS over HTTP |
| Authorization | **PASS** | STUDENT and INSTRUCTOR 403; no token 401 |
| Ownership | **PASS** | A student sees only own enrollments; `studentId` in the body rejected |
| Duplicate and capacity | **PASS** | 409; 5 parallel rounds never exceeded capacity |
| Session revocation | **PASS** | Token after logout 401; expiry 401 |
| Restart persistence | **PASS** | Backend and PostgreSQL restarts |
| Accessibility | **PARTIAL** | K-03, K-05 FAIL (MINOR); NVDA NOT RUN |
| Cancellation | **DEFERRED** | PO decision |

**Blocking findings:** none in the product (no BLOCKER, no MAJOR on `5478b53`, no critical security finding). F-04 (#54, MAJOR) is a CI evidence gap and was not rechecked. The only open acceptance condition from QA's side is the native Chrome repeat of the UI rows (§6, condition 1).

## 8. Re-check on the new head `16c0e66`, 2026-12-13

PR #75 head moved to `16c0e6645b45b072dd8080225caaf70a0734ca2e` (one commit: "docs(api): reconcile approved Sprint3 MVP contract and drift checks").

| Check | Result |
| --- | --- |
| Diff `5478b53..16c0e66` | Only `api/openapi.yaml`, docs, `scripts/validate_openapi.py` and its requirements, `scripts/run_postgres_ci.py` (report folder), `.github/workflows/ci.yml` (artifact path), `backend/pom.xml` (new `mvp-openapi-contract-checks` execution) and the test class `MvpOpenApiContractCheck`. **No change under `backend/src/main` or `frontend/`** (frontend `src` byte-identical) |
| Hosted CI | [Run 49105177954](https://github.com/mert494/student-information-system/actions/runs/49105177954) on `16c0e66`: **12/12 SUCCESS** |
| QA local build | Backend `clean verify`: **PASS**: 532 unit, 5 HTTP contract, 5 `MvpOpenApiContractCheck`, 1 guard; 0 failures; coverage check met. Frontend `npm ci`, build, `test:coverage`: **105 PASS**, lines 95.77% |
| `scripts/validate_openapi.py` | NOT RUN locally (hosted run only) |
| HTTP checks on the `16c0e66` backend (same PostgreSQL data) | **PASS**: 48 of 50 as in the first run; the other 2 gave 409 because the first run had already created that enrollment and course `QA103`, which is the correct duplicate rejection (checked in the database) |
| Native Chrome UI rows | **NOT RUN** yet; planned on `16c0e66` |

**F-10:** accepted by the PO as an MVP scope limitation ([comment](https://github.com/mert494/student-information-system/pull/75#issuecomment-7671699563)); architecture approval by Arda ([AD-F10-01](https://github.com/mert494/student-information-system/pull/75#issuecomment-7674151666), 2026-12-13); authorization rules stay unchanged.

Because the production code is unchanged, the results in §3 and §7 carry over to `16c0e66`. No new finding.

## 9. Delta acceptance on the frozen source `596221b`, 2026-12-13

PR #75 head: `596221b31d3ae3fe6046d7e8f5ca741c8b807797` (one commit after `16c0e66`: "docs: record AD-F10-01 and refresh Sprint 3 readiness").

| Check | Result |
| --- | --- |
| Diff `16c0e66..596221b` | `api/openapi.yaml` (+11: F-10 scope lines under `x-scope`, decision links and a note; no path or schema change) and `docs/sprint3/Sprint3_Submission_Readiness.md`. `backend/src` and `frontend/src` byte-identical to `16c0e66` |
| Hosted CI | [Run 49149086588](https://github.com/mert494/student-information-system/actions/runs/49149086588) on `596221b`: **12/12 SUCCESS** |
| QA local build | Backend `clean verify`: **PASS**: 532 unit, 5 HTTP contract, 5 `MvpOpenApiContractCheck`, 1 guard; 0 failures; coverage check met |
| `scripts/validate_openapi.py` (pinned tools, isolated venv) | **PASS**: 15 paths, 21 operations, 20 schemas, 39 examples. `--self-test` **PASS** with 6 negative controls |
| HTTP checks on the `596221b` backend | **PASS**: same result as on `16c0e66` (48 of 50 as in the first run; 2 correct duplicate 409s from existing data) |
| Final Delivery Manifest, PDF, ZIP | NOT RUN by QA (package integrity is reported by Mert) |
| Native Chrome UI rows | **NOT RUN** yet; planned on `596221b` |

**F-10:** closed as an accepted MVP scope limitation (PO [comment](https://github.com/mert494/student-information-system/pull/75#issuecomment-7671699563) and [AD-F10-01](https://github.com/mert494/student-information-system/pull/75#issuecomment-7674151666)); `api/openapi.yaml` on `596221b` records it under `deferred`.

**Delta decision:** the `16c0e66..596221b` delta is **ACCEPTED** by QA. No new finding. The P1 decision stays conditional only on the native Chrome repeat.

## 10. Native Chrome run and final QA decision, 2026-12-14

**SHA:** `596221b31d3ae3fe6046d7e8f5ca741c8b807797` (PR #75 head, checked before the run). **Browser:** Google Chrome 158.0.8127.109 (64-bit), Windows 11 26H2, Incognito; run by Ahmet by hand. Row results: checklist §8 (N-01…N-18).

**Result: 18 PASS, 0 FAIL, 0 BLOCKED.** ADMIN and STUDENT login and logout, Student, Course and Offering creation, ADMIN and self enrollment, duplicate rejection, full offering not offered, direct URL to an admin page refused, own enrollments only, Back after logout, server-side session revocation, keyboard-only login and 200% zoom all passed. Each create and enroll step was checked in the database.

**Findings, final status:**

| ID | Grade | Final status |
| --- | --- | --- |
| F-06 | MINOR | Open, not blocking (seen again: generic form-level messages) |
| F-07 | MINOR | Open, not blocking (seen again: full #12 stays offered and the 409 message stays until refresh) |
| F-08 | MINOR | Open, not blocking (seen again: one generic 409 text) |
| F-09 | MINOR | Open, not blocking (320 px case not repeated; 200% on a wide window is fine) |
| F-10 | MINOR | **Closed: accepted MVP scope limitation** (PO and AD-F10-01) |
| F-11 | MINOR | Open, not blocking |
| F-12 | MINOR | **New**, open, not blocking (mixed English UI text; IDs instead of codes in offering lists) |

No BLOCKER, no MAJOR product finding, no critical security finding. The only open MAJOR item, F-04, is a #54 CI evidence gap and is separated from the P1 decision in §11.

**Final QA decision: ACCEPT the P1 scope on `596221b`.** All QA conditions in §6 are met: native Chrome repeat done (condition 1), F-10 closed (condition 2), MINOR findings listed here for tracking (condition 3), and the release SHA is `596221b` (condition 4). Not run and not blocking: concurrent bootstrap, exact window instants, 200-character course text, an unexpected 500, NVDA, the 320 px reflow repeat and the delivery package (manifest, PDF, ZIP). Final acceptance per feature stays with the PO.

## 11. Scope of F-04 and of the final P1 acceptance, 2026-12-14

**F-04 is not part of the P1 product acceptance.**

- **What it is:** a gap in the evidence for the CI pipeline itself (#54, S3-03). The failure exercises N1–N7 show that the CI turns red when a test fails or a coverage report is missing. They have local evidence only (Mert's table and Barış's dry-run kit on #54); no hosted negative run is recorded.
- **What it is not:** a defect in the SIS application. It does not change any P1 row result.
- **Why it does not block the final P1 ACCEPT on `596221b`:** the P1 decision rests on positive evidence that ran on that exact SHA: hosted run 49149086588 (12/12 jobs, including 8 PostgreSQL jobs and the `CI result` gate), Barış's independent PostgreSQL acceptance (126/126), QA's local build and HTTP checks, and the native Chrome run (§10). None of these depends on the negative exercises.
- **What stays open:** F-04 remains MAJOR and open in #54 until hosted negative runs are recorded. It is not reported as fixed and is not counted as PASS.

**Acceptance by the other roles on the same SHA `596221b31d3ae3fe6046d7e8f5ca741c8b807797`:**

| Role | Decision | Record |
| --- | --- | --- |
| Architecture (Arda) | APPROVED for the architecture/API-contract scope | [review](https://github.com/mert494/student-information-system/pull/75#pullrequestreview-6333512902), 2026-12-14 |
| Product Owner (Nurefşan) | APPROVED for the stated P1 MVP scope; F-06…F-09, F-11, F-12 acknowledged as tracked MINOR findings; F-10 accepted scope limitation | [review](https://github.com/mert494/student-information-system/pull/75#pullrequestreview-6334365264), 2026-12-14 |

Neither decision authorizes merge, release or submission, and a later commit needs a SHA-specific delta check before these decisions, or this QA decision, are carried forward.

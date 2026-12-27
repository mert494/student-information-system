# Sprint 4 E2E Scenario Specification

| Field | Value |
| --- | --- |
| Document | Browser end-to-end scenarios: test IDs, preconditions, steps and acceptance criteria |
| Version | Draft 0.12, 2026-12-27 |
| Author | Ahmet Serdar Erünsal (QA, `ahmetserdar41`) |
| Related issue | #64 (S3-13 continues in Sprint 4 as S4-05). A dedicated Sprint 4 E2E issue: [TODO] |
| Source baseline | `develop` `f50d76f5a98f377ad9b59b017d9c3d3f20a5ca69` (tree `1fabfd8`); UI texts, routes and API codes below were read from this commit |
| Parent plan | [Sprint 4 QA/E2E work plan](Sprint4_QA_E2E_Work_Plan.md), §6 |
| Status | Draft. Not reviewed. Playwright harness approved (#81, Arda). Implemented so far: E2E-02-b/d (#98) and E2E-15-a…f (#105, #115; carried in #117). No case is accepted yet: acceptance needs a hosted browser run on the final SHA (G-01). See §5.1 and the Grade acceptance matrix in §5.2. |

## 1. Purpose and boundaries

This document fixes, for each of the 15 E2E scenarios listed in §5 (E2E-01…E2E-14 from the work plan §6, and E2E-15 for the Grade workflow, added in Draft 0.7): stable test IDs, preconditions, steps, and the acceptance criteria that QA will apply. It is written so that the tests can be built on the existing Playwright harness without new infrastructure.

- The harness itself (location, config, fixtures) is not in the repository yet. It exists only on Mert's machine. Section 4 states what the harness must provide; it does not prescribe how.
- Out of scope, as agreed: prerequisites, advisor approval and enrollment cancellation. Grades and the Instructor grade workflow were brought into scope by the #60/#64 decisions (FR-06/FR-07) and are covered by E2E-15.
- Concurrency (last-seat races, T-05-07/T-05-08) stays in the PostgreSQL integration tests. E2E checks the UI result only.
- A scenario counts as PASS only after it has really run on the final SHA (§3). Writing it does not count.

## 2. Test ID convention

- **Scenario ID:** `E2E-NN`. E2E-01 … E2E-14 are the work-plan scenarios; E2E-15 is the Grade workflow (FR-06/FR-07). These IDs do not change; a new scenario gets the next free number.
- **Case ID:** `E2E-NN-x`, where `x` is a lower-case letter (`E2E-03-b`). One Playwright `test()` per case. The case ID is the first token of the test title, for example `test('E2E-03-b duplicate Student Number is rejected', …)`, so that JUnit XML and the HTML report can be mapped to this document without a lookup table.
- **Tags:** `@p1` or `@p2` in the title. CI on every PR runs `@p1`; `@p2` runs in a separate job or manually (decision with Barış).
- **Removed cases** keep their ID and are marked "withdrawn" here; IDs are never reused.

## 3. Global acceptance rules (apply to every case)

| Rule | Requirement |
| --- | --- |
| G-01 Final SHA | Acceptance evidence comes from a hosted CI run on the final head SHA (and its tested merge SHA). Local runs are diagnostic only. |
| G-02 No skips | The accepted suite contains no `test.skip`, `test.fixme`, `test.fail` or conditional skip. A skipped case counts as NOT RUN, never as PASS. (Related: the partial-skip CI gap found in the #77 review.) |
| G-03 No retry passes | `retries: 0` for acceptance runs. A case that passes only on retry is reported as FLAKY and is not PASS. Retries may be used only in diagnostic (non-acceptance) runs; those runs are never acceptance evidence. |
| G-04 Independent proof | Every case that changes data also checks the result outside the UI, through the API with the session's own token (captured from the login response, never from web storage). Every negative case checks both the UI message **and** that nothing was stored. |
| G-05 Isolation | Each case creates its own data with a unique per-run suffix (for example the run ID). No case depends on another case's data or order. |
| G-06 No fixed sleeps | Waits only on visible UI state, network responses or role/text locators. No `waitForTimeout`. |
| G-07 Session lifetime | Access tokens live exactly 15 minutes (AD-AUTH-02). A case must finish within one session or log in again; no case may rely on a token older than 15 minutes. |
| G-08 Evidence | JUnit XML for every run; trace, screenshot and video only for failed cases. No passwords, tokens or JWT secret in reports, traces or logs. In the public repository the product suites publish no HTML report, trace or screenshot; §5.4 lists what is published instead. |
| G-09 Locale and time | Browser context: locale `tr-TR`, time zone `Europe/Istanbul`. Assertions use the Turkish UI texts quoted below. |
| G-10 Locators | No CSS class or DOM-structure selectors. Order: `getByRole` (buttons, headings, alerts, status regions), `getByLabel` (form fields), `getByText` only to check that an informational text is visible. Texts use `exact: true`. Rules from the real MvpApp markup on `f50d76f`: (1) the login page has two `role="status"` regions (the MvpApp notice and the always-present LoginView submission status), so a status locator must be filtered by text, for example `getByRole('status').filter({ hasText: 'Oturum kapatıldı.' })`; (2) buttons use `aria-disabled`, not `disabled`, so a busy state is checked with `toHaveAttribute('aria-disabled', 'true')` plus a request count, never `toBeDisabled()`; (3) headings are located with `getByRole('heading', { name, exact: true })` because more than one `h1` can be on the page, and mount focus is checked with `toBeFocused()`; (4) field errors are checked with `getByRole('alert')`, `toHaveAttribute('aria-invalid', 'true')` and `toHaveAccessibleDescription(...)`. Tests start from the real app root (`main.tsx` → MvpApp); the AuthDemo preview page and its `auth-demo-notice` are never used. Agreed with Azra (UI owner) on 2026-12-20. |

## 4. Shared preconditions

### 4.1 Environment (ENV)

| ID | Precondition | Owner / status |
| --- | --- | --- |
| ENV-01 | Frontend built from the tested SHA and served same-origin with `/api/health` and `/api/v1/*` proxied to the backend (Compose Nginx from #78 or `vite preview` with proxy) | Mert/Barış; #78 open |
| ENV-02 | Backend jar from the same SHA, `SPRING_PROFILES_ACTIVE=postgres`, `SIS_AUTH_ENABLED=true`, per-run `SIS_AUTH_JWT_SECRET_BASE64` (≥ 32 random bytes) | Barış |
| ENV-03 | Fresh empty PostgreSQL 18.7 database (same pinned digest as CI) per run; Flyway applies V1–V6 at startup; no reuse of an existing database or volume | Barış |
| ENV-04 | Pinned Playwright 1.66.0 and Chromium build; `@axe-core/playwright` 4.14.1 for E2E-13 | Mert (harness); Arda approval pending |
| ENV-05 | `GET /api/health` returns 200 through the proxy before any case starts | Harness |

### 4.2 Data fixture (DATA)

| ID | Data | Created by |
| --- | --- | --- |
| DATA-01 | One ACTIVE ADMIN account | Provisioning (see BLK-01) |
| DATA-02 | Students A and B, each ACTIVE and linked to its own ACTIVE STUDENT account | Provisioning |
| DATA-03 | One Department, one Academic Term, one Instructor reference | Provisioning |
| DATA-04 | Courses and Offerings needed by a case | The case itself, through the UI or API as ADMIN (G-05) |
| DATA-05 | One INACTIVE STUDENT account (for E2E-02-c only) | **Not needed:** E2E-02-c withdrawn (Draft 0.3) |

Passwords and the JWT secret are generated per run, kept only in process environment or masked CI secrets, and never written to the repository or reports.

### 4.3 Blocking dependencies

| ID | Blocker | Affects | Needed decision / owner |
| --- | --- | --- | --- |
| BLK-01 | The operator CLI (`--operator=` with `bootstrap`, `student`, `department`, `term` or `instructor`) requires an interactive non-echo console (`System.console()`); it exits with code 2 in CI. No other product path creates ADMIN, linked Student accounts, Department, Term or Instructor. | All scenarios | Approved non-interactive test provisioning (S4-04 / D-03). Arda (design), Barış (CI). |
| BLK-02 | Account status can only be set to `ACTIVE` by the product; there is no API or CLI to deactivate an account. | E2E-02-c | Either a test-only provisioning step approved by Arda, or the case stays at unit/integration level and E2E-02-c is withdrawn. **Resolved (Draft 0.3):** E2E-02-c withdrawn by the PO. |
| BLK-03 | The Playwright harness is not in the repository. | All | Mert: open it as a Draft PR so the cases can be built on it and reviewed. |
| BLK-04 | Tool decision. | All | Arda. |
| BLK-05 | E2E CI job in the `CI result` gate. | G-01 | Barış (workflow), QA review. |
| BLK-06 | Restarting only the backend inside the CI job. | E2E-11 | Barış (depends on #78 / S4-03-B). |

## 5. Scenario overview

| ID | Scenario | Priority | Cases | Covers (Sprint 3 IDs) | Extra preconditions |
| --- | --- | --- | --- | --- | --- |
| E2E-01 | Login, logout, Back, reload | P1 | a–e | AT-01, A-01, A-03, T-01-01, T-01-04, N-01, N-07, N-13 | DATA-01, DATA-02 |
| E2E-02 | Same generic login failure | P1 | a–d | A-02, T-01-02, T-01-03 | DATA-01, DATA-05 for c |
| E2E-03 | Student create/edit, duplicate number | P1 | a–d | AT-07, S-01…S-04, N-02, N-03 | DATA-01 |
| E2E-04 | Course create, duplicate code, inactive course | P1 | a–d | AT-02, C-01…C-04, T-OF-04, N-04 | DATA-01, DATA-03 |
| E2E-05 | Offering create, Istanbul time window | P1 | a–c | AT-09, O-01…O-06, T-05-20, N-05 | DATA-01, DATA-03 |
| E2E-06 | ADMIN enrolls on behalf of a student | P1 | a–b | AT-10, AE-01, AE-02, N-06 | DATA-01–03 |
| E2E-07 | STUDENT self-enrollment | P1 | a–d | AT-03, E-01, E-02, N-08…N-11 | DATA-01–03 |
| E2E-08 | Capacity, window and status rules | P1 | a–e | AT-08, E-03, E-04, T-05-03, T-05-05, N-15 | DATA-01–03 |
| E2E-09 | Ownership and role boundaries | P1 | a–d | AT-05, R-01, R-02, R-04, E-05, T-05-09, N-12, N-14, N-16 | DATA-01–03 |
| E2E-10 | Server-side session revocation | P1 | a–c | A-03, T-01-04, N-07, N-13 | DATA-02 |
| E2E-11 | Data survives a backend restart | P2 | a | AT-06, T-X-05 | DATA-01, BLK-06 |
| E2E-12 | Keyboard-only use, visible focus | P1 | a–c | K-01, K-02, N-17 | DATA-01, DATA-02 |
| E2E-13 | Automated axe scan per screen | P1 | a–b | K-03, K-04, test strategy §11 | DATA-01, DATA-02 |
| E2E-14 | Reflow at 320 px and 200% zoom | P2 | a–b | K-05, F-09, N-18 | DATA-01, DATA-02 |
| E2E-15 | Grade lifecycle and access (FR-06/FR-07) | P1 | a–f | #60 decision, PO Grade matrix (6 items), PO INACTIVE decision | DATA-G (§E2E-15) |

Total: 15 scenarios, 52 cases (P1: 13 scenarios, 49 cases; P2: 2 scenarios, 3 cases). E2E-02-c is Deferred (withdrawn in Draft 0.3), so 51 cases are active (P1: 48).

### 5.1 Implementation and evidence status (2026-12-26)

Three kinds of result are kept apart in this table and in §5.2: **local** (run by QA on its own machine from the unmodified source), **QA copy** (run by QA with documented local-only changes, for example Docker replaced by a local PostgreSQL) and **hosted** (GitHub Actions). Only a hosted browser run on the final SHA can make a case PASS (G-01).

| Cases | Implemented in | Local / QA copy result | Hosted browser run | Missing for acceptance |
| --- | --- | --- | --- | --- |
| E2E-02-b, E2E-02-d | #98 `22c36ed`; carried in #117 `84f42c6` | QA copy on #117: 2/2, retry 0, skip 0, verifier PASS ([#117 review](https://github.com/mert494/student-information-system/pull/117#pullrequestreview-6510253909)) | NOT RUN | Hosted run on final SHA (G-01) |
| E2E-15-a…e | #105 `e4f88b3`; carried in #117 `84f42c6` | QA copy on #117: part of 6/6 ×2 ([#117 review](https://github.com/mert494/student-information-system/pull/117#pullrequestreview-6510253909)) | NOT RUN | Hosted run on final SHA (F105-2) |
| E2E-15-f | #115 `366eadf`; carried in #117 `84f42c6` | QA copy on #117: part of 6/6 ×2 ([#115 review](https://github.com/mert494/student-information-system/pull/115#pullrequestreview-6510253483)) | NOT RUN | Hosted run on final SHA (F105-2) |
| E2E-10-c | not yet | — | — | Implementation |
| All other active cases | not yet | — | — | BLK-01 decision (provisioning or an approved synthetic fixture like #105's), then implementation |

The QA copy for #117 changed only: Docker → local PostgreSQL 18.7 (Windows), the installed Chrome channel, and `owned-fixture.ts` using local `psql` instead of `docker exec`. Specs, verifier and inventories were unchanged. Four earlier local attempts failed for environment reasons (Vite cache through a node_modules junction; Docker-only fixture helper) and are not counted.

### 5.2 Grade acceptance matrix (FR-06 / FR-07)

Sources: technical contract [#60 comment 8005720596](https://github.com/mert494/student-information-system/issues/60#issuecomment-8005720596) (Arda), PO decisions [#60 comment 7964232674](https://github.com/mert494/student-information-system/issues/60#issuecomment-7964232674) and [#60 comment 8046418822](https://github.com/mert494/student-information-system/issues/60#issuecomment-8046418822) (PO). All results are for #117 `84f42c6` unless stated.

Column meaning (each kind of result is kept in its own column):
- **API/DB (local)**: QA ran the API and database tests from the unmodified source on native Windows PostgreSQL 18.7 (`grade-persistence-it` 31/31, backend unit 655/655), plus the QA live probes named in the row.
- **API/DB (hosted CI)**: the GitHub Actions job conclusion on `84f42c6` (run 51828554901, `grade-persistence-it` success). QA did not inspect these artifacts, so this is the job result only.
- **Browser (QA copy)**: the E2E case passed in the QA copy described in §5.1 (local, with documented local-only changes).
- **Browser (hosted)**: the #118 hosted browser run (F105-2), judged by the checks in §5.4. NOT RUN for every row; the run has not been started.
- **PO acceptance**: the PO's product acceptance of the row. Not given for any row: the PO's latest record ([#52 comment 8046483225](https://github.com/mert494/student-information-system/issues/52#issuecomment-8046483225)) asks for the documentation and states it is not final product acceptance.
- "n/a (API/DB only)": the rule has no browser case by design; it is not counted as a browser PASS.

| ID | Rule | Expected result | Tests | API/DB (local) | API/DB (hosted CI) | Browser (QA copy) | Browser (hosted) | PO acceptance | Evidence |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| GA-01 | Assigned Instructor sees only assigned offerings and their roster, and can create and read a Grade | `{items}` with exactly the contract fields; first PUT 201 + `Location`; GET 200 | IT `assignedOfferingAndRosterHaveExactWrappersAndFields`, `firstCreateHasLocationVersionZeroAndExplicitNulls`; E2E-15-a | PASS | job success | PASS (E2E-15-a) | NOT RUN | Not given | [#94](https://github.com/mert494/student-information-system/pull/94#pullrequestreview-6497360289), [#117](https://github.com/mert494/student-information-system/pull/117#pullrequestreview-6510253909) |
| GA-02 | Unassigned Instructor cannot read or change another offering's Grades | 403 for roster, GET, PUT and publication; cross-offering denial before existence check; 404 only inside an authorised scope; nothing written | IT `adminStudentUnboundAndUnassignedCannotReadOrMutateGrades`, `crossOfferingDenialPrecedesGradeExistenceAndAuthorizedMissingIs404`; E2E-15-d | PASS | job success | PASS (E2E-15-d) | NOT RUN | Not given | [#94](https://github.com/mert494/student-information-system/pull/94#pullrequestreview-6497360289), [#117](https://github.com/mert494/student-information-system/pull/117#pullrequestreview-6510253909) |
| GA-03 | Access follows the live account, role, Instructor binding, assignment and session | Role/binding/assignment change takes effect at once; missing, revoked or inactive session 401 | IT `liveRoleBindingAssignmentAndSessionChangesInvalidateAccess`, `revokedInactiveAndMissingSessionsAre401` | PASS | job success | n/a (API/DB only) | n/a (API/DB only) | Not given | [#94](https://github.com/mert494/student-information-system/pull/94#pullrequestreview-6497360289) |
| GA-04 | At most one Grade per Registration | Second create 409; two concurrent first creates give one 201 and one 409 with one audit row; a direct second `grade` row for the same registration is rejected by the database; nothing else written | IT `existingPutRequiresVersionAndStaleOrDuplicateCreateCannotWrite`, `concurrentFirstCreatesSerializeToOne201AndOne409`, `databaseRangeScaleVersionStateAndUniqueConstraintsRejectInvalidRows`; QA live probe on #94 `865133d` (8 concurrent first PUTs: one 201, seven 409, one CREATE audit, 3/3) | PASS | job success | n/a (API/DB only) | n/a (API/DB only) | Not given | [#94](https://github.com/mert494/student-information-system/pull/94#pullrequestreview-6497360289) |
| GA-05 | Value 0–100, at most two decimals, never rounded | `0.00` and `100.00` accepted; `-0.01`, `100.01`, `1.001`, `1.230` and `0.000` 400 over HTTP and rejected by the database (no rounding); strings and coerced values 400; nothing stored | Unit `GradeTest` (range/scale), `GradeJsonDecoderTest`; IT `httpRangeAndScaleBoundariesRejectWithoutRounding`, `databaseRangeScaleVersionStateAndUniqueConstraintsRejectInvalidRows`, `auditValueChecksRejectExcessScale` | PASS | job success | n/a (API/DB only) | n/a (API/DB only) | Not given | [#94](https://github.com/mert494/student-information-system/pull/94#pullrequestreview-6497360289) |
| GA-06 | A new Grade is a DRAFT | 201, `DRAFT`, version 0, `publishedValue` and `publishedAt` explicit `null`; a reason on any never-published operation is 400 | IT `firstCreateHasLocationVersionZeroAndExplicitNulls`, `reasonIsRejectedOnEveryNeverPublishedOperation`; E2E-15-a | PASS | job success | PASS (E2E-15-a) | NOT RUN | Not given | [#94](https://github.com/mert494/student-information-system/pull/94#pullrequestreview-6497360289) |
| GA-07 | Only the assigned Instructor publishes; publication is versioned and not repeatable | POST `{version}` 200 → `PUBLISHED`, version +1, one PUBLISH audit row; missing/malformed body 400; stale 409; repeat publication 409 with no version or audit change | IT `publicationHasRequiredVersionAndRejectsStaleAndRepeatWithoutMutation`, `correctionBackToPublishedValueHasCoherentStateAndRepeatPublishIsRejected`; Unit `repeatedPublicationIsRejectedWithoutChangingImmutableAggregate`; E2E-15-a | PASS | job success | PASS (E2E-15-a) | NOT RUN | Not given | [#94](https://github.com/mert494/student-information-system/pull/94#pullrequestreview-6497360289) |
| GA-08 | No silent overwrite of a concurrent change | Existing-Grade PUT without version 428; stale version 409; UI locks the editor until an explicit reload; no automatic resend; nothing written | IT `existingPutRequiresVersionAndStaleOrDuplicateCreateCannotWrite`, `concurrentStaleWritersCannotSilentlyOverwrite`; E2E-15-b (409), E2E-15-c (428) | PASS | job success | PASS (E2E-15-b, -c) | NOT RUN | Not given | [#94](https://github.com/mert494/student-information-system/pull/94#pullrequestreview-6497360289), [#105](https://github.com/mert494/student-information-system/pull/105#pullrequestreview-6499312359) |
| GA-09 | Student sees only their own published Grades | `GET /api/v1/me/grades` returns only `value` from `published_value` and `publishedAt`; no draft, status, reason or audit; a DRAFT is not listed; another student sees "Henüz yayımlanmış bir notunuz bulunmuyor." and gets 403 on the instructor route | IT `correctionsRequireReasonAndStudentSeesOnlyPreviousPublishedSnapshot`; E2E-15-a, E2E-15-d | PASS | job success | PASS (E2E-15-a, -d) | NOT RUN | Not given | [#94](https://github.com/mert494/student-information-system/pull/94#pullrequestreview-6497360289), [#105](https://github.com/mert494/student-information-system/pull/105#pullrequestreview-6499312359) |
| GA-10 | A correction of a published Grade needs a reason | Missing, blank, Unicode-whitespace-only or NUL-containing reason 400 with nothing written; valid Unicode text kept | IT `correctionsRequireReasonAndStudentSeesOnlyPreviousPublishedSnapshot`; Unit `everyCorrectionAfterPublicationNeedsReason`, `unicodeWhitespaceOnlyCorrectionReasonsAreRejected`, `rejectsNulReasonBeforeCallingTheGradeService`; QA live probe | PASS | job success | PASS (reason entered in E2E-15-a) | NOT RUN | Not given | [#107](https://github.com/mert494/student-information-system/pull/107#pullrequestreview-6501463007), [#94](https://github.com/mert494/student-information-system/pull/94#pullrequestreview-6497360289) |
| GA-11 | The previous published value stays visible until republication | During `CORRECTION_PENDING` the student sees the old value; a second pending correction keeps the last published value and time; after republication the new value | IT `correctionsRequireReasonAndStudentSeesOnlyPreviousPublishedSnapshot`, `secondPendingCorrectionRetainsLastPublishedValueAndTimestamp`; E2E-15-a | PASS | job success | PASS (E2E-15-a: 75 kept, 90 only after republish) | NOT RUN | Not given | [#94](https://github.com/mert494/student-information-system/pull/94#pullrequestreview-6497360289), [#117](https://github.com/mert494/student-information-system/pull/117#pullrequestreview-6510253909) |
| GA-12 | ADMIN cannot read or change Grade values | No "Not yönetimi"/"Notlarım" navigation; both deep links show "Bu sayfaya erişiminiz yok."; all Grade reads and mutations 403 | IT `adminStudentUnboundAndUnassignedCannotReadOrMutateGrades`; E2E-15-e | PASS | job success | PASS (E2E-15-e) | NOT RUN | Not given | [#94](https://github.com/mert494/student-information-system/pull/94#pullrequestreview-6497360289), [#117](https://github.com/mert494/student-information-system/pull/117#pullrequestreview-6510253909) |
| GA-13 | Every change is audited | CREATE, UPDATE, PUBLISH rows with server-side actor and time, old/new values and states, and the correction reason; written in the same transaction | IT `auditRecordsActorValuesStatesAndSamePhysicalTransaction`; E2E-15-a (database inventory outside the UI) | PASS | job success | PASS (inventory 5/12/4/2/7 after a…f) | NOT RUN | Not given | [#94](https://github.com/mert494/student-information-system/pull/94#pullrequestreview-6497360289), [#115](https://github.com/mert494/student-information-system/pull/115#pullrequestreview-6510253483) |
| GA-14 | Audit cannot be lost or changed | An audit insert failure rolls back the Grade change; runtime role has no UPDATE/DELETE on `grade_audit`; the trigger also rejects them for the owner; FK deletes are RESTRICT | IT `auditInsertFailureRollsBackCreateUpdateAndPublication`, `runtimeAuditPrivilegesAndOwnerDefenseRejectMutation`, `gradeAndAuditForeignKeysRestrictDeletesAndNoArtificialGradesExist` | PASS | job success | n/a (API/DB only) | n/a (API/DB only) | Not given | [#94](https://github.com/mert494/student-information-system/pull/94#pullrequestreview-6497360289) |
| GA-15 | INACTIVE CourseOffering: no Grade changes | Create, update, publish and republish 403 with Grade, version and audit unchanged; published value still visible to its student; a deactivation committed while a change waits is re-checked; the offering lock orders both cases | IT `inactiveOffering*` (5), `committedDeactivationWhileGradeWaitsIsRecheckedBeforeMutation`, `gradeOfferingLockSerializesConcurrentDeactivationUntilMutationCommits`; E2E-15-f; QA live and lock probes on the #117 jar | PASS | job success | PASS (E2E-15-f) | NOT RUN | Not given | [#111](https://github.com/mert494/student-information-system/pull/111#pullrequestreview-6510252786), [#115](https://github.com/mert494/student-information-system/pull/115#pullrequestreview-6510253483), [#117](https://github.com/mert494/student-information-system/pull/117#pullrequestreview-6510253909) |
| GA-16 | Strict request and error contract | Unknown or client-owned fields 400; the four-field Error DTO without internals; no POST/PATCH/`/publish` aliases; `no-store` headers | IT `unknownAndMalformedFieldsAre400AndErrorDtoIsSanitized`, `aliasesRemainUnimplementedAndSecurityHeadersAreNoStore` | PASS | job success | n/a (API/DB only) | n/a (API/DB only) | Not given | [#94](https://github.com/mert494/student-information-system/pull/94#pullrequestreview-6497360289) |
| GA-17 | OpenAPI and controller match | Six canonical routes and DTOs as in the contract; `INVALID_STATE` and `PRECONDITION_REQUIRED` in `Error.code` | `MvpOpenApiContractCheck` | PASS | job success | n/a (API/DB only) | n/a (API/DB only) | Not given | [#93](https://github.com/mert494/student-information-system/pull/93#pullrequestreview-6497360607), [#94](https://github.com/mert494/student-information-system/pull/94#pullrequestreview-6497360289) |

**Reading the matrix:** every row passes the API/DB tests locally on `84f42c6` and its hosted CI job is green, but **no row is accepted** yet. A row is accepted only when its API/DB results hold, its browser case (if any) is PASS in the hosted run, and the PO has accepted it; QA records each of these separately and does not infer one from another. Rows marked "n/a (API/DB only)" are covered at API and database level only; this is a deliberate choice (they are not visible in the UI or cannot be driven safely through it), not a gap hidden as PASS. Frontend acceptance is a separate decision and is not given by this matrix.

### 5.3 Deferred scope and earlier findings

| Item | Status | Source |
| --- | --- | --- |
| E2E-02-c (log in with an INACTIVE account) | **Deferred**: the product has no account deactivation feature. Not run and not counted as PASS. | PO decision 2026-12-19, recorded on GitHub in [#52 comment 8046483225](https://github.com/mert494/student-information-system/issues/52#issuecomment-8046483225); Draft 0.3 |
| Multiple assessment records per registration, weighted averages, enrollment cancellation and re-enrollment | **Deferred**: named by the PO as deferred scope. No E2E case. | [#52 comment 8046483225](https://github.com/mert494/student-information-system/issues/52#issuecomment-8046483225) |
| Prerequisites, advisor approval | **Deferred**: out of scope for this release (§1). No E2E case. | Sprint 4 scope agreement |
| Reactivating an INACTIVE offering | **Not covered**: not part of the PO INACTIVE decision; not tested. | [#111 review](https://github.com/mert494/student-information-system/pull/111#pullrequestreview-6510252786) |
| F-08 (generic 409 message) | **MINOR, Open** as in the Sprint 3 QA report; PO accepted it (relayed by Mert, 2026-12-19); the PO requires its original description and evidence to stay, not shown as fixed or closed without separate verification. Kept separate from technical QA: not re-tested on `84f42c6`. | [Sprint 3 QA report](../sprint3/Sprint3_QA_Acceptance_Report.md); [#52 comment 8046483225](https://github.com/mert494/student-information-system/issues/52#issuecomment-8046483225) |
| F-11 (e-mail login returns 401) | **MINOR, Open** as in the Sprint 3 QA report; PO accepted it (relayed by Mert, 2026-12-19); the PO requires its original description and evidence to stay, not shown as fixed or closed without separate verification. Kept separate from technical QA: not re-tested on `84f42c6`. | [Sprint 3 QA report](../sprint3/Sprint3_QA_Acceptance_Report.md); [#52 comment 8046483225](https://github.com/mert494/student-information-system/issues/52#issuecomment-8046483225) |
| F117-1 (CourseList Vitest race) | **MINOR, Open**: test synchronisation defect; the first 104/105 run stays recorded as FAIL. | [#117 review](https://github.com/mert494/student-information-system/pull/117#pullrequestreview-6510253909) |

### 5.4 Hosted browser evidence: what QA checks (F105-2)

The hosted run comes from the pilot workflow in #118 (`product-e2e.yml`), pinned to `SOURCE_SHA` = #117 `84f42c6`. The repository is public, so the run publishes only `junit.xml`, `execution.json`, `source.json`, `inactive-proof.json`, `run-facts.json` and `SHA256SUMS` per suite. `results.json`, `run.json`, the HTML report, traces and screenshots stay on the runner because they can hold session tokens or typed passwords. The full verifier (`scripts/verify_playwright_evidence.py` of the pinned source) therefore runs only inside the job; QA cannot re-run it on the artifact.

A row in §5.1 or §5.2 becomes hosted-browser PASS only when every check below holds. QA records which checks were made on the published files and which rest on the job log.

| # | Check | Where |
| --- | --- | --- |
| H-01 | The run was started by the `run-product-e2e` label on #118 and finished `success`; the label actor and time are on the PR. | Run page, PR timeline |
| H-02 | The job log shows the checkout of `84f42c63193f6f4087d193c2f5bd6235f7d7cdd8`, a clean tree, and the recorded tool versions. | Job log |
| H-03 | The synthetic run passes and its negative control fails with exit 1. | Job log, job summary |
| H-04 | The job summary shows the in-job verifier PASS for `anonymous` (2 cases) and `grade` (6 cases, including the exact INACTIVE case), and a passed credential and recording scan. | Job summary |
| H-05 | The artifact digest from the API matches the downloaded file, and every file matches `SHA256SUMS`. | Artifact, recomputed by QA |
| H-06 | `run-facts.json` and `execution.json` carry `headSha` = `84f42c6…`, the same `runId` (`gha-<run_id>-<attempt>-anon` / `-grade`) and one `invocationId` per suite. | Published files |
| H-07 | `junit.xml`: 2 and 6 test cases, names equal to the inventories of the pinned source, 0 failures, errors, skipped. | Published files |
| H-08 | `execution.json`: `retries` 0, `workers` 1, one passed event with `retry` 0 per case. | Published files |
| H-09 | `inactive-proof.json` has the same `runId`, `invocationId` and `headSha`; four operations (create, update, publish, republish), each 403 `FORBIDDEN` with `beforeSha256` = `afterSha256` = `snapshotSha256`; `uiWrites` 2; `ui403Observed`, `studentPublishedSnapshotPreserved` and `otherStudentItemsEmpty` true. | Published files |

Checks H-05…H-09 are a partial independent re-check made by QA. They do not replace the in-job verifier: the flaky and skipped counts of `results.json` are seen only through H-04. A green job without H-05…H-09 is not product E2E acceptance.

## 6. Scenario details

UI texts are quoted exactly as on `f50d76f`. "API" means a request with the given account's own token through the same origin. Status codes are those of [`api/openapi.yaml`](../../api/openapi.yaml).

### E2E-01 Login, logout, Back and reload (P1)

| Case | Steps | Acceptance |
| --- | --- | --- |
| E2E-01-a | Log in as ADMIN. | Heading "Ana sayfa" is shown. The navigation contains exactly "Ana sayfa", "Öğrenciler", "Dersler", "Ders açılışları", "Kayıt işlemleri". |
| E2E-01-b | Log in as Student A. | The navigation contains exactly "Ana sayfa" and "Kayıt işlemleri". |
| E2E-01-c | Log in as ADMIN, capture the token, click logout. | Status "Oturum kapatıldı." and the login form are shown. API `GET /api/v1/students` with the captured token returns 401. |
| E2E-01-d | After E2E-01-c, press browser Back twice. | Only the login form is visible; no protected content (no list, no navigation) appears, and no `/api/v1` request returns 200. |
| E2E-01-e | Log in as Student A, reload the page. | The login form is shown again (token kept only in tab memory, as the UI states). |

### E2E-02 Same generic login failure (P1)

| Case | Steps | Acceptance |
| --- | --- | --- |
| E2E-02-a | Log in with ADMIN's username and a wrong password. | Alert "Geçersiz kullanıcı adı/e-posta veya şifre." (`LoginView` `GENERIC_LOGIN_ERROR`; `MvpApp` stores "Giriş başarısız." but `LoginView` uses it only as a flag and never shows it) and no other notice. `POST /api/v1/auth/login` returns 401. |
| E2E-02-b | Log in with an unknown username. Exact criteria in §6.1. | See §6.1. When DATA-01 exists, E2E-02-a also asserts that its 401 body equals the E2E-02-b body apart from `requestId` (no account enumeration). |
| E2E-02-c | Log in as the INACTIVE account (DATA-05). | **Deferred (withdrawn, out of scope).** The PO decided on 2026-12-19 (recorded in [#52 comment 8046483225](https://github.com/mert494/student-information-system/issues/52#issuecomment-8046483225)) that the current product has no account deactivation feature, so this case is not tested. Authentication and RBAC checks stay in scope. |
| E2E-02-d | Double submit while the login request is pending. Exact criteria in §6.2. | See §6.2. |

#### 6.1 E2E-02-b: unknown username (exact acceptance)

| Item | Requirement |
| --- | --- |
| Backend | Real frontend and real backend with PostgreSQL. No `route.fulfill`, no mocked response. |
| Role and data | Anonymous user; no account is needed. Username `e2e-unknown-<runId>`, which must not exist (G-05); password any non-empty dummy value, for example `Wrong-Pass-1`. No real password in the test or report (G-08). |
| Steps | 1. Open the app root `/` (MvpApp, not AuthDemo). 2. `getByLabel('E-posta veya Kullanıcı Adı', { exact: true })` → fill the username. 3. `getByLabel('Şifre', { exact: true })` → fill the password. 4. Press Enter in the password field. 5. Wait for the login response. |
| API | Exactly **1** `POST /api/v1/auth/login` with JSON body keys exactly `username` and `password`. Response **401**, `Content-Type: application/json`, `Cache-Control: no-store`, body keys exactly `code`, `message`, `details`, `requestId` with `code` = `UNAUTHENTICATED`, `message` = `Authentication is required`, `details` = `[]`, `requestId` a UUID. No `accessToken`. **0** other `/api/v1` requests during the case. |
| UI | Exactly one `getByRole('alert')` with exact text "Geçersiz kullanıcı adı/e-posta veya şifre." (the text "Giriş başarısız." must not be visible). Both fields: `aria-invalid="true"` and `toHaveAccessibleDescription('Geçersiz kullanıcı adı/e-posta veya şifre.')`. Submit button text "Giriş Yap" with `aria-disabled="false"`; form `aria-busy="false"`. No other status text: the only `role="status"` region is the empty LoginView submission status. Typed username kept; URL unchanged; no navigation and no session bar ("Oturum bilgisi" heading absent). |
| PASS | Every API and UI line above holds in one run with `retries: 0` (G-03). |
| FAIL | Any other status code; a 200 or a token; more than one login request; any other `/api/v1` request; a missing, different or second alert; a visible server message or "Giriş başarısız."; `aria-invalid` not `true` or description not linked; the session bar appears. A 5xx or network error is FAIL (environment), never PASS. |

Observed on `f50d76f` with the local QA stack on 2026-12-20 (diagnostic, not acceptance evidence): every line above held.

#### 6.2 E2E-02-d: double submit while pending (exact acceptance)

| Item | Requirement |
| --- | --- |
| Backend | Real frontend and real backend. To make the pending window deterministic, the test **holds** the login request with `page.route('**/api/v1/auth/login', …)` and releases it with `route.continue()` once the pending checks are done. `route.fulfill()` or `route.abort()` is not allowed: the response must come from the real backend. No `waitForTimeout` (G-06). |
| Role and data | Same as §6.1 (anonymous, unknown username `e2e-unknown-<runId>`). The case asserts single-flight, not login success, so no account is needed. |
| Steps | 1. Fill both fields as in §6.1. 2. Press Enter (request 1 is held). 3. While held: press Enter again, click the submit button once, and try to type one character into the password field. 4. Run the pending checks. 5. Release the request. 6. Wait for the alert. |
| API | Exactly **1** `POST /api/v1/auth/login` seen by the browser over the whole case, also after the release. The single response is 401 as in §6.1. |
| UI while pending | Button text "Giriş yapılıyor..." and `aria-disabled="true"` (not `disabled`, so do not use `toBeDisabled()`); form `aria-busy="true"`; status region (filtered by text) "Giriş isteği işleniyor."; both fields `readOnly` and `aria-disabled="true"`; field values unchanged (password length unchanged after the typing attempt); no alert visible. |
| UI after release | Same final state as §6.1: one alert, button "Giriş Yap" with `aria-disabled="false"`, form `aria-busy="false"`, status region empty, fields editable again with values kept. |
| PASS | All lines hold in one run with `retries: 0`. |
| FAIL | A second login request; any field value changed while pending; the button or form not marked busy; the busy state never ends; any alert while pending; any mocked or aborted response. |

Observed on `f50d76f` with the local QA stack on 2026-12-20, holding the request in the page (diagnostic, not acceptance evidence): one request, busy state and readOnly fields as above, final state as in §6.1.

### E2E-03 Student create and edit, duplicate number (P1)

| Case | Steps | Acceptance |
| --- | --- | --- |
| E2E-03-a | As ADMIN, open "Öğrenciler", fill "Öğrenci numarası", "Ad", "Soyad", "E-posta", save. | Status "Öğrenci kaydedildi."; the new row appears in "Öğrenci listesi" with "Aktif". API `GET /api/v1/students` contains it with the same values. |
| E2E-03-b | Create a second student with the same Student Number. | Message "İşlem çakıştı. …" (409). API: the student count and the first student's data are unchanged. |
| E2E-03-c | Edit the student from case a: change the surname and set the status to passive. | "Öğrenci numarası" is read-only in the edit form. Row shows the new surname and "Pasif"; API returns the same. |
| E2E-03-d | Submit the create form with a required field empty. | Message "Alanları kontrol edin. Zorunlu alanlar boş bırakılamaz." (400); nothing stored. |

### E2E-04 Course create, duplicate code, inactive course (P1)

| Case | Steps | Acceptance |
| --- | --- | --- |
| E2E-04-a | As ADMIN, open "Dersler", fill "Ders kodu", "Ders adı", "Yerel kredi", "AKTS kredisi", department, save. | Status "Ders kaydedildi."; the course appears in the list. API `GET /api/v1/courses` returns the same code, name and credits, with decimal credits unchanged (no float rounding). |
| E2E-04-b | Create another course with the same code. | 409 message; API: no second course with that code. |
| E2E-04-c | Set the course from case a to inactive, open "Ders açılışları". | The course is not offered in the "Aktif ders" select. |
| E2E-04-d | API: `POST /api/v1/course-offerings` for the inactive course. | Rejected with the contract's error (400 for a non-ACTIVE course); API: no offering stored. |

### E2E-05 Offering with an Istanbul time window (P1)

| Case | Steps | Acceptance |
| --- | --- | --- |
| E2E-05-a | As ADMIN, create an offering: active course, term, instructor, "Kontenjan" 2, start and end as ISO-8601 with `+03:00`. | Status "Ders açılışı kaydedildi.". Reading it back with "Getir" shows the same values in "Ders açılışı sonucu". API `GET /api/v1/course-offerings/{id}` returns instants equal to the entered times (same instant, timezone-aware comparison). |
| E2E-05-b | Create an offering whose end is before its start. | 400 message; nothing stored. |
| E2E-05-c | Create an offering with capacity 0. | 400 message; nothing stored. |

### E2E-06 ADMIN enrolls on behalf of a student (P1)

| Case | Steps | Acceptance |
| --- | --- | --- |
| E2E-06-a | As ADMIN, open "Kayıt işlemleri" ("Öğrenci adına kayıt"), choose Student A and an open offering, submit. | Status "Kayıt oluşturuldu: #<id> — Öğrenci #<A>". As Student A, the enrollment appears in "Kendi kayıtlarım". |
| E2E-06-b | Repeat the same enrollment. | 409 message; Student A still has exactly one enrollment for that offering. |

### E2E-07 STUDENT self-enrollment (P1)

| Case | Steps | Acceptance |
| --- | --- | --- |
| E2E-07-a | Log in as Student A, open "Kayıt işlemleri". | Heading "Kayıtlarım"; "Henüz kaydınız yok." for a fresh student. |
| E2E-07-b | Open the offering selection. | Only currently eligible offerings are listed (ACTIVE, window open, capacity left, not already enrolled), matching API `GET /api/v1/course-offerings` for Student A. |
| E2E-07-c | Choose an open offering, submit "Kayıt oluştur". | Status "Kayıt oluşturuldu: #<id> — Öğrenci #<A>"; the row appears in "Kendi kayıtlarım"; API `GET /api/v1/enrollments` returns it. |
| E2E-07-d | API: repeat the same enrollment with Student A's token. | 409; still one enrollment. (The UI no longer offers the offering, by E2E-07-b.) |

### E2E-08 Capacity, window and status rules (P1)

| Case | Steps | Acceptance |
| --- | --- | --- |
| E2E-08-a | Offering with capacity 1; Student A enrolls. Log in as Student B. | The full offering is not listed for B. API `POST /api/v1/enrollments` for it with B's token returns 409; still one enrollment. |
| E2E-08-b | Offering whose window ended in the past. | Not listed for Student A; API enrollment returns 409. |
| E2E-08-c | Offering whose window starts in the future. | Not listed; API enrollment returns 409. |
| E2E-08-d | INACTIVE offering. | Not listed; API enrollment returns 409. |
| E2E-08-e | ADMIN sets Student B to passive, then tries "Öğrenci adına kayıt" for B. | 409 message; no enrollment stored. |

### E2E-09 Ownership and role boundaries (P1)

| Case | Steps | Acceptance |
| --- | --- | --- |
| E2E-09-a | Students A and B each have one enrollment. Log in as A. | "Kendi kayıtlarım" shows only A's enrollment. |
| E2E-09-b | API with A's token: `GET /api/v1/enrollments/{B's enrollment id}`. | 403 without B's data in the body. A non-existent ID gives 404. |
| E2E-09-c | API with A's token: `POST /api/v1/students/{B}/enrollments`. | 403; nothing stored for B. |
| E2E-09-d | As A, open `#/students`, `#/courses` and `#/offerings` directly. | "Bu sayfaya erişiminiz yok." on each; no student, course or offering data is rendered. Any `/api/v1/students` call made with A's token returns 403. |

### E2E-10 Server-side session revocation (P1)

| Case | Steps | Acceptance |
| --- | --- | --- |
| E2E-10-a | Context 1: log in as A, capture token T1. Context 2: use T1 through the API (200). Context 1: log out. Context 2: use T1 again. | The second call returns 401. |
| E2E-10-b | Context 3: separate login as A (token T2) before the logout in case a. | After the logout of T1, T2 still works (200): revocation is per session, not per account. |
| E2E-10-c | Tab A: log in as A and capture token T1 from the login response. Context B: `POST /api/v1/auth/logout` with T1 (no UI). Tab A: open "Kayıt işlemleri" (any action that calls the API). | The API call returns 401 and the UI shows heading "Oturum Süresi Doldu" (focused) with the button "Tekrar Giriş Yap"; no protected data is rendered. No `page.route` or other mocked response: a faked 401 is not acceptance evidence. The 15-minute timer path may additionally be checked with `page.clock`, recorded as a separate observation. |

### E2E-11 Data survives a backend restart (P2)

| Case | Steps | Acceptance |
| --- | --- | --- |
| E2E-11-a | As ADMIN, create a student and a course. Restart only the backend (same database, same JWT secret). Log in again. | The student and course are listed with the same values. The previous token is not required to work. **Blocked by BLK-06.** |

### E2E-12 Keyboard-only use and visible focus (P1)

| Case | Steps | Acceptance |
| --- | --- | --- |
| E2E-12-a | Login page with keyboard only. | The first Tab reaches "İçeriğe geç"; then identifier, password and the submit button in that order; Enter submits; no keyboard trap. |
| E2E-12-b | As ADMIN, using only the keyboard, move through the navigation and create a course. | The course is created (API check). Every focused control has a visible focus indicator (non-empty outline or box-shadow in the computed style). |
| E2E-12-c | As Student A, keyboard only, enroll in an open offering. | Enrollment created (API check); focus is never lost to `body` after an action. |

### E2E-13 Automated axe scan (P1)

| Case | Steps | Acceptance |
| --- | --- | --- |
| E2E-13-a | Scan with axe tags `wcag2a`, `wcag2aa`, `wcag21a`, `wcag21aa`, `wcag22aa`: login, login error, ADMIN home, "Öğrenciler", "Dersler", "Ders açılışları", "Öğrenci adına kayıt", access denied. | Zero violations. Any exclusion must be listed in this document with a reason and an Arda or PO decision. |
| E2E-13-b | Same scan for Student A: home, "Kayıtlarım" (empty and with one row), session-expired panel. | Zero violations. |

Automated axe checks cover only part of WCAG 2.2; the manual checks in #67 (Azra) are still needed.

### E2E-14 Reflow at 320 px and 200% zoom (P2)

| Case | Steps | Acceptance |
| --- | --- | --- |
| E2E-14-a | Viewport 320 × 256 CSS px; visit every screen of E2E-13. | No horizontal scrolling (`document.documentElement.scrollWidth <= clientWidth`) and no clipped control. |
| E2E-14-b | Viewport 640 × 400 CSS px (a 1280 × 800 window at 200% zoom); same screens. | Same as E2E-14-a. |

F-09 is an open MINOR finding in this area. E2E-14 is expected to fail until F-09 is fixed or the PO re-accepts it. It must not be marked `test.fail` to make it green (G-02).

### E2E-15 Grade lifecycle and access (P1)

**DATA-G (fixture):** a fresh database with only synthetic data created by the runner: accounts `e2e-instructor` (assigned to offering 1), `e2e-other-instructor` (not assigned), `e2e-student` (registration 1 in offering 1), `e2e-other-student`, `e2e-admin`; zero sessions, grades and audit rows at start. Backend runtime connections use `SET ROLE sis_grade_runtime`. This fixture is test data, not provisioning acceptance (BLK-01 stays open for the other scenarios).

| Case | Steps | Acceptance |
| --- | --- | --- |
| E2E-15-a | Instructor: "Not yönetimi" → student → enter 70, "Taslak Kaydet"; change to 75, "Notu Güncelle"; "Notu Yayımla". Student (second page) checks "Notlarım". Instructor enters 90 with "Düzeltme gerekçesi", "Notu Güncelle". Student checks again. Instructor "Notu Yayımla". Student checks again. | Responses: PUT 201 (version 0, no published value), PUT 200 (version 1), POST 200 `PUBLISHED`; correction PUT 200 `CORRECTION_PENDING` with published value 75, and the editor note shows 75. Student sees 75 after the first publish and still 75 (never 90, never the status or the reason) while the correction is pending; 90 after republish. Audit (outside the UI): CREATE, UPDATE, PUBLISH, UPDATE with reason, PUBLISH, in that order. |
| E2E-15-b | Instructor opens the grade; the same grade is changed through the API with the current version (91). In the UI enter 92 with a reason, "Notu Güncelle". | PUT 409; alert contains 409; "Notu Güncelle" disabled; "Not kaydını yeniden yükle" restores 91 and re-enables the button. Nothing written for 92. |
| E2E-15-c | Same as b, but the outgoing PUT has its `version` removed (request modified with `route.continue`, never `fulfill`). | Real backend PUT 428; alert contains 428; editor locked; reload shows 91; no automatic resend; API: draft 91, published 90. Nothing written for 93. |
| E2E-15-d | `e2e-other-instructor`: API GET students of offering 1; GET, PUT and POST publication on the grade. Then `e2e-other-student` opens "Notlarım" and calls GET on the grade. | All five API calls 403. Other student sees "Henüz yayımlanmış bir notunuz bulunmuyor." and no grade data. |
| E2E-15-e | `e2e-admin`: no "Not yönetimi"/"Notlarım" navigation; open `#/instructor/grades` and `#/me/grades` directly; API GET `/api/v1/me/grades`, instructor offerings, students, the grade; PUT and POST publication. | Both deep links show exactly "Bu sayfaya erişiminiz yok."; all six API calls 403. |
| E2E-15-f | Starts from the state after a–e (draft 91, published 90, `CORRECTION_PENDING`, version 5). Setup outside the UI: two extra registrations in offering 1, one DRAFT (65) created through the API, then offering 1 set to `INACTIVE`. Instructor tries: first create on the empty registration (API); correction to 92 with a reason in the UI ("Notu Güncelle"); republication in the UI ("Notu Yayımla"); publication of the DRAFT (API). Student checks "Notlarım". | All four requests 403 `FORBIDDEN`; the snapshot of Grade, version and audit is identical before and after each one (`inactive-proof.json`); the UI shows a 403 alert, the note still shows 90, and exactly two UI writes are sent (no automatic resend); the student still sees 90; the other student still sees `{ items: [] }`. |

PASS for E2E-15: all six cases in one run with `retries: 0`, no skips, the `--suite grade` verifier PASS (six exact cases and the INACTIVE proof), and the final database inventory (5/12/4/2/7 as in `grade_product_inventory.json`) checked outside the UI. FAIL: any other status code, any value change from a rejected request, the student ever seeing a pending value, a mocked or aborted response, or a pass only on retry.

## 7. Exit criteria for the E2E part of the final report

1. BLK-01, BLK-03, BLK-04 and BLK-05 are resolved.
2. Every P1 case, including E2E-15-a…f, is PASS in one hosted CI run on the final head SHA, with `retries: 0` and no skipped cases.
3. P2 cases are PASS, or each open one is listed with its blocker (BLK-06, F-09) and a PO decision.
4. E2E-02-c is either PASS or formally Deferred with BLK-02 recorded. **Met:** Deferred by the PO on 2026-12-19 (Draft 0.3).
5. The JUnit XML, `execution.json`, the job summary with the verifier result, and the run's SHA are linked in the final quality acceptance matrix. No HTML report is published for the product suites (§5.4).

## 8. Change log

| Version | Date | Change |
| --- | --- | --- |
| Draft 0.1 | 2026-12-17 | First version: 14 scenarios split into 44 cases with IDs, preconditions, global rules G-01…G-09, blockers BLK-01…BLK-06. |
| Draft 0.2 | 2026-12-19 | E2E-02-a: corrected the expected alert text to the one `LoginView` actually renders (found during the S4-13 F-03 desk review). No other change. |
| Draft 0.3 | 2026-12-19 | E2E-02-c withdrawn as out of scope by the PO (no account deactivation feature); BLK-02 and DATA-05 no longer block any case. Active cases: 43 (P1: 40). |
| Draft 0.4 | 2026-12-20 | Added E2E-10-c (session expiry UI through a real server-side revocation, no mocks) and rule G-10 (accessible locators, agreed with Azra). First data-free cases to automate: E2E-02-b and the empty-form and double-submit checks. Active cases: 44 (P1: 41). |
| Draft 0.5 | 2026-12-20 | Exact acceptance criteria for E2E-02-b (§6.1) and new case E2E-02-d, double submit while pending (§6.2), requested by Mert for #81. The no-enumeration comparison moved from E2E-02-b to E2E-02-a. Active cases: 45 (P1: 42). |
| Draft 0.6 | 2026-12-24 | Grades in scope (#60/#64): new scenario E2E-15 (5 cases, matching #105) with fixture DATA-G and exact acceptance. Status line and §5.1 implementation/evidence status updated (#81 approved, #98 and #105 implemented). Active cases: 50 (P1: 47). |
| Draft 0.7 | 2026-12-26 | Requested by Mert for final FR-06/FR-07 acceptance: new §5.2 Grade acceptance matrix (GA-01…GA-17: rule, expected result, tests, local/hosted CI/QA-copy/hosted-browser status, evidence links) on #117 `84f42c6`; new case E2E-15-f (INACTIVE offering, #115); §5.1 separates local, QA-copy and hosted results; new §5.3 keeps E2E-02-c and other out-of-scope features Deferred and F-08/F-11 in their earlier state. No case is marked PASS without a hosted browser run. Active cases: 51 (P1: 48). |
| Draft 0.8 | 2026-12-26 | E2E-02-c Deferred decision linked to the PO record on GitHub (#52 comment 8046483225), replacing [TODO]; deferred scope extended with the PO list (multiple assessment records, weighted averages, enrollment cancellation and re-enrollment); F-08/F-11 rows cite the PO rule that they keep their original description; new §5.4 lists the hosted browser evidence checks H-01…H-09 for #118; §7 item 5 and G-08 no longer expect an HTML report. |
| Draft 0.9 | 2026-12-26 | Requested by Mert: §5.2 keeps API/DB (local), API/DB (hosted CI), Browser (QA copy), Browser (hosted) and PO acceptance in separate columns; hosted CI is labelled as the job result only; PO acceptance is "Not given" for every row; acceptance rule stated per row. |
| Draft 0.10 | 2026-12-27 | Requested by the PO ([#119 comment 8105909585](https://github.com/mert494/student-information-system/pull/119#issuecomment-8105909585)): §1 and §2 now give 15 scenarios and the E2E-15 ID; §7 names E2E-15 in the P1 exit criterion. No result changed: hosted browser stays NOT RUN, PO acceptance stays Not given. |
| Draft 0.11 | 2026-12-27 | Requested by the PO ([#119 comment 8121405434](https://github.com/mert494/student-information-system/pull/119#issuecomment-8121405434)): G-03 now says that retries are allowed only in diagnostic runs and are never acceptance evidence; the work plan §13 says the same. No result changed: hosted browser stays NOT RUN and final PO acceptance stays Not given. |
| Draft 0.12 | 2026-12-27 | Requested by the PO ([#119 review 6522534612](https://github.com/mert494/student-information-system/pull/119#pullrequestreview-6522534612)): the PO is named by role, not by personal name (§5.2 sources, E2E-02-c). In the work plan, the §11 row that listed the PO as owner of the F-08/F-11 tracking status is removed; that status stays recorded in §7. No result changed: hosted browser stays NOT RUN and final PO acceptance stays Not given. |

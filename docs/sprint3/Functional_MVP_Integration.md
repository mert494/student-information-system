# Local functional MVP integration — December 11, 2026

Related: [Sprint 3 decisions #52](https://github.com/mert494/student-information-system/issues/52), #56–#59, #60–#62. Local preparation under Mert's responsibility; no acceptance, publication or merge is implied.

## Source and attribution

- Detached base: PR #74 `ca409b61d2853198c73213211004f84e08254f41`, over PR #73 `0a085bd2fea92d82cbf9c72a89920e5507435f95` and #69 foundation. The five reviewed CI files remain unchanged.
- Backend: exact verified B-combined-118 source candidate, tree `0a18070b3e684a84c02034615b2cd77979990d02`. Mert/Codex preparation and Barış's independent database verification retain their original provenance. Backend source, tests, OpenAPI and V1–V6 are unchanged by this frontend task.
- Frontend: exact PR #72 snapshot `af9131d9a8b62239b8fbbbff38b11b7a09aead45`, including PR #70. Azra's LoginView, SessionPanel, RoleNavBar, CourseList and supporting styles/types are reused unchanged. Existing Figma prototype records were inspected; no live Figma review or final design acceptance is claimed.
- New integration: Mert/Codex, `MvpApp`, `api/sis`, `mvp/*`, two test files, main entry and Vite proxy adjustment. No dependency or lockfile changes. Existing labeled synthetic previews remain separate from the real main entry and supply no product data.
- PR #68 QA Draft 0.6 informs checks; its old CI/API readiness statements are historical. No Ahmet/PO acceptance is claimed. PR #71 remains independent: its additional health Failsafe discovery would need reconciliation with the strict two-test foundation inventory before incorporation; its tests/POM were not silently imported or rewritten.

## Wire contract boundary

Mert explicitly authorized reversible local use of existing backend routes/JSON, with all mappings centralized in `frontend/src/api/sis.ts`. Only login/logout has the final [AD-AUTH-06 JSON contract](https://github.com/mert494/student-information-system/issues/52#issuecomment-7599943977). [AD-API-01](https://github.com/mert494/student-information-system/issues/52#issuecomment-7596742802) approves behavior; Student/Course names and Offering/Enrollment routes/DTOs still await final Arda confirmation. The provisional OpenAPI was not rewritten or declared approved.

| Screen / authority | Actual backend operations used | Wire data / behavior |
| --- | --- | --- |
| Login / logout | POST `/api/v1/auth/login`, POST `/api/v1/auth/logout` | `{username,password}` → `{accessToken,tokenType,expiresIn,account:{id,role}}`; logout has no body, expects 204 |
| ADMIN Student | GET/POST `/api/v1/students`; GET/PATCH `/api/v1/students/{id}` | `id,studentNumber,firstName,lastName,email,status`; array list; immutable Student Number |
| ADMIN Course | GET/POST `/api/v1/courses`; GET/PATCH `/api/v1/courses/{id}` | `id,courseCode,courseName,localCredit,ectsCredit,departmentId,status`; array list; immutable Course Code |
| ADMIN Offering | POST `/api/v1/course-offerings`; GET `/api/v1/course-offerings/{id}` | `courseId,termId,instructorId,capacity,enrollmentStart,enrollmentEnd,status`, plus response `id` |
| STUDENT Enrollment | GET/POST `/api/v1/enrollments` | POST only `{courseOfferingId}`; own array/read model `id,studentId,courseOfferingId`; owner comes from live server principal |
| ADMIN on-behalf Enrollment | POST `/api/v1/students/{studentId}/enrollments` | POST only `{courseOfferingId}`; real Student selection from authorized Student list |

Adapter also supports existing owner-scoped GET `/api/v1/enrollments/{id}`; there is no additional UI route for it. It defines no backend endpoints. Creation expects 201; update/read expects 200. PATCH sends only changed mutable fields, never null or immutable keys; clearing a required field is rejected. Server normalization and database constraints remain authoritative. No extra email syntax, credit maximum/scale or academic rules were introduced.

The error adapter renders safe status-specific text and a UUID requestId, never raw error messages/details, SQL or credentials. 401 invalidates memory state and aborts pending work; 403 denies an operation without pretending the session is revoked. 409 remains a conflict, with duplicate/capacity/active/window guidance and no optimistic success.

JWTs stay only in memory; no browser storage, refresh token, token decoding for authority or fake identity. Login role only controls navigation; live backend role/ownership checks remain mandatory. Logout success requires real 204. On network failure the UI clears local state and explicitly says server revocation was not confirmed. A conservative 900-second timer and visibility check clear expired state. Reload requires login.

## Completed and blocked functionality

- Implemented API-backed ADMIN Student/Course listing, creation, read-before-edit and PATCH; loading, empty, retry/error and pending states. Existing CourseList is reused. Success is displayed after the actual successful HTTP response.
- Implemented ADMIN Offering creation and read by existing ID, using real active Course options. Term/Instructor inputs start empty and require existing IDs provided by authorized setup; no production fixture or hardcoded ID is supplied.
- Implemented Student self-enrollment, own registration list and ADMIN on-behalf enrollment with real Student options. ADMIN never calls the Student-only own-list operation. Unknown/deferred routes and INSTRUCTOR management access are denied.
- **BLOCKED:** Offering discovery/list, Term/Instructor selectors and Department selector: no approved implemented listing contract. Manual entry of an operator-supplied existing reference does not satisfy catalog/discovery acceptance. Student available-Offering browsing/demo remains incomplete.
- **BLOCKED:** Enrollment cancellation has no implemented wire/schema contract; no cancellation UI or policy was invented. General ADMIN enrollment history and INSTRUCTOR assigned-Offering screens also lack usable routes here. No grade, prerequisite or advisor workflows were added.
- Pending: final Arda route/JSON approval; unresolved TIMESTAMP/TIMESTAMPTZ architecture review (existing migrations untouched); Barış's complete PostgreSQL evidence, Ahmet QA, PO acceptance and actual authenticated browser/database demo. Existing controlled provisioning services require verified ADMIN context; no bootstrap admin or public reference/account creation was added.
- Technical adapter limits: numeric IDs must be positive JavaScript-safe integers; larger Long values fail closed instead of rounding. This is a client limitation, not an approved database limit. Credits use raw JSON numeric tokens and reviver `context.source` to preserve BigDecimal precision without dependencies; use a current supporting browser (tested Node 24.13.1). Unsupported credit parsing fails closed. Timestamp strings preserve explicit offsets and fractional precision; the backend validates their range.

## Local execution and evidence scope

From repository root, with JDK 21 and Node 24:

```bash
cd frontend
npm ci --no-fund --no-audit
npm run build
npm run test:coverage
# Separate terminals, backend already configured for its actual database/auth services:
VITE_BACKEND_URL=http://127.0.0.1:8080 npm run dev
```

For an already provisioned, authorized disposable PostgreSQL environment export `SPRING_PROFILES_ACTIVE=postgres`, `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `SIS_AUTH_ENABLED=true`, and externally supplied `SIS_AUTH_JWT_SECRET_BASE64` (at least 32 random decoded bytes). Do not log these values. Run `backend/mvnw` from `backend/`; no account credentials or reference fixtures are embedded in this UI. Consult `PostgreSQL_CI.md` for the seven isolated integration profiles and evidence requirements. The same-origin `/api/v1` proxy preserves the full path; only legacy `/api/health` rewrites to `/health`. Production hosting must provide equivalent same-origin routing; Vite's dev proxy is not a deployed reverse proxy.

Verification on this local candidate:

- JDK 21.0.1 / Maven 3.9.16 `clean verify`: 530 unit tests, no failures/errors/skips; JaCoCo 956/1041 lines = 91.8348%, unchanged 50% gate PASS. All 118 PostgreSQL checks compile; **NOT RUN** locally (Docker/PostgreSQL unavailable).
- Frontend typecheck/build and 104 tests PASS: 58 inherited + 33 adapter + 13 React orchestration; 372/389 lines = 95.6298%, unchanged 50% gate PASS. HTTP fixtures in unit tests are not real database evidence.
- Existing Python suites: 25 CI/coverage + 24 submission-validator tests PASS; seven-profile/118 inventory validation and actionlint PASS.
- No dependency changes. Local frontend verification reused the existing node_modules with matching lockfile and `npm ls --all`; a fresh offline npm install is unavailable because the cache lacks `ws-8.23.0`. Hosted clean `npm ci` remains required.
- Actual packaged Spring Boot startup and live Vite HTTP smoke PASS: direct/proxied health 200, real main entry served, six protected/login/logout requests 401 with authentication disabled. This proves startup/proxy/fail-closed behavior only. Authenticated persisted login, writes, concurrency and the full browser demo are **NOT RUN**.
- PR #74 hosted run 48765342336 attempt 2 validates only the original foundation 2/2, not this combined source or all 118. No new hosted run/publication occurred.

## Next integration step

Preserve this detached candidate. After Arda wire/lookup decisions and Barış/Ahmet evidence, separately authorize a source-attributed backend review branch over #73/#74 and a frontend integration branch over the reconciled #70/#72/backend base. Reconcile #71 Failsafe discovery explicitly. Run clean hosted build, unit/coverage gates and all seven isolated PostgreSQL profiles, then execute the PO demo with authorized synthetic test accounts in a disposable database. Do not publish duplicate UI contributions or claim acceptance from unit tests. No commit/push/PR/merge is authorized by this document.

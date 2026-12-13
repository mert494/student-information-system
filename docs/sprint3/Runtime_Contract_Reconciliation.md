# Sprint3 MVP contract reconciliation — December13,2026

Refs #52, #56–#59, #65–#67 and PR75. Based on published5478b533853cfaf9e91d37cf3ec4b71173755741/tree71db31030fd06ba6bcc0bcea4ef5984cd4d71301. Historical reconciliation and illustrative0.1.0 draft remain in Git history and immutable C. This successor changes documentation/contract checks only; no product routes, entities, permissions or V1–V6 bytes change.

## Authoritative disposition and boundary

[Arda review6304236739](https://github.com/mert494/student-information-system/pull/75#pullrequestreview-6304236739) explicitly preserves implemented names/types/routes, excludes Section, retains Instant and approves exactly `{code,message,details,requestId}`. AD-RUNTIME01(comment7622780133) and02(comment7622820052) were proposals; [AD-RUNTIME03](https://github.com/mert494/student-information-system/issues/52#issuecomment-7623557376) released the bounded runtime. The final review dispositions supersede the older pending wire/Section/OffsetDateTime questions. The updated OpenAPI0.2.0-review reflects those decisions and still requires Arda's final document/check pass; no stable external API publication or merge is approved by a COMMENTED review.

`details` is a required array of safe validation tokens, empty when none; `requestId` is a required UUID string. All four Error fields are required and additional properties forbidden. Every documented400/401/403/404/409/500 uses that schema. SQL, exception text, credentials, hashes and raw request data are never user-facing. Frontend retains status-mapped messages and only a validated requestId; it does not render arbitrary message/details.

## Implemented operations

Bearer is the default; only GET/health and POSTlogin are public without credentials. A supplied invalid bearer is still rejected. Role/binding/ownership always comes from live persisted Account/Session state, not client JSON or stale JWT role. ADMIN mutation guards run in the write transaction; final enrollment success follows actual commit.

| Actual operation | Request → response | Current role / ownership | Implemented documented status categories |
| --- | --- | --- | --- |
| GET `/health` | No body → HealthResponse | Public | 200,401,500 |
| POST `/api/v1/auth/login` | LoginRequest → LoginResponse | Public | 200,400,401,500 |
| POST `/api/v1/auth/logout` | No body → No body | ADMIN,INSTRUCTOR,STUDENT | 204,400,401,403,500 |
| GET `/api/v1/students` | No body → StudentResponse[] | ADMIN | 200,401,403,500 |
| POST `/api/v1/students` | StudentCreateRequest → StudentResponse | ADMIN | 201,400,401,403,409,500 |
| GET `/api/v1/students/{id}` | No body → StudentResponse | ADMIN,STUDENT | 200,400,401,403,404,500 |
| PATCH `/api/v1/students/{id}` | StudentPatch → StudentResponse | ADMIN | 200,400,401,403,404,409,500 |
| GET `/api/v1/courses` | No body → CourseResponse[] | ADMIN | 200,401,403,500 |
| POST `/api/v1/courses` | CourseCreateRequest → CourseResponse | ADMIN | 201,400,401,403,409,500 |
| GET `/api/v1/courses/{id}` | No body → CourseResponse | ADMIN | 200,400,401,403,404,500 |
| PATCH `/api/v1/courses/{id}` | CoursePatch → CourseResponse | ADMIN | 200,400,401,403,404,409,500 |
| POST `/api/v1/course-offerings` | CourseOfferingCreateRequest → CourseOfferingResponse | ADMIN | 201,400,401,403,500 |
| GET `/api/v1/course-offerings` | No body → CourseOfferingResponse[] | ADMIN,STUDENT | 200,401,403,500 |
| GET `/api/v1/course-offerings/{id}` | No body → CourseOfferingResponse | ADMIN | 200,400,401,403,404,500 |
| GET `/api/v1/departments` | No body → DepartmentLookup[] | ADMIN | 200,401,403,500 |
| GET `/api/v1/academic-terms` | No body → ReferenceLookup[] | ADMIN | 200,401,403,500 |
| GET `/api/v1/instructors` | No body → ReferenceLookup[] | ADMIN | 200,401,403,500 |
| POST `/api/v1/enrollments` | EnrollmentCreateRequest → EnrollmentResponse | STUDENT | 201,400,401,403,404,409,500 |
| GET `/api/v1/enrollments` | No body → EnrollmentResponse[] | STUDENT | 200,401,403,500 |
| GET `/api/v1/enrollments/{id}` | No body → EnrollmentResponse | STUDENT | 200,400,401,403,404,500 |
| POST `/api/v1/students/{studentId}/enrollments` | EnrollmentCreateRequest → EnrollmentResponse | ADMIN | 201,400,401,403,404,409,500 |

For Student GET-by-ID, STUDENT is restricted to their linked own Student; ADMIN may read any. For Offering discovery, ADMIN sees retained records; linked STUDENT sees currently eligible snapshots; direct Offering GET-by-ID stays ADMIN-only. Enrollment own list/read is STUDENT-only; foreign existing record403, absent404. ADMIN on-behalf enrollment returns the implemented Student-only Location; that URI grants no ADMIN read permission. Lists are plain arrays with unspecified ordering, not paginated envelopes.

## DTO / old-draft / adapter comparison

| Contract | Current approved shape | Historical0.1.0 draft discrepancy | Actual adapter |
| --- | --- | --- | --- |
| Login/logout | username/password → accessToken,Bearer,900,account(id,role); POSTlogout no body | /sessions/sessionId and DELETElogout | Exact existing `/api/v1/auth/*`; memory-only token, no fakeidentity |
| Student | Long id,studentNumber,firstName,lastName,email,status | String studentId/fullName; missing GET and precise PATCH | Existing camel-case wire mapping; no normalization keys |
| Course | Long id,courseCode,courseName,separate BigDecimal localCredit/ectsCredit,Long departmentId,status | String courseId/title/single credits | Decimal numeric tokens preserved; no binary-floating credit rewrite |
| Offering | Long id/courseId/termId/instructorId,positive Integercapacity,Instantstart/end,status | Missing Offering/lookup contract; Course/Offering conflation | Actual generated-reference selectors and offset-bearing inputs |
| Enrollment | id,studentId,courseOfferingId; request onlycourseOfferingId | /registrations with client Course/term/status identity | Self has no Student/role authority; ADMIN explicit target only |
| Error | Exactlyfour required fields; safe tokenarray and UUID | Two-field error forbade actual details/requestId | Safe status text +validated UUID only |

No arbitrary field max-length, credit precision/scale/maximum, academic catalog attribute or finalRFC/EAI email policy is added. Email documentation describes the existing conservative checks. Full Long int64 remains the server contract; current frontend safely rejects IDs beyond JavaScript safe-integer range rather than rounding. This is an interoperability limitation, not a new server ID rule.

Strict PATCH uses application/json: omitted stays unchanged, explicitnull fails, immutablekey submission fails even unchanged/null, unknown/duplicate names and malformed/trailing JSON fail. Empty{} is a no-op readback. Validation/uniqueness conflicts roll back all fields. No DELETE operation is exposed; deactivation retains history.

## Instant and business time

Java/API/persistence remain Instant; V4 remains TIMESTAMPTZ and JDBC timezoneUTC. Require ISO-8601 with explicitoffset or Z, normalize to the same instant; do not preserve a caller's textualoffset or infer machine localtime. Enrollmentstart inclusive, end exclusive; Europe/Istanbul is the agreed business interpretation. `2026-12-11T00:00:00+03:00` equals `2026-12-10T21:00:00Z`; the new decoder conformance check proves equivalence and offset-free rejection. Existing PostgreSQL boundary checks retain Istanbul readback/Clock and exact boundary assertions. No migration or extra timestamp policy is introduced.

## P1 scope and independent evidence

[PO cancellation deferral](https://github.com/mert494/student-information-system/issues/52#issuecomment-7623534204) is explicit: self/Adminenrollment, ownlist, capacity/duplicates and ownership remain required; cancellation is DEFERRED, not failed acceptance. Preserve older requirement/comment7603300118. PR68 T-05-18 needs a contributor-owned scope overlay; no QA branch is edited. Grades, prerequisites and advisor workflows remain deferred; Section is out of MVP, not an unimplemented requiredfield.

Published71db hosted run48839405833 passed12jobs/126PGchecks; local browser persistence/ownership was actual in-app-browser execution, not independent nativeChrome QA. Barış reports independent C126 and restart/checksums but its archive is not present in the inspected locations; record contributor-reported pending checksum/content verification. A/B independent runs remain NOT RUN. Ahmet's PR72 accessibility approval is limited toaf9131d, not this full MVP. No new Azra Draft PR/source was found; do not replace the working frontend with unpublished/mock enrollment work.

## Reproducible checks and successor identity

Maven clean verify now adds five separate MvpOpenApiContractCheck cases: actual controller route/method inventory; record DTO/schema/serialized-example compatibility; strict PATCH and Error shape; bearer/role/adapter/Location consistency; equivalentoffset/UTC decoding. Reports are `target/mvp-contract-reports`, excluded from unit/HTTP coverage. Existing532units,5healthHTTP,1reportguard and8PGprofiles126checks remain separate and unchanged. ExistingBoot SnakeYAML is reused; no Maven dependency version/cache change.

`python -B scripts/validate_openapi.py api/openapi.yaml --fixtures backend/target/mvp-contract-examples.json --self-test` adds structural/semantic validation, actual serialized DTO fixture validation and six negativecontrols. Install only the isolated Python tooling from scripts/openapi-validation-requirements.txt; no global installation is needed. Latest execution receipts and exact source tree are in the provisional submission manifest, never inferred from this document. The old hosted/Barış evidence remains attached to71db; the successor needs its own hostedrun and final reviewer disposition after separatelyauthorized publication.

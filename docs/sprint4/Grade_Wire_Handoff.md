# FR-06 / FR-07 wire handoff — #60

Authority: [Arda's final technical decision8005720596](https://github.com/mert494/student-information-system/issues/60#issuecomment-8005720596).
Review contract artifacts in #93, then active OpenAPI/controller/persistence parity in #94. Earlier technical proposals are superseded.

Azra can use [the active OpenAPI](../../api/openapi.yaml) and [exact TypeScript wire types and route templates](../../frontend/src/api/gradeContract.ts).
No changes to Azra's branches are included.

| Method | Route | Response |
| --- | --- | --- |
| GET | `/api/v1/instructor/course-offerings` | `{ items: AssignedOffering[] }` |
| GET | `/api/v1/instructor/course-offerings/{offeringId}/students` | `{ items: InstructorStudent[] }` |
| GET | `/api/v1/instructor/course-offerings/{offeringId}/registrations/{registrationId}/grade` | `InstructorGradeResponse` |
| PUT | Same Grade route | First create201 + Location/version0; existing update200 |
| POST | Same Grade route + `/publication` | `InstructorGradeResponse`,200 |
| GET | `/api/v1/me/grades` | `{ items: StudentPublishedGrade[] }` |

Bearer transport only. Unknown/duplicate fields, coercions and trailing JSON are rejected. No POST-create, PATCH-update or `/publish` alias.
PUT sends numeric `value` in0..100 with at most two fractional digits, optional `version` only on creation, and no reason before first publication.
Every existing PUT needs the current version; omit =>428, stale =>409. After publication every PUT requires a trimmed nonblank reason.
Publication sends exactly `{ version: integer }`; missing/malformed =>400; stale or repeated publication =>409. Do not retry publication as an idempotent success.
Reload after409/428 and require an explicit new user action. All responses are no-store.

`publishedValue` and `publishedAt` are required properties with explicit null before publication.
Student DTOs contain only the published snapshot, including during CORRECTION_PENDING. Do not derive Student visibility from the Instructor status.
Errors retain exactly `code`, `message`, `details`, `requestId`; statuses400/401/403/404/409/428/500. Repeated publication uses `INVALID_STATE`.
ADMIN has no Grade access. Offering assignment and Registration ownership are checked server-side using the live Account/Session/binding inside the mutation transaction.

## Migration and S4-04 boundary

V7 follows the actual V1–V6 inventory; no applied migration is changed and no Grade is synthesized for existing Enrollment rows.
Flyway needs a separately controlled migration owner with CREATEROLE for the NOLOGIN `sis_grade_runtime` capability role.
Provision a separate runtime login as a member of that role; it must not own tables, be superuser or inherit broader privileges.
Spring supports separate `SPRING_FLYWAY_USER`/`SPRING_FLYWAY_PASSWORD` and runtime datasource credentials; supply these privately.
Grade transactions use `SET LOCAL ROLE sis_grade_runtime`, including authorization and audit insertion. Audit grants are SELECT/INSERT only; UPDATE/DELETE/TRUNCATE are also rejected by a trigger, including for the owner.

The new strict `combined-grade-v1-v7` inventory is150 tests across nine PostgreSQL profiles at this PR's source.
Historical126 and #90's127 remain evidence of their own source SHAs; do not relabel them as V7 evidence.
Barış's source-derived inputs are [migration/checksum inventory](../../backend/src/main/resources/grade-schema/schema-inputs-v7.json), [canonical schema metadata](../../backend/src/main/resources/grade-schema/metadata-v7.txt) and its [SHA256](../../backend/src/main/resources/grade-schema/metadata-v7.sha256).
The algorithm is the exact `sis-pg18-metadata-v1` implementation from #92's approved source; it excludes owners, row data, sequence current values and ACLs. Grade runtime ACLs are separately asserted by real PostgreSQL tests.
These inputs authorize no target or CLI activation.
#92 is unchanged and remains closed pending E1–E6, deployment coordination and final target acceptance.

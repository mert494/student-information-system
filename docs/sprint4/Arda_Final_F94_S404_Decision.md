# Arda final F94 / S4-04 decision — #60, #65

Source: Mert relayed these decisions in-session; the published binding records
were subsequently located and read in full:

- [F94-6 exact concurrency decision](https://github.com/mert494/student-information-system/issues/60#issuecomment-8009234819)
- [V7 lock/coordinator/fingerprint decision](https://github.com/mert494/student-information-system/pull/101#issuecomment-8009235995)
- [E6 exclusive same-session decision, exact #103 HEAD](https://github.com/mert494/student-information-system/pull/103#issuecomment-8009809362)

These authorize implementation, not activation, merge or deployment. The later
E6 record resolves the earlier V7 record's stray wording “outer shared lease”:
the lease is exclusive and same-session throughout.

## F94-6 binding behavior

- Existing Grade, versionless PUT: 428 PRECONDITION_REQUIRED, including lock contention.
- Existing Grade, stale version: 409 CONFLICT.
- First create, no version: 201 CREATED.
- First create, supplied version: 409 CONFLICT.
- Two concurrent first-create attempts: one 201 and one 409.

F94-5: Error enum contains INVALID_STATE and PRECONDITION_REQUIRED; validate actual
HTTP errors against OpenAPI. F94-7: reject reasons consisting only of Unicode
whitespace/separators, including U+00A0; preserve valid reason characters.

## S4-04 V7 binding lock and authority contract

SHARE ROW EXCLUSIVE on all twelve tables, in exactly this order:

academic_term → account → course → course_offering → department → enrollment →
flyway_schema_history → grade → grade_audit → instructor → session → student.

The eleven business tables must be empty. History must exactly match successful
V1–V7 migrations and the checksum manifest. Use a separate limited coordinator;
it has SELECT/MAINTAIN on the12 tables, INSERT only on Account and exact Account identity-sequence USAGE. Do not grant it GradeAudit INSERT/UPDATE/DELETE/TRUNCATE. Runtime GradeAudit stays SELECT/INSERT-only;
UPDATE/DELETE/TRUNCATE append-only rejection remains. Any privilege/lock conflict
requires separate review rather than weakened security.

Fingerprint v2 includes ACL/grants/grant options, ownership, role attributes and
memberships, default privileges, RLS policies, extensions and event triggers.
PostgreSQL system_identifier and Docker project/volume/image identity belong to
independent deployment attestation, never the schema fingerprint.

## E6 binding coordination contract

Provisioning takes exclusive transaction-level pg_advisory_xact_lock on
(0x534953,1). Flyway takes exclusive session-level pg_advisory_lock on that same
key, on the same physical connection as migration. Shared locks and separate
lease connections are forbidden. Lease loss must abort migration without a
successful result; preserve Flyway schema-history locking. Exclude nonparticipant
DDL through role/ownership/connection privileges. Integrate Barış's implementation
only from its published exact HEAD; do not modify his branch.

## Required real PostgreSQL evidence and release boundary

F94-5/6/7; V7 order/freshness; coordinator privileges; fingerprint/attestation
negatives; migration/provisioning contention; lease loss/process kill;
nonparticipant DDL denial; backup/restore ACL, owner, trigger and checksum checks.
A restored database is not automatically an accepted provisioning target.

Normal commits/push and hosted CI on #93/#94/#101 are authorized. #92 and #101
remain Draft and CLI remains closed. No merge, deployment, production migration,
force push or relaxed security gates.

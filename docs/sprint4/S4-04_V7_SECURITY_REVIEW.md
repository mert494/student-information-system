# S4-04 V7 security and lock candidate — #65

Implements the findings in [Arda's review6485436019](https://github.com/mert494/student-information-system/pull/92#pullrequestreview-6485436019) and [Barış's evaluation8007336904](https://github.com/mert494/student-information-system/pull/92#issuecomment-8007336904).
Depends on #94's V7 source; carries forward #92's closed implementation. This is an isolated review successor, not an activation or merge decision. Do not apply #92 twice.

## Arda: explicit V7 lock decision required

`createFreshDemo` retains the legacy nine-table implementation and rejects V7. The separate `createFreshDemoV7ReviewCandidate` is unwired from the CLI and tests this **unapproved** plan:

| Order | Table | Proposed mode |
| --- | --- | --- |
| 1 | academic_term | SHARE ROW EXCLUSIVE |
| 2 | account | SHARE ROW EXCLUSIVE |
| 3 | course | SHARE ROW EXCLUSIVE |
| 4 | course_offering | SHARE ROW EXCLUSIVE |
| 5 | department | SHARE ROW EXCLUSIVE |
| 6 | enrollment | SHARE ROW EXCLUSIVE |
| 7 | flyway_schema_history | ACCESS SHARE |
| 8 | grade | SHARE ROW EXCLUSIVE |
| 9 | grade_audit | ACCESS SHARE |
| 10 | instructor | SHARE ROW EXCLUSIVE |
| 11 | session | SHARE ROW EXCLUSIVE |
| 12 | student | SHARE ROW EXCLUSIVE |

The original nine-table relative order is preserved. GradeAudit is still append-only: no UPDATE/DELETE/TRUNCATE/MAINTAIN grant is added. The candidate uses SELECT for its ACCESS SHARE lock and the locked, empty Grade parent plus immutable RESTRICT FK to exclude audit insertion. The test-only operator role uses MAINTAIN for the other business-table locks and INSERT only on Account. This privilege/lock design needs Arda's explicit review; it is not silently treated as approved.
PostgreSQL18 [LOCK privilege rules](https://www.postgresql.org/docs/18/sql-lock.html#SQL-LOCK-NOTES) explain why SELECT/INSERT alone cannot acquire the stronger audit lock. History ACCESS SHARE does not exclude a nonparticipant history writer: E6 remains mandatory.

## Source authority and independent resource witness

The v2 catalog covers v1 structure plus ACLs/grant options (schemas, relations, sequences, columns, routines, types, default privileges), database/schema/object owners, role attributes/memberships/settings, RLS policies, extensions, parameter privileges and event triggers. Foreign-server/table authority is denied rather than silently omitted. Passwords, OIDs, row data, sequence current values and deployment identifiers are not expected-manifest inputs.

`DemoAdminTrustedSchema` loads only the versioned v2 resource, verifies its SHA and fixed V1–V7 checksum list; no runtime/CLI/env supplied fingerprint is accepted. `DemoAdminV7Fixture.main` reproduces the explicit test role/template and immutable migrations into **target build output only**, never into the trusted source or resource registry. The candidate's test roles/schema owners are review inputs, not Barış's actual target authority. Final fingerprint acceptance is still pending.

`DemoAdminV7Guard` checks both current role and session login for superuser/BYPASSRLS, rejects DDL ownership/CREATE/TEMP/replication-role authority and validates audit permissions/trigger. `DemoAdminResourceAttestation` verifies an independent Ed25519 signature, exact resource/DB tuple, fresh nonce and short expiry. The independent `s404_resource_witness.py` observes Docker container/project/volume creation identity/network/pinned image/no published PostgreSQL port and reads the database tuple inside that identified container. It cannot enroll expected values or sign itself.

The attestation protocol/key/operation-to-resource binding is a review candidate. No real trust key, resource registry or Barış identity is installed. An independently controlled attester and execution/network/credential binding must be accepted before E3/E5 can close. A copied-volume experiment on newly owned resources preserves the PostgreSQL tuple but is rejected by volume binding; this is test evidence, not actual target acceptance.

Barış's unnamed-UID finding is addressed by `backend/Dockerfile.s404-review`: explicit `sisoperator` UID/GID10001 and an owned0700 output directory. It is an isolated image candidate, not a change to #78/Compose or an accepted image identity. A read-only runtime still needs a dedicated private output mount. The container probe exercises only file ownership/0600 receipt creation with dummy data; it makes no DB operation and is not provisioning acceptance.

## E6 and test boundaries

The source keeps `(0x534953,1)`, one provisioning transaction,5s lock/30s statement timeout and read-only REPEATABLE_READ verification. Tests include session/xact lease contention, explicit rollback/connection close after lease loss, and two counterexamples: a separate migration connection survives lease loss; a privileged nonparticipant can perform DDL despite the advisory lock. These passing counterexample tests prove why E6 remains blocked. No partial Flyway strategy or startup bean is installed; Barış's lease/fencing HEAD is still missing.

Local review inventory: [exact classes/counts](../../scripts/s404_v7_review_inventory.json). Run the two classes with the existing Failsafe plugin override on a new explicitly owned PostgreSQL18.7 server, then validate XML with `verify_s404_v7_reports.py --started-at <actual start epoch>`. Signature/observer unit fixtures are separate from PostgreSQL evidence. The Docker witness tool requires `--confirm-disposable CREATE_NEW_ONLY`, creates only unique labelled empty resources and exposes no host PostgreSQL port.

#100 remains the owner of hosted provisioning integration. POM, automatic CI inventory, runner and workflow are unchanged from #94. The local V7 class now has26 cases (including Grade/Audit freshness) and changes account/session cases to non-ADMIN rows with exact `DatabaseNotFresh` expectations; Barış must reconcile #100's24-case count on integration. No local proof is labelled hosted acceptance. #90's127 and historical126 remain bound to their own source SHAs.

CLI remains unconditionally closed before Spring/DataSource/Flyway. Outstanding: Arda's V7 lock/authority/attestation/final fingerprint review; independently enrolled E3/E5 values; Barış's complete E6 abort/fencing/nonparticipant exclusion; Ahmet's independent reproduction. No existing SIS DB/volume is used, no production migration, deployment, merge or force push.

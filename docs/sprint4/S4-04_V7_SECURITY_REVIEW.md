# S4-04 V7 security and lock candidate — #65
**Current combined status (F101-1):** E6 from #103 is installed in this source, including the same-session `MigrationLease` startup strategy. #102's shared-lease design is not installed. Implementation evidence, independent review and activation are separate: CLI remains closed. F103-1 is present and independently verified on native Windows PostgreSQL 18.7 at #103 `49f4f49` and #108 `e2bca35`; architecture acceptance remains separate. This is not merge/deployment approval. See [independent review6497361032](https://github.com/mert494/student-information-system/pull/101#pullrequestreview-6497361032) and [the E6 runbook](S4-04_E6_Migration_Lease.md).

Implements the findings in [Arda's review6485436019](https://github.com/mert494/student-information-system/pull/92#pullrequestreview-6485436019) and [Barış's evaluation8007336904](https://github.com/mert494/student-information-system/pull/92#issuecomment-8007336904).
Depends on #94's V7 source; carries forward #92's closed implementation. This is an isolated review successor, not an activation or merge decision. Do not apply #92 twice.

## Arda final V7 lock order

`createFreshDemo` retains the legacy nine-table implementation and rejects V7. The separate `createFreshDemoV7ReviewCandidate` is unwired from the CLI and implements the final twelve-table plan recorded in [the relayed decision](Arda_Final_F94_S404_Decision.md); the published decision is [8009235995](https://github.com/mert494/student-information-system/pull/101#issuecomment-8009235995):

| Order | Table | Approved mode |
| --- | --- | --- |
| 1 | academic_term | SHARE ROW EXCLUSIVE |
| 2 | account | SHARE ROW EXCLUSIVE |
| 3 | course | SHARE ROW EXCLUSIVE |
| 4 | course_offering | SHARE ROW EXCLUSIVE |
| 5 | department | SHARE ROW EXCLUSIVE |
| 6 | enrollment | SHARE ROW EXCLUSIVE |
| 7 | flyway_schema_history | SHARE ROW EXCLUSIVE |
| 8 | grade | SHARE ROW EXCLUSIVE |
| 9 | grade_audit | SHARE ROW EXCLUSIVE |
| 10 | instructor | SHARE ROW EXCLUSIVE |
| 11 | session | SHARE ROW EXCLUSIVE |
| 12 | student | SHARE ROW EXCLUSIVE |

The separate NOLOGIN/NOSUPERUSER/NOBYPASSRLS `sis_s404_coordinator` has canonical SELECT/MAINTAIN on exactly these twelve tables, INSERT only on Account, Account identity-sequence USAGE, and no other INSERT/UPDATE/DELETE/TRUNCATE/REFERENCES/TRIGGER. The login has SET permission with INHERIT FALSE and ADMIN FALSE. On the same transaction/connection, the operator validates authority and takes the exclusive advisory lease, switches locally to coordinator for the ordered locks, then switches back before freshness and Account insertion. The ordinary operator has no audit MAINTAIN/DML; `sis_grade_runtime` retains audit SELECT/INSERT only. All twelve SRX locks, the before-history intermediate lock set, coordinator SQL-denial, trigger defense and transaction identity are tested on PostgreSQL18.7. MAINTAIN also permits PostgreSQL maintenance operations; this role is never exposed to an HTTP/CLI entry point or accepted as deployment authority.

## Source authority and independent resource witness

The v2 catalog covers v1 structure plus ACLs/grant options (schemas, relations, sequences, columns, routines, types, default privileges), database/schema/object owners, role attributes/memberships/settings, RLS policies, extensions, parameter privileges and event triggers. Foreign-server/table authority is denied rather than silently omitted. Passwords, OIDs, row data, sequence current values and deployment identifiers are not expected-manifest inputs.

`DemoAdminTrustedSchema` loads only the versioned v2 resource, verifies its SHA and fixed V1–V7 checksum list; no runtime/CLI/env supplied fingerprint is accepted. `DemoAdminV7Fixture.main` reproduces the explicit test role/template and immutable migrations into **target build output only**, never into the trusted source or resource registry. The candidate's test roles/schema owners are review inputs, not Barış's actual target authority. Final fingerprint acceptance is still pending.

`DemoAdminV7Guard` checks both current role and session login for superuser/BYPASSRLS, rejects DDL ownership/CREATE/TEMP/replication-role authority and validates audit permissions/trigger. `DemoAdminResourceAttestation` verifies an independent Ed25519 signature, exact resource/DB tuple, fresh nonce and short expiry. The independent `s404_resource_witness.py` observes Docker container/project/volume creation identity/network/pinned image/no published PostgreSQL port and reads the database tuple inside that identified container. It cannot enroll expected values or sign itself.

The attestation protocol/key/operation-to-resource binding is a review candidate. No real trust key, resource registry or Barış identity is installed. An independently controlled attester and execution/network/credential binding must be accepted before E3/E5 can close. A copied-volume experiment on newly owned resources preserves the PostgreSQL tuple but is rejected by volume binding; this is test evidence, not actual target acceptance.

Barış's unnamed-UID finding is addressed by `backend/Dockerfile.s404-review`: explicit `sisoperator` UID/GID10001 and an owned0700 output directory. It is an isolated image candidate, not a change to #78/Compose or an accepted image identity. A read-only runtime still needs a dedicated private output mount. The container probe exercises only file ownership/0600 receipt creation with dummy data; it makes no DB operation and is not provisioning acceptance.

## E6 and test boundaries

The source template is [s404_coordinator_authority.sql](../../scripts/s404_coordinator_authority.sql); runtime/startup never installs it. The coordinator has no inherited role memberships; the login membership explicitly disables inheritance.

The combined candidate now includes #103 `49f4f494b01ca8ee79e896ea2f78b87e4628ddb7`, reconciled as the delta from the previously carried `0742d27`: `MigrationLease` is a postgres-profile startup bean and runs actual Flyway and its schema-history lock on one exclusive, unpooled physical connection. Provisioning keeps the same `(0x534953,1)` key, one transaction, 5s lock/30s statement timeout and read-only REPEATABLE_READ verification. The shared-lease #102 candidate was not integrated; it must not be confused with the integrated exclusive #103 implementation. The DDL fence/coordinator templates still require explicit controlled installation; startup does not install them. Primitive counterexample probes demonstrate why separate connections and advisory locking alone are insufficient; actual Flyway fencing/nonparticipant-denial tests cover the integrated E6 implementation. E6 is implemented and has Linux test evidence, not accepted for activation. The published F103-1 candidate narrowly tolerates only SQLSTATE22023 from setting client_connection_check_interval, logs a warning and reads the actual setting back. Other errors stop migration. Its architectural acceptance belongs to Arda. [Ahmet’s exact-head #103 review](https://github.com/mert494/student-information-system/pull/103#pullrequestreview-6501462670) closes F103-1–4 on `49f4f494b01ca8ee79e896ea2f78b87e4628ddb7`; [the #108 review](https://github.com/mert494/student-information-system/pull/108#pullrequestreview-6501462846) independently verifies the combined backend at `e2bca3534982fe9ae0ca8f3dafed7499d612bca1`. Those approvals do not automatically cover later HEADs. Local execution evidence is recorded separately.

Local review inventory: [exact classes/counts](../../scripts/s404_v7_review_inventory.json). Run the two classes with the existing Failsafe plugin override on a new explicitly owned PostgreSQL18.7 server, then validate XML with `verify_s404_v7_reports.py --started-at <actual start epoch>`. Signature/observer unit fixtures are separate from PostgreSQL evidence. The Docker witness tool requires `--confirm-disposable CREATE_NEW_ONLY`, creates only unique labelled empty resources and exposes no host PostgreSQL port.

The combined POM and CI inventory already reconcile #100's existing provisioning profile with #103 and narrow #90: runtime9, Grade24, provisioning26 and lease11 form part of the 11-profile/188-case snapshot. No second hosted provisioning profile is added. The new fixed lease testcase is `withoutEarlyDetectionTheLeaseStaysHeldUntilTheDdlOfAKilledProcessEnds`; the ten earlier identities remain. The local opt-in review inventory remains 26+52 and is not hosted acceptance. Historical 126/127 and standalone #100/#103 evidence retains its own source SHA; it is never relabelled as this candidate's execution.

CLI remains unconditionally closed before Spring/DataSource/Flyway. Outstanding: final coordinator authority/attestation/fingerprint acceptance; independently enrolled E3/E5 values; architectural acceptance of the published F103-1 platform fallback; and exact-head independent re-review of new changes. The integrated E6 implementation is not pending development, with native Windows QA acceptance scoped to the exact HEADs above; architecture and activation acceptance remain separate. No existing SIS DB/volume is used, no production migration, deployment, merge or force push.

## Restore result and retained rejection

The standalone `DemoAdminV7RestoreProbe` uses only its own new empty source/restore databases and actual pg_dump/psql with owner/ACL commands retained. Owners, ACLs/grant options, audit trigger/UPDATE/DELETE/TRUNCATE defense and all seven history checksums survive. PostgreSQL18.7 deparses fifteen CHECK definitions differently after restore (casts/parentheses), so the exact structural/security fingerprint differs. The trusted manifest is not relaxed or regenerated from the restored target; target-identity and exact-schema guards continue rejecting it. Restore-equivalence canonicalization requires a separately reviewed technical decision. The probe is outside hosted provisioning inventory and is not actual target/restore acceptance.

## Combined exact-source inventory

Historical content integration used #94 `c878e3aafa1f3256d5fb5203a53189cc008822c7`, prior #101 `a776d96b48b0e5fac9a34464dd82b91f02f192b2`, #103 `0742d279195f489ab3fd97b659c3ddb53a512d71`, #100 `64001b40a6fb2a759b21b84402d03b4948e7462d` and narrow #90 `628d8145d58261aa639e9c3249b0777267c4f97a`. F101-2 preparation is now based directly on current #94 `865133d3bd641ef63ba5d90797a9b67a368df3b0`: local reconciliation commit `7a51fda` reproduces #101 `8159288`'s exact Git tree before follow-up edits. Grade/OpenAPI/V1-V7 were already present and were not replayed. Original inventory bytes stay under scripts/inventory-history with source SHA/file digest. This local successor does not rewrite #101 or any team branch; no force push is authorized.

The current11-profile snapshot has explicit runtime9, Grade24, provisioning26 and migration-lease11 class inventories, preserving historical global definitions through count/identity-only snapshot overrides. Actual report testcase names are pinned for this source; same-count substitution, missing/extra, stale, retry/flaky and skipped XML remain rejected. The52 security/fingerprint/attestation/coordinator cases remain local opt-in and do not masquerade as hosted provisioning tests. No duplicate #100 job or competing suite name is added.

E6 source-derived fingerprint candidate: `239b176df3be595babc02042f6df137515c524c6ae08b309b61843a2af9b8e5b`. It includes the installed fencing objects, owners/ACL and explicit non-superuser migrator template. No real target identities are enrolled. Backup/restore keeps the E6 owner/ACL/function/event-trigger controls, but the15 CHECK deparse differences still fail exact fingerprint validation. Restoration runs DDL with the exclusive lease on its actual restore connection; it does not bypass/disable the fence.

E6 guard SQL is explicitly LF-pinned in .gitattributes: an actual Windows CRLF checkout reproduced a different function-body fingerprint. Only line endings changed in the integration candidate; #103 and V1–V7 migration blobs remain untouched.

Published binding references are now in Arda_Final_F94_S404_Decision.md. Coordinator privileges follow the explicit SELECT/MAINTAIN12 + Account-only INSERT/sequence USAGE list; audit mutation remains denied. This supersedes the earlier tighter MAINTAIN-only capability proposal without changing runtime audit permissions.

Failure semantics: V1–V7 and the injected probe migrations are transactional, but separate successful migrations may already have committed before a later failure. Neither session loss nor process kill rolls back earlier committed migrations or non-transactional SQL. Such attempts fail startup and never emit ready/success; exact history/fingerprint checks reject unaccepted partial/drifted schemas. No automatic repair, baseline or clean is performed.

## Isolated manifest reproduction prerequisites (F101-3)

The committed v2 manifest is a source-derived review candidate for a dedicated,
fresh PostgreSQL18.7 cluster. It is not a portable per-database schema signature:
`DemoAdminSecurityMetadata` records all cluster roles, memberships and relevant
settings as well as object/schema/database ACL grantors and owners. Passwords and
volatile OIDs are excluded, but superuser/role names and authority are intentional inputs.

- Use an explicitly owned disposable cluster whose bootstrap superuser is `postgres`.
  The committed ACL/ownership/membership rows contain that name. A `pgadmin`-bootstrapped
  cluster differs even if its application tables are identical; reject the mismatch.
- Do not use a shared developer/QA cluster containing unrelated roles, role settings
  or extra memberships (including grants involving `sis_grade_runtime`). Fresh databases
  alone do not remove cluster-wide state. Never clean up or rename another team's roles
  to force a match.
- Match the test-only roles and grants in `DemoAdminV7Fixture`: owner/operator/login/
  migrator/coordinator and Grade runtime roles, exact SET/INHERIT/ADMIN membership options,
  owners, ACLs and the installed E6 fence. The fixture bootstrap pre-creates the Grade
  runtime role; its migrator remains NOCREATEROLE. A bare V7 path without that role
  needs separately controlled role-creation authority. Fixture bootstrap authority and
  deployment authority are different.
- `SIS_DEMO_TEST_DISPOSABLE=yes` is mandatory. SIS_DEMO_TEST_SERVER must name only the
  newly owned loopback server; credentials are process-only inputs. Each fixture creates
  a new database. Fixed test roles belong only to that isolated server.
- `DemoAdminV7Fixture.main` writes a reproduction under target/s404-security-source only.
  Comparing that diagnostic is allowed; replacing the trusted resource, enrolling a
  failed target, relaxing canonicalization or adding an exception is not. Real target
  authority/attestation and any different manifest template need separate architecture review.

## PUBLIC database TEMP discrepancy (F101-5)

`scripts/s404_coordinator_authority.sql` does not revoke database TEMPORARY from PUBLIC.
Its absence of a direct coordinator TEMP grant does not remove PostgreSQL's default
PUBLIC TEMP privilege; the coordinator/login can therefore have effective TEMP authority.
The security fixture instead executes `REVOKE ALL ON DATABASE ... FROM PUBLIC` before
its explicit grants. That removes PUBLIC CONNECT/TEMP and is part of the reviewed
fixture's database-authority fingerprint. The standalone SQL template is not equivalent
to the complete fixture/deployment policy. The guard still rejects effective TEMP or
an exact fingerprint mismatch; the coordinator must not be treated as accepted merely
because the template executed. No REVOKE, role policy or expected fingerprint is changed
by this finding. The architecture owner must separately decide the deployment PUBLIC
TEMP policy before real target acceptance.

## Terminated lease test cleanup (F101-4)

Only the deliberately terminated lease resource tolerates a close-time SQLSTATE08006,
or PgJDBC42.7.14 PSQLException UNKNOWN_STATE (empty) with the exact close wrapper message
"Unable to close connection properly". Both require a causal SocketException containing
connection-reset text, and only after the
server confirms termination and absence of that backend PID. The unrelated migration
connection and all body assertions/errors remain ordinary failing resources. Fifteen unit
cases cover expected reset cleanup and propagation of unconfirmed resets, unrelated
SQL/socket errors and primary assertion/connection failures. The 52 security testcase
identities remain unchanged. Native Windows exposed PgJDBC's empty-state close wrapper; the six added unit cases
cover that signature and reject generic unknown-state errors, unrelated driver errors,
timeouts, missing reset causes and unconfirmed termination. No assertion or unrelated
connection error is suppressed. This F101-4 accommodation remains confined to tests. The separately imported #103
`49f4f49` production delta adds a checked platform fallback; it does not remove the GUC
on supporting servers. Native Windows execution, architectural acceptance and independent
QA acceptance must be reported separately; none is implied by Linux or mock results.

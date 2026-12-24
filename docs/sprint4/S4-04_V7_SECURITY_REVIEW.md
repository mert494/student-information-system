# S4-04 V7 security and lock candidate â€” #65

Implements the findings in [Arda's review6485436019](https://github.com/mert494/student-information-system/pull/92#pullrequestreview-6485436019) and [BarÄ±ÅŸ's evaluation8007336904](https://github.com/mert494/student-information-system/pull/92#issuecomment-8007336904).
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

`DemoAdminTrustedSchema` loads only the versioned v2 resource, verifies its SHA and fixed V1â€“V7 checksum list; no runtime/CLI/env supplied fingerprint is accepted. `DemoAdminV7Fixture.main` reproduces the explicit test role/template and immutable migrations into **target build output only**, never into the trusted source or resource registry. The candidate's test roles/schema owners are review inputs, not BarÄ±ÅŸ's actual target authority. Final fingerprint acceptance is still pending.

`DemoAdminV7Guard` checks both current role and session login for superuser/BYPASSRLS, rejects DDL ownership/CREATE/TEMP/replication-role authority and validates audit permissions/trigger. `DemoAdminResourceAttestation` verifies an independent Ed25519 signature, exact resource/DB tuple, fresh nonce and short expiry. The independent `s404_resource_witness.py` observes Docker container/project/volume creation identity/network/pinned image/no published PostgreSQL port and reads the database tuple inside that identified container. It cannot enroll expected values or sign itself.

The attestation protocol/key/operation-to-resource binding is a review candidate. No real trust key, resource registry or BarÄ±ÅŸ identity is installed. An independently controlled attester and execution/network/credential binding must be accepted before E3/E5 can close. A copied-volume experiment on newly owned resources preserves the PostgreSQL tuple but is rejected by volume binding; this is test evidence, not actual target acceptance.

BarÄ±ÅŸ's unnamed-UID finding is addressed by `backend/Dockerfile.s404-review`: explicit `sisoperator` UID/GID10001 and an owned0700 output directory. It is an isolated image candidate, not a change to #78/Compose or an accepted image identity. A read-only runtime still needs a dedicated private output mount. The container probe exercises only file ownership/0600 receipt creation with dummy data; it makes no DB operation and is not provisioning acceptance.

## E6 and test boundaries

The source template is [s404_coordinator_authority.sql](../../scripts/s404_coordinator_authority.sql); runtime/startup never installs it. The coordinator has no inherited role memberships; the login membership explicitly disables inheritance.

The source keeps `(0x534953,1)`, one provisioning transaction,5s lock/30s statement timeout and read-only REPEATABLE_READ verification. Tests include session/xact lease contention, explicit rollback/connection close after lease loss, and two counterexamples: a separate migration connection survives lease loss; a privileged nonparticipant can perform DDL despite the advisory lock. These passing counterexample tests prove why E6 remains blocked. No partial Flyway strategy or startup bean is installed; BarÄ±ÅŸ's #102 HEAD `242a07e6cb7af30e34410aa01d05c926fc5e90d6` was inspected. It uses shared leases, contradicting the final exclusive same-connection decision, and is therefore NOT integrated. Same-connection termination/process-kill probes here validate the primitive protocol, not Flyway acceptance.

Local review inventory: [exact classes/counts](../../scripts/s404_v7_review_inventory.json). Run the two classes with the existing Failsafe plugin override on a new explicitly owned PostgreSQL18.7 server, then validate XML with `verify_s404_v7_reports.py --started-at <actual start epoch>`. Signature/observer unit fixtures are separate from PostgreSQL evidence. The Docker witness tool requires `--confirm-disposable CREATE_NEW_ONLY`, creates only unique labelled empty resources and exposes no host PostgreSQL port.

#100 remains the owner of hosted provisioning integration. POM and automatic provisioning CI inventory remain unchanged; inherited #94 HTTP-schema validation is carried forward once. The V7 persistence class has26 cases (including Grade/Audit freshness) and changes account/session cases to non-ADMIN rows with exact `DatabaseNotFresh` expectations; BarÄ±ÅŸ must reconcile #100's24-case count on integration. No local proof is labelled hosted acceptance. #90's127 and historical126 remain bound to their own source SHAs.

CLI remains unconditionally closed before Spring/DataSource/Flyway. Outstanding: final coordinator authority/attestation/fingerprint acceptance; independently enrolled E3/E5 values; BarÄ±ÅŸ's complete E6 abort/fencing/nonparticipant exclusion; Ahmet's independent reproduction. No existing SIS DB/volume is used, no production migration, deployment, merge or force push.

## Restore result and retained rejection

The standalone `DemoAdminV7RestoreProbe` uses only its own new empty source/restore databases and actual pg_dump/psql with owner/ACL commands retained. Owners, ACLs/grant options, audit trigger/UPDATE/DELETE/TRUNCATE defense and all seven history checksums survive. PostgreSQL18.7 deparses fifteen CHECK definitions differently after restore (casts/parentheses), so the exact structural/security fingerprint differs. The trusted manifest is not relaxed or regenerated from the restored target; target-identity and exact-schema guards continue rejecting it. Restore-equivalence canonicalization requires a separately reviewed technical decision. The probe is outside hosted provisioning inventory and is not actual target/restore acceptance.

## Combined exact-source inventory

Sources: #94 `c878e3aafa1f3256d5fb5203a53189cc008822c7`, prior #101 `a776d96b48b0e5fac9a34464dd82b91f02f192b2`, #103 `0742d279195f489ab3fd97b659c3ddb53a512d71`, #100 `64001b40a6fb2a759b21b84402d03b4948e7462d` and narrow #90 `628d8145d58261aa639e9c3249b0777267c4f97a`. Original inventory bytes are retained under scripts/inventory-history with source SHA and file digest. Historical126/127 are never relabelled as this candidate's evidence.

The current11-profile snapshot has explicit runtime9, Grade24, provisioning26 and migration-lease10 class inventories, preserving historical global definitions through count/identity-only snapshot overrides. Actual report testcase names are pinned for this source; same-count substitution, missing/extra, stale, retry/flaky and skipped XML remain rejected. The52 security/fingerprint/attestation/coordinator cases remain local opt-in and do not masquerade as hosted provisioning tests. No duplicate #100 job or competing suite name is added.

E6 source-derived fingerprint candidate: `239b176df3be595babc02042f6df137515c524c6ae08b309b61843a2af9b8e5b`. It includes the installed fencing objects, owners/ACL and explicit non-superuser migrator template. No real target identities are enrolled. Backup/restore keeps the E6 owner/ACL/function/event-trigger controls, but the15 CHECK deparse differences still fail exact fingerprint validation. Restoration runs DDL with the exclusive lease on its actual restore connection; it does not bypass/disable the fence.

E6 guard SQL is explicitly LF-pinned in .gitattributes: an actual Windows CRLF checkout reproduced a different function-body fingerprint. Only line endings changed in the integration candidate; #103 and V1–V7 migration blobs remain untouched.

Published binding references are now in Arda_Final_F94_S404_Decision.md. Coordinator privileges follow the explicit SELECT/MAINTAIN12 + Account-only INSERT/sequence USAGE list; audit mutation remains denied. This supersedes the earlier tighter MAINTAIN-only capability proposal without changing runtime audit permissions.

Failure semantics: V1–V7 and the injected probe migrations are transactional, but separate successful migrations may already have committed before a later failure. Neither session loss nor process kill rolls back earlier committed migrations or non-transactional SQL. Such attempts fail startup and never emit ready/success; exact history/fingerprint checks reject unaccepted partial/drifted schemas. No automatic repair, baseline or clean is performed.

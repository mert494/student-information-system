# S4-04-A: closed CLI, reviewable JDBC implementation candidate

Historical #92/f3c774e V6 record below. The current V7 successor is specified in
[the V7 security/lock review](S4-04_V7_SECURITY_REVIEW.md); this historical record
does not approve its fingerprint, authority or lock plan.

Refs [#65](https://github.com/mert494/student-information-system/issues/65), [#52](https://github.com/mert494/student-information-system/issues/52). Specific implementation sub-Issue [TODO]. Base `2df1fa19eed3f4a5b972f8ab5126f4a0730f3991`. This candidate carries forward the local 22 December implementation without changing #85/#89/#90 or importing their unrelated diffs.

`--operator=demo-admin` always exits2 before opening a context, datasource or Flyway. It validates exact mode/confirmation, opt-in flags and active profiles `postgres,operator`; include/group/additional/custom-default/config-import/application-JSON/system-property profile overrides are refused. Legacy Console/operator/bootstrap behavior stays intact. No endpoint, listener, credential default or authentication bypass is introduced.

## Implemented candidate components

| Component | Behavior |
|---|---|
| InitialAdminBootstrap.createFreshDemo | Existing REQUIRES_NEW/READ_COMMITTED template; local5s lock/30s statement timeouts; existing advisory key `(0x534953,1)`; nine exact SHARE ROW EXCLUSIVE table locks; transaction guard twice; any-ADMIN and all-table freshness; existing normalization/Argon2id/store insertion; ID returned after commit |
| DemoAdminVerifier | PostgreSQL-enforced read-only REPEATABLE_READ; separate nonlocking projection; password/dummy check; ACTIVE/ADMIN and absent Student/Instructor bindings; no Session/rehash/update |
| DemoAdminPreflight | JDBC-only read-only preflight; strict parameterless single-target URL; current database/server identifier/version/recovery; schema read privileges; exact6 migration/checksum/success rows; catalog SHA256; same validator callable at protected transaction boundary |
| DemoAdminMetadata | Stable UTF8 catalog manifest v1, Java-sorted JSON-array rows; fixed search_path restored after use; no OIDs, owners, current sequence values or business data; definitions for relations/columns/constraints/indexes/sequences/views/triggers/routines/enums |
| DemoAdminExecution/Receipt | Internal, unwired adapter boundary: CREATE_NEW reservation before operation; initial POSIX0600 or owner-only Windows ACL; alias/replacement/existing-path refusal; no credential fields; publication only after committed operation returns; failures have no successful receipt |

Expected metadata resource `backend/src/main/resources/demo-admin/metadata-v1.txt` was produced from a newly empty PostgreSQL18.7 DB migrated with this checkout's immutable V1–V6. Candidate SHA256: `c1fbb2f37144fa8b27d40bf836e482bdd3aacf6fc2e9ebbc333a3a8b22de8397`. This is a reproducible source-derived **candidate**, not an accepted deployment fingerprint. Its catalog coverage/serialization requires Arda review before being treated as normative. Roles/ACL authorization and deployment/volume identity are separate gates, not claimed by this hash. No runtime target can enroll its own expected values.

The PG test writes a regenerated manifest to `backend/target/demo-admin-metadata-v1.txt` and requires byte equality with the versioned resource. A migration/schema change must fail review checks until the manifest and expected history receive explicit review. V1–V6 are unchanged. There is no migration/baseline/repair in the operator components.

## Exit and output boundary

| Exit | Meaning |
|---|---|
|0|Internal adapter: operation committed and receipt published|
|1|Unexpected/precommit failure, no success claimed|
|2|Invalid/denied config, existing output, or closed CLI authority gate|
|3|Existing ADMIN/nonfresh DB refusal|
|4|VERIFY mismatch|
|5|Operation completed/committed but output failed; explicitly disclose committed state; do not retry CREATE; later VERIFY to a new path|

Receipt fields: schemaVersion, mode, status, accountId, role, environment (`demo`/`test` only). Parent directory must be operator-owned/controlled. A private hard-link reservation anchors file identity even on Windows where BasicFileAttributes.fileKey is null; unsupported/denied link creation fails before DB access. The reserved file is empty until commit; mismatches/failures remove that reservation. An output failure cannot undo a committed account. No automatic retries, business-data deletes, resets or partial-success exit0.

## BLOCKED activation gates

[Barış's inventory](https://github.com/mert494/student-information-system/blob/81dcf0479c8929cd8ad0b2e2b21ebb19f5ddfa2d/docs/sprint4/S4-04_Resource_Inventory.md) calls E1–E6 proposals. **BLOCKED:** formal E1–E6 acceptance; actual authorized server system_identifier/volume/project identity; acceptance of source-derived schema fingerprint/catalog coverage; enforceable deployment and migration coordination. An environment variable cannot approve these. There is no enabled production registry or complete CLI datasource/credential adapter. Do not claim the internal adapter is an operational demo command.

## Shared migration/provisioning lock design — not wired into startup

Provisioning holds the existing transaction-scoped two-int advisory lock until commit. Proposed FlywayMigrationStrategy wrapper would own a dedicated open JDBC connection, acquire the **session-scoped lock with the same two-int key**, run Flyway while that lease remains held, then unlock in finally and close. This is required because Flyway may use several connections/transactions: a callback-local xact lock can end before migration ends, and a different lock key would not coordinate. Session/xact locks on the same database/key conflict; real PG test demonstrates exclusion. No Spring bean/callback/startup behavior is added here.

Before approval: resolve nonparticipating deploy/raw DDL exclusion, lock acquisition order, connection-loss cancellation and migration failure semantics with Arda/Barış. A lost lease connection while Flyway continues is unsafe; the wrapper must abort migration, and operations must remain stopped. Host flock plus checking sessions is insufficient against a new nonparticipant. Same-key advisory locks coordinate participants only. Until the complete protocol is accepted and tested, activation stays blocked.

## Tests and reproducibility

JDK21; backend `mvnw.cmd clean verify`. PG tests are **opt-in**, not silently added to existing CI127 inventory/POM includes. Use a new disposable PostgreSQL18.7 server with dummy postgres/isolated-test-only credentials; set `SIS_DEMO_TEST_DISPOSABLE=yes`, `SIS_DEMO_TEST_SERVER=jdbc:postgresql://127.0.0.1:<new-port>`, then:

```text
mvnw.cmd test-compile failsafe:integration-test failsafe:verify -Pruntime-persistence-it -Dit.test=DemoAdminPersistenceCheck
```

The suite creates a separate new `sis_demo_admin_<UUID>` database per case and runs test-only Flyway setup. Never supply an existing SIS/demo server.24 real PG cases cover create/verify/unchanged rows, DB-enforced read-only, existing ADMIN, all9 table freshness cases (with FK dependencies), metadata/checksum/DB/server mismatch, source manifest consistency, same physical transaction/xmin, two concurrent creates, independent writer before/after locks, lock timeout, constraint rollback, connection termination and shared migration advisory key. The tests' expectation factory/no-op callbacks are test-only and cannot authorize CLI activation.

No independent QA or deployment acceptance is asserted. Existing hosted inventory remains126 at this develop base; #90's127 is separate and unchanged. A future dedicated hosted profile and exact suite/case inventory need a separately reported scope/review, without weakening existing guard rules.

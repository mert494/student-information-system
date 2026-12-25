# Restore CHECK equivalence review candidate — #65

Decision provenance update: the original preparation used the user-relayed team message. The architecture direction is now formally recorded in [Arda’s #101 decision8041443197](https://github.com/mert494/student-information-system/pull/101#issuecomment-8041443197). It mandates separate trusted restore semantics and preserves the initial exact fingerprint; it does not approve this implementation or a #101 HEAD. [The #94 decision8041440724](https://github.com/mert494/student-information-system/pull/94#issuecomment-8041440724) approves only865133d and explicitly tracks F94-8. Local4a87556, e10a454 and756a031 remain review candidates. The original source heads and timestamped evidence are preserved; their former pending-record provenance is superseded only within these published scopes. See [the reconciliation and follow-up register](S4_OFFICIAL_DECISION_FOLLOWUP.md).

This tool is completely separate from provisioning. It never supplies a fingerprint, target identity, registry entry or acceptance flag to production. The exact source manifest and V1–V7 migrations remain fixed. The first provisioning exact-fingerprint check is unchanged; the restored database still fails it and does not inherit source target identity. The Java capture asserts both rejections, owners/ACL/event-trigger/audit protections and migration checksums.

## Argument, not similarity

QA portability follow-up (distinct from Arda's trust-anchor F110-1): [Ahmet's #110 review](https://github.com/mert494/student-information-system/pull/110#pullrequestreview-6501463471) observed native Windows PostgreSQL reporting bare `18.7`. The review candidate supports that exact release only when `server_version_num` is exactly `180007` and `version()` binds the same display version to an x86_64 Windows/MSVC 64-bit build. The pinned x86_64 Debian/Linux 64-bit capture remains supported. Unknown platforms/build identities, missing numeric evidence, prerelease/lookalike versions and mismatched contexts fail closed. Locale/collation, binary-cast, typed-tree and source-manifest checks remain mandatory. The Docker capture still requires its original pinned image and owned-container checks; no native adapter or operational target support was added. Version metadata is evidence about execution context, never the manifest trust anchor. New candidates require independent review; the old APPROVE is not inherited.

F110-1 follow-up: [Arda's exact-HEAD review](https://github.com/mert494/student-information-system/pull/110#issuecomment-8047422275) requires an independent anchor. The verifier now pins SHA-256 `239b176df3be595babc02042f6df137515c524c6ae08b309b61843a2af9b8e5b` in source. Its bytes were independently fetched from immutable #101 `815928867bb6cd2d6785f48f4fe1a7d440fee207`, file `backend/src/main/resources/demo-admin/security-metadata-v2.txt` (Git blob `ad17061f72a9c055092aa09b4aa534e8e3645d74`), and matched the local Git object and Arda's decision. The adjacent checksum is only a consistency check, never the expected trust anchor. Changing both manifest and checksum is rejected before reading capture metadata. Target, environment and CLI values cannot select the expected digest. The change remains a local review candidate; independent re-review is pending.

The capture must exactly match the versioned trusted source manifest (including its SHA-256). All non-constraint security/structural metadata and all other constraints must match. CHECK sets, validation state, columns, type modifiers and collations must match. PostgreSQL 18.7 and identical database locale/collation context are required. Fresh pinned owned servers and their unmodified pg_catalog are part of the execution assumptions; capture JSON by itself is not resource attestation.

The parser rejects unknown nodes, fields, functions, types and coercions. Equality of normalized typed trees preserves operator/function/type IDs, column numbers, literal Datum bytes, argument order, null-test kinds, collations and thresholds. Only these rules are allowed:

1. Source positions and PostgreSQL display-only coercion forms have no evaluation effect. A function ID, argument or type is never removed.
2. Association of pure, total SQL AND expressions: in three-valued SQL logic, AND is the minimum on FALSE < UNKNOWN < TRUE. Therefore regrouping any finite list preserves its result, including UNKNOWN. The complete 27 three-input truth cases are also checked. The supported operators/functions are fixed built-in comparisons, length/btrim, int4-to-numeric and scale; user functions, arithmetic that could raise evaluation-order errors, volatility and new operators are not admitted.
3. Only binary, non-narrowing varchar-to-text relabels are admitted. The actual catalog cast must be binary with no cast function. For the fixed literal varchar arrays, applying this unchanged element coercion to the array is equivalent to applying it to every literal element before constructing the text array. Dimensions, element order/bytes, type modifiers and collation remain identical. NULL input/ANY behavior is preserved because the same text equality and operands remain.

These are sufficient typed-expression equivalence arguments for this fragment on the pinned server, not a general SQL theorem prover. Different or unsupported normal forms fail even if examples happen to agree. PostgreSQL CHECK accepts TRUE and UNKNOWN; proving equality of all three truth values is stronger than proving equal acceptance only.

## Real execution controls

The 15 textual differences (nine enum arrays and six numeric checks) are reviewed individually in the generated report. All 25 public CHECK trees are checked, including three whose rendered text is identical but display-form AST fields differ.

Real DML is executed against rollback-only probe tables having the exact referenced column SQL type and one source/restored CHECK. This intentionally isolates the CHECK from unrelated FK, NOT NULL and other CHECK errors. These behavior samples are auxiliary; they are never the universal equivalence argument.

Each actual restored CHECK is then ALTERed under the same-session exclusive lease. Its new PostgreSQL tree must be rejected by the proof engine. A valid source value rejected by the mutated CHECK is demonstrated on the isolated typed probe. All 15 mutations and probe DDL are rolled back. A real unsupported COALESCE transformation is also rejected as unproven, despite potentially agreeing on selected acceptance examples. The final constraint definitions and absence of probe tables are rechecked. Only the newly owned tmpfs server is removed.

## Reproduce

Compile the backend test classes (run a successful verify for a jar/classpath report). From this checkout, set JAVA_HOME to JDK21, then run:

```powershell
python scripts/capture_owned_restore.py <new-output-directory> --classpath-report backend/target/surefire-reports/TEST-com.example.sis.grade.domain.GradeTest.xml
python -B -m unittest discover -s scripts/tests -v
```

The capture does not accept an existing DB/server target. Its Java helper uses the established synthetic V7 fixture only. This execution is not operational backup scheduling, RPO/RTO acceptance, production migration, resource identity acceptance or provisioning acceptance.

Primary semantics references:
- [PostgreSQL 18 primitive expression nodes: RelabelType, ArrayCoerceExpr, CoercionForm](https://github.com/postgres/postgres/blob/REL_18_7/src/include/nodes/primnodes.h)
- [SQL three-valued logical operators](https://www.postgresql.org/docs/18/functions-logical.html)
- [CHECK semantics and NULL acceptance](https://www.postgresql.org/docs/18/ddl-constraints.html#DDL-CONSTRAINTS-CHECK-CONSTRAINTS)

The architecture decision is published. Arda’s exact-head review of this proof fragment/implementation and Ahmet’s independent reproduction remain pending; publication of the architecture record is not implementation acceptance. CLI remains closed. No fingerprint exception, push, merge or deployment is authorized.

# Official decisions, follow-ups and restore comparison — #60 / #64 / #65

This is a documentation reconciliation. It supersedes earlier user-relay provenance only within the official scopes below; it does not rewrite tests, authorize operations or approve local successor heads. The referenced open PRs remain Draft.

## Verified official decisions

| PR / official record | Exact approved SHA | Scope | Limit |
| --- | --- | --- | --- |
| [#93 / 8041439725](https://github.com/mert494/student-information-system/pull/93#issuecomment-8041439725) | `7bfc93cac362b8a47fcfd2d591243bb2bf06915d` | Canonical OpenAPI artifact only | No runtime/product/merge/deployment/CLI authority |
| [#94 / 8041440724](https://github.com/mert494/student-information-system/pull/94#issuecomment-8041440724) | `865133d3bd641ef63ba5d90797a9b67a368df3b0` | Grade backend only | F94-8 tracked MINOR; new4a87556 and frontend not covered |
| [#95 / 8041441657](https://github.com/mert494/student-information-system/pull/95#issuecomment-8041441657) | `24b0de322ba71ba9db6114a01d5d5da456636131` | Synthetic page.setContent/network-abort runner tooling only | Not product E2E/runtime acceptance |
| [#98 / 8041442464](https://github.com/mert494/student-information-system/pull/98#issuecomment-8041442464) | `22c36ed841d0afd1878fa9d42b6c6fd3d6765d12` | Anonymous E2E-02-b/d and evidence verifier only | Docker runner not independently executed; F98-1/2/3 follow-ups open |
| [#101 / 8041443197](https://github.com/mert494/student-information-system/pull/101#issuecomment-8041443197) | `None — architecture only` | Separate restore-equivalence architecture direction | No implementation SHA approved; current8159288 is explicitly not approved |

All five comments were read through GitHub and authored by ardaberkkara1. The first four named SHAs match current PR HEADs. #101’s comment does not name an approved implementation SHA;8159288 is only the current PR context.

#93 approval applies to api/grade-openapi-candidate.yaml, not its deliberately inactive api/openapi.yaml. The candidate is byte-identical to #94’s active API; its reconciliation patch was reapplied to the exact raw develop2df1fa1 blob in a separate temporary index and reproduced that candidate. No working source or approved branch was changed.

## Historical provenance and preserved candidates

- F94-8 `4a87556b62a099851c550702af894275c91cdef6`: separate successor to approved865133d. The official backend approval tracks F94-8; it does not approve this fix HEAD.
- Restore `e10a4543b82ad2745e9f8a382ef5dec966e27552`: the architecture reference is now published, while the proof fragment and implementation still require exact-head review.
- Combined `756a0311cdc33bc5d3a42daa487c34ea2fb60cbc`: its local5/5 evidence remains valid for that snapshot; no final hosted or independent runtime approval is inferred.
- The original S4_FINAL_REVIEW.zip, SHA e1e40d7e9117b94a3dac3b3f759d7131ad2991b6f34aefd19b6b55968cd819b3, remains unchanged. Its pending-record/user-relay fields describe preparation time. This scoped update supersedes their current decision status, not their execution evidence. Local implementation/independent-review pending statuses remain.
- This documentation successor changes no production, proof or test code from e10a454; prior135 Python results are not relabelled as a new run.

## #105 follow-up list

Source: [Ahmet review6499312359](https://github.com/mert494/student-information-system/pull/105#pullrequestreview-6499312359), exact e4f88b320679b40e8dcc9e1dd02f64214cb4888a. His APPROVE covers five test definitions, fixture and grade verifier. His runtime copy removed the F103-1 line, used installed Chrome and replaced Docker with native PG; this does not approve a final integrated/pinned runtime.

| ID | Severity / owner | State and next step |
| --- | --- | --- |
| F105-1 | MAJOR dependency; Mert UI delta / Azra source coordination | OPEN. #104e0a7151 alone failed4/5 in Ahmet’s negative control. Separate four-file2415157 exists but has no PR. Plan its own Draft PR on #104 after push/PR approvals; leave Azra’s branch unchanged. If Azra carries the same changes, compare/reverse-apply-check and omit the duplicate overlay. |
| F105-2 | MINOR acceptance; final runtime/QA | OPEN. Hosted12/12 for e4f88b3 did not run browser cases. A hosted real-runtime run must bind the final integrated SHA after dependency reconciliation. Prior local5/5 on756a031 does not close this item. No workflow/runtime resource was created here. |
| F105-3 | NIT; Mert runner | LOCAL FIX READY / INDEPENDENT REVIEW PENDING. 23b269035dbb7c16035c158caae47d591ae8d642 on basee4f88b3 changes only native root resolution in scripts/run_grade_e2e.mjs. Case identities, fixture, verifier and product code are unchanged. |

New checks on23b2690: Node syntax PASS; environment sanitizer2/2; frontend105/105; Grade E2E TypeScript PASS. A probe executes the actual runner preamble with a real Windows8.3 module URL: the new root is native canonical, and long-path input also works. Local Vite client/entry return200; real headless page is nonblank with zero JS errors. The old404 was NOT reproduced on this machine (old client also200), so independent closure remains pending. No backend, Docker, database, volume or operational resource was created. Full Grade product E2E was not rerun on23b2690; its prior5/5 belongs to756a031.

The review’s F103 dependency still applies to upstream #1018159288. Local e2bca35 carries #10349f4f49 with preserved Windows evidence. These five official records do not approve that successor or replace independent exact-head reproduction. F98-1 cleanup, F98-2 port race and F98-3 jar/source binding remain carried follow-ups; this patch does not broaden into them.

## #106 comparison — complementary scope, no new backup implementation

Inspected [#106](https://github.com/mert494/student-information-system/pull/106) at597b64178c5a612ec0fa12f30f71a86c3f300ad2, based on6a4aa9fbee76554e7dd175a0315a13e08c89b4bd (#91 operations branch). Its script was NOT executed and Barış’s branch was not changed.

| Aspect | #106 operational tool | Existing e10a454 review |
| --- | --- | --- |
| Role | sis_backup.sh owns dump/restore, snapshot and operational data/access checks | Isolated review/capture and typed equivalence proof; not another operational backup CLI |
| Reference | Backup constraints.txt/access.txt plus versioned known_check_rewrites.tsv | Fixed trusted #101 v2 manifest239b176d… and source/restore typed trees |
| Constraint binding | Relation/name/type/convalidated in CONSTRAINTS | Same plus column number/type/typmod/collation and typed Var/operator/function/literal binding |
| Method | Exact whole-line lookup maps known source text to restored text, then diff; author-reported390 matching examples | Restricted typed argument; auxiliary420 DML observations,15 actual changed-tree rejections and unknown COALESCE rejection |
| Security | access.txt compares owners/ACL/roles/functions/triggers etc; useful independent controls | Full trusted nonconstraint metadata equality, preserved exact fingerprint, actual audit/DDL-denial assertions |
| Target boundary | Author proposes retaining #101’s restored-target denial;10 new mappings still await decision | Restored target stays rejected; no initial fingerprint/source-registry enrollment change |

New static check: all15 TSV before/after pairs are byte-identical to our captured CHECK definitions. There is no second transformation list to invent. A lookup can encode previously reviewed equivalences, but the mapping and finite390 examples alone are not the typed semantic argument requested by8041443197. #106’s67/67 and390 comparisons are author-reported prior evidence, not new independent results here.

Keep Barış as operational-tool owner and retain our checker as a separate review/evidence component. Do not copy a second TSV, create another backup command, wire a provisioning exception or automatically install a hook. Arda must review any future evidence interface/source-of-authority boundary. #106 text files lack conbin/column-type capture needed by our checker; no adapter is implemented here. Our fixture-specific capture is not a general production restore adapter.

## Publication boundary

The companion local PUBLICATION_PLAN.md/JSON freezes exact bases/heads and approval gates. It is a proposal only. No push, PR creation, branch merge, hosted product runtime/resource creation, real restore or deployment occurs. Existing Draft status and CLI closure remain. Preserved756a031 does not contain23b2690; a future post-runner integration SHA must be recorded and retested when authorized, not guessed or substituted for the preserved snapshot.

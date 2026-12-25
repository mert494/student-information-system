# Sprint 4 demo and delivery review — #52 / #60 / #64 / #65

This is preparation, not final product acceptance. Author-run integrated validation and Ahmet's independent QA remain separate. All PRs stay Draft; provisioning CLI is closed. No production migration, operational resource creation, publication or deployment is part of this candidate.

## Official product decisions

[Inactive offering policy](https://github.com/mert494/student-information-system/issues/52#issuecomment-8046417758) requires HTTP403 for Instructor Grade create, update, publish and republish on an INACTIVE CourseOffering. Existing published Grades remain visible to their respective Students; Grade records/version and audit history must be preserved.

[Final demo/delivery criteria](https://github.com/mert494/student-information-system/issues/52#issuecomment-8046483225) specify 1 ADMIN, 1 assigned INSTRUCTOR and 2 STUDENT accounts, CENG301 — Operating Systems, Fall2026. These are the required demo configuration, not provisioned resources. The automated Grade suite intentionally retains its existing synthetic five-account/two-student inventory, including an extra unassigned Instructor for denial checks. Its fixtures are not provisioning acceptance.

Demo sequence: create DRAFT Grades for both Students; publish; each Student reads only their own Grade; draft/unpublished Grades stay hidden; correct StudentA with a reason; retain the previous published value until republication, then show the correction. Demonstrate ADMIN read/create/update/publish denial, unassigned Instructor403, cross-student denial, 409/428 and explicit reload without mutation replay. Finally deactivate the offering: all four mutations must return403 while previous publications/history remain intact. The current suite has one Grade and does not by itself prove the full two-published-Student demo.

## Five preserved Grade test IDs plus the INACTIVE regression / SRS traceability

Exact titles remain in `scripts/grade_product_inventory.json`; the first five titles and bodies remain unchanged. The sixth scenario extends the fixture in a controlled phase after the original five finish. Retries0, repeatEach1, workers1; any skip/retry/failure invalidates acceptance evidence.

| Existing test ID / title | Requirement | Evidence exercised |
| --- | --- | --- |
| Grade lifecycle: create, update, publish, correction, previous snapshot, republish | FR-06 / FR-07 | Real DRAFT writes, student empty state, publication, reasoned correction, previous snapshot, republication |
| 409 stale update locks editor until an explicit real reload | FR-06 | Real conflict, disabled mutation, one PUT, explicit GET reload, no replay |
| 428 real versionless update locks editor and reload recovers without automatic replay | FR-06 | Version removed from outgoing request, real backend428, one PUT, explicit reload |
| Cross-user Instructor/Student requests are denied and other student sees no grade | FR-06 / FR-07 | Assignment and student isolation, empty unauthorized student's collection |
| ADMIN Grade denial covers role navigation, deep links, reads and mutations | FR-06 / FR-07 | Role navigation and direct API denial |
| INACTIVE CourseOffering: four mutations return 403 without writes and published snapshot stays visible | FR-06 / FR-07 | Four real403/FORBIDDEN responses; full Grade/audit snapshot hashes unchanged; real UI403, previous student publication, other-student isolation |

The [SRS FR-06/FR-07 definitions](../sprint2/SRS_Draft.md) describe assigned-course Grade entry and own published Grade access. INACTIVE is an additional [official #60 PO rule](https://github.com/mert494/student-information-system/issues/60#issuecomment-8046418822), exercised by the separate sixth test ID.

## Preserved baseline finding: inactive offering mutations

Separate test-only candidate `89ffc2d00d438066630cd3b9e199c7d4fd6c12d4`, based on integrated `8b6e080a959333237bc5276d733a617c5b4d280f`, tests existing production behavior over real HTTP/PostgreSQL18.7. Test class: `GradeInactiveOfferingDecisionCheck`.

| Test ID suffix | Expected | Observed |
| --- | --- | --- |
| inactiveOfferingCreateMustReturn403WithoutWrites | 403; no Grade/audit change | FAIL:201, Grade/audit created |
| inactiveOfferingUpdateMustReturn403WithoutWrites | 403; no version/audit change | FAIL:200, Grade/version/audit changed |
| inactiveOfferingPublishMustReturn403WithoutWrites | 403; history unchanged | FAIL:200, publication/version/audit changed |
| inactiveOfferingRepublishMustReturn403WithoutWrites | 403; old publication retained | FAIL:200, corrected publication/version/audit changed |
| inactiveOfferingKeepsPublishedSnapshotAndAllGradeAuditHistory | Prior publication visible only to its Student, full rows unchanged | PASS for deactivation and reads without a mutation attempt |

Tracking: #52; separate implementation issue [TODO]. No production policy patch was applied. The first author-run attempt had a local signing-configuration error; the second exposed the product failures but also an existing CREATE_NEW evidence-file collision. Both are retained. The fresh third run executed all five cases: four failures, one pass, zero error/skip/test retry. Those baseline failures remain preserved. The local backend successor adds ACTIVE eligibility under the existing transaction-held CourseOffering FOR SHARE lock before mutation, with31 real Grade HTTP tests (the original24 plus these five and two lock-order checks). New-source acceptance requires independent review; old APPROVE decisions do not transfer.

## Independent QA closures are exact-HEAD scoped

| Finding | Reviewed HEAD | Official QA source / boundary |
| --- | --- | --- |
| F103-1–4 | #103 `49f4f494b01ca8ee79e896ea2f78b87e4628ddb7` | [6501462670](https://github.com/mert494/student-information-system/pull/103#pullrequestreview-6501462670): E6/native Windows fallback; not combined provisioning or architecture acceptance |
| F94-8 | #107 `4a87556b62a099851c550702af894275c91cdef6` | [6501463007](https://github.com/mert494/student-information-system/pull/107#pullrequestreview-6501463007): closed by independent NUL400/no-write verification; later integrated HEAD not automatically approved |
| F105-1 | #104 `5d33f53a1d1247fdfec4a19ec3dff709dfdcefe5` | [6501463315](https://github.com/mert494/student-information-system/pull/104#pullrequestreview-6501463315): UI wiring; use current104 directly, never reapply2415157 |
| F105-3 | #109 `23b269035dbb7c16035c158caae47d591ae8d642` | [6501463165](https://github.com/mert494/student-information-system/pull/109#pullrequestreview-6501463165): native realpath only |
| F101 follow-ups / F108-1/2 | #108 `e2bca3534982fe9ae0ca8f3dafed7499d612bca1` | [6501462846](https://github.com/mert494/student-information-system/pull/108#pullrequestreview-6501462846): backend QA; new document corrections need their own review |

F105-4 counter alignment changes only synthetic fixture setup; the next run records all eight sequence states, the genuine pre-alignment negative control, aligned state and postflight consistency. It does not change test identities, fixture row inventory, product code or migrations. The sixth scenario first checks the original five-case postflight5/9/2/1/6. It then uses only the inspected, labelled, pinned tmpfs fixture to add two synthetic Students and Registrations (default IDs), creates one DRAFT through the real active backend, and deactivates the offering without a new product endpoint. Three additional real logins yield final accounts5/sessions12/students4/Grades2/audits7. All four refused operations compare hashes of full Grade and audit rows, including version/timestamps. Previously aligned sequences advance normally; postflight checks still cover all eight tables. No token, password, SQL row content, trace or sensitive fixture dump is placed in the extra proof artifact. The verifier requires the sixth ID, exact four-operation proof, source/invocation identity, unchanged snapshot digests, original-five intermediate counts and exact final inventory. Previous five-only evidence is rejected. Frontend403 uses the existing error alert and preserves the server snapshot; no new UI feature is added.

F105-2 remains OPEN: ordinary CI does not run the hosted real-runtime browser scenarios on the final integrated SHA. Local Chromium runs and Ahmet's local compositions are not that acceptance.

Arda's [F110-1 trust-anchor rejection](https://github.com/mert494/student-information-system/pull/110#issuecomment-8047422275) remains distinct from [Ahmet's F110-1 QA portability note](https://github.com/mert494/student-information-system/pull/110#pullrequestreview-6501463471). Local fixes require new independent review; the old APPROVE cannot override Arda's blocker. See [restore proof boundary](https://github.com/mert494/student-information-system/blob/9d8658bde41cb20f6c8ba2a5bae5835c028d3777/docs/sprint4/RESTORE_CHECK_EQUIVALENCE.md) in the separate restore candidate; restore tools are not imported into this product tree. F106-1 timing portability belongs to Barış; no change to his implementation.

## Backup/recovery evidence and deferred scope

Approved policy: daily backups, RPO≤24h, RTO≤4h; a 12h backup interval is compatible with the RPO target. The cadence is a policy, not evidence of a running scheduler. The author's fresh synthetic source→dump→restore check proves supported CHECK semantics, V1–V7 history/security consistency, GradeAudit defenses and restore-target rejection. It does not exercise production-size recovery, scheduling, off-machine copies or data-loss age. The capture does not separately instrument restore duration, so no measured operational RTO compliance is claimed. Ahmet's [#106 review](https://github.com/mert494/student-information-system/pull/106#pullrequestreview-6501463634) reports independent synthetic row/content checks and notes F106-1 timing portability; it explicitly excludes scheduling and real RPO/RTO acceptance. A timed approved operational restore and data consistency report remain required.

Multiple assessment records, weighted averages, enrollment cancellation/re-enrollment and E2E-02-c remain deferred. Sprint3 MINOR findings retain their [original descriptions/evidence](../sprint3/Sprint3_QA_Acceptance_Report.md): F-08 — generic409 details cannot distinguish full/closed, and an end-before-start offering shows the required-fields message; F-11 — the login label permits e-mail but e-mail returns401, username works. Neither finding was retested, fixed or closed here.

Exact candidate/source SHA, individual test IDs/results, retry/skip data and relative evidence paths are recorded in the ignored review package, independently of prior archives. Hosted preparation is a recipe only; no workflow dispatch, push or PR update is authorized.

# Provisional Sprint3 submission readiness — December13,2026

Refs #52,#64–#67,PR68–75. Deadline from Mert and #66: December14,2026,23:59 Europe/Istanbul. This directory/archive is PROVISIONAL, NOT FINAL-APPROVED, NOT submitted and not a release. No receipt/tag/main integration is fabricated. Successor is local/uncommitted on top of5478b533853cfaf9e91d37cf3ec4b71173755741; exact computed source tree and file hashes belong to the external SOURCE_MANIFEST.json.

## Installation, runtime and operator provisioning

Prerequisites: JDK21, Node24/npm, Python3, Git, Docker/Compose with approved PostgreSQL18.7 image digest64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328. No dependency caches or credentials are shipped. Build the backend with full `cd backend; ./mvnw -B -ntp clean verify` (Windows mvnw.cmd). Build the frontend with `npm ci --no-fund --no-audit`, `npm run build`, `npm run test:coverage`. No skip-tests packaging is accepted as verified evidence.

The submission root RUNBOOK.md provides isolated disposable PostgreSQL and full126 verification, explicit CREATE_NEW_ONLY confirmation, UTF8/primary authenticated TCP readiness and retained resources. RUNTIME_DEMO.md provides the same approved Compose→datasource→backend→Vite topology. Export private datasource credentials and SIS_AUTH_JWT_SECRET_BASE64 through process environment; enable SPRING_PROFILES_ACTIVE=postgres and SIS_AUTH_ENABLED=true. Never put secrets in VITE variables, URLs, command arguments, Git or evidence. Default auth-disabled mode exposes only process GET/health and denies business routes.

Start PostgreSQL before Spring; Flyway validates/applies V1→V6 and Hibernate validates mappings. Start the verified JAR, then frontend devserver with VITE_BACKEND_URL matching loopback backend. Public `/health` and dev `/api/health` proxy must succeed; anonymous `/api/v1/*` is401. Vite preview alone is not an API reverse proxy; hosted deployment/TLS is a separate topology decision, not silently implemented for the local MVP.

Use a trusted interactive console, never directSQL/bootstrapHTTP/defaultcredentials:

```bash
java -jar backend/target/sis-foundation-0.0.1-SNAPSHOT.jar --operator=bootstrap
java -jar backend/target/sis-foundation-0.0.1-SNAPSHOT.jar --operator=department
java -jar backend/target/sis-foundation-0.0.1-SNAPSHOT.jar --operator=term
java -jar backend/target/sis-foundation-0.0.1-SNAPSHOT.jar --operator=instructor
java -jar backend/target/sis-foundation-0.0.1-SNAPSHOT.jar --operator=student
```

Bootstrap only a NEW isolated database without an existingADMIN; it locks and commits under the approved mechanism. Existing demo_admin/password are operator-owned and must never be reset withSQL. Each later operation authenticates a realADMIN, rechecks live role in transaction and revokes its temporarySession. Enter credentials privately one operation at a time. No public account/reference creation endpoint is invented.

## Scope, contract and demo

FR01–05 P1: real login/logout/live roles/ownership; ADMIN Student/Course create/list/read/PATCH; controlled references and Offerings; Student self/Admin on-behalf enrollment; own-enrollment reads; constraints, locking, rollback and persistence. Cancellation is explicitlyDEFERRED by POcomment7623534204; grades, prerequisites and advisor workflows are deferred; Section is outsideMVP under Arda review6304236739. Historical SRS/QA requirements remain in history; PR68 T05-18 is deferred for December14 rather than marked failed/passed.

Use [December14_Demo.md](December14_Demo.md). Offering1 is historical and closedDecember12. Create a NEW Offering through real ADMIN UI with actual Course/Term/Instructor selections, positive capacity2 and `2026-12-11T00:00:00+03:00`→`2026-12-15T00:00:00+03:00`(exclusive). Record actual generatedID. ADMIN enrolls DEMO-UI-002; demo_student later self-enrolls. A rehearsal repeat uses another NEW Offering, not cancellation/deletion/SQLextension. NativeChrome and independent QA evidence must identify the actual source/runtime and be recorded separately from in-app-browser verification.

## Evidence / approval / contributor ledger

| Contributor | Actual provenance | Acceptance boundary |
| --- | --- | --- |
| Mert / mert494 | PR69/70/71/74/75, combined code and local executions; Codex-assisted preparation | Author execution, not independent acceptance |
| Barış / baryyss-001 | PR73 originalfoundation ancestry; reported finalC126 validation | Archive9dcf547a… requires actual file/content verification; A/B independentNOTRUN |
| Arda / ardaberkkara1 | #52 architecture, PR75 review6304236739 | Wire/Section/Instant/Error dispositions recorded; final successor OpenAPI/check approval pending |
| Azra / azrayy | Original PR72 authors retained through -x cherry-picks; prior auth/navigationa11y | New six-task local work unavailable/unpublished; no replacement/cherry-pick authorized |
| Ahmet / ahmetserdar41 | PR68 strategy and PR72 scopedindependent review | No actual independent fullMVP/nativeChrome acceptance found for75 |
| Nurefşan / nsnkcc | #52 P1/role/product decisions and cancellationdeferral7623534204 | Scope decisions recorded; final submission acceptance separate |

Published71db has actual hostedrun48839405833 attempt2,12/12jobs,126PG checks; all13artifacts hash/CRCchecked. Its previousMert local/browser proof and contributor-reported Barış result are historical evidence of that source only. The successor adds documentation and isolatedcontractchecks/testexecution, not runtimeproduct/schema changes; previous approvals are not automatically transferred. New successor hostedCI is NOT RUN until separatelyauthorized push. Exact new localresults/counts/checksums are included in provisional evidence, separate from historical126.

## Actual submission requirements and remaining blockers

Issue66 requires six-member contribution chains, exact reviewedsource/CI/runtime evidence, explicit POacceptance/deferrals, separate authorizedintegration/release proposal, attachment/access/deadline confirmation and actualreceipt only after submission. Issue66 comments7426208732/7443889990 propose durable final-SHA evidence layout; they are not an official upload-format decision. Final integrated develop/main SHA's hostedartifacts must replace/cross-reference intermediate PR evidence after separatelyauthorized integration. No Maven caching change is included.

The authoritative course upload portal/channel, team/filename/size rules, finalrelease/tag approval and actualdeliveryreceipt are NOT supplied or verified here. Mert must confirm these before uploading; this package alone cannot close66. Barış's actualarchive, Ahmet's fullP1/Chrome acceptance, Arda's finaldocument/check approval, a freshdemoOffering/rehearsal and finalscopedPO acceptance remain explicit gates. Do not label missing evidence inspected or nativeChrome accepted.

## Controlled publication and integration proposal — NOT executed

Request Mert's separate authorization to stage/commit only the exact changed-file manifest and normallypush `feature/sprint3-final-mvp-review`, expectedremoteHEAD5478b533853cfaf9e91d37cf3ec4b71173755741. If that HEAD moved, stop and reconcile. No forcepush, branch/settings/secretchange, ReadyforReview, merge, release or submission is covered. Proposedmessage: `docs(api): reconcile approved Sprint3 MVP contract and drift checks`.

Logical integration order: #69foundation→#73database→#74CI→#75 plus this separatelyreviewed successor. #70/#71/#72 are already represented by seven original-author -x commits in75: do not independently merge the same changes again. The team must explicitly choose their reviewed cherry-pick disposition (or authorize a deduplicated integration if originalPR merges are required). #68 QA strategy may integrate as a separate contributor-owned document after its scope update/review; it grants no productacceptance. Retargeting/closing/merging anyPR requires separate authorization and checks on the actual resulting commit.

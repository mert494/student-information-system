# Sprint 3 final MVP — independent review entry point

Refs #52, #55–#59, #61, #63, #64, #69–#74. This is a Draft review candidate, not product acceptance or merge authorization.

## Source and contributor reconciliation

Base: PR74 `ca409b61d2853198c73213211004f84e08254f41`, stacked on PR73 `0a085bd2fea92d82cbf9c72a89920e5507435f95` and PR69. New branch: `feature/sprint3-final-mvp-review`; Draft target: `codex/ci-postgres-integration`. No merge commits or contributor branch edits are used. Original #70/#71/#72 commits are cherry-picked with original authors and `-x` source identity. Barış's PostgreSQL foundation remains original ancestry; Azra's auth/navigation work retains its authorship; Mert's later implementation is Codex-assisted. PR68 remains independent QA design, not an implementation parent or acceptance result. Full per-file provenance is in Final_MVP_Provenance.json.

The complete backend/UI product source is the tested 302-file tree `5390983f2fed45be9c4dcd958c4a13152d912610`, not merely the 26 runtime corrections. The final review tree additionally retains both historical #70/#71 reports, this review/provenance/demo documentation, and a minimal CI reconciliation: generate an ephemeral signing key for both HTTP and runtime PostgreSQL profiles; retain separate health HTTP/guard artifacts. No Java/TypeScript product behavior or V1–V6 byte changes are introduced by publication. The actual final commit and tree are recorded externally in the C manifest and PR, avoiding a self-referential source hash.

## Arda's architecture reconciliation

Read [Runtime_Contract_Reconciliation.md](Runtime_Contract_Reconciliation.md): actual Controller, request/response DTO, draft OpenAPI differences, frontend adapter, errors, authorization, UTC/Instant/TIMESTAMPTZ/Istanbul boundaries and evidence are compared route by route. AD-RUNTIME-01 comment7622780133 and AD-RUNTIME-02 comment7622820052 began as proposals. [AD-RUNTIME-03](https://github.com/mert494/student-information-system/issues/52#issuecomment-7623557376) permits the operator bootstrap, controlled references, minimum lookup/discovery and runtime corrections; it does not finalize every route/DTO or replace OpenAPI approval. `api/openapi.yaml` remains provisional. Arda must disposition final wire naming, Section representation, boundary type/precision and OpenAPI reconciliation; passing tests cannot approve these decisions.

## December 14 scope and QA

[Nurefşan's cancellation deferral](https://github.com/mert494/student-information-system/issues/52#issuecomment-7623534204) moves cancellation to the next release. Preserve the older requirement/comment7603300118 as history. PR68 T-05-18 should be treated as DEFERRED for December14, not failed implementation or completed QA; no contributor QA branch is edited here. Required P1 flows remain real login/logout, admin Student/Course operations, reference-backed Offerings, Student self-enrollment, Admin enrollment, capacity/duplicates/time/status/ownership and persistent own-list. No cancellation route is required by this release. Grades, prerequisites and advisor workflows remain outside scope.

Barış: execute the new final C package in NEW isolated databases, record exact final tree, 126 testcase identities, V1–V6 checksums, rollback/races/restart and evidence checksum. Earlier A85/B118 acceptance does not imply final126 acceptance. Ahmet: independently exercise P1 browser/security flows, own-record isolation, rejection cases, restart and sanitized evidence. Native Chrome authenticated acceptance is pending; existing in-app-browser evidence is explicitly local. Arda: review the matrix and exact published diff, with explicit outstanding decisions. Nurefşan: accept the scoped P1 demonstration and cancellation deferral. No independent sign-off is fabricated.

## Executable gates

JDK21 Maven clean verify: expected 532 unit tests, five separate health HTTP checks and one report guard. Frontend build/coverage: expected105. Eight real PostgreSQL profiles: postgres-it2; student12; course12; application38; enrollment21; authentication14; http19; runtime8 =126 across fourteen fresh databases. Unit/frontend gates remain50%; actual metrics belong to the run evidence. Python CI/coverage fixtures and existing Sprint2 validators must pass; actionlint must pass. Failures, missing/zero/stale reports, unexpected skips or mismatched suite counts fail closed.

Hosted CI runs only after publication. Require backend/frontend/inventory, all eight independently executing PostgreSQL jobs and aggregate success; retain separate HTTP/guard and sanitized integration diagnostics for30days. Required repository secret NAMES: SIS_CI_POSTGRES_USER and SIS_CI_POSTGRES_PASSWORD (already configured by Mert; values are never inspected). A two-test foundation CI run is not complete-backend evidence. Local tests or a Draft PR do not grant final approval, merge or release authorization.

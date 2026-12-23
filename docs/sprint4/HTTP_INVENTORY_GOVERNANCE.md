# Exact HTTP inventory governance

Related #53/#64. [Arda's formal governance acceptance](https://github.com/mert494/student-information-system/pull/89#pullrequestreview-6466461412) is bound to #89 HEAD `b7e93a320270aaa1daddd97e2a8f967f01dcf1b9`. [Follow-up technical disposition](https://github.com/mert494/student-information-system/pull/89#pullrequestreview-6467661584) keeps implementation/reconciliation/QA gates OPEN.

The version-controlled `backend/src/test/resources/http-contract-inventory-v1.tsv` is the normative expected suite/case set. Expected cases must never be inferred from reports being validated. Its five exact identities remain unchanged in this governance increment.

| Responsibility | Owner |
|---|---|
| Inventory maintainer; proposes exact identity changes with rationale | Mert |
| Exact contract, identity stability, lifecycle and guard technical approval | Arda |
| Independent exact-HEAD positive/negative reproduction | Ahmet |
| Hosted runner/jobs/artifact evidence | Barış |
| Product-scope additions/removals/behavior changes | Nurefşan |

No role substitutes for another. Author-local tests are not independent QA. Manifest changes require a PR with rationale, before/after inventory and matching source tests; product-scope changes additionally require Nurefşan. Arda reviews the exact diff; Ahmet independently validates; Barış confirms hosted evidence. Format version changes only when the format changes, not for comment updates or ordinary case changes.

## Reconciliation after #85 integration

#85 source is `df789025f68e6a311c798b32e6769407f5254517`; #89's original six-file implementation delta is that SHA to `b7e93a3…`. The accepted post-#85 develop SHA is **not yet available**. This follow-up is based on #89 and must not be merged as a stacked substitute for final develop reconciliation.

On the newly accepted develop SHA, compare that original delta and this governance increment to the actual accepted tree, retain overlapping fixes once, and record exact base/head/inventory hashes. Do not predeclare the future SHA or rebase an approved branch here. Re-run the unchanged exact-inventory, filename/class/suite/case, current invocation token, report freshness and H1 checks. Required negatives: dropped, foreign, duplicate, unexpected, stale report/token, missing token, skipped execution. Required positive: current clean lifecycle and a clean restoration after negatives. Ahmet repeats independently; Barış runs hosted CI on the reconciled exact HEAD. Arda's exact technical approval and separate merge authorization remain necessary.

Historical PostgreSQL126 and new127 evidence must use the reporter/inventory of their own tested source SHA. HTTP governance does not relabel PostgreSQL evidence or change its inventory/count thresholds.

## Change history

| Date | Change | Authority / boundary |
|---|---|---|
| 2026-12-23 | Replace stale PENDING governance comment with accepted owner model; preserve every exact case and format v1 | Formal review6466461412; technical closure remains OPEN |

# S4-05-A: offline integration evidence reporting

Related: [Issue #64](https://github.com/mert494/student-information-system/issues/64).
Implementation base: `f50d76f5a98f377ad9b59b017d9c3d3f20a5ca69`.
This is a local review candidate, not independent acceptance or a final submission.

## Scope

The standard-library Python reporter reads existing GitHub metadata, checkout
logs and original PostgreSQL diagnostic ZIPs. The default CLI independently fetches GitHub evidence; it does not run tests,
start Docker, connect to databases or alter workflows, caches or artifacts.
The inventory and exact XML verifier are imported from the unchanged
[`run_postgres_ci.py`](../../scripts/run_postgres_ci.py).
The accepted source selects eight profiles and 126 integration cases. No count
is duplicated in reporter code; a different source snapshot must pass the same
existing inventory validation, including POM, source and migration consistency.

Each profile is selected at most once. Unit tests repeatedly executed inside
PostgreSQL jobs are not added to integration totals. Only a completely validated
PASS profile contributes to `verified_tests`; an unknown test count is JSON null,
displayed as `unknown`, never an invented zero executed tests.

## Status meanings

| Status | Meaning |
| --- | --- |
| PASS | Selected integration artifact, identity, runner result and exact XML all validate. |
| FAIL | Runner explicitly reported failure, or evidence is malformed/inconsistent. This alone does not classify an application regression. |
| NOT RUN | The selected job is explicitly completed/skipped in original execution metadata. |
| MISSING EVIDENCE | Required input/artifact/XML is unavailable, or no evidence was selected. Execution may have occurred. |

Reports always separate unit, integration, contract, browser E2E and F-04.
Only integration artifacts are validated in this bounded implementation. Other
categories remain MISSING EVIDENCE, not NOT RUN and not PASS. They cannot be
declared PASS through manifest assertions. `required_categories` must include
integration; including an unsupported category blocks acceptance. With only
integration required, overall PASS means integration evidence acceptance only.
`--require-complete` additionally requires all five categories PASS and therefore
cannot return zero in this integration-only increment. No full-course or F-04
completion is inferred from green integration jobs.

## Inputs and provenance

Start from the [example manifest](templates/integration-evidence-manifest.example.json).
All zero IDs/hashes are placeholders; the example cannot produce PASS. Keep the
completed manifest and inputs in a private ignored directory. File references
are relative to the manifest, or explicit absolute paths; every reference includes
the SHA256 of the original bytes. Do not edit downloads to make hashes match.

For every attempt from 1 through `identity.report_attempt`, retain original JSON:

- GitHub `GET /repos/{owner}/{repo}/actions/runs/{run_id}/attempts/{attempt}`:
  `id`, `run_attempt`, `head_sha`, `repository.full_name` are checked.
- GitHub `GET .../attempts/{attempt}/jobs?per_page=100`: all pages must be
  collected into one snapshot with the actual total_count. Truncated snapshots
  and duplicate job IDs/names are rejected. Each job must retain run_id.
- For selected evidence, retain the original job checkout log. The full tested
  merge SHA must appear as the timestamped standalone output of checkout's
  `git log -1`. PR HEAD and tested merge SHA are distinct manifest fields.
- Retain artifact metadata from GitHub with `id`, `name`, `digest`, and
  `workflow_run.id/head_sha`, plus the original downloaded ZIP.

An evidence row names `execution_attempt` and original `job_id`, separately from
`report_job_id` at the report attempt. Inherited evidence requires original
success, identical job name/status/conclusion and exact started_at/completed_at.
The earliest matching execution across every retained attempt must be selected.
Changing an attempt label, selecting a failed old execution, or using a newly
executed job as an inherited one is rejected. Artifact names must retain the
original execution attempt suffix, not the retry report attempt.

These checks detect inconsistent supplied evidence; offline metadata is not a
signed attestation and cannot prove its own download authenticity. Ahmet must
independently compare retained inputs with GitHub and review the final tested
SHA. A checksum preserves bytes, not trust in their origin. Logs may contain
private information; reports do not reproduce log content or runner errors.

## Archive and result validation

ZIP SHA256 must match both its file reference and GitHub artifact digest.
Reading verifies ZIP CRCs without extracting anything. Unsafe/absolute/traversal,
Windows drive/backslash/reserved/control-character paths, duplicate/case-alias
members, symlinks and encrypted members are rejected. Limits: 2048 members,
64 MiB archive/expanded total and 16 MiB per member. Larger legitimate artifacts
require a separately reviewed limit change, not bypassing checks.

SHA256SUMS must list every non-directory member except itself exactly once.
Duplicate JSON keys/nonfinite numbers, invalid numeric types, mismatched
profile/count/status/Maven exit and inconsistent job success are rejected.
PASS requires zero Maven exit, matching result counts and the existing strict
Failsafe verifier: every expected class, exact testcase counts, no duplicate,
foreign, skipped, hidden failed or flaky cases. XML must be UTF-8; DTD/entities
are rejected by the existing verifier. Missing PASS XML gives MISSING EVIDENCE.
A FAIL runner result remains FAIL with unknown executed count, including a
dependency failure before Failsafe. Do not call that an application regression.
Temporary copies contain verified XML only and are deleted after validation;
input ZIPs are never extracted, rewritten or timestamped.

## Commands

Run from this checkout root using an installed Python 3.11+ interpreter.

```powershell
python -B scripts/report_integration_evidence.py --help
python -B scripts/report_integration_evidence.py --manifest _local/s4-05/inputs/manifest.json --output _local/s4-05/report-1
python -B -m unittest discover -s scripts/tests -v
python -B -m unittest discover -s tests -v
python -B scripts/run_postgres_ci.py --print-matrix
git diff --check
```

Output must be a fresh directory outside the manifest directory; existing output
is never overwritten. It contains `report.md` and `report.json`. Exit 0 means
all selected mandatory categories PASS (see the explicit origin-verification field). Any missing, NOT RUN, failed or invalid
mandatory evidence exits nonzero. Invalid identity manifests produce a failure
report without claiming source identity. Output path refusal leaves inputs alone.
Missing identity input produces MISSING EVIDENCE. Secrets and generated reports
must not be committed; original artifacts remain in their original locations.

## PR #78 provenance reference

Run [49855260166](https://github.com/mert494/student-information-system/actions/runs/49855260166),
head `e692c231fce64f24099310319e5435336eb9a09f`, tested merge
`7f847313b8aa70d0f9b988a750679fd529d1b7c9`.
The independent read of attempt 1 and 2 job APIs found nine successful jobs
with identical original execution timestamps in both snapshots. GitHub assigned
new report job IDs; those do not establish reruns. Student changed from
17:09:10–17:09:44Z to 17:13:14–17:14:42Z; Course changed from
17:09:10–17:10:32Z to 17:13:14–17:14:16Z on 2026-12-16. Both reran.
Aggregate changed from 17:10:53–17:10:58Z to 17:14:45–17:14:52Z.
All times here are UTC evidence timestamps, not jury scheduling times.

The retained Course attempt-1 ZIP (artifact17026113687) proves Failsafe3.6.1
resolution failed with Maven Central429. Its runner result has empty counts and
missing Failsafe XML. The reporter must return FAIL/unknown, not count12 tests.
The Student attempt-1 APT403 prevented runner artifacts; missing evidence alone
cannot establish that its tests were never executed. That classification needs
the job installation log, outside this artifact-only failure diagnosis.

## Independent review and next boundary

Ahmet: real report inputs, retry provenance and count separation. Arda: fail-closed
logic and trust boundaries. No independent approval is recorded here.
Next reporting increment can validate unit/contract evidence in separate slots
without changing CI. Browser E2E and F-04 require their own approved evidence
contracts. This implementation does not edit PR77/78, Issues, repository settings,
product code, existing migrations, inventory or CI runners.

## F79-1 remediation and independent origin verification

The realistic pre-fix regression reproduces the false PASS when the base SHA
appears at the end of `HEAD is now at ... Merge ... into <base>`. The corrected
parser requires exactly one `git log -1 --format=%H` command immediately followed
by its standalone full-SHA output, a matching PR merge checkout ref, no mixed
standalone source SHA and a log timestamp inside the original job execution.

The manifest additionally requires `identity.pr_number`, `identity.base_sha` and
`merge_commit` (a normal path/SHA256 reference to raw Git commit-object bytes).
Export those bytes with `git cat-file commit <tested_merge_sha>` using a binary-safe
file writer. The reporter recomputes the Git object ID from its type, byte length
and payload; exactly two ordered parents must equal base and PR HEAD. Every run
attempt must retain the immutable execution `head_sha` and use the pull_request
event. The historical base/HEAD relationship is proved by the raw merge object's
ordered parents, not by mutable PR decoration.
Old manifests lacking this proof fail closed; do not edit original downloaded files.

By default the CLI also performs independent read-only GitHub API checks of the
historical merge/tree/parents, every attempt run and complete paginated job list,
each original job log byte-for-byte, and artifact identity/digest. Optional private
`GITHUB_TOKEN` is read only from process environment; it is never written to a report.
There are no automatic retries. Missing permission, unavailable/expired logs or
network failure cannot produce an origin-verified PASS.

`--offline` explicitly opts into integrity-only reporting. Its report says
`OFFLINE: origin unverified`; a structurally valid offline PASS is not authenticity
or independent acceptance. Even Git object hashes and mutually matching checksums
cannot establish that operator-supplied runs/logs came from GitHub. A coherent
forgery requires independent API comparison. API verification trusts HTTPS/GitHub,
not a signed workflow attestation; neither mode proves absence of an unlogged
working-tree edit after checkout or cryptographically binds historical XML to source.
The eight existing artifacts contain no such signed source attestation. Do not
claim that this historical limitation has been eliminated by a manifest field.

Safe fixed validation messages now identify row failures without copying log or
runner content. Legitimate inherited successful retries retain their original
timestamps/job IDs and still count once. No workflow, cache, runner, inventory,
product or V1–V6 changes are part of this correction.

## F79-4 / F79-5 local correction candidate

Related [independent review](https://github.com/mert494/student-information-system/pull/79#pullrequestreview-6397319009).
These corrections require independent re-review and new-head hosted CI before
acceptance; the previous 109-test green run does not validate this changed code.

The HTTP client uses a scoped urllib opener. Bearer authentication is attached
only to the initial `https://api.github.com` request as an unredirected header;
redirects strip Authorization, Proxy-Authorization and Cookie, including hops
back to the API origin. TLS validation, 30-second request timeout, urllib's
redirect bounds and 64 MiB response limit remain enforced. Redirect destinations
must use HTTPS/default or 443 port, without userinfo or fragments, on the fixed
API host or GitHub Actions storage under `.blob.core.windows.net` or
`.actions.githubusercontent.com`. Other targets fail closed. There is no
operator-configurable host or HTTP override. Future storage-host changes require
review; failures never silently switch to offline. Network errors use fixed
messages without bearer values or signed redirect URLs.

Run `pull_requests` is mutable association metadata. When present and nonempty,
it must contain exactly the expected integer PR number; wrong, ambiguous or
malformed associations still fail. Nested `head.sha` and `base.sha` are not
historical execution evidence. An empty list, including after merge, is allowed
while immutable run/attempt/repository/event/head, merge hash/tree/ordered
parents and the unique timestamped checkout PR ref remain required. This does
not add support for push-event/final-develop-SHA evidence. Offline reports still
say origin unverified, and note the mutable/absent decoration limitation.

Regression coverage includes real HTTP requests to two loopback stub servers,
cross-origin and chained redirects, credential stripping, production URL policy,
bounded loops, remote failures, secret-free CLI output, advanced/empty PR
decoration and identity/provenance forgeries. Only test-local patches route HTTP
to loopback; production HTTPS and fixed-host restrictions remain unchanged.

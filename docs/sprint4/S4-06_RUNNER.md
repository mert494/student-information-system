# S4-06-A: provisional synthetic browser runner

Related: [Issue #64](https://github.com/mert494/student-information-system/issues/64).
Base: accepted Sprint 3 `f50d76f5a98f377ad9b59b017d9c3d3f20a5ca69`.
Branch: `codex/s4-06-playwright-harness` (review-only provisional publication candidate).

The Scrum Master authorized isolated technical feasibility evaluation. Arda's
formal tooling acceptance remains PENDING. No production tooling adoption,
product E2E acceptance, CI integration or independent review is claimed.
The root AGENTS rules preserve approved architecture and require permission for
changes; they do not add a separate Arda pre-approval gate for this expressly
authorized synthetic evaluation. The existing Sprint 4 criteria distinguish
candidate evaluation from runner adoption and real-stack testing.

## Scope and dependency boundary

One Playwright spec creates synthetic HTML with page.setContent, clicks an
accessible Increment button and verifies Count=1. Every page network request is
aborted and recorded; the successful assertion path also requires zero requests.
There is no SIS navigation, baseURL, webServer, user account, fixture seed, API,
Docker process, backend, database or JWT key. Browser service workers are blocked.
This is a browser-runner self-test, not one of the proposed 14 product scenarios.

The existing nine Vitest files/105 tests remain under src. Vitest discovery is
explicitly src/**/*.{test,spec}.{ts,tsx}; Playwright discovery is only
e2e/harness/runner.spec.ts. Unit source coverage include/exclude and the 50% gate
are unchanged. E2E type checking uses a separate tsconfig.e2e.json with Node types;
the existing production tsconfig is untouched.

Exact devDependency: `@playwright/test` `1.66.0`. Its dependency closure adds only
`playwright` `1.66.0` and `playwright-core` `1.66.0`. Existing dependency entries are
unchanged; no React, Vite, Vitest, TypeScript or cache configuration update.
The existing Node requirement `>=24.13.1 <25` is retained. The installed Playwright
package requires Node >=20; observed local Node 24.13.1/npm 11.8.0 satisfy that.

Only Chromium headless shell was selected; the pinned package's browser metadata
maps it to revision 1259/browser 160.0.8195.19.
Playwright also installed its bundled FFmpeg 1013 and Windows inspection helper
winldd 1007. Video remains off. Browser/support binaries stay under the isolated
checkout's ignored _local/s4-06/browsers, not in Git or another worktree.
No system package installation or Docker startup occurred. Other host operating
systems, Linux dependencies and CI runner behavior remain unverified.

## Configuration and output

One worker, zero retries, repeatEach default 1, fullyParallel=false, forbidOnly=true,
15 s test timeout, 5 s assertion timeout and 90 s global timeout. Reports: list console,
JUnit XML, JSON and HTML. Failure-only trace/screenshot contain synthetic data.
HTML is never opened automatically. No authentication storage state is produced.

SIS_E2E_RUN_ID is required: lowercase alphanumeric/hyphens, 1–64 characters.
Each invocation must select a fresh ID. Main-process configuration refuses an
existing evidence directory instead of allowing Playwright to clean old evidence.
Workers reload configuration after reporters create their directory; that reload
does not falsely reject the current execution. All outputs are in
_local/s4-06/<run-id>/, already covered by the existing ignore rule.

SIS_E2E_NEGATIVE_CONTROL may be absent or exactly ASSERTION_FAILURE. That opt-in
changes only the synthetic expected Count from 1 to 2, causing a real failed
assertion/exit 1. Unknown values are rejected. It never converts failure into PASS.
Unset it before a positive run. Do not add real credentials to this harness.

## Reproduction on this Windows host

Use the isolated worktree's frontend directory. Dependency/browser installation
belongs only to the explicitly authorized feasibility scope. These commands
create no Issues, commits, workflows or PRs. Do not use npm init playwright, which
can scaffold unrelated files or a workflow.

```powershell
npm ci --no-fund --no-audit
$env:PLAYWRIGHT_BROWSERS_PATH = Join-Path (Resolve-Path '..') '_local/s4-06/browsers'
& './node_modules/.bin/playwright.cmd' install chromium --only-shell
npm run build
npm run test:e2e:typecheck
npm run test:coverage

$env:SIS_E2E_RUN_ID = 'discovery-new-001'
npm run test:e2e:list

Remove-Item Env:SIS_E2E_NEGATIVE_CONTROL -ErrorAction SilentlyContinue
$env:SIS_E2E_RUN_ID = 'harness-pass-new-001'
npm run test:e2e
$positiveExit = $LASTEXITCODE

$env:SIS_E2E_RUN_ID = 'harness-failure-new-001'
$env:SIS_E2E_NEGATIVE_CONTROL = 'ASSERTION_FAILURE'
npm run test:e2e
$negativeExit = $LASTEXITCODE
Remove-Item Env:SIS_E2E_NEGATIVE_CONTROL
if ($positiveExit -ne 0 -or $negativeExit -ne 1) { throw 'Unexpected runner result' }
```

Use new IDs if these paths exist; never delete earlier evidence to make a run pass.
For a newly authorized dependency setup the exact addition command was
npm install --save-dev --save-exact @playwright/test@1.66.0 --no-fund --no-audit.
The lockfile now permits npm ci. Direct local CLI paths avoid fetching a different
Playwright version via an unpinned npx invocation. On Linux/macOS use the local
playwright executable rather than .cmd; browser system dependencies require a
separate environment review. No --with-deps or OS installation was executed here.

## Observed local validation

| Check | Result |
| --- | --- |
| Existing production build/typecheck | PASS |
| Separate E2E typecheck | PASS |
| Vitest unit suite | PASS: 9 files, 105 tests |
| Unit line coverage | PASS: 385/402, 95.7711%; existing 50% gate |
| Playwright discovery | One synthetic test in one file |
| Positive browser execution | One PASS, exit 0 |
| Deliberate assertion control | One FAIL, exit 1; expected 2/received 1 |
| Retry evidence | Both reports verify one result, retry 0, configured retries 0 |
| Report outputs | JUnit, JSON and HTML verified separately for positive/failure runs |

Generated evidence stays in _local/s4-06; it must not be staged. Verify the JSON
stats (expected 1/unexpected 0 for success; expected 0/unexpected 1 for failure),
single spec/test/result and retry 0, the matching JUnit test/failure counts, and
HTML index.html. Failure evidence must retain the assertion failure, not a
configuration/install error. Trace/screenshot are diagnostic attachments only.
Synthetic browser tests are excluded from the 105 unit count and are not SIS FR
or full-stack E2E evidence. No hosted Playwright run was performed.

## Review and next boundary

Arda: formal runner/tooling and host/browser adoption decision. Ahmet: independently
reproduce pass/failure/discovery/report separation. Azra: real product locators only
after the approved scenario/fixture contract exists. None of these reviews is
recorded as completed here. The 17 December execution instruction authorizes focused stage/commit/push and a review-only Draft PR of these seven files. Merge remains unauthorized; publication does not constitute formal tooling acceptance.

Real-product E2E remains dependent on S4-03-B confirmed private runtime resources,
approved S4-04 repeat-execution provisioning and the D-14 scenario matrix. Do not
expand this self-test to Instructor/grade workflows or infer their approval.
While those decisions/reviews are pending, S4-15-A can document the accepted
architecture by reusing Arda's existing diagrams plus a source-grounded addendum;
the unmerged Compose/reporting candidates must remain explicitly labeled.

E2E-02-c (inactive account) remains unresolved and separate from the runner. No account-deactivation feature is introduced. Ahmet owns the 44 cases across 14 product scenarios; this harness does not implement those cases.

# Anonymous product E2E â€” #64

Only Ahmet's exact E2E-02-b/d criteria are implemented in `frontend/e2e/product/auth-anonymous.spec.ts`. No E2E-02-c, Grade, fixture account, mocked response or synthetic page is used. Other product scenarios require their own accessible exact criteria; they are not inferred from Draft0.5, which is unavailable here. The original criteria are preserved alongside this document.

Prerequisites: JDK21, Node24, locked frontend dependencies/Playwright1.66.0, installed Chromium and Python3; Docker with the repository-pinned PostgreSQL18.7 image. Build backend from this checkout using `backend/mvnw clean verify`. Keep the reviewed checkout clean. In frontend, run `npm run test:e2e:product:typecheck`, then set `SIS_PRODUCT_E2E_DISPOSABLE=CREATE_NEW_ONLY` and a new lowercase `SIS_PRODUCT_E2E_RUN_ID` (max40 characters), then `npm run test:e2e:product`.

The runner creates a new named/labelled tmpfs PostgreSQL container on a random loopback port and starts its own backend/frontend on fresh ports. It accepts no existing JDBC target. Ambient Spring/SIS/JVM overrides are removed; backend config is bound to the checked-out classpath and owned JDBC URL. Before and after tests it requires Account/Session counts0/0. Password and JWT values are random process-only inputs, never evidence fields. Only the owned processes/container are stopped. No existing SIS volume/container, migration repair or fixture account is touched. `JAVA_HOME`, `PLAYWRIGHT_BROWSERS_PATH` and `SIS_E2E_PYTHON` can select installed runtimes. No new dependency versions are introduced.

Evidence goes to ignored `_local/product-e2e/<runId>`; an existing ID refuses before DB access. JUnit, JSON and execution marker are bound to source HEAD and a fresh invocation UUID. The runner prints success only after the Python verifier accepts the exact two-case version-controlled inventory, zero retry/repeat/skip/failure, execution (not discovery), matching XML/JSON/marker identities, freshness and empty-fixture checks. XML/JSON absence or invalidity fails closed. Readiness polling is bounded infrastructure startup, not a UI sleep or a test retry. Trace/video/screenshots are disabled to avoid credential capture.

Verifier regressions: `python3 -m unittest discover -s scripts/tests -p test_verify_playwright_evidence.py`. Those synthetic evidence fixtures are verifier tests, not product execution evidence. The original one-case synthetic runner and its configuration remain unchanged and must not be presented as product acceptance. The verifier protects accidental stale/misclassified evidence; it is not a signed origin attestation.

## Grade suite — #60 / #64

`npm --prefix frontend run test:e2e:grade` uses the same environment sanitizer,
execution reporter and strict XML/JSON/marker verifier (`--suite grade`). It retains
five sequential real-backend cases: lifecycle/publication/correction/previous-value/
republication; 409 reload; actual backend 428 after removing the outgoing version;
cross-user denial; ADMIN navigation/deep-link/API denial. No mocked response or retry.
The anonymous two-case fixture/inventory and default verifier remain unchanged.

Review base: #98 `22c36ed841d0afd1878fa9d42b6c6fd3d6765d12` on #95
`24b0de322ba71ba9db6114a01d5d5da456636131`. Runtime dependencies are #101
`815928867bb6cd2d6785f48f4fe1a7d440fee207` (already includes #94 `865133d`,
#92/#103/#90 and inventories), Azra #104 `e0a7151b904834af2d47733e5d412b903d23ff9e`,
and Mert's four-file UI fix `2415157cba853081a90d369fa73d4b4543f60aba` based on #104.
The test PR contains none of those product changes. Base #98 alone cannot run Grade.
If Azra incorporates that fix, use her updated exact HEAD and omit the fix overlay;
reverse-apply-check the patch before applying it anywhere. Never apply #101's included
dependencies twice. Re-review/retest after any runtime dependency changes.

Build the combined backend with `backend/mvnw clean verify` (`mvnw.cmd` on Windows)
and install locked frontend dependencies/Chromium. Set `JAVA_HOME`, optionally
`PLAYWRIGHT_BROWSERS_PATH` and `SIS_E2E_PYTHON`, then set
`SIS_GRADE_E2E_DISPOSABLE=CREATE_NEW_ONLY` and a fresh `SIS_GRADE_E2E_RUN_ID`.
The runner creates only its own tmpfs PostgreSQL18.7 and Java/Vite processes; it
accepts no existing JDBC target. Runtime connections SET ROLE sis_grade_runtime.
A test-only Argon2id helper hashes a random stdin password; fixture SQL creates
five synthetic accounts/two students, not operator provisioning. The fixture starts
with zero sessions/grades/audits; the final exact inventory is nine sessions, one
Grade and six audit entries. Errors, skips, retries, source drift or unmatched
XML/JSON/marker identities reject success. Source-file/JAR/helper digests bind the
actual combined tree, including any uncommitted runtime overlays.

CLI stays closed; fixtures are not provisioning acceptance. No restore fingerprint
exception, schema manifest or migration change is part of this test-only delta.
F103-1 is still pending at #103 `0742d279195f489ab3fd97b659c3ddb53a512d71`;
Linux Docker PostgreSQL evidence does not establish native Windows compatibility.

## INACTIVE Grade regression successor - #60 / #64

The original five Grade test IDs remain intact. A separate sixth ID checks four 403/FORBIDDEN mutations on an inactive offering, full Grade/version/audit snapshot equality and student publication visibility. See [the updated FR-06/FR-07/demo map](S4_FINAL_DEMO_DELIVERY.md). The same owned runner, pinned PostgreSQL18.7, native realpath, real Chromium, runtime role, original eight identity alignments and zero retry/skip rules remain required. The extra fixture controller accepts only this inspected labelled tmpfs container and manifest identity; there is no external DB URL or new product endpoint. It records hashes/counts, never credentials or full rows. Evidence now requires inactive-proof.json, six exact cases, original-five intermediate counts and final 5/12/4/2/7; stale five-case evidence is rejected. Hosted final-SHA evidence and independent acceptance remain pending.

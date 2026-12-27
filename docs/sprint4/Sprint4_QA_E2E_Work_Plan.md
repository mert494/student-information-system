# Sprint 4 QA Work Plan: Automated Integration and End-to-End Test Report

**Version:** Draft 0.4, 2026-12-27 (Draft 0.3 and 0.2: 2026-12-27; Draft 0.1: 2026-12-15)
**Author:** Ahmet (`ahmetserdar41`), independent QA
**Status:** Two parts with different status. §1.1 records the product scope the PO has already approved; this plan does not change it. Everything else (QA activities, estimates, entry and exit criteria) is a proposal for team review and is not approved. Tool choice and CI changes need Arda's (architecture) and Barış's (DevOps) decisions.
**Related Issue:** [TODO] (no Sprint 4 issue exists yet)
**Baseline:** release `v0.3.0-mvp`, `develop` `f50d76f5a98f377ad9b59b017d9c3d3f20a5ca69` (tree `1fabfd888e3f28de782e101c74eb101f8c650b7d`)
**Sprint 4 dates and deadline:** [TODO] (to be confirmed by Mert)

## 1. Goal

Deliver an automated integration and end-to-end (E2E) test report for the Sprint 3 MVP and the Sprint 4 changes. The report must rest on tests that ran on a named commit SHA, against the real frontend, backend and PostgreSQL, and be repeatable in hosted CI.

### 1.1 Approved product scope (PO decisions, recorded here)

This section repeats decisions already taken; it is not part of the proposal.

| Item | Status | Source |
| --- | --- | --- |
| Grades: FR-06 (Instructor records, publishes and corrects a grade) and FR-07 (Student sees only their own published grade) | **In Sprint 4 scope**, approved | PO decisions [#60 comment 7964232674](https://github.com/mert494/student-information-system/issues/60#issuecomment-7964232674) and [#60 comment 8046418822](https://github.com/mert494/student-information-system/issues/60#issuecomment-8046418822) (INACTIVE offering); technical contract [#60 comment 8005720596](https://github.com/mert494/student-information-system/issues/60#issuecomment-8005720596) (Arda) |
| INSTRUCTOR login | In scope only as part of the FR-06 Grade workflow. The Sprint 3 F-10 record keeps its original description; this plan does not close it. | as above |
| Multiple assessment records per registration, weighted averages, enrollment cancellation and re-enrollment, account deactivation (E2E-02-c) | **Deferred** by the PO | [#52 comment 8046483225](https://github.com/mert494/student-information-system/issues/52#issuecomment-8046483225) |
| Advisor approval, prerequisites | Out of scope, as in Sprint 3 | Sprint 3 scope |
| Final PO product acceptance | **Not given.** The PO will decide after the hosted browser tests and independent QA evidence are complete. | [#119 comment 8098296025](https://github.com/mert494/student-information-system/pull/119#issuecomment-8098296025) |

The Grade scenarios (E2E-15) and the Grade acceptance matrix (GA-01…GA-17) are in `Sprint4_E2E_Scenario_Specification.md` §5.2.

### 1.2 Proposed QA activities (this plan)

The plan covers the six work items requested by Mert:

1. assessment of the current test inventory (§3);
2. comparison of Playwright and alternative browser E2E tools (§4);
3. E2E scenarios on the real frontend, backend and PostgreSQL (§5, §6);
4. the six open MINOR findings and the NOT RUN checks (§7);
5. hosted negative CI evidence for F-04 (§8);
6. the final quality acceptance matrix (§9).

## 2. Rules

The Sprint 3 rules stay in force:

- **PASS** only when the test ran on a named SHA, locally by QA or in hosted CI. Author-only evidence is recorded as such and does not count for acceptance.
- **NOT RUN** and **DEFERRED** are reported as they are; they are never turned into PASS.
- Test data is synthetic. No real personal data, no committed secrets; CI credentials are generated per run.
- Each small development PR is reviewed independently on its own head SHA (§12).

## 3. Current test inventory (on `f50d76f`)

| Level | What exists | Runs in hosted CI | Gap for Sprint 4 |
| --- | --- | --- | --- |
| Backend unit | 61 test classes (41 `*Test`, 14 `*Check`, 2 `*IT`, plus support classes); about 543 tests in `clean verify` on `596221b` (QA run); JaCoCo gate 50% | Yes, `Backend unit` | Map each class to the matrix IDs |
| Frontend unit | 9 Vitest files, 105 tests, lines 95.77% (happy-dom, Testing Library) | Yes, `Frontend unit` | No real browser and no real API: rendering only |
| PostgreSQL integration | 8 Failsafe profiles, 126 tests, inventory-checked (`scripts/postgres_ci_inventory.json`); PostgreSQL 18.7 service container pinned by digest | Yes, 8 jobs plus `PostgreSQL inventory` | Covers backend and DB only, not the UI |
| HTTP contract | `*HttpTest`, `MvpOpenApiContractCheck` (5), `validate_openapi.py` with self-test | Partly (contract check inside `clean verify`) | `validate_openapi.py` is not a CI job |
| Browser E2E | None automated. Manual: checklist §5 (63 rows on `5478b53`) and native Chrome N-01…N-18 on `596221b` | No | The main gap: this is the core of the Sprint 4 report |
| Accessibility | Manual keyboard and 200% zoom; NVDA NOT RUN | No | No automated a11y check (for example axe) |
| CI negative exercises (#54) | N1–N7, local evidence only | No | F-04: no hosted negative run |

**Step 1 output:** an inventory table in the report with, for each test class or file, the matrix IDs it proves (T-xx, AT-xx), the level, and whether it runs in CI. Duplicates and untested P1 rules are listed.

## 4. E2E tool comparison

Versions are the npm registry values on 2026-12-15. The frontend requires Node `>=24.13.1 <25`.

| Criterion | Playwright (`@playwright/test` 1.66.0) | Cypress 16.6.0 | Selenium WebDriver 4.55.0 | WebdriverIO 10.2.0 |
| --- | --- | --- | --- | --- |
| License | Apache-2.0 | MIT (Cloud features paid) | Apache-2.0 | MIT |
| Node 24 support | Yes (`>=20`) | Yes | Yes (`^24.22.1`) | Yes (`>=24.22.1 <25`) |
| Browsers | Chromium, Chrome, Firefox, WebKit | Chrome family, Firefox, Electron; WebKit experimental | All with drivers | All with drivers |
| Runs headless on `ubuntu-24.04` | Yes, browser install step | Yes | Yes, needs driver setup | Yes |
| Several sessions in one test (ADMIN and STUDENT at once) | Yes, isolated browser contexts | Limited: one browser tab per test | Yes, several drivers | Yes, multiremote |
| Network control and API calls in a test | Yes (`request` fixture, routing) | Yes (`cy.request`, `cy.intercept`) | No built-in | Partial |
| Accessibility checks | `@axe-core/playwright` 4.14.1 (MPL-2.0) | `cypress-axe` (community) | axe via plugin | axe via plugin |
| Debug evidence for the report | Trace viewer, video, screenshots, HTML and JUnit reports | Video, screenshots, JUnit | Screenshots; reports via extra tools | Reporters, screenshots |
| Fits the current stack | TypeScript, no conflict with Vitest | TypeScript, separate runner | Java or JS; more setup | TypeScript |
| Setup effort (estimate) | Low | Low | High | Medium |

**Recommendation (proposal, decision by Arda):** Playwright. It is the only option that gives isolated ADMIN and STUDENT sessions in one test (needed for the ownership and session-revocation scenarios), has trace files that can be attached as report evidence, and has a maintained axe integration. Cypress is the fallback if the team prefers its interactive runner.

**Step 2 output:** a short decision record (proposal, options, criteria, a 2-hour spike result) for Arda to approve on the Sprint 4 issue.

## 5. E2E architecture (proposal)

- **Location:** `frontend/e2e/` with its own `playwright.config.ts`; pinned exact versions, as for the other frontend tools. Vitest coverage stays unit-only; E2E does not count toward the 50% unit gate.
- **System under test:** the built frontend (`vite build`) served by `vite preview` with the same `/api/v1` proxy as `vite dev`, the backend jar with `SPRING_PROFILES_ACTIVE=postgres` and `SIS_AUTH_ENABLED=true`, and PostgreSQL 18.7 (same pinned digest as CI). Whether `vite preview` can carry the proxy, or a small reverse proxy is needed, is checked in the spike.
- **Data setup:** a new empty database per run; Flyway V1–V6; first ADMIN and student accounts created with the operator CLI, never with SQL inserts into product tables; passwords and the JWT secret generated per run and passed only through the environment.
- **Browsers:** Chromium in CI on every PR; Chromium plus Firefox in a nightly or manual run (proposal).
- **CI job:** a new `E2E (Playwright)` job after `Backend unit` and `Frontend unit`, included in the `CI result` gate. It uploads the HTML report, JUnit XML and traces of failed tests (30-day retention, as the other jobs). Workflow changes are Barış's; QA proposes the job and reviews it.
- **Local run:** one script for Windows and Linux. Known Windows limits from Sprint 3 (non-ASCII `%TEMP%` path) are documented.

## 6. E2E scenarios

Each scenario lists the matrix and checklist IDs it automates. "API check" means the test also reads the API or database state to prove the UI result.

| ID | Scenario | Covers | Priority |
| --- | --- | --- | --- |
| E2E-01 | ADMIN and STUDENT login and logout; Back after logout shows the login form; the old token gets 401 | AT-01, A-01, A-03, T-01-01, T-01-04, N-01, N-07, N-13 | P1 |
| E2E-02 | Wrong password, unknown user and inactive Account give the same generic message | A-02, T-01-02, T-01-03 | P1 |
| E2E-03 | ADMIN creates and edits a Student; duplicate Student Number rejected with nothing stored | AT-07, S-01…S-04, N-02, N-03 | P1 |
| E2E-04 | ADMIN creates a Course; it appears in the list; duplicate Course Code rejected; inactive Course not offered | AT-02, C-01…C-04, T-OF-04, N-04 | P1 |
| E2E-05 | ADMIN creates a CourseOffering (capacity, window in Europe/Istanbul time); stored instants checked by API | AT-09, O-01…O-06, T-05-20, N-05 | P1 |
| E2E-06 | ADMIN enrolls a student on their behalf; duplicate rejected | AT-10, AE-01/02, N-06 | P1 |
| E2E-07 | STUDENT sees the restricted menu and only open offerings; self-enrolls; duplicate rejected | AT-03, E-01, E-02, N-08…N-11 | P1 |
| E2E-08 | Capacity, window and status: full, closed, future and inactive offerings are not offered or are rejected; an inactive student is rejected | AT-08, E-03, E-04, T-05-03, T-05-05, N-15 | P1 |
| E2E-09 | Ownership: student A never sees student B's enrollments; sending B's ID is rejected; direct URL to an admin page refused | AT-05, R-01, R-02, R-04, E-05, T-05-09, N-12, N-14, N-16 | P1 |
| E2E-10 | Session revocation: logout in one browser context; the other context's calls with the same token fail; database session row revoked | A-03, T-01-04, N-07, N-13 | P1 |
| E2E-11 | Restart persistence: data created, backend restarted, data still visible | AT-06, T-X-05 | P2 (CI time) |
| E2E-12 | Keyboard-only login and main flows; visible focus | K-01, K-02, N-17 | P1 |
| E2E-13 | Automated axe scan of each screen (the WCAG 2.2 A/AA rules axe can check) | K-03, K-04, test strategy §11 | P1 |
| E2E-14 | Reflow at 320 px width and 200% zoom | K-05, F-09, N-18 | P2 |
| E2E-15 | Grade workflow (FR-06/FR-07): Instructor records, publishes and corrects a grade; Student sees only their own published grade; ADMIN denied; INACTIVE offering. Added after this plan; details in the scenario specification §5.2 and §6 | GA-01…GA-17 | P1 |

Concurrent scenarios (T-05-07, T-05-08: parallel requests for the last seat) stay in the PostgreSQL integration tests, where they already run 5 parallel rounds; E2E only checks the UI result. INSTRUCTOR rows R-03 and E-06 (Sprint 3 matrix) stay at API level. The Instructor grade workflow is covered by E2E-15 in the scenario specification; this does not change the F-10 record.

## 7. Open MINOR findings and NOT RUN checks

**MINOR findings** (all still open, not fixed). The PO status differs per finding: only F-08 and F-11 have a recorded PO acceptance as tracked findings ([#52 comment 8046483225](https://github.com/mert494/student-information-system/issues/52#issuecomment-8046483225)). For the others this plan claims no PO acceptance beyond what the Sprint 3 QA report records.

| ID | Finding | PO status | Sprint 4 QA action |
| --- | --- | --- | --- |
| F-06 | Focus goes to `<body>` after an invalid submit; no field-level `aria-invalid` | MINOR, Open; as recorded in the Sprint 3 QA report (no separate PO acceptance cited here) | E2E and axe check; becomes a regression test when fixed |
| F-07 | Old success message stays next to a new 409; offering list not refreshed after enrolling | MINOR, Open; as recorded in the Sprint 3 QA report (no separate PO acceptance cited here) | E2E-07/08 assert the current behaviour and flip to the fixed behaviour with the fix PR |
| F-08 | One generic 409 text; "full" and "closed" cannot be told apart | MINOR, Open; accepted by the PO as a tracked finding | Stays a tracked finding; no new PO decision is needed for this documentation delivery. E2E asserts the current single 409 text. |
| F-09 | Session bar wider than the viewport at 320 px | MINOR, Open; as recorded in the Sprint 3 QA report (no separate PO acceptance cited here) | E2E-14 |
| F-11 | Login label says e-mail, but only the username works | MINOR, Open; accepted by the PO as a tracked finding | Stays a tracked finding; no new PO decision is needed for this documentation delivery. An E2E-02 variant asserts the current behaviour (username only). |
| F-12 | Mixed English UI text; IDs instead of course codes in offering lists | MINOR, Open; as recorded in the Sprint 3 QA report (no separate PO acceptance cited here) | Text check in E2E; list of strings for Azra |
| F-01 | Profiles other than `default`/`postgres` fail at startup | MINOR, Open; as recorded in the Sprint 3 QA report (no separate PO acceptance cited here) | One unit or startup test if the team fixes it; otherwise stays a documented limitation |

Each finding gets its own GitHub issue (to be created with the team's approval) so fix PRs can reference it.

**NOT RUN checks from Sprint 3:**

| Check | Plan |
| --- | --- |
| Concurrent first-ADMIN bootstrap | Integration test with two parallel CLI runs against one empty database; exactly one ADMIN |
| Exact enrollment window instants (start inclusive, end exclusive) | Integration test with a controllable clock, or an offering whose window starts or ends one minute from the test start |
| 200-character course text | E2E-04 variant plus API check |
| Unexpected 500 shape | Integration test that forces a database failure; body follows the four-field Error DTO with no stack trace |
| Screen reader (NVDA) | Manual run on Windows with the protocol in `Sprint3_Usability_Accessibility_Protocol.md`; cannot be automated |
| 320 px reflow | E2E-14 |
| Delivery package (manifest, PDF, ZIP) | Checksum check against `SHA256SUMS-DELIVERABLES.txt` for the Sprint 4 package |
| Local PostgreSQL inventory re-run | Run `run_postgres_ci.py` locally once on the Sprint 4 candidate |

## 8. F-04: hosted negative CI evidence

- **Goal:** prove in hosted CI that the gate turns red for each failure type N1–N7 (and N8, a failing E2E test, once the E2E job exists).
- **Method:** one throwaway branch per scenario, each with Barış's minimal patch from #54, opened as a Draft PR to `develop` and labelled "do not merge". Record the run URL, the failing step and the `CI result` conclusion. Close the PR and delete the branch after the run.
- **Needs:** Mert's authorization for the throwaway PRs (outward GitHub actions); no workflow change.
- **Exit:** every N row has a hosted run on a named SHA that failed at the expected step, and a positive control run that passed. F-04 is then closed in #54.

## 9. Final quality acceptance matrix

The Sprint 4 report ends with one matrix, one row per requirement or acceptance criterion:

| Column | Content |
| --- | --- |
| Requirement | FR, BR, NFR or AT ID |
| Test IDs | T-xx, E2E-xx, integration profile |
| Level | Unit, integration, E2E, manual |
| SHA | Commit the result belongs to |
| Evidence | CI run URL and artifact name, or QA log |
| Result | PASS, FAIL, PARTIAL, NOT RUN, DEFERRED |
| Findings | F-xx links |

The QA decision (ACCEPT, ACCEPT with conditions, REJECT) is taken on the final release SHA, as in Sprint 3; PO and architecture acceptance stay separate.

## 10. Work breakdown and estimate

Estimates are QA person-hours and do not include waiting for decisions.

| # | Work item | Estimate | Depends on |
| --- | --- | --- | --- |
| W1 | Test inventory assessment and mapping to the matrix | 4 h | None |
| W2 | Tool comparison, 2-hour spike, decision record | 6 h | Arda's decision |
| W3 | E2E harness: local stack script, data setup, first green test | 10 h | W2; operator CLI usable in CI |
| W4 | CI job proposal and review with Barış | 4 h (QA side) | W3; Barış implements |
| W5 | E2E scenarios E2E-01…E2E-14 | 16 h | W3 |
| W6 | MINOR findings and NOT RUN checks | 10 h | W3 (F-08 and F-11 are tracked findings; no new decision needed) |
| W7 | Accessibility: axe in E2E, manual NVDA run | 6 h | W5 |
| W8 | F-04 hosted negative runs | 5 h | Mert's authorization |
| W9 | Final matrix and E2E test report | 8 h | All above |
| W10 | Reviews of small development PRs | about 1 h per PR, estimated 8 h | PRs opened |
| | **Total** | **about 77 h** (about 2 weeks part-time) | |

**Proposed order:** W1 and W2 first (days 1–2), then W3 and W4 (days 3–5), W5–W8 in parallel with development, W9 in the last two days before the deadline.

## 11. Infrastructure dependencies

| Dependency | Owner | Needed for |
| --- | --- | --- |
| Tool decision (Playwright or alternative) | Arda | W3 onward |
| E2E CI job, browser install and caching, report artifacts | Barış | W4, hosted E2E evidence |
| Maven and npm dependency caching or mirror; Maven Central returned 429 in Sprint 3 CI runs | Barış | Reliable hosted runs |
| Non-interactive operator CLI mode for CI (passwords from environment, not echoed) | Mert or backend owner, approved by Arda | W3 data setup |
| Whether `vite preview` carries the `/api/v1` proxy, or a reverse proxy is needed | Arda, Barış | W3 |
| Throwaway PRs for F-04 | Mert | W8 |
| F-08 and F-11 tracked-finding status, already recorded ([#52 comment 8046483225](https://github.com/mert494/student-information-system/issues/52#issuecomment-8046483225)); no new decision needed | Nurefşan | W6 |
| Windows machine with NVDA | Ahmet | W7 |
| Sprint 4 issue(s) for this work | Mert | Traceability |

## 12. Acceptance conditions

**Entry (to start automating):** tool decision recorded; Sprint 4 issue exists; the E2E data setup does not need SQL inserts into product tables.

**Exit (for the Sprint 4 QA report):**

1. E2E-01…E2E-10, E2E-12, E2E-13 and E2E-15 (Grade workflow, all six cases) PASS in hosted CI on the final release SHA, with the evidence listed in the scenario specification §5.4 (the product suites publish no HTML report or traces, because the repository is public).
2. The E2E job is part of the `CI result` gate, and a hosted negative run (N8) shows that a failing E2E test turns the gate red.
3. F-04 closed: N1–N7 hosted negative runs recorded.
4. Every MINOR finding is either fixed with a regression test or recorded again as an accepted limitation by the PO.
5. Every Sprint 3 NOT RUN check has a result (PASS, FAIL or an explicit DEFERRED decision).
6. No BLOCKER, no MAJOR product finding and no critical security finding open on the release SHA.
7. The final acceptance matrix (§9) is complete and every PASS row has evidence.
8. A later commit after QA acceptance gets a SHA-specific delta check before the decision carries forward.

**Reviewing small development PRs:** each PR is reviewed on its head SHA for tests, evidence and behaviour; QA re-runs the affected E2E scenarios locally when the PR touches the UI or the API; the review states the SHA and what was and was not run.

## 13. Risks

| Risk | Effect | Mitigation |
| --- | --- | --- |
| Maven Central or npm rate limits (HTTP 429) | Red CI without a code failure; delays | Dependency cache; record infrastructure failures separately from test failures |
| Flaky E2E tests (timing) | False failures; lost trust | Web-first assertions, no fixed sleeps. Retries only in diagnostic (non-acceptance) runs, always reported. Acceptance runs use `retries: 0` (scenario specification G-03); a case that passes only on retry is FLAKY and never counted as PASS. |
| CI time grows | Slower PR feedback | Chromium only on PRs; restart and Firefox runs nightly or manual |
| Late tool or CI decisions | W3–W5 move to the end of the sprint | Decisions requested on day 1; spike results attached |
| Sprint 4 product changes touch the same screens | Scenarios need rework | Stable selectors (roles and labels, which also checks accessibility) |

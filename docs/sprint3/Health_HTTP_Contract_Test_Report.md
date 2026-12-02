# Backend health HTTP contract tests — local validation

Related Issue: [#53](https://github.com/mert494/student-information-system/issues/53). Validated on 2 December 2026 against foundation `27befc73f8f835705d6e6c41184e4a35df51035c`. This is a local candidate; no staging, new commit, push or GitHub mutation was performed for this work.

## Approach and compatibility

`HealthControllerHttpIT` uses Spring Framework 7.1.0 `MockMvcBuilders.standaloneSetup` with a real `HealthController` and a mocked `HealthService`. It exercises DispatcherServlet routing, HTTP status, content negotiation and JSON serialization through the framework, with no listening server or Spring Boot application startup. This does not verify Boot auto-configuration, an embedded server or a real service/runtime integration.

The existing Boot 4.2.0 dependencies resolve JUnit Jupiter/Platform 6.1.3, Mockito 5.24.0, JSONassert 1.5.3 and Spring Test 7.1.0. Jackson 3.1.8 is selected by the existing web stack. Standalone MockMvc and strict JSON comparison are already available on that classpath. The resolved classpath does not include Boot's modular Web MVC test support, so no `@WebMvcTest` starter/module is added. No application/test dependency or previously resolved plugin version is changed; Clean 3.5.0 is now declared explicitly to reuse the existing Maven cleanup tool.

The POM reuses the existing Surefire 3.6.1 and JaCoCo 0.8.16 plugins. The new `http-contract-tests` execution runs `*HttpIT` at Maven's `integration-test` phase. Default unit discovery keeps the existing `*Test` suite. `clean verify` runs both suites and fails on test errors; `mvn test` runs the unit suite only. The existing `failIfNoTests` requirement is inherited by the HTTP execution. A separate report guard now rejects zero executed/all-skipped suites as well as invalid evidence.

HTTP execution uses a separate late-bound JaCoCo property and data file, derived from `${unit.coverage.data-file}.http-contract` so the existing Windows verifier's ASCII path remains effective. Unit JaCoCo execution, inclusion rules and the 0.50 threshold are unchanged. This follows [Spring's MockMvc setup options](https://docs.spring.io/spring-framework/reference/testing/mockmvc/setup-options.html), [Surefire execution parameters](https://maven.apache.org/surefire/maven-surefire-plugin/test-mojo.html) and [JaCoCo agent properties](https://www.jacoco.org/jacoco/trunk/doc/prepare-agent-mojo.html).

## Implemented HTTP execution guard

Root cause: Surefire's `failIfNoTests` rejects no discovered tests, but a discovered five-test suite with all five disabled still produces a successful Maven result. The guard now validates executed test evidence independently.

Maven lifecycle order:

1. Existing unit tests and their JaCoCo report run at `test`.
2. Existing Clean 3.5.0 runs `clear-http-contract-reports` at `pre-integration-test`. It synchronously removes only `target/http-contract-reports`, with default output deletion disabled and cleanup errors fatal. This also runs for a non-clean `verify`, so previous reports cannot satisfy the guard.
3. The HTTP agent and HTTP tests run in their existing separate phases, followed by the HTTP coverage report at `post-integration-test`.
4. `http-contract-report-guard` runs `HttpContractReportGuard` during `verify`. Its class selector is explicit, skip flags are forced off and failure ignoring is forced off. Its reports go to `target/http-contract-guard-reports`; its JVM has no JaCoCo agent, so this build-evidence check does not count toward application unit or HTTP coverage.
5. The existing independent unit JaCoCo check remains BUNDLE/LINE/COVEREDRATIO with minimum 0.50.

The Java XML validator uses only JDK XML APIs and the existing JUnit dependency. It rejects missing directories, no XML reports, empty/non-regular reports, malformed XML, unexpected suites, invalid or inconsistent counts, foreign/unnamed testcases, failures/errors, and zero non-skipped executions. XML external entities and DTDs are disabled. It validates only `TEST-*.xml` in the HTTP report directory that was reset before this build's HTTP execution. See [Clean's scoped cleanup parameters](https://maven.apache.org/plugins/maven-clean-plugin/clean-mojo.html).

## Tests implemented

| Test | Verified behavior |
| --- | --- |
| `getHealthReturnsTheServiceSnapshotAsJson` | GET `/health`, HTTP 200, JSON content type, strict JSON fields `status`, `service`, numeric `uptimeSeconds`; one service call and no extra interactions. |
| `eachHttpRequestReadsAFreshServiceSnapshot` | Two HTTP requests return successive service snapshots, including zero uptime; exactly two service calls. |
| `postHealthUsesTheFrameworkMethodNotAllowedResponse` | POST `/health` returns MVC's 405 with GET in Allow; service is not called. |
| `anUnmappedPathUsesTheFrameworkNotFoundResponse` | An unrelated unmapped route returns MVC's 404; service is not called. |
| `anIncompatibleAcceptHeaderUsesTheFrameworkNotAcceptableResponse` | Accept: text/plain returns MVC's 406 for the JSON mapping; service is not called. |

The tests pin existing annotation/record behavior and framework status handling, without adding a product route, error-body schema, security policy or business requirement. Existing service unit tests continue to verify uptime rounding and the actual health values.

## Executed validation

Environment: Windows; Oracle JDK 21.0.1; Maven 3.9.16; bundled Python 3.12.14. Existing Maven/wrapper caches were copied by value into the isolated candidate and the Maven run used offline mode. No generated results were copied into `backend/target`. Guard validation was completed with the same offline dependencies and local Windows process access.

| Executed check | Exit | Observed result |
| --- | --- | --- |
| Maven Wrapper `clean verify` with the settings/ASCII path arguments recorded below | 0 | BUILD SUCCESS; 4 unit tests, 5 HTTP tests and 1 separate report-guard check, zero failures/errors/skips; both JaCoCo reports generated; unchanged unit gate passes. |
| Backend unit coverage validator | 0 | 4 executed unit tests; 9/13 lines = 69.2308%; minimum 50%. |
| Coverage-tool safety suite | 0 | 7 passed; excluded from application coverage. |
| `git diff --check` and new-file whitespace checks | 0 / clean | No whitespace errors; new files are checked separately because they remain untracked. |

## Exact final successful commands

Cwd: `C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\CANDID~1\backend`; exit `0`.

```text
C:\WINDOWS\system32\cmd.exe /d /c mvnw.cmd --settings "C:\Users\Mert Altan Coşkun\student-information-system\_local\issue53-health-http-20261202\execution-guard\final\maven-settings.xml" -B -ntp -o -Dstyle.color=never -Dunit.coverage.data-file=C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\CANDID~1\backend\target\jacoco-unit.exec clean verify
```

Cwd: `C:\Users\Mert Altan Coşkun\student-information-system\_local\issue53-health-http-20261202\candidate`; exit `0`.

```text
"C:\Program Files\WindowsApps\OpenAI.CodexPrimaryRuntime.v26-1123-915-0_26.1123.915.0_x64__3k8sg7r9htsxt\dependencies\python\python.exe" -X utf8 -B scripts/verify_coverage.py backend --coverage backend/target/site/jacoco/jacoco.xml --tests backend/target/surefire-reports
```

Cwd: `C:\Users\Mert Altan Coşkun\student-information-system\_local\issue53-health-http-20261202\candidate`; exit `0`.

```text
"C:\Program Files\WindowsApps\OpenAI.CodexPrimaryRuntime.v26-1123-915-0_26.1123.915.0_x64__3k8sg7r9htsxt\dependencies\python\python.exe" -X utf8 -B -m unittest discover -s scripts/tests -v
```

Cwd: `C:\Users\Mert Altan Coşkun\student-information-system\_local\issue53-health-http-20261202\candidate`; exit `0`.

```text
git --no-optional-locks diff --check
```

## Coverage and report separation

| Metric | Covered / executable lines | Percent | Meaning |
| --- | --- | --- | --- |
| Backend application unit coverage | 9/13 | 69.2308% | Unchanged from the foundation; only the original four unit tests. |
| HTTP-contract execution coverage | 5/13 | 38.4615% | Separate diagnostic metric; controller and response exercised while service is mocked. It is not added to unit coverage or given a new threshold. |

The two JaCoCo XML reports contain distinct sessions. The additional report-guard verification check is excluded from both application metrics; a guard-only replay left the unit data file and unit XML hash unchanged. Unit reports contain exactly the original two test classes and four test cases; HTTP reports contain exactly the five new test cases. All four production classes remain in both coverage denominators; the application bootstrap remains uncovered. No combined coverage percentage is claimed.

Generated local paths, deliberately excluded from Git:

- Unit JUnit: `backend/target/surefire-reports/`; coverage: `backend/target/site/jacoco/index.html` and `jacoco.xml`; data: `backend/target/jacoco-unit.exec`.
- Guard JUnit: `backend/target/http-contract-guard-reports/`; one build-evidence check, outside application coverage.
- HTTP JUnit: `backend/target/http-contract-reports/`; coverage: `backend/target/site/jacoco-http-contract/index.html` and `jacoco.xml`; data: `backend/target/jacoco-unit.exec.http-contract`.
- The sibling local `../evidence` directory outside this candidate retains exact commands, logs, source provenance and measured results. Those local files are not published evidence links.

The existing workflow already runs Maven `clean verify`, so this candidate's HTTP tests and report guard participate in that command without a workflow edit. Its current artifact paths cover the existing unit diagnostics; they do not include the new HTTP or guard report directories. No hosted execution or new artifact-retention behavior is claimed.

## Environment observation and checks not rerun

The first sandbox attempt was stopped after the existing Mockito unit test hit Windows attach-pipe access denied (`could not open (5) pipe ... to send result of operation load`). This was an environment/setup failure, not an HTTP contract assertion result. Its log and native-stream diagnostic are preserved in the local evidence directory. The same source/configuration and Maven arguments then completed with local process access. The non-failing Mockito dynamic-agent warning remains; no agent flags, mock-maker setting or system runtime was changed.

Frontend source, lockfile, configuration and reports were not involved in this backend test/configuration change. Frontend tests and the frontend coverage validator were therefore not rerun, and no fresh frontend result is claimed. The unrelated Sprint 2 checker suite, Docker/database, runtime smoke and hosted CI were not run. No OpenAPI, production behavior, workflow, authentication, session, PostgreSQL or academic rule is changed.

## Execution-guard validation

All negative source/input mutations were confined to disposable copies. The candidate's five HTTP tests and original four unit tests are unchanged; all disposable source mutations were restored afterward. The final candidate was rebuilt cleanly and passed.

| Case | Exact controlled change / input | Maven exit | Observed result |
| --- | --- | --- | --- |
| Normal final | Unmodified candidate, `clean verify` | 0 | 4 unit + 5 HTTP + 1 guard check pass. |
| All HTTP disabled | Add class-level `@Disabled` in a disposable HTTP test copy | 1 | Five skipped HTTP tests; guard rejects zero executed tests. |
| No HTTP discovery | Change only the disposable HTTP include to `*NoMatchingHttpIT.java` | 1 | Surefire fails at `http-contract-tests`. |
| HTTP assertion failure | Disposable HTTP assertion expects 201 instead of 200 | 1 | HTTP assertion fails before the guard. |
| Missing report | Disposable guard setup deletes the generated HTTP XML before validation | 1 | No current-build XML reports. |
| Empty report | Disposable guard setup truncates the generated XML before validation | 1 | Empty report rejected. |
| Malformed report | Disposable guard setup writes `<testsuite` before validation | 1 | XML parse failure rejected. |
| Zero-executed report | Disposable guard setup supplies an otherwise valid zero-test suite | 1 | Guard rejects zero executed tests. |
| Unit coverage below 50% | Add an uncalled production helper only in a disposable copy; threshold unchanged | 1 | 9/47 lines = 19.1489%; HTTP and guard pass, native unit gate fails at 0.50. |
| Stale previous report | Seed a passing build, then run `-DskipTests=true verify` without clean | 1 | Pre-HTTP cleanup removes previous XML; the forced guard rejects missing current evidence. |
| Guard selector override | Direct guard invocation with `-Dtest=HealthControllerHttpIT` | 0 | Still runs the one guard check; unit data/report hashes unchanged. |

The report-corruption controls inject their fixture immediately before the real validation logic in disposable guard copies; the candidate validator is not changed. Those full `clean verify` runs execute the normal HTTP tests first, then fail on the supplied evidence. Native coverage failure uses actual uncovered source in its disposable build, not a lowered threshold or synthetic ratio.

Exact commands, working directories, exit codes and logs are retained locally outside the candidate under `../execution-guard/final/commands.json`; measured suite counts and coverage are in `results.json`. The following commands are copied from that ledger.

### all-http-disabled

Cwd: `C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\ALL-HT~1\backend`; exit `1`.

```text
C:\WINDOWS\system32\cmd.exe /d /c mvnw.cmd --settings "C:\Users\Mert Altan Coşkun\student-information-system\_local\issue53-health-http-20261202\execution-guard\final\maven-settings.xml" -B -ntp -o -Dstyle.color=never -Dunit.coverage.data-file=C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\ALL-HT~1\backend\target\jacoco-unit.exec clean verify
```

### no-http-discovered

Cwd: `C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\NO-HTT~1\backend`; exit `1`.

```text
C:\WINDOWS\system32\cmd.exe /d /c mvnw.cmd --settings "C:\Users\Mert Altan Coşkun\student-information-system\_local\issue53-health-http-20261202\execution-guard\final\maven-settings.xml" -B -ntp -o -Dstyle.color=never -Dunit.coverage.data-file=C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\NO-HTT~1\backend\target\jacoco-unit.exec clean verify
```

### http-assertion-failure

Cwd: `C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\HTTP-A~1\backend`; exit `1`.

```text
C:\WINDOWS\system32\cmd.exe /d /c mvnw.cmd --settings "C:\Users\Mert Altan Coşkun\student-information-system\_local\issue53-health-http-20261202\execution-guard\final\maven-settings.xml" -B -ntp -o -Dstyle.color=never -Dunit.coverage.data-file=C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\HTTP-A~1\backend\target\jacoco-unit.exec clean verify
```

### missing-report

Cwd: `C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\MISSIN~1\backend`; exit `1`.

```text
C:\WINDOWS\system32\cmd.exe /d /c mvnw.cmd --settings "C:\Users\Mert Altan Coşkun\student-information-system\_local\issue53-health-http-20261202\execution-guard\final\maven-settings.xml" -B -ntp -o -Dstyle.color=never -Dunit.coverage.data-file=C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\MISSIN~1\backend\target\jacoco-unit.exec clean verify
```

### empty-report

Cwd: `C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\EMPTY-~1\backend`; exit `1`.

```text
C:\WINDOWS\system32\cmd.exe /d /c mvnw.cmd --settings "C:\Users\Mert Altan Coşkun\student-information-system\_local\issue53-health-http-20261202\execution-guard\final\maven-settings.xml" -B -ntp -o -Dstyle.color=never -Dunit.coverage.data-file=C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\EMPTY-~1\backend\target\jacoco-unit.exec clean verify
```

### malformed-report

Cwd: `C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\MALFOR~1\backend`; exit `1`.

```text
C:\WINDOWS\system32\cmd.exe /d /c mvnw.cmd --settings "C:\Users\Mert Altan Coşkun\student-information-system\_local\issue53-health-http-20261202\execution-guard\final\maven-settings.xml" -B -ntp -o -Dstyle.color=never -Dunit.coverage.data-file=C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\MALFOR~1\backend\target\jacoco-unit.exec clean verify
```

### zero-executed-report

Cwd: `C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\ZERO-E~1\backend`; exit `1`.

```text
C:\WINDOWS\system32\cmd.exe /d /c mvnw.cmd --settings "C:\Users\Mert Altan Coşkun\student-information-system\_local\issue53-health-http-20261202\execution-guard\final\maven-settings.xml" -B -ntp -o -Dstyle.color=never -Dunit.coverage.data-file=C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\ZERO-E~1\backend\target\jacoco-unit.exec clean verify
```

### unit-below-50

Cwd: `C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\UNIT-B~1\backend`; exit `1`.

```text
C:\WINDOWS\system32\cmd.exe /d /c mvnw.cmd --settings "C:\Users\Mert Altan Coşkun\student-information-system\_local\issue53-health-http-20261202\execution-guard\final\maven-settings.xml" -B -ntp -o -Dstyle.color=never -Dunit.coverage.data-file=C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\UNIT-B~1\backend\target\jacoco-unit.exec clean verify
```

### stale-report-seed

Cwd: `C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\STALE-~1\backend`; exit `0`.

```text
C:\WINDOWS\system32\cmd.exe /d /c mvnw.cmd --settings "C:\Users\Mert Altan Coşkun\student-information-system\_local\issue53-health-http-20261202\execution-guard\final\maven-settings.xml" -B -ntp -o -Dstyle.color=never -Dunit.coverage.data-file=C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\STALE-~1\backend\target\jacoco-unit.exec clean verify
```

### stale-report-rejected

Cwd: `C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\STALE-~1\backend`; exit `1`.

```text
C:\WINDOWS\system32\cmd.exe /d /c mvnw.cmd --settings "C:\Users\Mert Altan Coşkun\student-information-system\_local\issue53-health-http-20261202\execution-guard\final\maven-settings.xml" -B -ntp -o -Dstyle.color=never -Dunit.coverage.data-file=C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\EXECUT~1\final\STALE-~1\backend\target\jacoco-unit.exec -DskipTests=true verify
```

### guard-selector-cannot-be-overridden

Cwd: `C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\CANDID~1\backend`; exit `0`.

```text
C:\WINDOWS\system32\cmd.exe /d /c mvnw.cmd --settings "C:\Users\Mert Altan Coşkun\student-information-system\_local\issue53-health-http-20261202\execution-guard\final\maven-settings.xml" -B -ntp -o -Dstyle.color=never -Dunit.coverage.data-file=C:\Users\MERTAL~1\STUDEN~1\_local\ISSUE5~2\CANDID~1\backend\target\jacoco-unit.exec -Dtest=HealthControllerHttpIT org.apache.maven.plugins:maven-surefire-plugin:3.6.1:test@http-contract-report-guard
```

## Implementation inventory

- Modified: [backend/pom.xml](../../backend/pom.xml), scoped cleanup and separate HTTP/guard execution configuration using existing Maven tooling.
- Added: [HealthControllerHttpIT.java](../../backend/src/test/java/com/example/sis/health/HealthControllerHttpIT.java).
- Added: [HttpContractReportGuard.java](../../backend/src/test/java/com/example/sis/health/HttpContractReportGuard.java), fail-closed HTTP report validation.
- Added: this validation report.

The execution-guard gap is fixed and all required positive/negative controls have the expected exits. The normal final build passes with the original independent unit gate. No staging, commit, push, PR or workflow operation occurred. Hosted verification and existing diagnostic-retention limitations remain separate; Issue #53 is not declared complete.

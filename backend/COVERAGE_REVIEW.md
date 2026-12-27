# Local backend coverage measurement (#65 / #91)

This opt-in instrumentation does not alter test selection, the default unit gate,
Sonar thresholds, application privileges or the hosted workflow.

1. With JDK21 and the existing Mockito test agent, run `mvnw clean verify` once.
   Retain `target/jacoco-unit.exec` outside `target`; keep its JUnit results.
2. Prepare each of the twelve source-inventory PostgreSQL profiles on its own
   **new disposable cluster**, using the existing runner's setup/environment.
   On the same compiled classes, run:
   `mvnw test-compile failsafe:integration-test failsafe:verify -P<profile>,integration-coverage -Dintegration.coverage.data-file=<fresh-data-dir>/<profile>.exec`.
   Do not clean/recompile to different bytecode or change source between runs.
3. Run the unchanged local opt-in security inventory on its own fresh fixture:
   `mvnw test-compile failsafe:integration-test failsafe:verify -Pdemo-admin-persistence-it,integration-coverage -Dit.test=DemoAdminPersistenceCheck,DemoAdminV7SecurityCheck -Dintegration.coverage.data-file=<fresh-data-dir>/security.exec`.
   **The current result is78/79 FAIL.** Preserve the E6 error and all79 IDs;
   do not skip it, change the manifest, or suppress the failed exit status.
4. Keep exactly14 execution files: `unit.exec`, one per inventory profile, and
   `security.exec`. Record `COVERAGE_INPUTS.json` schema1: compiled class-tree and
   backend main-source SHA-256; for each record, label, filename, file SHA-256,
   compiled-class SHA-256, actual Maven exit and the JUnit class/name/status cases.
   The supplied verifier rejects missing, stale/mixed, duplicate or extra inputs.
5. Run `python scripts/verify_backend_coverage_inputs.py --data-dir <fresh-data-dir> --merge`.
   It writes one `target/site/jacoco-combined/jacoco.xml`. If any suite failed it
   still returns1 and records FAIL; the XML then measures executed code only.
   This is not independent QA, a passing gate or final system acceptance.

Give Sonar **only** this combined XML via
`sonar.coverage.jacoco.xmlReportPaths=target/site/jacoco-combined/jacoco.xml`.
Do not also import overlapping unit/integration XML files, sum percentages or
count the26 repeated DemoAdmin cases twice. The existing unit-only report/gate
remains separate. Actual Sonar new-code coverage requires analysis of the exact
review SHA with the existing rule profile and new-code definition.

The measurement input JSON is reproducibility metadata, not a trusted provisioning
manifest, restore authorization, or replacement for independent test execution.

# December 14 persistent demonstration

Use the existing approved operator CLI and actual ADMIN UI; no SQL seed, password reset, auth bypass, hardcoded IDs or credentials. Existing fresh demo database is preserved. Passwords are entered privately by the operator. Do not copy tokens or secrets into evidence.

The existing Offering1 closes December12 at20:00 Europe/Istanbul and must remain historical; do not extend it with SQL or delete its enrollments. In the actual ADMIN Offering form, select real existing Course, Term and Instructor lookup results, ACTIVE status and positive capacity2. Create a NEW synthetic Offering covering rehearsal and submission, e.g. start `2026-12-11T00:00:00+03:00`, end `2026-12-15T00:00:00+03:00` (exclusive). Verify UTC response `2026-12-10T21:00:00Z` to `2026-12-14T21:00:00Z`. Record the real generated ID; never assume it is2. This is synthetic demo scheduling, not a new academic rule.

1. ADMIN logs in; show Student/Course list/read and one mutable PATCH, using separate positive Local/ECTS values and actual Department reference.
2. Create the fresh Offering through the real UI. Preserve Offering1 and its enrollment history.
3. ADMIN enrolls the separate synthetic Student DEMO-UI-002 through the authorized existing operation. Record actual Student/Offering IDs from returned data.
4. Log out; demo_student logs in, discovers the new eligible Offering, self-enrolls and sees only their own Enrollment. Do not preregister this Student on the new Offering during setup.
5. Demonstrate duplicate rejection and Admin-page denial without revealing another Student's record. Logout and re-login use persisted real Sessions.
6. Restart only this demo's known backend/database service, rediscover a dynamic port, re-login and show retained records. Never remove database/container/volume or run Flyway clean/repair.

If enrollment was already performed during rehearsal, use another NEW Offering through the ADMIN UI. Do not cancel/delete/reset existing enrollments. [Cancellation is PO-deferred](https://github.com/mert494/student-information-system/issues/52#issuecomment-7623534204), so it is absent from December14 demo/acceptance/API scope. Native Chrome/operator and independent QA checks remain separate pending evidence; previously observed in-app-browser behavior is not relabeled native Chrome acceptance.

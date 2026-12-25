# INACTIVE Grade mutation review — #60

[Official PO rule8046418822](https://github.com/mert494/student-information-system/issues/60#issuecomment-8046418822): an assigned Instructor cannot create, update, publish or republish Grades on an INACTIVE CourseOffering. Return the existing403/FORBIDDEN contract without changing Grade, version or audit history. Previously published snapshots remain visible only to their respective Students. This is a local review candidate, not final Sprint4 or independent QA acceptance.

`GradeService.scope` reads the offering status under its existing `FOR SHARE` row lock, on the same mutation transaction/connection. It checks ACTIVE before intent observation, registration/Grade locks, value writes or audit insertion. Account/role/session and Instructor assignment checks retain their order and meaning; ADMIN remains denied. Student publication reads and Instructor Grade reads retain their existing behavior. No endpoint, migration, error schema, privilege, fingerprint, CLI or optimistic-version rule changes.

The lock order remains account/session authorization → CourseOffering FOR SHARE → Registration FOR UPDATE → Grade FOR UPDATE. PostgreSQL status UPDATE (including the existing `CourseOfferingPersistenceService.changeStatus` path) conflicts with the offering share lock. If deactivation commits first, a waiting READ_COMMITTED Grade scope reads/rechecks INACTIVE and rejects403. If Grade obtains the share lock first, deactivation waits until the mutation commits/rolls back; it cannot change eligibility between the status check and the write. That Grade operation linearizes before deactivation, and subsequent mutations reject403. These arguments require every status writer to use normal PostgreSQL row updates; no bypass/constraint/privilege exception is introduced.

Seven additional real HTTP/PostgreSQL test IDs in `GradeHttpPersistenceCheck`:

- `inactiveOfferingCreateMustReturn403WithoutWrites`
- `inactiveOfferingUpdateMustReturn403WithoutWrites`
- `inactiveOfferingPublishMustReturn403WithoutWrites`
- `inactiveOfferingRepublishMustReturn403WithoutWrites`
- `inactiveOfferingKeepsPublishedSnapshotAndAllGradeAuditHistory`
- `committedDeactivationWhileGradeWaitsIsRecheckedBeforeMutation`
- `gradeOfferingLockSerializesConcurrentDeactivationUntilMutationCommits`

The first five reuse the assertions from preserved `89ffc2d`; they join the existing31-case Grade HTTP class rather than inheriting/repeating its original24 tests in another class. Full Grade and audit JSON snapshots cover every stored field, including version and timestamps. Concurrency checks observe actual `pg_blocking_pids` waits in both orders; no mocked database response or timing sleep determines success. Existing24 testcase identities remain unchanged. Current combined profile inventory becomes195=188+7; historical snapshots/global Grade24 definitions stay unchanged via an explicit current-snapshot override. Test results are recorded separately by exact source SHA.

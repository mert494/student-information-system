package com.example.sis.operator;

import static org.junit.jupiter.api.Assertions.*;
import com.example.sis.auth.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Real PostgreSQL security/transaction review evidence; resource signatures use
 * synthetic test-only authority. Actual Docker observations are tested separately.
 * This suite is LOCAL/OPT-IN and does not compete with Baris's hosted #100 profile.
 */
class DemoAdminV7SecurityCheck {
    DemoAdminV7Fixture f;final String password="Synthetic-v7-test-password";
    @BeforeEach void fresh() throws Exception {f=new DemoAdminV7Fixture();}
    void deny(){assertThrows(RuntimeException.class,()->f.guard().preflight(f.operator,f.target));assertEquals(0,f.accounts());assertEquals(0,f.sessions());}
    @Test void sourceDerivedSecurityManifestAndV7HistoryMatch() {
        f.guard().preflight(f.operator,f.target);
        assertEquals(DemoAdminTrustedSchema.candidate().fingerprint(),DemoAdminMetadata.sha256(f.metadata()));
        assertEquals(DemoAdminTrustedSchema.V7_HISTORY,f.jdbc.sql("select version||':'||checksum||':'||success::text from flyway_schema_history order by installed_rank").query(String.class).list());
        assertEquals(0,DemoAdminTrustedSchema.class.getConstructors().length,"No caller-supplied runtime manifest constructor");
    }
    @Test void actualRoleAndLoginAreNotSuperuserOrBypassRlsAndOwnNoObjects() {
        assertEquals(List.of(false,false,false,false),f.op.sql("select r.rolsuper,r.rolbypassrls,s.rolsuper,s.rolbypassrls from pg_roles r cross join pg_roles s where r.rolname=current_user and s.rolname=session_user").query((r,n)->List.of(r.getBoolean(1),r.getBoolean(2),r.getBoolean(3),r.getBoolean(4))).single());
        assertFalse(f.op.sql("select has_schema_privilege(current_user,'public','CREATE')").query(Boolean.class).single());f.guard().preflight(f.operator,f.target);
    }
    @Test void superuserConnectionIsDenied() {assertThrows(IllegalArgumentException.class,()->f.guard().preflight(f.admin,f.target));assertEquals(0,f.accounts());}
    @Test void wrongExpectedRoleIsDenied() {var g=new DemoAdminV7Guard(DemoAdminTrustedSchema.candidate(),f.attest(),f.payload,f.signature,f.target,"wrong_role",DemoAdminV7Fixture.LOGIN);assertThrows(IllegalArgumentException.class,()->g.preflight(f.operator,f.target));}
    @Test void bypassRlsAttributeIsDenied() {f.ddl("alter role "+DemoAdminV7Fixture.ROLE+" bypassrls");try{deny();}finally{f.ddl("alter role "+DemoAdminV7Fixture.ROLE+" nobypassrls");}}
    @Test void createRoleAuthorityIsDenied() {f.ddl("alter role "+DemoAdminV7Fixture.ROLE+" createrole");try{deny();}finally{f.ddl("alter role "+DemoAdminV7Fixture.ROLE+" nocreaterole");}}
    @Test void modifiedColumnAclChangesFingerprint() {String before=f.metadata();f.ddl("grant update(username_normalized) on account to "+DemoAdminV7Fixture.ROLE);assertNotEquals(before,f.metadata());deny();}
    @Test void publicAuditGrantChangesFingerprint() {String before=f.metadata();f.ddl("grant select on grade_audit to public");assertNotEquals(before,f.metadata());deny();}
    @Test void auditRuntimeUpdateGrantIsDenied() {f.ddl("grant update on grade_audit to sis_grade_runtime");deny();}
    @Test void schemaOwnershipChangeIsDenied() {f.ddl("alter schema public owner to "+DemoAdminV7Fixture.ROLE);deny();}
    @Test void roleMembershipChangesFingerprint() {
        String before=f.metadata();f.ddl("grant "+DemoAdminV7Fixture.OWNER+" to "+DemoAdminV7Fixture.ROLE);
        try{assertNotEquals(before,f.metadata());deny();}finally{f.ddl("revoke "+DemoAdminV7Fixture.OWNER+" from "+DemoAdminV7Fixture.ROLE);}
    }
    @Test void rlsPolicyAndFlagsChangeFingerprint() {String before=f.metadata();f.ddl("alter table grade enable row level security");f.ddl("create policy unexpected on grade using (true)");assertNotEquals(before,f.metadata());deny();}
    @Test void extensionChangeIsDenied() {String before=f.metadata();f.ddl("create extension hstore");assertNotEquals(before,f.metadata());deny();}
    @Test void unexpectedSchemaIsDenied() {f.ddl("create schema unexpected");deny();}
    @Test void wrongMigrationChecksumIsDenied() {f.jdbc.sql("update flyway_schema_history set checksum=0 where version='7'").update();deny();}
    @Test void missingOrExtraMigrationIsDenied() {f.jdbc.sql("delete from flyway_schema_history where version='7'").update();deny();}
    @Test void unexpectedMigrationHistoryRowIsDenied() {f.jdbc.sql("insert into flyway_schema_history(installed_rank,version,description,type,script,checksum,installed_by,execution_time,success) values (8,'8','unexpected','SQL','V8__unexpected.sql',0,current_user,0,true)").update();deny();}
    @Test void missingAuditTriggerIsDenied() {f.ddl("drop trigger grade_audit_append_only on grade_audit");deny();}
    @Test void disabledAuditTriggerIsDenied() {f.ddl("alter table grade_audit disable trigger grade_audit_append_only");deny();}
    @Test void privilegedParameterGrantChangesFingerprintAndIsDenied() {
        String before=f.metadata();f.ddl("grant set on parameter session_replication_role to "+DemoAdminV7Fixture.ROLE);
        try{assertNotEquals(before,f.metadata());deny();}finally{f.ddl("revoke set on parameter session_replication_role from "+DemoAdminV7Fixture.ROLE);}
    }
    @Test void operatorCannotModifyAuditOrItsTrigger() {
        for(String sql:List.of("update grade_audit set reason='tamper' where false","delete from grade_audit where false","truncate grade_audit","drop table grade_audit","alter table grade_audit disable trigger grade_audit_append_only")) {
            var error=assertThrows(org.springframework.dao.DataAccessException.class,()->f.op.sql(sql).update());assertEquals("42501",((SQLException)error.getMostSpecificCause()).getSQLState());
        }assertEquals(0,f.op.sql("select count(*) from grade_audit").query(Long.class).single());
    }
    @Test void ownerCannotUpdateDeleteOrTruncateAudit() {for(String sql:List.of("update grade_audit set reason='tamper' where false","delete from grade_audit where false","truncate grade_audit"))assertThrows(org.springframework.dao.DataAccessException.class,()->f.jdbc.sql(sql).update());}
    @Test void wrongCanonicalJdbcTargetIsDeniedBeforeWrite() {assertThrows(IllegalArgumentException.class,()->f.guard().preflight(f.operator,f.target+"?x=1"));assertEquals(0,f.accounts());}
    @Test void wrongActualDatabaseIsDeniedEvenWithIdenticalSchemaAndRoles() throws Exception {
        var other=new DemoAdminV7Fixture();assertThrows(IllegalArgumentException.class,()->f.guard().validate(other.op));assertEquals(0,other.accounts());assertEquals(0,f.accounts());
    }
    @Test void wrongIndependentlyExpectedSystemIdentifierIsDenied() throws Exception {
        var i=f.identity;var wrong=new DemoAdminResourceAttestation.Identity(i.jdbcTarget(),i.database(),"0",i.serverVersion(),i.recovery(),i.project(),i.containerId(),i.volumeName(),i.volumeCreatedAt(),i.networkId(),i.imageId(),i.imageDigest());
        byte[] bytes=f.payload(wrong);var authority=new DemoAdminResourceAttestation(wrong,f.key.getPublic(),java.time.Clock.systemUTC(),"d".repeat(32));
        var guard=new DemoAdminV7Guard(DemoAdminTrustedSchema.candidate(),authority,bytes,f.sign(bytes),f.target,DemoAdminV7Fixture.ROLE,DemoAdminV7Fixture.LOGIN);
        assertThrows(IllegalArgumentException.class,()->guard.preflight(f.operator,f.target));assertEquals(0,f.accounts());
    }
    @Test void changedAttestationCannotAuthorizeSameDatabase() {byte[] changed=f.payload.clone();changed[5]^=1;var g=new DemoAdminV7Guard(DemoAdminTrustedSchema.candidate(),f.attest(),changed,f.signature,f.target,DemoAdminV7Fixture.ROLE,DemoAdminV7Fixture.LOGIN);assertThrows(IllegalArgumentException.class,()->g.preflight(f.operator,f.target));assertEquals(0,f.accounts());}
    @ParameterizedTest @ValueSource(strings={"project","volume","network","container"})
    void independentlySignedWrongResourceIsDeniedEvenWhenPgTupleMatches(String field) throws Exception {
        var id=f.identity;var copied=new DemoAdminResourceAttestation.Identity(id.jdbcTarget(),id.database(),id.systemIdentifier(),id.serverVersion(),id.recovery(),
            field.equals("project")?"copied-project":id.project(),field.equals("container")?"e".repeat(64):id.containerId(),field.equals("volume")?"copied-volume":id.volumeName(),id.volumeCreatedAt(),field.equals("network")?"e".repeat(64):id.networkId(),id.imageId(),id.imageDigest());
        byte[] payload=f.payload(copied);var g=new DemoAdminV7Guard(DemoAdminTrustedSchema.candidate(),f.attest(),payload,f.sign(payload),f.target,DemoAdminV7Fixture.ROLE,DemoAdminV7Fixture.LOGIN);
        assertThrows(IllegalArgumentException.class,()->g.preflight(f.operator,f.target));assertEquals(0,f.accounts());
    }
    @Test void createAndVerifyUseSamePhysicalTransactionsWithAllV7Locks() {
        var pids=new ArrayList<String>();var calls=new java.util.concurrent.atomic.AtomicInteger();
        Long id=f.bootstrap.createFreshDemoV7ReviewCandidate("first",password,client->{
            f.guard().validate(client);pids.add(client.sql("select pg_backend_pid()::text||':'||txid_current()::text").query(String.class).single());
            if(calls.incrementAndGet()==2) {
                var locks=client.sql("select c.relname||':'||l.mode from pg_locks l join pg_class c on c.oid=l.relation where l.pid=pg_backend_pid() and l.granted and c.relnamespace='public'::regnamespace and c.relname in ('academic_term','account','course','course_offering','department','enrollment','flyway_schema_history','grade','grade_audit','instructor','session','student') order by 1").query(String.class).list();
                for(String table:DemoAdminV7Locks.TABLES)assertTrue(locks.contains(table+":ShareRowExclusiveLock"),table);
                assertEquals(DemoAdminV7Fixture.ROLE,client.sql("select current_user").query(String.class).single());
            }
        });
        assertEquals(pids.get(0),pids.get(1));assertEquals(pids.get(0).split(":")[1],f.jdbc.sql("select xmin::text from account where id=:id").param("id",id).query(String.class).single());
        String before=f.jdbc.sql("select row_to_json(a)::text from account a").query(String.class).single();
        f.connections.set(0);assertEquals(id,f.verifier.verify("first",password,f.guard()).orElseThrow());assertEquals(1,f.connections.get());
        assertEquals(before,f.jdbc.sql("select row_to_json(a)::text from account a").query(String.class).single());assertEquals(0,f.sessions());
    }
    @Test void verifyOnlyIsDatabaseReadOnlyEvenWithInsertPrivilege() {
        var error=assertThrows(org.springframework.dao.DataAccessException.class,()->f.verifier.verify("missing",password,client->{f.guard().validate(client);client.sql("insert into account(username_normalized,password_hash,status,role) values ('forbidden','synthetic','ACTIVE','ADMIN')").update();}));
        assertEquals("25006",((SQLException)error.getMostSpecificCause()).getSQLState());assertEquals(0,f.accounts());assertEquals(0,f.sessions());
    }
    @Test void concurrentCreateAndVerifyPreserveSnapshotWithoutSessionWrites() throws Exception {
        try(var pool=Executors.newFixedThreadPool(2)){
            var locked=new CountDownLatch(1);var release=new CountDownLatch(1);var calls=new java.util.concurrent.atomic.AtomicInteger();
            var creation=pool.submit(()->f.bootstrap.createFreshDemoV7ReviewCandidate("first",password,client->{f.guard().validate(client);if(calls.incrementAndGet()==2){locked.countDown();try{assertTrue(release.await(15,TimeUnit.SECONDS));}catch(InterruptedException e){throw new RuntimeException(e);}}}));
            try {assertTrue(locked.await(15,TimeUnit.SECONDS));assertTrue(f.verifier.verify("first",password,f.guard()).isEmpty());}
            finally{release.countDown();}
            long id=creation.get(15,TimeUnit.SECONDS);assertEquals(id,f.verifier.verify("first",password,f.guard()).orElseThrow());assertEquals(1,f.accounts());assertEquals(0,f.sessions());
        }
    }
    @Test void sameDatabaseSessionLeaseBlocksProvisioningTransaction() throws Exception {
        try(var c=f.admin.getConnection();var s=c.createStatement()) {
            s.execute("select pg_advisory_lock(5458259,1)");
            try {assertThrows(org.springframework.dao.DataAccessException.class,()->f.bootstrap.createFreshDemoV7ReviewCandidate("first",password,f.guard()));assertEquals(0,f.accounts());}
            finally{s.execute("select pg_advisory_unlock(5458259,1)");}
        }
    }
    @Test void nonparticipantOwnerDdlIsRejectedWithoutAnExclusiveLease() throws Exception {
        try(var c=f.admin.getConnection();var s=c.createStatement()) {
            s.execute("set role "+DemoAdminV7Fixture.OWNER);
            assertEquals("42501",assertThrows(SQLException.class,()->s.execute("create table public.nonparticipant_probe(id int)")).getSQLState());
            s.execute("select pg_advisory_lock_shared(5458259,1)");
            assertEquals("42501",assertThrows(SQLException.class,()->s.execute("create table public.nonparticipant_probe(id int)")).getSQLState());
        }
    }
    @Test void separateLeaseCannotAuthorizeAnUnleasedMigrationConnection() throws Exception {
        try(var terminatedLease=new TerminatedLease(f.admin.getConnection());var migration=f.admin.getConnection();var pool=Executors.newSingleThreadExecutor()) {
            var lease=terminatedLease.connection();
            int leasePid;try(var s=lease.createStatement();var r=s.executeQuery("select pg_backend_pid()")){r.next();leasePid=r.getInt(1);}
            try(var s=lease.createStatement()){s.execute("select pg_advisory_lock(5458259,1)");}
            migration.setAutoCommit(false);try(var s=migration.createStatement()){assertEquals("42501",assertThrows(SQLException.class,()->s.execute("create table lease_loss_probe(id int)")).getSQLState());}migration.rollback();
            assertTrue(f.jdbc.sql("select pg_terminate_backend(:pid,5000)").param("pid",leasePid).query(Boolean.class).single());
            assertFalse(f.jdbc.sql("select exists(select 1 from pg_stat_activity where pid=:pid)").param("pid",leasePid).query(Boolean.class).single());
            terminatedLease.confirmTermination();
            try(var s=f.admin.getConnection();var q=s.createStatement();var r=q.executeQuery("select pg_try_advisory_xact_lock(5458259,1)")){assertTrue(r.next());assertTrue(r.getBoolean(1));}
            assertTrue(migration.isValid(2),"An unrelated migration connection survives lease loss; protocol alone is insufficient");
            migration.rollback();migration.close();assertTrue(migration.isClosed());
            assertTrue(f.jdbc.sql("select to_regclass('lease_loss_probe') is null").query(Boolean.class).single());
        }
    }
    @Test void coordinatorCanLockAllTwelveTablesButHasNoAuditDmlOrOwnership() throws Exception {
        try(var c=f.operator.getConnection();var s=c.createStatement()) {
            c.setAutoCommit(false);s.execute("set local role sis_s404_coordinator");
            for(String table:DemoAdminV7Locks.TABLES)s.execute("lock table public.\""+table+"\" in share row exclusive mode");
            try(var r=s.executeQuery("select has_table_privilege(current_user,'public.grade_audit','SELECT') and has_table_privilege(current_user,'public.account','INSERT') and has_sequence_privilege(current_user,'public.account_id_seq','USAGE')")){assertTrue(r.next());assertTrue(r.getBoolean(1));}
            for(String privilege:List.of("INSERT","UPDATE","DELETE","TRUNCATE","TRIGGER")) {
                try(var r=s.executeQuery("select has_table_privilege(current_user,'public.grade_audit','"+privilege+"')")){assertTrue(r.next());assertFalse(r.getBoolean(1));}
            }
            c.rollback();
        }
        for(String command:List.of("insert into grade_audit default values","update grade_audit set reason='x' where false","delete from grade_audit where false","truncate grade_audit","alter table grade_audit disable trigger grade_audit_append_only","create table unauthorized(id int)")) {
            try(var c=f.operator.getConnection();var s=c.createStatement()) {
                s.execute("set role sis_s404_coordinator");assertEquals("42501",assertThrows(SQLException.class,()->s.execute(command)).getSQLState(),command);
            }
        }
        f.guard().preflight(f.operator,f.target);
    }
    @Test void coordinatorDmlGrantIsDeniedByAuthorityAndFingerprint() {
        f.ddl("grant insert on grade_audit to sis_s404_coordinator");deny();
    }
    @Test void defaultPrivilegesAndGrantOptionsAreFingerprintInputs() {
        String before=f.metadata();f.ddl("alter default privileges for role sis_s404_schema_owner in schema public grant select on tables to sis_s404_operator with grant option");
        assertNotEquals(before,f.metadata());deny();
    }
    @Test void eventTriggerIsFingerprintInput() {
        String before=f.metadata();f.ddl("create function public.review_ddl_event() returns event_trigger language plpgsql as $$ begin return; end $$");
        f.ddl("create event trigger review_ddl_event on ddl_command_start execute function public.review_ddl_event()");
        assertNotEquals(before,f.metadata());deny();
    }
    @Test void nonparticipantOperatorAndCoordinatorCannotDdlEvenWithAdvisoryLease() throws Exception {
        for(String role:List.of(DemoAdminV7Fixture.ROLE,DemoAdminV7Locks.COORDINATOR))try(var c=f.operator.getConnection();var s=c.createStatement()) {
            s.execute("set role "+role);s.execute("select pg_advisory_lock(5458259,1)");
            for(String ddl:List.of("create table public.intruder(id int)","alter table public.grade add column intruder int","drop table public.grade_audit","alter schema public owner to sis_s404_operator"))
                assertEquals("42501",assertThrows(SQLException.class,()->s.execute(ddl)).getSQLState());
        }
    }

    @Test void historyContentionShowsApprovedOrderBeforeGradeLocks() throws Exception {
        assertEquals(List.of("academic_term","account","course","course_offering","department","enrollment","flyway_schema_history","grade","grade_audit","instructor","session","student"),DemoAdminV7Locks.TABLES);
        var pid=new java.util.concurrent.atomic.AtomicInteger();
        try(var blocker=f.admin.getConnection();var s=blocker.createStatement();var pool=Executors.newSingleThreadExecutor()) {
            blocker.setAutoCommit(false);s.execute("lock table flyway_schema_history in row exclusive mode");
            var creation=pool.submit(()->f.bootstrap.createFreshDemoV7ReviewCandidate("first",password,client->{f.guard().validate(client);pid.set(client.sql("select pg_backend_pid()").query(Integer.class).single());}));
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(4);
            while(!f.jdbc.sql("select exists(select 1 from pg_locks where pid=:pid and relation='flyway_schema_history'::regclass and mode='ShareRowExclusiveLock' and not granted)").param("pid",pid.get()).query(Boolean.class).single()) {
                assertFalse(creation.isDone());assertTrue(System.nanoTime()<deadline);Thread.onSpinWait();
            }
            var actual=f.jdbc.sql("select c.relname from pg_locks l join pg_class c on c.oid=l.relation where l.pid=:pid and l.granted and l.mode='ShareRowExclusiveLock' order by c.relname").param("pid",pid.get()).query(String.class).list();
            var first=new ArrayList<>(DemoAdminV7Locks.TABLES.subList(0,6));Collections.sort(first);assertEquals(first,actual);
            blocker.commit();assertNotNull(creation.get(15,TimeUnit.SECONDS));
        }
    }
    @Test void losingSamePhysicalLeaseConnectionRollsBackItsDdl() throws Exception {
        try(var migration=f.admin.getConnection();var s=migration.createStatement()) {
            migration.setAutoCommit(false);s.execute("select pg_advisory_lock(5458259,1)");
            s.execute("create table same_connection_abort_probe(id int)");int pid;try(var r=s.executeQuery("select pg_backend_pid()")){assertTrue(r.next());pid=r.getInt(1);}
            f.jdbc.sql("select pg_terminate_backend(:pid)").param("pid",pid).query(Boolean.class).single();
            assertThrows(SQLException.class,migration::commit);
            assertTrue(f.jdbc.sql("select to_regclass('same_connection_abort_probe') is null").query(Boolean.class).single());
            assertTrue(f.jdbc.sql("select pg_try_advisory_xact_lock(5458259,1)").query(Boolean.class).single());
        }
    }
    /** Primitive protocol probe only, not an accepted Flyway implementation. */
    public static class LeaseProcessProbe {
        public static void main(String[] args) throws Exception {
            try(var c=DriverManager.getConnection(args[0],DemoAdminV7Fixture.LOGIN,DemoAdminV7Fixture.OP_PASSWORD);var s=c.createStatement()) {
                c.setAutoCommit(false);s.execute("select pg_advisory_lock(5458259,1)");s.execute("select pg_sleep(5)");c.rollback();
            }
        }
    }
    @Test void killedProcessCannotLeaveAnUnleasedContinuingConnection() throws Exception {
        var child=new ProcessBuilder(java.nio.file.Path.of(System.getProperty("java.home"),"bin","java").toString(),"-cp",System.getProperty("java.class.path"),LeaseProcessProbe.class.getName(),f.target)
            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        int pid=0;
        try {
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
            while(pid==0) {
                pid=f.jdbc.sql("select pid from pg_stat_activity where datname=current_database() and usename=:login and query='select pg_sleep(5)' and state='active'").param("login",DemoAdminV7Fixture.LOGIN).query(Integer.class).optional().orElse(0);
                assertTrue(child.isAlive());assertTrue(System.nanoTime()<deadline);Thread.onSpinWait();
            }
            assertTrue(f.jdbc.sql("select exists(select 1 from pg_locks where pid=:pid and classid=5458259 and objid=1 and objsubid=2 and granted and mode='ExclusiveLock')").param("pid",pid).query(Boolean.class).single());
            child.destroyForcibly();assertTrue(child.waitFor(10,TimeUnit.SECONDS));assertNotEquals(0,child.exitValue());
            deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(15);
            while(f.jdbc.sql("select exists(select 1 from pg_stat_activity where pid=:pid)").param("pid",pid).query(Boolean.class).single()) {assertTrue(System.nanoTime()<deadline);Thread.onSpinWait();}
            assertTrue(f.jdbc.sql("select pg_try_advisory_xact_lock(5458259,1)").query(Boolean.class).single());assertEquals(0,f.accounts());
        } finally {child.destroyForcibly();}
    }

    @Test void missingE6EventTriggerIsDenied() {f.ddl("drop event trigger sis_require_migration_lease");deny();}
    @Test void disabledE6EventTriggerIsDenied() {f.ddl("alter event trigger sis_require_migration_lease disable");deny();}
    @Test void changedE6FunctionOwnerIsDenied() {f.ddl("alter function public.require_migration_lease() owner to sis_s404_schema_owner");deny();}
    @Test void publicE6FunctionExecutionGrantIsDenied() {f.ddl("grant execute on function public.require_migration_lease() to public");deny();}
    @Test void changedE6FenceBodyIsDeniedBySourceManifest() {f.ddl("create or replace function public.require_migration_lease() returns event_trigger language plpgsql set search_path=pg_catalog as $$ begin return; end $$");deny();}
    @Test void runtimeAndCoordinatorCannotDisableE6EvenWhenHoldingLease() throws Exception {
        for(String role:List.of(DemoAdminV7Fixture.ROLE,DemoAdminV7Locks.COORDINATOR))try(var c=f.operator.getConnection();var s=c.createStatement()) {
            s.execute("set role "+role);s.execute("select pg_advisory_lock(5458259,1)");
            for(String ddl:List.of("alter event trigger sis_require_migration_lease disable","drop event trigger sis_require_migration_lease","drop function public.require_migration_lease() cascade"))
                assertEquals("42501",assertThrows(SQLException.class,()->s.execute(ddl)).getSQLState());
        }
    }
    @Test void allV1ThroughV7RunViaApplicationWithNonSuperuserMigrator() throws Exception {
        var migrated=new DemoAdminV7Fixture(true);migrated.guard().preflight(migrated.operator,migrated.target);
        assertEquals(DemoAdminTrustedSchema.V7_HISTORY,migrated.jdbc.sql("select version||':'||checksum||':'||success::text from flyway_schema_history order by installed_rank").query(String.class).list());
        assertNotNull(migrated.bootstrap.createFreshDemoV7ReviewCandidate("non-super-migration",password,migrated.guard()));assertEquals(0,migrated.sessions());
    }

    /** The successor manifest for #101 differs from the trusted one by exactly these rows. Until it is approved, the trusted manifest must
     * keep refusing a target that already has the application login. */
    @Test void approvedApplicationLoginAddsExactlyThreeRowsAndStaysOutsideTheTrustedManifest() {
        var trusted=List.of(f.metadata().split("\n"));
        f.addApplicationLogin();
        try {
            var candidate=new ArrayList<>(List.of(f.metadata().split("\n")));assertTrue(candidate.containsAll(trusted));
            for(String row:trusted)assertTrue(candidate.remove(row));
            assertEquals(List.of("database-authority\t[\"postgres\", true, -1, false, \"postgres\", \"sis_app_runtime\", \"CONNECT\", false]",
                "role\t[\"sis_app_runtime\", false, true, false, false, true, false, false, -1, null, null]",
                "membership\t[\"sis_grade_runtime\", \"sis_app_runtime\", \"postgres\", false, true, true]"),candidate);
            deny();
        } finally {f.removeApplicationLogin();}
        assertEquals(trusted,List.of(f.metadata().split("\n")));
    }
    @Test void actualFlywayLeaseSerializesWithTwelveLockProvisioning() throws Exception {
        try(var gate=f.admin.getConnection();var statement=gate.createStatement();var pool=Executors.newFixedThreadPool(2)) {
            statement.execute("select pg_advisory_lock(5458259,77)");
            com.example.sis.persistence.PostgresTestAccounts.useOnly(f.target,f.admin.getUsername(),f.admin.getPassword());
            var migration=pool.submit(()->new org.springframework.boot.builder.SpringApplicationBuilder(com.example.sis.SisFoundationApplication.class).web(org.springframework.boot.WebApplicationType.NONE).run(
                "--spring.profiles.active=postgres","--sis.auth.enabled=false","--spring.datasource.url="+f.target,
                "--spring.datasource.username="+f.admin.getUsername(),"--spring.datasource.password="+f.admin.getPassword(),
                "--spring.flyway.user="+DemoAdminV7Fixture.MIGRATOR,"--spring.flyway.password="+DemoAdminV7Fixture.OP_PASSWORD,
                "--spring.flyway.init-sqls[0]=SET ROLE "+DemoAdminV7Fixture.OWNER+";",
                "--spring.flyway.init-sqls[1]=select pg_advisory_lock(5458259,77);","--spring.flyway.init-sqls[2]=select pg_advisory_unlock(5458259,77);"));
            try {
                long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(15);
                while(!f.jdbc.sql("select exists(select 1 from pg_locks lease join pg_locks gate using(pid) where lease.classid=5458259 and lease.objid=1 and lease.mode='ExclusiveLock' and lease.granted and gate.classid=5458259 and gate.objid=77 and not gate.granted)").query(Boolean.class).single()) {if(migration.isDone())migration.get().close();assertTrue(System.nanoTime()<deadline);Thread.onSpinWait();}
                var provision=pool.submit(()->f.bootstrap.createFreshDemoV7ReviewCandidate("after-flyway",password,f.guard()));
                deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(4);
                while(!f.jdbc.sql("select exists(select 1 from pg_locks where classid=5458259 and objid=1 and mode='ExclusiveLock' and not granted)").query(Boolean.class).single()){if(provision.isDone())provision.get();assertTrue(System.nanoTime()<deadline);Thread.onSpinWait();}
                statement.execute("select pg_advisory_unlock(5458259,77)");
                try(var app=migration.get(30,TimeUnit.SECONDS)){assertTrue(app.isActive());assertNotNull(provision.get(15,TimeUnit.SECONDS));}
                assertEquals(1,f.accounts());assertEquals(0,f.sessions());
            } finally {statement.execute("select pg_advisory_unlock(5458259,77)");}
        }
    }

}

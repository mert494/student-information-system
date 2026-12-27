package com.example.sis.auth;

import static org.junit.jupiter.api.Assertions.*;
import java.sql.DriverManager;
import java.util.concurrent.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import com.example.sis.operator.DemoAdminMetadata;
import com.example.sis.operator.DemoAdminPreflight;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Standalone opt-in tests; requires a newly owned disposable PostgreSQL server.
 * Test-only Flyway setup is separate from the operator, which never migrates.
 * Guard callbacks below are fault injection, not production schema authorization.
 */
class DemoAdminPersistenceCheck {
    JdbcClient jdbc; DriverManagerDataSource data; InitialAdminBootstrap bootstrap; String target;
    DemoAdminVerifier verifier;
    final String password="Synthetic-test-only-secret";
    // Hosted CI supplies its own disposable-server credentials; the defaults keep the documented local reproduction.
    final String databaseUser=System.getenv().getOrDefault("SIS_DEMO_TEST_USER","postgres");
    final String databasePassword=System.getenv().getOrDefault("SIS_DEMO_TEST_PASSWORD","isolated-test-only");
    final DemoAdminTransactionGuard testGuard=client->{};
    @BeforeEach void freshDatabase() throws Exception {
        assertEquals("yes",System.getenv("SIS_DEMO_TEST_DISPOSABLE"));
        String server=System.getenv("SIS_DEMO_TEST_SERVER");assertNotNull(server);
        assertTrue(server.startsWith("jdbc:postgresql://127.0.0.1:"));
        String database="sis_demo_admin_"+java.util.UUID.randomUUID().toString().replace("-","");com.example.sis.persistence.PostgresTestAccounts.created(database);
        try(var connection=DriverManager.getConnection(server+"/postgres",databaseUser,databasePassword);
            var statement=connection.createStatement()) {statement.execute("DO $$ BEGIN IF NOT EXISTS(SELECT FROM pg_roles WHERE rolname='sis_s404_coordinator') THEN CREATE ROLE sis_s404_coordinator NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS; END IF; END $$");statement.execute("create database "+database);}
        target=server+"/"+database;
        data=new DriverManagerDataSource(target,databaseUser,databasePassword);
        Flyway.configure().dataSource(data).locations("classpath:db/migration").load().migrate();
        var setup=JdbcClient.create(data);setup.sql("grant usage on schema public to sis_s404_coordinator").update();
        for(String table:DemoAdminV7Locks.TABLES)setup.sql("grant maintain on public.\""+table+"\" to sis_s404_coordinator").update();
        jdbc=JdbcClient.create(data);var store=new AccountSessionStore(jdbc);var hashing=new PasswordHashing();
        var manager=new JdbcTransactionManager(data);
        bootstrap=new InitialAdminBootstrap(jdbc,store,hashing,manager);
        verifier=new DemoAdminVerifier(jdbc,store,hashing,manager);
    }
    long accounts() {return jdbc.sql("select count(*) from public.account").query(Long.class).single();}
    @Test void createsVerifiesAndDoesNotMutateRows() {
        Long id=bootstrap.createFreshDemoV7ReviewCandidate(" First-Admin ",password,testGuard);
        String before=jdbc.sql("select row_to_json(a)::text from public.account a").query(String.class).single();
        assertEquals(id,verifier.verify("first-admin",password,testGuard).orElseThrow());
        assertTrue(verifier.verify("first-admin","wrong",testGuard).isEmpty());
        assertTrue(verifier.verify("missing",password,testGuard).isEmpty());
        assertEquals(before,jdbc.sql("select row_to_json(a)::text from public.account a").query(String.class).single());
        assertEquals(0L,jdbc.sql("select count(*) from public.session").query(Long.class).single());
        assertThrows(InitialAdminBootstrap.AdminAlreadyExists.class,()->bootstrap.createFreshDemoV7ReviewCandidate("second",password,testGuard));
        assertEquals(1,accounts());
    }
    @Test void databaseEnforcesVerifierReadOnly() {
        assertThrows(RuntimeException.class,()->verifier.verify("missing",password,
                client->client.sql("insert into public.department(name) values ('forbidden')").update()));
        assertEquals(0L,jdbc.sql("select count(*) from public.department").query(Long.class).single());
    }
    @Test void constraintFailureRollsBack() {
        // Deliberate test-only DB fault, not a new product migration/constraint.
        jdbc.sql("alter table public.account add constraint test_deny_admin check (role <> 'ADMIN')").update();
        var failure=assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                ()->bootstrap.createFreshDemoV7ReviewCandidate("first",password,testGuard));
        assertTrue(failure.getMostSpecificCause().getMessage().contains("test_deny_admin"));
        assertEquals(0,accounts());
    }
    @Test void guardDriftRollsBackBeforeInsertion() {
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        assertThrows(IllegalStateException.class,()->bootstrap.createFreshDemoV7ReviewCandidate("first",password,client->{
            if(calls.incrementAndGet()==2)throw new IllegalStateException("TEST_SCHEMA_DRIFT");
        }));
        assertEquals(2,calls.get());assertEquals(0,accounts());
    }
    @Test void concurrentCreatesHaveExactlyOneSuccess() throws Exception {
        try(var workers=Executors.newFixedThreadPool(2)) {
            var start=new CountDownLatch(1);
            Callable<Boolean> attempt=()->{start.await();try {bootstrap.createFreshDemoV7ReviewCandidate("first",password,testGuard);return true;}
                catch(InitialAdminBootstrap.AdminAlreadyExists denied){return false;}};
            var one=workers.submit(attempt);var two=workers.submit(attempt);start.countDown();
            assertNotEquals(one.get(35,TimeUnit.SECONDS),two.get(35,TimeUnit.SECONDS));assertEquals(1,accounts());
        }
    }
    @Test void independentWriterForcesBoundedLockTimeout() throws Exception {
        try(var connection=data.getConnection();var statement=connection.createStatement()) {
            connection.setAutoCommit(false);
            statement.execute("insert into public.department(name) values ('writer')");
            long start=System.nanoTime();
            assertThrows(RuntimeException.class,()->bootstrap.createFreshDemoV7ReviewCandidate("first",password,testGuard));
            long elapsed=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
            assertTrue(elapsed>=4000 && elapsed<15000,"bounded lock timeout: "+elapsed);
            connection.rollback();assertEquals(0,accounts());
        }
    }
    @Test void committedIndependentWriterMakesDatabaseNotFresh() {
        jdbc.sql("insert into public.department(name) values ('existing')").update();
        assertThrows(InitialAdminBootstrap.DatabaseNotFresh.class,()->bootstrap.createFreshDemoV7ReviewCandidate("first",password,testGuard));
        assertEquals(0,accounts());
    }
    private String manifest() {
        var tx=new org.springframework.transaction.support.TransactionTemplate(new JdbcTransactionManager(data));
        tx.setReadOnly(true);
        return tx.execute(status->DemoAdminMetadata.canonical(jdbc));
    }
    private String sourceFingerprint() {
        try(var in=getClass().getResourceAsStream("/grade-schema/metadata-v7.sha256")) {
            assertNotNull(in);return new String(in.readAllBytes(),java.nio.charset.StandardCharsets.US_ASCII).strip();
        }catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
    }
    private DemoAdminPreflight.Expected expected() {
        String server=jdbc.sql("select system_identifier::text from pg_control_system()").query(String.class).single();
        int version=jdbc.sql("select current_setting('server_version_num')::int").query(Integer.class).single();
        String database=jdbc.sql("select current_database()").query(String.class).single();
        var history=com.example.sis.operator.DemoAdminTrustedSchema.V7_HISTORY;
        // Test-only expectation. CLI never learns a target or fingerprint from its connection.
        return new DemoAdminPreflight.Expected(target,database,server,version,sourceFingerprint(),history);
    }
    @Test void structuralPreflightCannotAuthorizeSuperuserOrAmbiguousTarget() {
        var guard=new DemoAdminPreflight(expected());
        assertThrows(IllegalArgumentException.class,()->guard.preflight(data,target));
        assertThrows(IllegalArgumentException.class,()->guard.preflight(data,target+"?x=1"));
        assertEquals(0,accounts());
    }
    @Test void canonicalMetadataComesFromVersionedMigrationsAndIgnoresData() throws Exception {
        String before=manifest();
        java.nio.file.Path output=java.nio.file.Path.of("target/demo-admin-metadata-v1.txt");
        java.nio.file.Files.writeString(output,before,java.nio.charset.StandardCharsets.UTF_8);
        try(var resource=getClass().getResourceAsStream("/grade-schema/metadata-v7.txt")) {
            assertNotNull(resource,"Versioned source-derived expected manifest is mandatory");
            assertEquals(new String(resource.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8),before);
        }
        bootstrap.createFreshDemoV7ReviewCandidate("first",password,testGuard);
        assertEquals(before,manifest());
    }
    @Test void freshnessAndInsertUseSamePhysicalTransaction() {
        var identifiers=new java.util.ArrayList<String>();
        Long id=bootstrap.createFreshDemoV7ReviewCandidate("first",password,client->identifiers.add(client.sql("select pg_backend_pid()::text||':'||txid_current()::text").query(String.class).single()));
        assertEquals(2,identifiers.size());assertEquals(identifiers.get(0),identifiers.get(1));
        String xmin=jdbc.sql("select xmin::text from public.account where id=:id").param("id",id).query(String.class).single();
        assertEquals(identifiers.get(0).split(":")[1],xmin);
    }
    @Test void structuralGuardRejectsSuperuserInsideCreateTransaction() {
        var guard=new DemoAdminPreflight(expected());
        assertThrows(IllegalArgumentException.class,()->bootstrap.createFreshDemoV7ReviewCandidate("first",password,guard));
        assertEquals(0,accounts());
    }
    @Test void verificationPreservesAllBusinessRowsAndRejectsInactiveOrLinkedAdmin() {
        Long id=bootstrap.createFreshDemoV7ReviewCandidate("first",password,testGuard);
        jdbc.sql("insert into instructor(account_id) values (:id)").param("id",id).update();
        String before=allRows();assertTrue(verifier.verify("first",password,testGuard).isEmpty());assertEquals(before,allRows());
        jdbc.sql("update account set status='INACTIVE' where id=:id").param("id",id).update();
        before=allRows();assertTrue(verifier.verify("first",password,testGuard).isEmpty());assertEquals(before,allRows());
    }
    String allRows() {
        var snapshot=new StringBuilder();
        for(String table:java.util.List.of("academic_term","account","course","course_offering","department","enrollment","instructor","session","student"))
            snapshot.append(jdbc.sql("select coalesce(jsonb_agg(to_jsonb(t) order by id),'[]'::jsonb)::text from public.\""+table+"\" t").query(String.class).single());
        return snapshot.toString();
    }
    @Test void migrationSessionLeaseSharesAdvisoryKeyWithProvisioning() throws Exception {
        try(var connection=data.getConnection();var statement=connection.createStatement()) {
            statement.execute("select pg_advisory_lock(5458259,1)");
            try {assertThrows(RuntimeException.class,()->bootstrap.createFreshDemoV7ReviewCandidate("first",password,testGuard));assertEquals(0,accounts());}
            finally {statement.execute("select pg_advisory_unlock(5458259,1)");}
        }
    }
    @Test void independentWriterAfterTableLocksWaitsForCommit() throws Exception {
        try(var workers=Executors.newFixedThreadPool(2)) {
            var locked=new CountDownLatch(1);var release=new CountDownLatch(1);var calls=new java.util.concurrent.atomic.AtomicInteger();
            var creation=workers.submit(()->bootstrap.createFreshDemoV7ReviewCandidate("first",password,client->{
                if(calls.incrementAndGet()==2) {locked.countDown();try {assertTrue(release.await(15,TimeUnit.SECONDS));}catch(InterruptedException e){throw new RuntimeException(e);}}
            }));
            assertTrue(locked.await(15,TimeUnit.SECONDS));
            var writer=workers.submit(()->jdbc.sql("insert into department(name) values ('after-lock')").update());
            try {assertThrows(TimeoutException.class,()->writer.get(300,TimeUnit.MILLISECONDS));}
            finally {release.countDown();}
            assertNotNull(creation.get(15,TimeUnit.SECONDS));assertEquals(1,writer.get(15,TimeUnit.SECONDS));assertEquals(1,accounts());
        }
    }
    @Test void connectionTerminationRollsBack() {
        assertThrows(RuntimeException.class,()->bootstrap.createFreshDemoV7ReviewCandidate("first",password,client->{
            int pid=client.sql("select pg_backend_pid()").query(Integer.class).single();
            JdbcClient.create(data).sql("select pg_terminate_backend(:pid)").param("pid",pid).query(Boolean.class).single();
        }));assertEquals(0,accounts());
    }
    @ParameterizedTest @ValueSource(strings={"academic_term","account","course","course_offering","department","enrollment","grade","grade_audit","instructor","session","student"})
    void eachBusinessTableRejectsExistingRows(String table) {
        // FK dependencies are real rows as required by the unchanged V1-V6 schema.
        switch(table) {
            case "department" -> jdbc.sql("insert into department(name) values ('existing')").update();
            case "academic_term" -> jdbc.sql("insert into academic_term default values").update();
            case "instructor" -> jdbc.sql("insert into instructor default values").update();
            case "account","session" -> {
                Long id=jdbc.sql("insert into account(username_normalized,password_hash,status,role) values ('existing','test-only','ACTIVE','STUDENT') returning id").query(Long.class).single();
                if(table.equals("session"))jdbc.sql("insert into public.session(account_id,created_at,expires_at) values (:id,now(),now()+interval '1 hour')").param("id",id).update();
            }
            case "student" -> seedStudent();
            case "course" -> seedCourse();
            case "course_offering","enrollment","grade","grade_audit" -> {
                seedCourse();jdbc.sql("insert into academic_term default values").update();jdbc.sql("insert into instructor default values").update();
                jdbc.sql("insert into course_offering(course_id,term_id,instructor_id,capacity,enrollment_start,enrollment_end,status) select c.id,t.id,i.id,20,now(),now()+interval '1 day','ACTIVE' from course c cross join academic_term t cross join instructor i").update();
                if(java.util.Set.of("enrollment","grade","grade_audit").contains(table)) {seedStudent();jdbc.sql("insert into enrollment(student_id,course_offering_id) select s.id,o.id from student s cross join course_offering o").update();}
            }
            default -> throw new AssertionError();
        }
        if(java.util.Set.of("grade","grade_audit").contains(table)) {
            jdbc.sql("insert into grade(registration_id,draft_value,status,created_at,updated_at) select id,70,'DRAFT',now(),now() from enrollment").update();
            if(table.equals("grade_audit")) {
                jdbc.sql("insert into account(username_normalized,password_hash,status,role) values ('audit-actor','test-only','ACTIVE','INSTRUCTOR')").update();
                jdbc.sql("insert into grade_audit(grade_id,actor_account_id,action,new_status,new_draft_value,occurred_at) select g.id,a.id,'CREATE','DRAFT',70,now() from grade g cross join account a").update();
            }
        }
        long before=accounts();
        assertEquals(1L,jdbc.sql("select count(*) from public.\""+table+"\"").query(Long.class).single());
        assertThrows(InitialAdminBootstrap.DatabaseNotFresh.class,()->bootstrap.createFreshDemoV7ReviewCandidate("new",password,testGuard));
        assertEquals(before,accounts());
    }
    void seedStudent() {jdbc.sql("insert into student(student_number,first_name,last_name,email,email_normalized,status) values ('test-1','Synthetic','Student','dummy@example.invalid','dummy@example.invalid','ACTIVE')").update();}
    void seedCourse() {
        jdbc.sql("insert into department(name) values ('test')").update();
        jdbc.sql("insert into course(course_code,course_code_normalized,course_name,local_credit,ects_credit,department_id,status) select 'T1','t1','Synthetic',1,1,id,'ACTIVE' from department").update();
    }
}

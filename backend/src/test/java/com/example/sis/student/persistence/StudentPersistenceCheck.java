package com.example.sis.student.persistence;

import static org.junit.jupiter.api.Assertions.*;

import com.example.sis.SisFoundationApplication;
import com.example.sis.student.domain.StudentStatus;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import javax.sql.DataSource;

/** Explicit student-persistence-it only. Real PostgreSQL, never H2 or a mocked database. */
class StudentPersistenceCheck {
    private static final AtomicLong TOKENS = new AtomicLong(System.nanoTime());
    private static ConfigurableApplicationContext context;
    private static StudentPersistenceService service;
    private static JdbcClient jdbc;

    private static ConfigurableApplicationContext start() {
        return com.example.sis.persistence.PostgresTestAccounts.application(SisFoundationApplication.class)
                .web(WebApplicationType.NONE).profiles("postgres").run();
    }

    @BeforeAll
    static void requireFreshDedicatedUtf8PostgresBeforeAnyMigration() throws Exception {
        assertEquals("yes", System.getenv("SIS_STUDENT_PERSISTENCE_DISPOSABLE"));
        String url = System.getenv("SPRING_DATASOURCE_URL");
        assertNotNull(url);
        try (var connection = DriverManager.getConnection(url, System.getenv("SPRING_DATASOURCE_USERNAME"),
                System.getenv("SPRING_DATASOURCE_PASSWORD")); var statement = connection.createStatement()) {
            try (var result = statement.executeQuery("select current_database(), current_setting('server_encoding')")) {
                assertTrue(result.next());
                assertTrue(result.getString(1).startsWith("sis_student_approved_"));
                assertEquals("UTF8", result.getString(2));
            }
            try (var result = statement.executeQuery("""
                    select count(*) from information_schema.tables
                    where table_schema not in ('pg_catalog','information_schema')
                    """)) {
                assertTrue(result.next());
                assertEquals(0L, result.getLong(1), "Use a fresh empty database; never reset an existing one");
            }
        }
        context = start();
        service = context.getBean(StudentPersistenceService.class);
        jdbc = JdbcClient.create(context.getBean(DataSource.class));
        assertEquals("18.7", jdbc.sql("show server_version").query(String.class).single().split(" ")[0]);
        assertEquals("7", context.getBean(Flyway.class).info().current().getVersion().getVersion());
        assertEquals(7, context.getBean(Flyway.class).info().applied().length);
    }

    @AfterAll
    static void closeOnlyOurContext() {
        if (context != null) {
            context.close();
        }
    }

    private static String token() { return Long.toUnsignedString(TOKENS.incrementAndGet()); }

    private static Student create(String number, String email, StudentStatus status) {
        return service.create(number, "Ada", "Örnek", email, status);
    }

    private static long countNumber(String number) {
        return jdbc.sql("select count(*) from public.student where student_number=:number")
                .param("number", number).query(Long.class).single();
    }

    @Test
    void freshV2UsesApprovedIdentityAndStatusStorage() {
        assertEquals("YES|BY DEFAULT|bigint", jdbc.sql("""
                select is_identity || '|' || identity_generation || '|' || data_type
                from information_schema.columns where table_schema='public' and table_name='student' and column_name='id'
                """).query(String.class).single());
        assertEquals(8, jdbc.sql("""
                select character_maximum_length from information_schema.columns
                where table_schema='public' and table_name='student' and column_name='status'
                """).query(Integer.class).single());
        assertEquals(1L, com.example.sis.persistence.PostgresTestAccounts.bootstrapJdbc(System.getenv("SPRING_DATASOURCE_URL")).sql("select count(*) from flyway_schema_history where version='1' and success")
                .query(Long.class).single());
    }

    @Test
    void insertCommitsAndReadsBackThroughANewApplicationContext() {
        String number = "read-" + token();
        var saved = create(" " + number + " ", " Student-" + token() + "@Example.TEST ", StudentStatus.INACTIVE);
        Long id = saved.getId();
        assertNotNull(id);
        try (var restarted = start()) {
            var read = restarted.getBean(StudentPersistenceService.class).find(id).orElseThrow();
            assertNotSame(saved, read);
            assertEquals(id, read.getId());
            assertEquals(number, read.getStudentNumber());
            assertEquals("Ada", read.getFirstName());
            assertEquals("Örnek", read.getLastName());
            assertEquals(saved.getEmail(), read.getEmail());
            assertEquals(saved.getEmailNormalized(), read.getEmailNormalized());
            assertEquals(StudentStatus.INACTIVE, read.getStatus());
            assertEquals(0, restarted.getBean(Flyway.class).migrate().migrationsExecuted);
        }
    }

    @Test
    void trimmedNfcStudentNumbersCollideEvenForAnInactiveExistingStudent() {
        String suffix = token();
        String canonical = "S-é-" + suffix;
        var original = create(canonical, "first-" + token() + "@example.test", StudentStatus.INACTIVE);
        assertSqlFailure("uq_student_student_number", "23505",
                () -> create(" S-e\u0301-" + suffix + " ", "next-" + token() + "@example.test", StudentStatus.ACTIVE));
        assertEquals(1, countNumber(canonical));
        assertEquals(original.getEmail(), service.find(original.getId()).orElseThrow().getEmail());
    }

    @Test
    void studentNumberUniquenessIsCaseSensitive() {
        String suffix = token();
        var first = create("Case-" + suffix, "first-" + token() + "@example.test", StudentStatus.ACTIVE);
        var second = create("case-" + suffix, "second-" + token() + "@example.test", StudentStatus.ACTIVE);
        assertNotEquals(first.getId(), second.getId());
        assertEquals(1, countNumber("Case-" + suffix));
        assertEquals(1, countNumber("case-" + suffix));
    }

    @Test
    void nfcAndCaseEmailVariantsCollideOnNormalizedKey() {
        String suffix = token();
        var first = create("mail-" + token(), " E\u0301leve-" + suffix + "@E\u0301xample.test ", StudentStatus.INACTIVE);
        String rejected = "rejected-" + token();
        assertSqlFailure("uq_student_email_normalized", "23505",
                () -> create(rejected, "ÉLEVE-" + suffix + "@ÉXAMPLE.TEST", StudentStatus.ACTIVE));
        assertEquals(0, countNumber(rejected));
        assertEquals("éleve-" + suffix + "@éxample.test", service.find(first.getId()).orElseThrow().getEmailNormalized());
    }

    @Test
    void statusUpdateCommitsAndChangesNoOtherValues() {
        var first = create("status-" + token(), " Status-" + token() + "@Example.TEST ", StudentStatus.ACTIVE);
        service.updateStatus(first.getId(), StudentStatus.INACTIVE).orElseThrow();
        var changed = service.find(first.getId()).orElseThrow();
        assertEquals(StudentStatus.INACTIVE, changed.getStatus());
        assertEquals(first.getStudentNumber(), changed.getStudentNumber());
        assertEquals(first.getFirstName(), changed.getFirstName());
        assertEquals(first.getLastName(), changed.getLastName());
        assertEquals(first.getEmail(), changed.getEmail());
        assertEquals(first.getEmailNormalized(), changed.getEmailNormalized());
    }

    @Test
    void invalidCompositeUpdateLeavesAllPersistedValuesUnchanged() {
        var first = create("invalid-update-" + token(), "first-" + token() + "@example.test", StudentStatus.ACTIVE);
        assertThrows(IllegalArgumentException.class,
                () -> service.updateDetails(first.getId(), "Changed", "Changed", "invalid", StudentStatus.INACTIVE));
        var read = service.find(first.getId()).orElseThrow();
        assertEquals("Ada", read.getFirstName());
        assertEquals("Örnek", read.getLastName());
        assertEquals(first.getEmailNormalized(), read.getEmailNormalized());
        assertEquals(StudentStatus.ACTIVE, read.getStatus());
        assertThrows(IllegalArgumentException.class, () -> service.updateStatus(first.getId(), null));
        assertEquals(StudentStatus.ACTIVE, service.find(first.getId()).orElseThrow().getStatus());
    }

    @Test
    void duplicateEmailUpdateRollsBackEveryOtherChange() {
        var owner = create("owner-" + token(), " Owner-" + token() + "@Example.TEST ", StudentStatus.INACTIVE);
        var target = create("target-" + token(), "target-" + token() + "@example.test", StudentStatus.ACTIVE);
        assertSqlFailure("uq_student_email_normalized", "23505",
                () -> service.updateDetails(target.getId(), "Changed", "Changed",
                        " " + owner.getEmailNormalized() + " ", StudentStatus.INACTIVE));
        var read = service.find(target.getId()).orElseThrow();
        assertEquals("Ada", read.getFirstName());
        assertEquals("Örnek", read.getLastName());
        assertEquals(target.getEmail(), read.getEmail());
        assertEquals(target.getEmailNormalized(), read.getEmailNormalized());
        assertEquals(StudentStatus.ACTIVE, read.getStatus());
        assertEquals(target.getStudentNumber(), read.getStudentNumber());
    }

    @Test
    void invalidCreateDoesNotWriteARow() {
        String number = "invalid-" + token();
        assertThrows(IllegalArgumentException.class,
                () -> service.create(number, " ", "Name", "a@example.test", StudentStatus.ACTIVE));
        assertThrows(IllegalArgumentException.class,
                () -> service.create(number, "Ada", "Name", "a@example.test", null));
        assertEquals(0, countNumber(number));
    }

    @Test
    void sqlStatusAndNotNullConstraintsAreAuthoritative() {
        assertSqlFailure("ck_student_status", "23514", () -> jdbc.sql("""
                insert into public.student(student_number,first_name,last_name,email,email_normalized,status)
                values (:number,'Ada','Name','direct@example.test','direct@example.test','PENDING')
                """).param("number", "sql-" + token()).update());
        assertSqlFailure("first_name", "23502", () -> jdbc.sql("""
                insert into public.student(student_number,first_name,last_name,email,email_normalized,status)
                values (:number,NULL,'Name','null@example.test','null@example.test','ACTIVE')
                """).param("number", "null-" + token()).update());
    }

    @Test
    void concurrentCanonicalStudentNumbersHaveOneCommittedWinner() throws Exception {
        String suffix = token();
        assertOneWinner("uq_student_student_number",
                () -> create(" Race-é-" + suffix + " ", "a-" + token() + "@example.test", StudentStatus.ACTIVE),
                () -> create("Race-e\u0301-" + suffix, "b-" + token() + "@example.test", StudentStatus.ACTIVE));
        assertEquals(1, countNumber("Race-é-" + suffix));
    }

    @Test
    void concurrentCanonicalEmailKeysHaveOneCommittedWinner() throws Exception {
        String suffix = token();
        assertOneWinner("uq_student_email_normalized",
                () -> create("race1-" + token(), " E\u0301-" + suffix + "@Example.test ", StudentStatus.ACTIVE),
                () -> create("race2-" + token(), "É-" + suffix + "@EXAMPLE.TEST", StudentStatus.ACTIVE));
        assertEquals(1L, jdbc.sql("select count(*) from public.student where email_normalized=:key")
                .param("key", "é-" + suffix + "@example.test").query(Long.class).single());
    }

    private static void assertSqlFailure(String name, String state, Executable operation) {
        verifySqlFailure(assertThrows(DataIntegrityViolationException.class, operation), name, state);
    }

    private static void verifySqlFailure(DataIntegrityViolationException error, String name, String state) {
        var sql = assertInstanceOf(SQLException.class, error.getMostSpecificCause());
        assertEquals(state, sql.getSQLState());
        assertTrue(sql.getMessage().contains(name), "Expected constraint/column " + name);
    }

    private static void assertOneWinner(String constraint, Executable first, Executable second) throws Exception {
        var gate = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var a = workers.submit(() -> attempt(gate, constraint, first));
            var b = workers.submit(() -> attempt(gate, constraint, second));
            gate.countDown();
            assertEquals(1, (a.get(30, TimeUnit.SECONDS) ? 1 : 0) + (b.get(30, TimeUnit.SECONDS) ? 1 : 0));
        }
    }

    private static boolean attempt(CountDownLatch gate, String constraint, Executable operation) throws Exception {
        gate.await();
        try {
            operation.execute();
            return true;
        } catch (DataIntegrityViolationException duplicate) {
            verifySqlFailure(duplicate, constraint, "23505");
            return false;
        } catch (Throwable failure) {
            throw new Exception(failure);
        }
    }
}


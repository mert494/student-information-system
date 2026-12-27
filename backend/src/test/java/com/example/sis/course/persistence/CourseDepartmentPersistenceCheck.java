package com.example.sis.course.persistence;

import static org.junit.jupiter.api.Assertions.*;

import com.example.sis.SisFoundationApplication;
import com.example.sis.course.domain.CourseStatus;
import com.example.sis.department.persistence.DepartmentPersistenceService;
import java.math.BigDecimal;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import javax.sql.DataSource;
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

/** Opt-in real PostgreSQL 18.7 checks; never a mock/H2 substitute. No existing database reset. */
class CourseDepartmentPersistenceCheck {
    private static final AtomicLong TOKENS = new AtomicLong(System.nanoTime());
    private static ConfigurableApplicationContext context;
    private static CoursePersistenceService courses;
    private static DepartmentPersistenceService departments;
    private static JdbcClient jdbc;

    private static ConfigurableApplicationContext start() {
        return com.example.sis.persistence.PostgresTestAccounts.application(SisFoundationApplication.class)
                .web(WebApplicationType.NONE).profiles("postgres").run();
    }

    @BeforeAll
    static void requireFreshDedicatedUtf8PostgresBeforeAnyMigration() throws Exception {
        assertEquals("yes", System.getenv("SIS_COURSE_PERSISTENCE_DISPOSABLE"));
        String url = System.getenv("SPRING_DATASOURCE_URL");
        assertNotNull(url);
        try (var connection = DriverManager.getConnection(url, System.getenv("SPRING_DATASOURCE_USERNAME"),
                System.getenv("SPRING_DATASOURCE_PASSWORD")); var statement = connection.createStatement()) {
            try (var result = statement.executeQuery(
                    "select current_database(), current_setting('server_encoding'), current_setting('server_version')")) {
                assertTrue(result.next());
                assertTrue(result.getString(1).startsWith("sis_course_approved_"));
                assertEquals("UTF8", result.getString(2));
                assertEquals("18.7", result.getString(3).split(" ")[0]);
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
        courses = context.getBean(CoursePersistenceService.class);
        departments = context.getBean(DepartmentPersistenceService.class);
        jdbc = JdbcClient.create(context.getBean(DataSource.class));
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
    private static Long department() { return departments.create("Department " + token()).getId(); }
    private static Course create(String code, Long department, CourseStatus status) {
        return courses.create(code, "Course", new BigDecimal("3.125"), new BigDecimal("6.0001"), department, status);
    }
    private static long countKey(String key) {
        return jdbc.sql("select count(*) from public.course where course_code_normalized=:key")
                .param("key", key).query(Long.class).single();
    }

    @Test
    void freshV3UsesIdentityAndUnconstrainedSeparateNumerics() {
        for (String table : new String[]{"department", "course"}) {
            assertEquals("YES|BY DEFAULT|bigint", jdbc.sql("""
                    select is_identity || '|' || identity_generation || '|' || data_type
                    from information_schema.columns where table_schema='public' and table_name=:table and column_name='id'
                    """).param("table", table).query(String.class).single());
        }
        assertEquals(2L, jdbc.sql("""
                select count(*) from information_schema.columns where table_schema='public' and table_name='course'
                and column_name in ('local_credit','ects_credit') and data_type='numeric'
                and numeric_precision is null and numeric_scale is null
                """).query(Long.class).single());
        assertEquals(2L, com.example.sis.persistence.PostgresTestAccounts.bootstrapJdbc(System.getenv("SPRING_DATASOURCE_URL")).sql("select count(*) from flyway_schema_history where version in ('1','2') and success")
                .query(Long.class).single());
    }

    @Test
    void departmentNamesHaveNoUnapprovedUniquenessPolicy() {
        String name = "Same name " + token();
        var first = departments.create(name);
        var second = departments.create(name);
        assertNotEquals(first.getId(), second.getId());
        assertEquals(name, departments.find(first.getId()).orElseThrow().getName());
        assertEquals(name, departments.find(second.getId()).orElseThrow().getName());
    }

    @Test
    void committedCourseSurvivesNewApplicationContextWithSeparateCredits() {
        Long department = department();
        var first = courses.create(" Read-" + token() + " ", "Name", new BigDecimal("0.0001"),
                new BigDecimal("123456789012345678901234567890.123456"), department, CourseStatus.INACTIVE);
        try (var restarted = start()) {
            var read = restarted.getBean(CoursePersistenceService.class).find(first.getId()).orElseThrow();
            assertNotSame(first, read);
            assertEquals(first.getCourseCode(), read.getCourseCode());
            assertEquals(first.getCourseCodeNormalized(), read.getCourseCodeNormalized());
            assertEquals(0, first.getLocalCredit().compareTo(read.getLocalCredit()));
            assertEquals(0, first.getEctsCredit().compareTo(read.getEctsCredit()));
            assertEquals(department, read.getDepartment().getId());
            assertNotNull(read.getDepartment().getName());
            assertEquals(CourseStatus.INACTIVE, read.getStatus());
            assertEquals(0, restarted.getBean(Flyway.class).migrate().migrationsExecuted);
        }
    }

    @Test
    void trimmedNfcCaseVariantsCollideGloballyIncludingInactiveCourses() {
        String suffix = token();
        var original = create(" CS-é-" + suffix + " ", department(), CourseStatus.INACTIVE);
        assertSqlFailure("uq_course_code_normalized", "23505",
                () -> create("cs-e\u0301-" + suffix, department(), CourseStatus.ACTIVE));
        assertEquals(1, countKey("cs-é-" + suffix));
        assertEquals(CourseStatus.INACTIVE, courses.find(original.getId()).orElseThrow().getStatus());
    }

    @Test
    void missingDepartmentIsRejectedByServiceAndDatabase() {
        String code = "missing-" + token();
        assertThrows(IllegalArgumentException.class, () -> create(code, Long.MAX_VALUE, CourseStatus.ACTIVE));
        assertEquals(0, countKey(code));
        assertSqlFailure("fk_course_department", "23503", () -> sqlInsert(code, Long.MAX_VALUE, "1", "1", "ACTIVE"));
        assertEquals(0, countKey(code));
    }

    @Test
    void databaseRejectsNonpositiveAndNonfiniteCreditsIndependently() {
        Long department = department();
        for (String invalid : new String[]{"0", "-1", "NaN", "Infinity", "-Infinity"}) {
            assertSqlFailure("ck_course_local_credit_positive", "23514",
                    () -> sqlInsert("bad-local-" + token(), department, invalid, "2", "ACTIVE"));
            assertSqlFailure("ck_course_ects_credit_positive", "23514",
                    () -> sqlInsert("bad-ects-" + token(), department, "2", invalid, "ACTIVE"));
        }
    }

    @Test
    void databaseEnforcesStatusAndRequiredValues() {
        Long department = department();
        assertSqlFailure("ck_course_status", "23514",
                () -> sqlInsert("status-" + token(), department, "1", "2", "PENDING"));
        assertSqlFailure("course_name", "23502", () -> jdbc.sql("""
                insert into public.course(course_code,course_code_normalized,course_name,local_credit,ects_credit,department_id,status)
                values (:code,:code,NULL,1,2,:department,'ACTIVE')
                """).param("code", "null-" + token()).param("department", department).update());
    }

    @Test
    void updateCommitsSeparateCreditsAndDepartmentWithoutChangingCode() {
        var first = create("Immutable-" + token(), department(), CourseStatus.ACTIVE);
        Long nextDepartment = department();
        courses.updateDetails(first.getId(), "Changed", new BigDecimal("1.2345"), new BigDecimal("9.8765"),
                nextDepartment, CourseStatus.INACTIVE).orElseThrow();
        var read = courses.find(first.getId()).orElseThrow();
        assertEquals(first.getCourseCode(), read.getCourseCode());
        assertEquals(first.getCourseCodeNormalized(), read.getCourseCodeNormalized());
        assertEquals("Changed", read.getCourseName());
        assertEquals(0, new BigDecimal("1.2345").compareTo(read.getLocalCredit()));
        assertEquals(0, new BigDecimal("9.8765").compareTo(read.getEctsCredit()));
        assertEquals(nextDepartment, read.getDepartment().getId());
        assertEquals(CourseStatus.INACTIVE, read.getStatus());
    }

    @Test
    void invalidCompositeUpdatesLeaveEveryPersistedValueUnchanged() {
        var first = create("atomic-" + token(), department(), CourseStatus.ACTIVE);
        assertThrows(IllegalArgumentException.class, () -> courses.updateDetails(first.getId(), "Changed",
                BigDecimal.ZERO, BigDecimal.TEN, department(), CourseStatus.INACTIVE));
        assertThrows(IllegalArgumentException.class, () -> courses.updateDetails(first.getId(), "Changed",
                BigDecimal.ONE, BigDecimal.TEN, Long.MAX_VALUE, CourseStatus.INACTIVE));
        assertThrows(IllegalArgumentException.class, () -> courses.updateStatus(first.getId(), null));
        var read = courses.find(first.getId()).orElseThrow();
        assertEquals(first.getCourseCode(), read.getCourseCode());
        assertEquals(first.getCourseName(), read.getCourseName());
        assertEquals(0, first.getLocalCredit().compareTo(read.getLocalCredit()));
        assertEquals(0, first.getEctsCredit().compareTo(read.getEctsCredit()));
        assertEquals(first.getDepartment().getId(), read.getDepartment().getId());
        assertEquals(CourseStatus.ACTIVE, read.getStatus());
    }

    @Test
    void inactiveCoursePreservesHistoryAndContinuesReservingItsCode() {
        var first = create("history-" + token(), department(), CourseStatus.ACTIVE);
        courses.updateStatus(first.getId(), CourseStatus.INACTIVE).orElseThrow();
        var read = courses.find(first.getId()).orElseThrow();
        assertEquals(CourseStatus.INACTIVE, read.getStatus());
        assertEquals(first.getCourseName(), read.getCourseName());
        assertEquals(first.getDepartment().getId(), read.getDepartment().getId());
        assertSqlFailure("uq_course_code_normalized", "23505",
                () -> create(first.getCourseCode().toUpperCase(java.util.Locale.ROOT), department(), CourseStatus.ACTIVE));
    }

    @Test
    void referencedDepartmentCannotBeDeletedAndNoCourseIsCascaded() {
        var first = create("fk-" + token(), department(), CourseStatus.ACTIVE);
        // V3 explicitly uses ON DELETE RESTRICT: PostgreSQL restrict_violation, not NO ACTION FK violation.
        assertSqlFailure("fk_course_department", "23001", () -> jdbc.sql("delete from public.department where id=:id")
                .param("id", first.getDepartment().getId()).update());
        assertTrue(departments.find(first.getDepartment().getId()).isPresent());
        assertTrue(courses.find(first.getId()).isPresent());
        assertEquals(first.getDepartment().getId(), courses.find(first.getId()).orElseThrow().getDepartment().getId());
    }

    @Test
    void concurrentNormalizedCodeCreationHasExactlyOneCommittedWinner() throws Exception {
        String suffix = token();
        Long department = department();
        var gate = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var a = workers.submit(() -> attempt(gate, () -> create(" Race-é-" + suffix + " ", department, CourseStatus.ACTIVE)));
            var b = workers.submit(() -> attempt(gate, () -> create("race-e\u0301-" + suffix, department, CourseStatus.ACTIVE)));
            gate.countDown();
            assertEquals(1, (a.get(30, TimeUnit.SECONDS) ? 1 : 0) + (b.get(30, TimeUnit.SECONDS) ? 1 : 0));
        }
        assertEquals(1, countKey("race-é-" + suffix));
    }

    private static void sqlInsert(String code, Long department, String local, String ects, String status) {
        jdbc.sql("""
                insert into public.course(course_code,course_code_normalized,course_name,local_credit,ects_credit,department_id,status)
                values (:code,:code,'Direct SQL',cast(:local as numeric),cast(:ects as numeric),:department,:status)
                """).param("code", code).param("local", local).param("ects", ects)
                .param("department", department).param("status", status).update();
    }

    private static void assertSqlFailure(String name, String state, Executable operation) {
        verifySqlFailure(assertThrows(DataIntegrityViolationException.class, operation), name, state);
    }

    private static void verifySqlFailure(DataIntegrityViolationException error, String name, String state) {
        var sql = assertInstanceOf(SQLException.class, error.getMostSpecificCause());
        assertEquals(state, sql.getSQLState());
        assertTrue(sql.getMessage().contains(name), "Expected constraint/column " + name);
    }

    private static boolean attempt(CountDownLatch gate, Executable operation) throws Exception {
        gate.await();
        try {
            operation.execute();
            return true;
        } catch (DataIntegrityViolationException duplicate) {
            verifySqlFailure(duplicate, "uq_course_code_normalized", "23505");
            return false;
        } catch (Throwable failure) {
            throw new Exception(failure);
        }
    }
}

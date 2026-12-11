package com.example.sis.course.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static com.example.sis.application.FieldUpdate.omitted;
import static com.example.sis.application.FieldUpdate.provided;
import static com.example.sis.persistence.application.PostgresApplicationFixture.assertSqlFailure;
import static com.example.sis.persistence.application.PostgresApplicationFixture.token;

import com.example.sis.course.application.CourseUpdateCommand;
import com.example.sis.course.domain.CourseStatus;
import com.example.sis.department.persistence.DepartmentPersistenceService;
import com.example.sis.persistence.application.PostgresApplicationFixture;
import jakarta.persistence.Persistence;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** #58 actual PostgreSQL service tests. No mocks, test-wide transaction or shared row assumptions. */
class CourseApplicationPersistenceCheck {
    private static PostgresApplicationFixture database;
    private static CoursePersistenceService courses;
    private static DepartmentPersistenceService departments;

    @BeforeAll
    static void startFreshCourseDatabase() throws Exception {
        database = PostgresApplicationFixture.open("SIS_COURSE_APPLICATION_URL", "sis_course_application_");
        courses = database.bean(CoursePersistenceService.class);
        departments = database.bean(DepartmentPersistenceService.class);
    }

    @AfterAll
    static void closeApplicationOnly() {
        if (database != null) {
            database.close();
        }
    }

    private static Long department() {
        return departments.create("SYNTHETIC TEST Department " + token()).getId();
    }

    private static Course create() {
        return courses.create("CS-" + token(), "Synthetic Course", new BigDecimal("3.125"),
                new BigDecimal("6.0001"), department(), CourseStatus.ACTIVE);
    }

    private static CourseUpdateCommand unchanged() {
        return new CourseUpdateCommand(omitted(), omitted(), omitted(), omitted(), omitted(), omitted());
    }

    private record Row(long id, String code, String key, String name, BigDecimal local,
                       BigDecimal ects, long department, String status) { }

    private static Row row(Long id) {
        return database.jdbc().sql("""
                select id,course_code,course_code_normalized,course_name,local_credit,ects_credit,department_id,status
                from public.course where id=:id
                """).param("id", id).query((rs, index) -> new Row(rs.getLong("id"), rs.getString("course_code"),
                        rs.getString("course_code_normalized"), rs.getString("course_name"),
                        rs.getBigDecimal("local_credit"), rs.getBigDecimal("ects_credit"),
                        rs.getLong("department_id"), rs.getString("status"))).single();
    }

    @Test
    void freshDatabaseMigratesV1ThroughV4AndValidatesJpaMappings() {
        database.assertV1ThroughV4();
        assertEquals(2L, database.jdbc().sql("""
                select count(*) from information_schema.columns where table_schema='public' and table_name='course'
                and column_name in ('local_credit','ects_credit') and numeric_precision is null and numeric_scale is null
                """).query(Long.class).single());
    }

    @Test
    void committedCoursesListAndReadWithLoadedCorrectDepartmentAndCanonicalCodes() {
        Long departmentId = department();
        String departmentName = departments.find(departmentId).orElseThrow().getName();
        String suffix = token();
        var first = courses.create(" CS-e\u0301-" + suffix + " ", "First Synthetic", new BigDecimal("3.125"),
                new BigDecimal("6.0001"), departmentId, CourseStatus.ACTIVE);
        var second = courses.create("CS-second-" + suffix, "Second Synthetic", BigDecimal.ONE,
                BigDecimal.TEN, departmentId, CourseStatus.INACTIVE);
        assertNotNull(first.getId());
        assertNotNull(second.getId());
        assertTrue(first.getId() > 0 && second.getId() > 0);
        assertNotEquals(first.getId(), second.getId());
        Set<Long> ids = Set.of(first.getId(), second.getId());
        var listed = courses.list().stream().filter(course -> ids.contains(course.getId())).toList();
        assertEquals(ids, listed.stream().map(Course::getId).collect(java.util.stream.Collectors.toSet()));
        // These calls happen after the read-only service transaction ended.
        for (var course : listed) {
            assertTrue(Persistence.getPersistenceUtil().isLoaded(course, "department"));
            assertEquals(departmentId, course.getDepartment().getId());
            assertEquals(departmentName, course.getDepartment().getName());
        }
        var read = courses.find(first.getId()).orElseThrow();
        assertNotSame(first, read);
        assertEquals("CS-é-" + suffix, read.getCourseCode());
        assertEquals("cs-é-" + suffix, read.getCourseCodeNormalized());
        assertTrue(Persistence.getPersistenceUtil().isLoaded(read, "department"));
        assertEquals(departmentName, read.getDepartment().getName());
        assertEquals(read.getCourseCodeNormalized(), row(first.getId()).key());
        assertTrue(departments.list().stream().anyMatch(value -> value.getId().equals(departmentId)));
    }

    @Test
    void changingOnlyNameCommitsAndPreservesAllOmittedFields() {
        var first = create();
        Row before = row(first.getId());
        courses.updatePartial(first.getId(), new CourseUpdateCommand(omitted(), provided("Changed"),
                omitted(), omitted(), omitted(), omitted())).orElseThrow();
        assertEquals(new Row(before.id(), before.code(), before.key(), "Changed",
                before.local(), before.ects(), before.department(), before.status()), row(first.getId()));
        assertEquals("Changed", courses.find(first.getId()).orElseThrow().getCourseName());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void localAndEctsUpdatesAreIndependentAndPreserveExactPositiveDecimals(boolean local) {
        var first = create();
        Row before = row(first.getId());
        var value = new BigDecimal("0.000000123456789");
        courses.updatePartial(first.getId(), new CourseUpdateCommand(omitted(), omitted(),
                local ? provided(value) : omitted(), local ? omitted() : provided(value),
                omitted(), omitted())).orElseThrow();
        Row after = row(first.getId());
        assertEquals(0, value.compareTo(local ? after.local() : after.ects()));
        assertEquals(local ? before.ects() : before.local(), local ? after.ects() : after.local());
        assertEquals(before.code(), after.code());
        assertEquals(before.key(), after.key());
        assertEquals(before.name(), after.name());
        assertEquals(before.department(), after.department());
        assertEquals(before.status(), after.status());
    }

    @Test
    void selectedDepartmentNameAndStatusChangesCommitWithoutChangingCodeOrCredits() {
        var first = create();
        Row before = row(first.getId());
        Long nextDepartment = department();
        courses.updatePartial(first.getId(), new CourseUpdateCommand(omitted(), provided("Changed"), omitted(), omitted(),
                provided(nextDepartment), provided(CourseStatus.INACTIVE))).orElseThrow();
        assertEquals(new Row(before.id(), before.code(), before.key(), "Changed", before.local(),
                before.ects(), nextDepartment, "INACTIVE"), row(first.getId()));
        var read = courses.find(first.getId()).orElseThrow();
        assertEquals(nextDepartment, read.getDepartment().getId());
        assertEquals(departments.find(nextDepartment).orElseThrow().getName(), read.getDepartment().getName());
    }

    @ParameterizedTest
    @ValueSource(strings = {"name", "local", "ects", "department", "status"})
    void explicitNullRequiredValueRejectsTheWholePersistedUpdate(String field) {
        var first = create();
        Row before = row(first.getId());
        var command = new CourseUpdateCommand(omitted(), provided(field.equals("name") ? null : "Changed"),
                provided(field.equals("local") ? null : BigDecimal.ONE),
                provided(field.equals("ects") ? null : BigDecimal.TEN),
                field.equals("department") ? provided(null) : omitted(),
                provided(field.equals("status") ? null : CourseStatus.INACTIVE));
        assertThrows(IllegalArgumentException.class, () -> courses.updatePartial(first.getId(), command));
        assertEquals(before, row(first.getId()));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void newOrAlreadyExistingCourseCodeWritesRejectOtherChangesBeforeAnyMutation(boolean duplicate) {
        var first = create();
        var owner = create();
        Row before = row(first.getId()), ownerBefore = row(owner.getId());
        String attempted = duplicate ? owner.getCourseCode().toUpperCase(Locale.ROOT) : "NEW-" + token();
        assertThrows(IllegalArgumentException.class, () -> courses.updatePartial(first.getId(),
                new CourseUpdateCommand(provided(attempted), provided("Changed"),
                        provided(BigDecimal.ONE), provided(BigDecimal.TEN), omitted(), provided(CourseStatus.INACTIVE))));
        assertEquals(before, row(first.getId()));
        assertEquals(ownerBefore, row(owner.getId()));
    }

    @ParameterizedTest(name = "local={0}, value={1}")
    @MethodSource("nonpositiveCredits")
    void nonpositiveCreditRejectsAllOtherSubmittedChanges(boolean local, String invalid) {
        var first = create();
        Row before = row(first.getId());
        var value = new BigDecimal(invalid);
        var command = new CourseUpdateCommand(omitted(), provided("Changed"),
                local ? provided(value) : provided(BigDecimal.ONE),
                local ? provided(BigDecimal.TEN) : provided(value), omitted(), provided(CourseStatus.INACTIVE));
        assertThrows(IllegalArgumentException.class, () -> courses.updatePartial(first.getId(), command));
        assertEquals(before, row(first.getId()));
    }

    static Stream<Arguments> nonpositiveCredits() {
        return Stream.of(Arguments.of(true, "0"), Arguments.of(true, "-0.01"),
                Arguments.of(false, "0"), Arguments.of(false, "-1"));
    }

    @Test
    void unknownDepartmentRejectsOtherValidChangesWithoutPartialWrites() {
        var first = create();
        Row before = row(first.getId());
        assertTrue(departments.find(Long.MAX_VALUE).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> courses.updatePartial(first.getId(),
                new CourseUpdateCommand(omitted(), provided("Changed"), provided(BigDecimal.ONE),
                        provided(BigDecimal.TEN), provided(Long.MAX_VALUE), provided(CourseStatus.INACTIVE))));
        assertEquals(before, row(first.getId()));
        assertTrue(departments.find(Long.MAX_VALUE).isEmpty());
    }

    @Test
    void realUniqueConflictRollsBackAnEarlierPartialUpdateInTheSameTransaction() {
        var owner = create();
        var target = create();
        Row ownerBefore = row(owner.getId()), targetBefore = row(target.getId());
        var transaction = new TransactionTemplate(database.bean(PlatformTransactionManager.class));
        // Course Code cannot be patched. A real duplicate CREATE inside the same
        // transaction proves updatePartial joins it and its flushed changes roll back.
        assertSqlFailure("uq_course_code_normalized", "23505", () -> transaction.executeWithoutResult(status -> {
            courses.updatePartial(target.getId(), new CourseUpdateCommand(omitted(), provided("Changed"),
                    provided(BigDecimal.ONE), provided(BigDecimal.TEN), omitted(), provided(CourseStatus.INACTIVE))).orElseThrow();
            courses.create(owner.getCourseCode().toUpperCase(Locale.ROOT), "Conflicting Synthetic",
                    BigDecimal.ONE, BigDecimal.TEN, ownerBefore.department(), CourseStatus.ACTIVE);
        }));
        assertEquals(targetBefore, row(target.getId()));
        assertEquals(ownerBefore, row(owner.getId()));
        assertEquals(targetBefore.name(), courses.find(target.getId()).orElseThrow().getCourseName());
    }

    @Test
    void inactiveCourseRemainsInUnfilteredListAndIdReadbackWithoutDeletion() {
        var first = create();
        Row before = row(first.getId());
        courses.updatePartial(first.getId(), new CourseUpdateCommand(omitted(), omitted(), omitted(), omitted(),
                omitted(), provided(CourseStatus.INACTIVE))).orElseThrow();
        assertEquals(new Row(before.id(), before.code(), before.key(), before.name(),
                before.local(), before.ects(), before.department(), "INACTIVE"), row(first.getId()));
        assertEquals(CourseStatus.INACTIVE, courses.find(first.getId()).orElseThrow().getStatus());
        assertTrue(courses.list().stream().anyMatch(course -> course.getId().equals(first.getId())
                && course.getStatus() == CourseStatus.INACTIVE));
    }

    @Test
    void anEntirelyOmittedCommandPreservesAllPersistedFields() {
        var first = create();
        Row before = row(first.getId());
        assertEquals(first.getId(), courses.updatePartial(first.getId(), unchanged()).orElseThrow().getId());
        assertEquals(before, row(first.getId()));
    }

    @Test
    void unknownCourseReturnsEmptyWithoutCreatingCourseOrDepartment() {
        assertTrue(courses.find(Long.MAX_VALUE).isEmpty());
        assertTrue(courses.updatePartial(Long.MAX_VALUE, new CourseUpdateCommand(omitted(), provided("Changed"),
                omitted(), omitted(), provided(Long.MAX_VALUE), omitted())).isEmpty());
        assertEquals(0L, database.jdbc().sql("select count(*) from public.course where id=:id")
                .param("id", Long.MAX_VALUE).query(Long.class).single());
        assertTrue(departments.find(Long.MAX_VALUE).isEmpty());
    }
}

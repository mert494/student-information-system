package com.example.sis.course.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static com.example.sis.application.FieldUpdate.omitted;
import static com.example.sis.application.FieldUpdate.provided;

import com.example.sis.course.application.CourseUpdateCommand;
import com.example.sis.course.domain.CourseStatus;
import com.example.sis.department.persistence.Department;
import com.example.sis.department.persistence.DepartmentRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;

/** Unit orchestration only. Department fixtures are explicitly synthetic, not a production catalog. */
class CoursePartialUpdateTest {
    private final CourseRepository courses = mock(CourseRepository.class);
    private final DepartmentRepository departments = mock(DepartmentRepository.class);
    private final CoursePersistenceService service = new CoursePersistenceService(courses, departments);

    private static Department syntheticDepartment(long id) {
        var department = mock(Department.class);
        when(department.getId()).thenReturn(id);
        when(department.getName()).thenReturn("SYNTHETIC TEST Department " + id);
        return department;
    }

    private static Course original() {
        return Course.create(" CS-e\u0301 ", "Original", new BigDecimal("3.125"),
                new BigDecimal("6.0001"), syntheticDepartment(1), CourseStatus.ACTIVE);
    }

    private void target(Course course) {
        when(courses.findById(1L)).thenReturn(Optional.of(course));
    }

    private void allowSave() {
        when(courses.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    }

    private static CourseUpdateCommand unchanged() {
        return new CourseUpdateCommand(omitted(), omitted(), omitted(), omitted(), omitted(), omitted());
    }

    private static void assertOriginal(Course course) {
        assertEquals("CS-é", course.getCourseCode());
        assertEquals("cs-é", course.getCourseCodeNormalized());
        assertEquals("Original", course.getCourseName());
        assertEquals(new BigDecimal("3.125"), course.getLocalCredit());
        assertEquals(new BigDecimal("6.0001"), course.getEctsCredit());
        assertEquals(1L, course.getDepartment().getId());
        assertEquals(CourseStatus.ACTIVE, course.getStatus());
    }

    @Test
    void listIncludesInactiveCoursesAndTheirDepartmentReferences() {
        var active = original();
        var inactive = Course.create("CS2", "Inactive", BigDecimal.ONE, BigDecimal.TEN,
                syntheticDepartment(2), CourseStatus.INACTIVE);
        when(courses.findAll()).thenReturn(List.of(active, inactive));
        var listed = service.list();
        assertEquals(List.of(active, inactive), listed);
        assertEquals("SYNTHETIC TEST Department 2", listed.get(1).getDepartment().getName());
        assertThrows(UnsupportedOperationException.class, listed::clear);
        verify(courses).findAll();
        verifyNoMoreInteractions(courses);
        verifyNoInteractions(departments);
    }

    @Test
    void emptyPersistedListDoesNotCreateSyntheticProductionRows() {
        when(courses.findAll()).thenReturn(List.of());
        assertTrue(service.list().isEmpty());
        verify(courses).findAll();
        verifyNoMoreInteractions(courses);
        verifyNoInteractions(departments);
    }

    @Test
    void partialNameUpdateKeepsCodeCreditsDepartmentAndStatus() {
        var course = original();
        target(course); allowSave();
        service.updatePartial(1L, new CourseUpdateCommand(omitted(), provided("Changed"),
                omitted(), omitted(), omitted(), omitted())).orElseThrow();
        assertEquals("Changed", course.getCourseName());
        assertEquals("CS-é", course.getCourseCode());
        assertEquals("cs-é", course.getCourseCodeNormalized());
        assertEquals(new BigDecimal("3.125"), course.getLocalCredit());
        assertEquals(new BigDecimal("6.0001"), course.getEctsCredit());
        assertEquals(1L, course.getDepartment().getId());
        assertEquals(CourseStatus.ACTIVE, course.getStatus());
        verifyNoInteractions(departments);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void localAndEctsCanBeUpdatedIndependentlyWithoutRounding(boolean local) {
        var course = original();
        target(course); allowSave();
        var value = new BigDecimal("0.000000123456789");
        service.updatePartial(1L, new CourseUpdateCommand(omitted(), omitted(),
                local ? provided(value) : omitted(), local ? omitted() : provided(value), omitted(), omitted()));
        assertEquals(local ? value : new BigDecimal("3.125"), course.getLocalCredit());
        assertEquals(local ? new BigDecimal("6.0001") : value, course.getEctsCredit());
        verifyNoInteractions(departments);
    }

    @Test
    void validCompositeUpdateResolvesExistingDepartmentThenUpdatesAllAllowedValues() {
        var course = original();
        var department = syntheticDepartment(2);
        target(course); allowSave();
        when(departments.findById(2L)).thenReturn(Optional.of(department));
        service.updatePartial(1L, new CourseUpdateCommand(omitted(), provided("Changed"),
                provided(BigDecimal.TEN), provided(BigDecimal.ONE), provided(2L), provided(CourseStatus.INACTIVE)));
        assertEquals("CS-é", course.getCourseCode());
        assertEquals("cs-é", course.getCourseCodeNormalized());
        assertEquals("Changed", course.getCourseName());
        assertEquals(BigDecimal.TEN, course.getLocalCredit());
        assertEquals(BigDecimal.ONE, course.getEctsCredit());
        assertSame(department, course.getDepartment());
        assertEquals(CourseStatus.INACTIVE, course.getStatus());
        verify(departments).findById(2L);
        verifyNoMoreInteractions(departments);
    }

    @Test
    void omittedCommandDoesNotWriteOrResolveADepartment() {
        var course = original();
        target(course);
        assertSame(course, service.updatePartial(1L, unchanged()).orElseThrow());
        assertOriginal(course);
        verify(courses).findById(1L);
        verifyNoMoreInteractions(courses);
        verifyNoInteractions(departments);
    }

    @Test
    void unknownCourseHasExplicitEmptyOutcomeWithoutDepartmentLookupOrSave() {
        when(courses.findById(99L)).thenReturn(Optional.empty());
        assertTrue(service.updatePartial(99L, new CourseUpdateCommand(omitted(), provided("Changed"),
                omitted(), omitted(), provided(42L), omitted())).isEmpty());
        verify(courses).findById(99L);
        verifyNoMoreInteractions(courses);
        verifyNoInteractions(departments);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCommands")
    void requiredNullBlankAndNonpositiveValuesRejectEveryChange(String label, CourseUpdateCommand command) {
        var course = original();
        target(course);
        assertThrows(IllegalArgumentException.class, () -> service.updatePartial(1L, command));
        assertOriginal(course);
        verify(courses, never()).saveAndFlush(any());
    }

    static Stream<Arguments> invalidCommands() {
        return Stream.of(
            Arguments.of("null name", new CourseUpdateCommand(omitted(), provided(null), provided(BigDecimal.ONE), provided(BigDecimal.TEN), omitted(), provided(CourseStatus.INACTIVE))),
            Arguments.of("null local", new CourseUpdateCommand(omitted(), provided("Changed"), provided(null), provided(BigDecimal.TEN), omitted(), provided(CourseStatus.INACTIVE))),
            Arguments.of("null ects", new CourseUpdateCommand(omitted(), provided("Changed"), provided(BigDecimal.ONE), provided(null), omitted(), provided(CourseStatus.INACTIVE))),
            Arguments.of("null department", new CourseUpdateCommand(omitted(), provided("Changed"), provided(BigDecimal.ONE), provided(BigDecimal.TEN), provided(null), provided(CourseStatus.INACTIVE))),
            Arguments.of("null status", new CourseUpdateCommand(omitted(), provided("Changed"), provided(BigDecimal.ONE), provided(BigDecimal.TEN), omitted(), provided(null))),
            Arguments.of("blank name", new CourseUpdateCommand(omitted(), provided(" \t"), omitted(), omitted(), omitted(), provided(CourseStatus.INACTIVE))),
            Arguments.of("zero local", new CourseUpdateCommand(omitted(), provided("Changed"), provided(BigDecimal.ZERO), omitted(), omitted(), provided(CourseStatus.INACTIVE))),
            Arguments.of("negative local", new CourseUpdateCommand(omitted(), provided("Changed"), provided(new BigDecimal("-1")), omitted(), omitted(), provided(CourseStatus.INACTIVE))),
            Arguments.of("zero ects", new CourseUpdateCommand(omitted(), provided("Changed"), omitted(), provided(BigDecimal.ZERO), omitted(), provided(CourseStatus.INACTIVE))),
            Arguments.of("negative ects", new CourseUpdateCommand(omitted(), provided("Changed"), omitted(), provided(new BigDecimal("-0.01")), omitted(), provided(CourseStatus.INACTIVE)))
        );
    }

    @Test
    void unknownDepartmentRejectsOtherValidChangesWithoutMutationOrProvisioning() {
        var course = original();
        target(course);
        when(departments.findById(99L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.updatePartial(1L,
                new CourseUpdateCommand(omitted(), provided("Changed"), provided(BigDecimal.ONE),
                        provided(BigDecimal.TEN), provided(99L), provided(CourseStatus.INACTIVE))));
        assertOriginal(course);
        verify(courses, never()).saveAndFlush(any());
        verify(departments).findById(99L);
        verifyNoMoreInteractions(departments);
    }

    @Test
    void invalidCreditWithValidNewDepartmentStillRejectsAllChanges() {
        var course = original();
        var department = syntheticDepartment(2);
        target(course);
        when(departments.findById(2L)).thenReturn(Optional.of(department));
        assertThrows(IllegalArgumentException.class, () -> service.updatePartial(1L,
                new CourseUpdateCommand(omitted(), provided("Changed"), provided(BigDecimal.ZERO),
                        provided(BigDecimal.ONE), provided(2L), provided(CourseStatus.INACTIVE))));
        assertOriginal(course);
        verify(courses, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"CS-é", "NEW"})
    void anyImmutableCodeWriteAttemptIsRejectedBeforeRepositoryAccess(String code) {
        assertThrows(IllegalArgumentException.class, () -> service.updatePartial(1L,
                new CourseUpdateCommand(provided(code), provided("Changed"), omitted(), omitted(), omitted(), omitted())));
        verifyNoInteractions(courses, departments);
    }

    @Test
    void deactivationAndReactivationPreserveAllCourseData() {
        var course = original();
        target(course); allowSave();
        for (var status : new CourseStatus[]{CourseStatus.INACTIVE, CourseStatus.ACTIVE}) {
            service.updatePartial(1L, new CourseUpdateCommand(omitted(), omitted(), omitted(), omitted(), omitted(), provided(status)));
            assertEquals(status, course.getStatus());
            assertEquals("CS-é", course.getCourseCode());
            assertEquals("Original", course.getCourseName());
            assertEquals(1L, course.getDepartment().getId());
        }
        verify(courses, never()).delete(any());
        verifyNoInteractions(departments);
    }

    @Test
    void databaseConstraintFailurePropagatesForRealTransactionRollback() {
        var course = original();
        target(course);
        var error = new DataIntegrityViolationException("synthetic foreign-key race");
        when(courses.saveAndFlush(any())).thenThrow(error);
        assertSame(error, assertThrows(DataIntegrityViolationException.class, () -> service.updatePartial(1L,
                new CourseUpdateCommand(omitted(), provided("Changed"), omitted(), omitted(), omitted(), omitted()))));
        // No mock rollback claim; real PostgreSQL execution remains a separate gate.
    }

    @Test
    void missingCommandPresenceOrIdRejectsBeforeRepositoryAccess() {
        assertThrows(NullPointerException.class, () -> service.updatePartial(null, unchanged()));
        assertThrows(NullPointerException.class, () -> service.updatePartial(1L, null));
        assertThrows(NullPointerException.class, () -> new CourseUpdateCommand(omitted(), null, omitted(), omitted(), omitted(), omitted()));
        verifyNoInteractions(courses, departments);
    }
}

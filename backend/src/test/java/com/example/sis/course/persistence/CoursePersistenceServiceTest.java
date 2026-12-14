package com.example.sis.course.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.example.sis.course.domain.CourseStatus;
import com.example.sis.department.persistence.Department;
import com.example.sis.department.persistence.DepartmentRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Mocked orchestration tests, not PostgreSQL persistence evidence. */
class CoursePersistenceServiceTest {
    private final CourseRepository courses = mock(CourseRepository.class);
    private final DepartmentRepository departments = mock(DepartmentRepository.class);
    private final CoursePersistenceService service = new CoursePersistenceService(courses, departments);

    private Course existing() {
        return Course.create("CS1", "Original", BigDecimal.ONE, BigDecimal.TEN,
                CourseTest.reference(1), CourseStatus.ACTIVE);
    }

    @Test
    void createResolvesExistingDepartmentAndNormalizesBeforeFlushedSave() {
        var department = CourseTest.reference(1);
        when(departments.findById(1L)).thenReturn(Optional.of(department));
        when(courses.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        var course = service.create(" E\u0301CS ", "Name", BigDecimal.ONE, BigDecimal.TEN, 1L, CourseStatus.ACTIVE);
        assertEquals("écs", course.getCourseCodeNormalized());
        assertSame(department, course.getDepartment());
        verify(courses).saveAndFlush(course);
        verifyNoMoreInteractions(courses);
    }

    @Test
    void missingDepartmentRejectsCreateWithoutSavingOrCreatingADepartment() {
        when(departments.findById(9L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> service.create("CS", "Name", BigDecimal.ONE, BigDecimal.TEN, 9L, CourseStatus.ACTIVE));
        verify(courses, never()).saveAndFlush(any());
        verify(departments, never()).save(any());
    }

    @Test
    void invalidCreditRejectsCreateBeforeAnyCourseWrite() {
        var department = CourseTest.reference(1);
        when(departments.findById(1L)).thenReturn(Optional.of(department));
        assertThrows(IllegalArgumentException.class,
                () -> service.create("CS", "Name", BigDecimal.ZERO, BigDecimal.TEN, 1L, CourseStatus.ACTIVE));
        verify(courses, never()).saveAndFlush(any());
    }

    @Test
    void readAndUnknownReadHaveNoHttpPolicy() {
        var course = existing();
        when(courses.findById(1L)).thenReturn(Optional.of(course));
        when(courses.findById(9L)).thenReturn(Optional.empty());
        assertSame(course, service.find(1L).orElseThrow());
        assertTrue(service.find(9L).isEmpty());
    }

    @Test
    void unknownUpdateReturnsEmptyAndDoesNotTouchDepartments() {
        when(courses.findById(9L)).thenReturn(Optional.empty());
        assertTrue(service.updateDetails(9L, "Name", BigDecimal.ONE, BigDecimal.TEN, 1L, CourseStatus.ACTIVE).isEmpty());
        assertTrue(service.updateStatus(9L, CourseStatus.INACTIVE).isEmpty());
        verifyNoInteractions(departments);
        verify(courses, never()).saveAndFlush(any());
    }

    @Test
    void invalidDepartmentUpdateLeavesAllExistingFieldsUnchanged() {
        var course = existing();
        when(courses.findById(1L)).thenReturn(Optional.of(course));
        when(departments.findById(9L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> service.updateDetails(1L, "Changed", BigDecimal.TEN, BigDecimal.ONE, 9L, CourseStatus.INACTIVE));
        assertEquals("Original", course.getCourseName());
        assertEquals(CourseStatus.ACTIVE, course.getStatus());
        assertEquals(1L, course.getDepartment().getId());
        verify(courses, never()).saveAndFlush(any());
    }

    @Test
    void invalidFieldsWithAnExistingNewDepartmentStillRejectAtomically() {
        var course = existing();
        when(courses.findById(1L)).thenReturn(Optional.of(course));
        var department = CourseTest.reference(2);
        when(departments.findById(2L)).thenReturn(Optional.of(department));
        assertThrows(IllegalArgumentException.class,
                () -> service.updateDetails(1L, "Changed", BigDecimal.ONE, BigDecimal.ZERO, 2L, CourseStatus.INACTIVE));
        assertEquals("Original", course.getCourseName());
        assertEquals(1L, course.getDepartment().getId());
        verify(courses, never()).saveAndFlush(any());
    }

    @Test
    void validUpdateCanChangeDepartmentAndCreditsButNotCourseCode() {
        var course = existing();
        when(courses.findById(1L)).thenReturn(Optional.of(course));
        var department = CourseTest.reference(2);
        when(departments.findById(2L)).thenReturn(Optional.of(department));
        when(courses.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        var changed = service.updateDetails(1L, "Changed", BigDecimal.TEN, BigDecimal.ONE, 2L, CourseStatus.INACTIVE).orElseThrow();
        assertEquals("CS1", changed.getCourseCode());
        assertEquals("cs1", changed.getCourseCodeNormalized());
        assertEquals(2L, changed.getDepartment().getId());
        assertEquals(BigDecimal.TEN, changed.getLocalCredit());
        assertEquals(BigDecimal.ONE, changed.getEctsCredit());
    }

    @Test
    void statusUpdateFlushesWithoutDeletingOrTouchingDepartmentRepository() {
        var course = existing();
        when(courses.findById(1L)).thenReturn(Optional.of(course));
        when(courses.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        assertEquals(CourseStatus.INACTIVE, service.updateStatus(1L, CourseStatus.INACTIVE).orElseThrow().getStatus());
        assertEquals("Original", course.getCourseName());
        verifyNoInteractions(departments);
        verify(courses, never()).delete(any());
    }

    @Test
    void databaseUniqueFailurePropagatesForTransactionRollback() {
        var department = CourseTest.reference(1);
        when(departments.findById(1L)).thenReturn(Optional.of(department));
        var failure = new DataIntegrityViolationException("synthetic duplicate");
        when(courses.saveAndFlush(any())).thenThrow(failure);
        assertSame(failure, assertThrows(DataIntegrityViolationException.class,
                () -> service.create("CS", "Name", BigDecimal.ONE, BigDecimal.TEN, 1L, CourseStatus.INACTIVE)));
    }

    @Test
    void nullIdentifiersAreRejectedBeforeRepositoryAccess() {
        assertThrows(NullPointerException.class, () -> service.find(null));
        assertThrows(NullPointerException.class, () -> service.updateStatus(null, CourseStatus.INACTIVE));
        assertThrows(NullPointerException.class,
                () -> service.updateDetails(null, "Name", BigDecimal.ONE, BigDecimal.TEN, 1L, CourseStatus.ACTIVE));
        assertThrows(NullPointerException.class,
                () -> service.create("CS", "Name", BigDecimal.ONE, BigDecimal.TEN, null, CourseStatus.ACTIVE));
        verifyNoInteractions(courses, departments);
    }
}

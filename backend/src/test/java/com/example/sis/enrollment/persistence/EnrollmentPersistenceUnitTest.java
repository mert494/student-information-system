package com.example.sis.enrollment.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.sis.course.persistence.Course;
import com.example.sis.course.domain.CourseStatus;
import com.example.sis.enrollment.domain.*;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.mockito.ArgumentCaptor;

/** Unit checks only: no claim about PostgreSQL locks, mappings, rollback or race safety. */
class EnrollmentPersistenceUnitTest {
    private final Instant start = Instant.parse("2026-12-10T00:00:00Z");
    private Course course() {
        var course = mock(Course.class);
        when(course.getId()).thenReturn(1L); when(course.getStatus()).thenReturn(CourseStatus.ACTIVE);
        return course;
    }
    private AcademicTerm term() {
        var term = mock(AcademicTerm.class); when(term.getId()).thenReturn(2L); return term;
    }
    private Instructor instructor() {
        var instructor = mock(Instructor.class); when(instructor.getId()).thenReturn(3L); return instructor;
    }
    @Test
    void validDefinitionKeepsReferencesInstantsAndStatusWithoutInventingCatalogFields() {
        var course=course(); var term=term(); var instructor=instructor();
        var row=CourseOffering.create(course,term,instructor,
                new CourseOfferingConfiguration(3,start,start.plusSeconds(3600)),CourseOfferingStatus.ACTIVE);
        assertNull(row.getId()); assertSame(course,row.getCourse()); assertSame(term,row.getTerm());
        assertSame(instructor,row.getInstructor()); assertEquals(3,row.getCapacity());
        assertEquals(start,row.getEnrollmentStart()); assertEquals(start.plusSeconds(3600),row.getEnrollmentEnd());
        assertEquals(CourseOfferingStatus.ACTIVE,row.getStatus());
    }
    @ParameterizedTest
    @ValueSource(ints={0,-1})
    void rejectsNonpositiveCapacity(int capacity) {
        assertThrows(IllegalArgumentException.class,()->CourseOffering.create(course(),term(),instructor(),
                new CourseOfferingConfiguration(capacity,start,start.plusSeconds(10)),CourseOfferingStatus.ACTIVE));
    }
    @Test
    void rejectsInactiveCourseAndInvalidWindow() {
        var inactive=course(); when(inactive.getStatus()).thenReturn(CourseStatus.INACTIVE);
        assertThrows(IllegalArgumentException.class,()->CourseOffering.create(inactive,term(),instructor(),
                new CourseOfferingConfiguration(1,start,start.plusSeconds(10)),CourseOfferingStatus.ACTIVE));
        assertThrows(IllegalArgumentException.class,()->CourseOffering.create(course(),term(),instructor(),
                new CourseOfferingConfiguration(1,start,start),CourseOfferingStatus.ACTIVE));
        assertThrows(IllegalArgumentException.class,()->CourseOffering.create(course(),term(),instructor(),
                new CourseOfferingConfiguration(1,null,start),CourseOfferingStatus.ACTIVE));
    }
    @Test
    void unsavedOrMissingReferencesAndStatusCannotBecomeAnOffering() {
        assertThrows(NullPointerException.class,()->CourseOffering.create(course(),null,instructor(),null,CourseOfferingStatus.ACTIVE));
        assertThrows(NullPointerException.class,()->CourseOffering.create(course(),term(),instructor(),null,null));
        assertThrows(IllegalArgumentException.class,()->CourseOffering.create(course(),new AcademicTerm(),instructor(),
                new CourseOfferingConfiguration(1,start,start.plusSeconds(10)),CourseOfferingStatus.ACTIVE));
    }
    @Test
    void ownQueriesAlwaysCarryResolvedOwnerAndReturnNoOtherStudentData() {
        var repository=mock(EnrollmentRepository.class);
        var record=mock(Enrollment.class); var offering=mock(CourseOffering.class);
        when(record.getId()).thenReturn(5L); when(record.getOffering()).thenReturn(offering); when(offering.getId()).thenReturn(7L);
        when(repository.findByIdAndStudent_Id(5L,2L)).thenReturn(Optional.of(record));
        when(repository.findByIdAndStudent_Id(5L,9L)).thenReturn(Optional.empty());
        when(repository.findAllByStudent_Id(2L)).thenReturn(List.of(record));
        var service=new EnrollmentRecordService(repository);
        assertEquals(new EnrollmentRecordService.Registration(5L,7L),service.findOwn(2L,5L).orElseThrow());
        assertTrue(service.findOwn(9L,5L).isEmpty()); assertEquals(1,service.listOwn(2L).size());
        assertThrows(NullPointerException.class,()->service.listOwn(null));
        verify(record,never()).getStudent();
    }
    @Test
    void ownTransactionUsesReadCommittedAndWaitsForCommitBeforeReturning() {
        var manager=mock(PlatformTransactionManager.class); var status=mock(TransactionStatus.class);
        when(manager.getTransaction(any())).thenReturn(status);
        var tx=EnrollmentTransactions.write(manager);
        String value=tx.execute(ignored->"written");
        assertEquals("written",value);
        var definition=ArgumentCaptor.forClass(TransactionDefinition.class);
        verify(manager).getTransaction(definition.capture());
        assertEquals(TransactionDefinition.ISOLATION_READ_COMMITTED,definition.getValue().getIsolationLevel());
        assertEquals(TransactionDefinition.PROPAGATION_REQUIRES_NEW,definition.getValue().getPropagationBehavior());
        assertFalse(definition.getValue().isReadOnly()); verify(manager).commit(status);
    }
    @Test
    void commitFailureNeverReturnsAnEnrolledResult() {
        var manager=mock(PlatformTransactionManager.class); var status=mock(TransactionStatus.class);
        when(manager.getTransaction(any())).thenReturn(status);
        doThrow(new IllegalStateException("commit failed")).when(manager).commit(status);
        assertThrows(IllegalStateException.class,()->EnrollmentTransactions.write(manager).execute(tx->"written"));
    }
}

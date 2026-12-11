package com.example.sis.student.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.example.sis.student.domain.StudentStatus;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;

/** Unit orchestration only; real transaction/constraint tests live in StudentPersistenceCheck. */
class StudentPersistenceServiceTest {
    private final StudentRepository repository = mock(StudentRepository.class);
    private final StudentPersistenceService service = new StudentPersistenceService(repository);

    @Test
    void canonicalizesCreateBeforeFlushedSave() {
        when(repository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        var result = service.create(" S-e\u0301 ", "Ada", "Example", " E\u0301leve@Example.TEST ", StudentStatus.ACTIVE);
        assertEquals("S-é", result.getStudentNumber());
        assertEquals("Éleve@Example.TEST", result.getEmail());
        assertEquals("éleve@example.test", result.getEmailNormalized());
        verify(repository).saveAndFlush(result);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void invalidCreateNeverCallsRepository() {
        assertThrows(IllegalArgumentException.class,
                () -> service.create(" ", "Ada", "Example", "a@example.test", StudentStatus.ACTIVE));
        assertThrows(IllegalArgumentException.class,
                () -> service.create("S", "Ada", "Example", "invalid", StudentStatus.ACTIVE));
        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"student_number", "email_normalized"})
    void constraintFailurePropagatesWithoutAnInventedHttpMapping(String constraint) {
        var failure = new DataIntegrityViolationException("synthetic " + constraint);
        when(repository.saveAndFlush(any())).thenThrow(failure);
        assertSame(failure, assertThrows(DataIntegrityViolationException.class,
                () -> service.create("S", "Ada", "Example", "a@example.test", StudentStatus.ACTIVE)));
        verify(repository).saveAndFlush(any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    void readsUsingLongIdentityWithoutDefining404Behavior() {
        var student = Student.create("S", "Ada", "Example", "a@example.test", StudentStatus.ACTIVE);
        when(repository.findById(1L)).thenReturn(Optional.of(student));
        assertSame(student, service.find(1L).orElseThrow());
        verify(repository).findById(1L);
    }

    @Test
    void missingStudentIsEmptyForReadAndUpdatesWithoutWriting() {
        when(repository.findById(9L)).thenReturn(Optional.empty());
        assertTrue(service.find(9L).isEmpty());
        assertTrue(service.updateDetails(9L, "New", "Name", "new@example.test", StudentStatus.ACTIVE).isEmpty());
        assertTrue(service.updateStatus(9L, StudentStatus.INACTIVE).isEmpty());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void nullIdsAreRejectedWithoutRepositoryAccess() {
        assertThrows(NullPointerException.class, () -> service.find(null));
        assertThrows(NullPointerException.class, () -> service.updateStatus(null, StudentStatus.ACTIVE));
        assertThrows(NullPointerException.class,
                () -> service.updateDetails(null, "A", "B", "a@example.test", StudentStatus.ACTIVE));
        verifyNoInteractions(repository);
    }

    @Test
    void invalidUpdateRejectsAllChangesBeforeSave() {
        var student = Student.create("S", "Ada", "Example", "a@example.test", StudentStatus.ACTIVE);
        when(repository.findById(1L)).thenReturn(Optional.of(student));
        assertThrows(IllegalArgumentException.class,
                () -> service.updateDetails(1L, "Changed", "Changed", "invalid", StudentStatus.INACTIVE));
        assertEquals("Ada", student.getFirstName());
        assertEquals(StudentStatus.ACTIVE, student.getStatus());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void updatesUseTheSameNormalizationPath() {
        var student = Student.create("S", "Ada", "Example", "a@example.test", StudentStatus.ACTIVE);
        when(repository.findById(1L)).thenReturn(Optional.of(student));
        when(repository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        service.updateDetails(1L, "New", "Name", " E\u0301@Example.test ", StudentStatus.INACTIVE);
        assertEquals("é@example.test", student.getEmailNormalized());
        assertEquals("S", student.getStudentNumber());
        verify(repository).saveAndFlush(student);
    }

    @Test
    void statusUpdatePreservesOtherValuesAndFlushes() {
        var student = Student.create("S", "Ada", "Example", "a@example.test", StudentStatus.ACTIVE);
        when(repository.findById(1L)).thenReturn(Optional.of(student));
        when(repository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        assertEquals(StudentStatus.INACTIVE, service.updateStatus(1L, StudentStatus.INACTIVE).orElseThrow().getStatus());
        assertEquals("a@example.test", student.getEmailNormalized());
        verify(repository).saveAndFlush(student);
    }

    @Test
    void failedUpdateConstraintIsPropagatedForTransactionalRollback() {
        var student = Student.create("S", "Ada", "Example", "a@example.test", StudentStatus.ACTIVE);
        when(repository.findById(1L)).thenReturn(Optional.of(student));
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("synthetic duplicate"));
        assertThrows(DataIntegrityViolationException.class,
                () -> service.updateDetails(1L, "New", "Name", "other@example.test", StudentStatus.INACTIVE));
    }
}

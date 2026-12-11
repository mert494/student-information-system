package com.example.sis.student.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static com.example.sis.application.FieldUpdate.omitted;
import static com.example.sis.application.FieldUpdate.provided;

import com.example.sis.student.application.StudentUpdateCommand;
import com.example.sis.student.domain.StudentStatus;
import java.util.ArrayList;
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

/** Repository orchestration and pure validation only; does not prove PostgreSQL rollback. */
class StudentPartialUpdateTest {
    private final StudentRepository repository = mock(StudentRepository.class);
    private final StudentPersistenceService service = new StudentPersistenceService(repository);

    private static Student original() {
        return Student.create("S1", "Ada", "Example", "ada@example.test", StudentStatus.ACTIVE);
    }

    private void target(Student student) {
        when(repository.findById(1L)).thenReturn(Optional.of(student));
    }

    private void allowSave() {
        when(repository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    }

    private static StudentUpdateCommand unchanged() {
        return new StudentUpdateCommand(omitted(), omitted(), omitted(), omitted(), omitted());
    }

    private static void assertOriginal(Student student) {
        assertEquals("S1", student.getStudentNumber());
        assertEquals("Ada", student.getFirstName());
        assertEquals("Example", student.getLastName());
        assertEquals("ada@example.test", student.getEmail());
        assertEquals("ada@example.test", student.getEmailNormalized());
        assertEquals(StudentStatus.ACTIVE, student.getStatus());
    }

    @Test
    void listReturnsPersistedActiveAndInactiveRecordsWithoutFilteringOrMutableContainer() {
        var active = original();
        var inactive = Student.create("S2", "Synthetic", "Inactive", "inactive@example.test", StudentStatus.INACTIVE);
        var stored = new ArrayList<>(List.of(active, inactive));
        when(repository.findAll()).thenReturn(stored);
        var listed = service.list();
        assertEquals(List.of(active, inactive), listed);
        assertThrows(UnsupportedOperationException.class, listed::clear);
        stored.clear();
        assertEquals(2, listed.size());
        verify(repository).findAll();
        verifyNoMoreInteractions(repository);
    }

    @Test
    void emptyPersistedListRemainsEmpty() {
        when(repository.findAll()).thenReturn(List.of());
        assertTrue(service.list().isEmpty());
        verifyNoMoreInteractionsAfterList();
    }

    private void verifyNoMoreInteractionsAfterList() {
        verify(repository).findAll();
        verifyNoMoreInteractions(repository);
    }

    @Test
    void onlySuppliedNameChangesAndAllOtherValuesRemain() {
        var student = original();
        target(student); allowSave();
        var command = new StudentUpdateCommand(omitted(), provided("New"), omitted(), omitted(), omitted());
        assertSame(student, service.updatePartial(1L, command).orElseThrow());
        assertEquals("New", student.getFirstName());
        assertEquals("Example", student.getLastName());
        assertEquals("ada@example.test", student.getEmailNormalized());
        assertEquals(StudentStatus.ACTIVE, student.getStatus());
        assertEquals("S1", student.getStudentNumber());
        verify(repository).saveAndFlush(student);
    }

    @Test
    void fullPartialCommandReusesNfcEmailNormalizationAndSeparateNames() {
        var student = original();
        target(student); allowSave();
        var command = new StudentUpdateCommand(omitted(), provided("Grace"), provided("Hopper"),
                provided(" E\u0301leve@EXAMPLE.TEST "), provided(StudentStatus.INACTIVE));
        service.updatePartial(1L, command).orElseThrow();
        assertEquals("S1", student.getStudentNumber());
        assertEquals("Grace", student.getFirstName());
        assertEquals("Hopper", student.getLastName());
        assertEquals("Éleve@EXAMPLE.TEST", student.getEmail());
        assertEquals("éleve@example.test", student.getEmailNormalized());
        assertEquals(StudentStatus.INACTIVE, student.getStatus());
    }

    @Test
    void omittedCommandReturnsCurrentRecordWithoutAnyWrite() {
        var student = original();
        target(student);
        assertSame(student, service.updatePartial(1L, unchanged()).orElseThrow());
        assertOriginal(student);
        verify(repository).findById(1L);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void unknownIdHasExplicitEmptyOutcomeAndNoWrite() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        var command = new StudentUpdateCommand(omitted(), provided("New"), omitted(), omitted(), omitted());
        assertTrue(service.updatePartial(99L, command).isEmpty());
        verify(repository).findById(99L);
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCommands")
    void requiredNullBlankAndInvalidFieldsRejectTheWholeUpdate(String label, StudentUpdateCommand command) {
        var student = original();
        target(student);
        assertThrows(IllegalArgumentException.class, () -> service.updatePartial(1L, command));
        assertOriginal(student);
        verify(repository, never()).saveAndFlush(any());
    }

    static Stream<Arguments> invalidCommands() {
        return Stream.of(
            Arguments.of("null first", new StudentUpdateCommand(omitted(), provided(null), provided("Changed"), provided("new@example.test"), provided(StudentStatus.INACTIVE))),
            Arguments.of("null last", new StudentUpdateCommand(omitted(), provided("Changed"), provided(null), provided("new@example.test"), provided(StudentStatus.INACTIVE))),
            Arguments.of("null email", new StudentUpdateCommand(omitted(), provided("Changed"), provided("Changed"), provided(null), provided(StudentStatus.INACTIVE))),
            Arguments.of("null status", new StudentUpdateCommand(omitted(), provided("Changed"), provided("Changed"), provided("new@example.test"), provided(null))),
            Arguments.of("blank first", new StudentUpdateCommand(omitted(), provided(" \t"), provided("Changed"), omitted(), provided(StudentStatus.INACTIVE))),
            Arguments.of("blank last", new StudentUpdateCommand(omitted(), provided("Changed"), provided(""), omitted(), provided(StudentStatus.INACTIVE))),
            Arguments.of("blank email", new StudentUpdateCommand(omitted(), provided("Changed"), omitted(), provided(" "), provided(StudentStatus.INACTIVE))),
            Arguments.of("invalid email", new StudentUpdateCommand(omitted(), provided("Changed"), provided("Changed"), provided("invalid"), provided(StudentStatus.INACTIVE)))
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"S1", "S2"})
    void anyImmutableStudentNumberWriteAttemptRejectsBeforeServiceMutation(String number) {
        var student = original();
        assertThrows(IllegalArgumentException.class, () -> service.updatePartial(1L,
                new StudentUpdateCommand(provided(number), provided("Changed"), omitted(), omitted(), omitted())));
        assertOriginal(student);
        verifyNoInteractions(repository);
    }

    @Test
    void statusTransitionsKeepTheRecordAndOtherValues() {
        var student = original();
        target(student); allowSave();
        for (var status : new StudentStatus[]{StudentStatus.INACTIVE, StudentStatus.ACTIVE}) {
            service.updatePartial(1L, new StudentUpdateCommand(omitted(), omitted(), omitted(), omitted(), provided(status)));
            assertEquals(status, student.getStatus());
            assertEquals("S1", student.getStudentNumber());
            assertEquals("Ada", student.getFirstName());
            assertEquals("ada@example.test", student.getEmailNormalized());
        }
        verify(repository, never()).delete(any());
    }

    @Test
    void duplicateConstraintFailurePropagatesToTheTransactionalBoundary() {
        var student = original();
        target(student);
        var failure = new DataIntegrityViolationException("synthetic email_normalized collision");
        when(repository.saveAndFlush(any())).thenThrow(failure);
        assertSame(failure, assertThrows(DataIntegrityViolationException.class, () -> service.updatePartial(1L,
                new StudentUpdateCommand(omitted(), provided("Changed"), omitted(), provided(" OTHER@example.test "), omitted()))));
        verify(repository).findById(1L);
        verify(repository).saveAndFlush(student);
        verifyNoMoreInteractions(repository);
        // This mock does not perform transaction rollback; real PostgreSQL evidence is separate.
    }

    @Test
    void missingCommandPresenceOrIdentifierIsRejectedWithoutRepositoryAccess() {
        assertThrows(NullPointerException.class, () -> service.updatePartial(null, unchanged()));
        assertThrows(NullPointerException.class, () -> service.updatePartial(1L, null));
        assertThrows(NullPointerException.class, () -> new StudentUpdateCommand(omitted(), null, omitted(), omitted(), omitted()));
        verifyNoInteractions(repository);
    }
}

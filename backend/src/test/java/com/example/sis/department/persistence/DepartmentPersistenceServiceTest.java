package com.example.sis.department.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DepartmentPersistenceServiceTest {
    private final DepartmentRepository repository = mock(DepartmentRepository.class);
    private final DepartmentPersistenceService service = new DepartmentPersistenceService(repository);

    @Test
    void createsThroughValidatedEntityWithoutANameUniquenessPrecheck() {
        when(repository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        var result = service.create("Computing");
        assertEquals("Computing", result.getName());
        verify(repository).saveAndFlush(result);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void invalidNameDoesNotReachTheRepository() {
        assertThrows(IllegalArgumentException.class, () -> service.create(" "));
        verifyNoInteractions(repository);
    }

    @Test
    void readsExistingDepartmentByLongId() {
        var department = Department.create("Computing");
        when(repository.findById(1L)).thenReturn(Optional.of(department));
        assertSame(department, service.find(1L).orElseThrow());
    }

    @Test
    void returnsEmptyForUnknownDepartmentWithoutHttpAssumptions() {
        when(repository.findById(9L)).thenReturn(Optional.empty());
        assertTrue(service.find(9L).isEmpty());
    }

    @Test
    void nullIdDoesNotReachTheRepository() {
        assertThrows(NullPointerException.class, () -> service.find(null));
        verifyNoInteractions(repository);
    }
}

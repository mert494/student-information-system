package com.example.sis.department.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class DepartmentListTest {
    private final DepartmentRepository repository = mock(DepartmentRepository.class);
    private final DepartmentPersistenceService service = new DepartmentPersistenceService(repository);

    @Test
    void listReadsSyntheticTestCatalogWithoutInventingNameUniqueness() {
        var first = Department.create("SYNTHETIC TEST Department");
        var second = Department.create("SYNTHETIC TEST Department");
        when(repository.findAll()).thenReturn(List.of(first, second));
        var listed = service.list();
        assertEquals(List.of(first, second), listed);
        assertThrows(UnsupportedOperationException.class, listed::clear);
        verify(repository).findAll();
        verifyNoMoreInteractions(repository);
    }

    @Test
    void emptyDepartmentCatalogStaysEmptyWithoutImplicitSeeding() {
        when(repository.findAll()).thenReturn(List.of());
        assertTrue(service.list().isEmpty());
        verify(repository).findAll();
        verifyNoMoreInteractions(repository);
    }
}

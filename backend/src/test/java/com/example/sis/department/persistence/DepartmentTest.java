package com.example.sis.department.persistence;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class DepartmentTest {
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\r\n", "\u2003"})
    void rejectsMissingDepartmentName(String name) {
        assertThrows(IllegalArgumentException.class, () -> Department.create(name));
    }

    @Test
    void preservesNameWithoutInventingNormalizationOrUniqueness() {
        var first = Department.create(" Bilgisayar Mühendisliği ");
        var second = Department.create(" Bilgisayar Mühendisliği ");
        assertEquals(" Bilgisayar Mühendisliği ", first.getName());
        assertEquals(first.getName(), second.getName());
        assertNull(first.getId());
        assertNotSame(first, second); // DB duplicate-name behavior is checked separately.
    }

    @Test
    void doesNotInventACatalogLengthLimit() {
        assertEquals(1000, Department.create("x".repeat(1000)).getName().length());
    }
}

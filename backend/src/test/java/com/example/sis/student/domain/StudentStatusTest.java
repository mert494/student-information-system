package com.example.sis.student.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StudentStatusTest {
    @Test
    void onlyTheTwoApprovedInternalStudentStatesAreRepresentable() {
        assertEquals(EnumSet.of(StudentStatus.ACTIVE, StudentStatus.INACTIVE), EnumSet.allOf(StudentStatus.class));
        assertEquals(StudentStatus.ACTIVE, StudentStatus.valueOf("ACTIVE"));
        assertEquals(StudentStatus.INACTIVE, StudentStatus.valueOf("INACTIVE"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUSPENDED", "DELETED"})
    void rejectsUnapprovedInternalStudentStates(String value) {
        assertThrows(IllegalArgumentException.class, () -> StudentStatus.valueOf(value));
    }

    @Test
    void nullIsNotAnInternalStudentStateName() {
        assertThrows(NullPointerException.class, () -> StudentStatus.valueOf(null));
    }
}

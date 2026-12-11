package com.example.sis.course.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CourseStatusTest {
    @Test
    void onlyTheTwoApprovedInternalCourseStatesAreRepresentable() {
        assertEquals(EnumSet.of(CourseStatus.ACTIVE, CourseStatus.INACTIVE), EnumSet.allOf(CourseStatus.class));
        assertEquals(CourseStatus.ACTIVE, CourseStatus.valueOf("ACTIVE"));
        assertEquals(CourseStatus.INACTIVE, CourseStatus.valueOf("INACTIVE"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ARCHIVED", "DELETED"})
    void rejectsUnapprovedInternalCourseStates(String value) {
        assertThrows(IllegalArgumentException.class, () -> CourseStatus.valueOf(value));
    }

    @Test
    void nullIsNotAnInternalCourseStateName() {
        assertThrows(NullPointerException.class, () -> CourseStatus.valueOf(null));
    }
}

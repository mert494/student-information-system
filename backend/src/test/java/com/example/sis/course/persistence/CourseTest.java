package com.example.sis.course.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.*;

import com.example.sis.course.domain.CourseStatus;
import com.example.sis.department.persistence.Department;
import java.math.BigDecimal;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class CourseTest {
    static Department reference(long id) {
        var department = mock(Department.class);
        when(department.getId()).thenReturn(id);
        return department;
    }

    private static Course course() {
        return Course.create(" CS-e\u0301 ", "Algorithms", new BigDecimal("3.125"),
                new BigDecimal("6.0001"), reference(1), CourseStatus.ACTIVE);
    }

    @Test
    void canonicalizesCodeAndPreservesDistinctExactCreditsAndDepartment() {
        var local = new BigDecimal("0.0001");
        var ects = new BigDecimal("123456789012345678901234567890.123456789");
        var department = reference(1);
        var course = Course.create(" E\u0301CS ", "Algorithms", local, ects, department, CourseStatus.ACTIVE);
        assertEquals("ÉCS", course.getCourseCode());
        assertEquals("écs", course.getCourseCodeNormalized());
        assertEquals("Algorithms", course.getCourseName());
        assertSame(local, course.getLocalCredit());
        assertSame(ects, course.getEctsCredit());
        assertSame(department, course.getDepartment());
        assertNull(course.getId());
    }

    @ParameterizedTest
    @MethodSource("invalidValues")
    void rejectsInvalidFieldsBeforeAnEntityIsProduced(
            String code, String name, BigDecimal local, BigDecimal ects, CourseStatus status) {
        assertThrows(IllegalArgumentException.class,
                () -> Course.create(code, name, local, ects, reference(1), status));
    }

    static Stream<Arguments> invalidValues() {
        var cases = Stream.<Arguments>builder();
        BigDecimal local = new BigDecimal("3"), ects = new BigDecimal("6");
        for (String value : new String[] {null, "", " ", "\t\r\n", "\u2003"}) {
            cases.add(arguments(value, "Name", local, ects, CourseStatus.ACTIVE));
            cases.add(arguments("CS1", value, local, ects, CourseStatus.ACTIVE));
        }
        for (BigDecimal value : new BigDecimal[] {null, BigDecimal.ZERO, new BigDecimal("-0.01")}) {
            cases.add(arguments("CS1", "Name", value, ects, CourseStatus.ACTIVE));
            cases.add(arguments("CS1", "Name", local, value, CourseStatus.ACTIVE));
        }
        cases.add(arguments("CS1", "Name", local, ects, null));
        return cases.build();
    }

    @Test
    void rejectsAbsentAndTransientDepartmentReferences() {
        assertThrows(IllegalArgumentException.class, () -> Course.create("CS1", "Name",
                BigDecimal.ONE, BigDecimal.TEN, null, CourseStatus.ACTIVE));
        assertThrows(IllegalArgumentException.class, () -> Course.create("CS1", "Name",
                BigDecimal.ONE, BigDecimal.TEN, Department.create("Unsaved"), CourseStatus.ACTIVE));
    }

    @Test
    void updatePreservesImmutableCodeAndValidatesAllInputsBeforeMutation() {
        var course = course();
        var nextDepartment = reference(2);
        assertThrows(IllegalArgumentException.class, () -> course.updateDetails("Changed",
                BigDecimal.ZERO, BigDecimal.TEN, nextDepartment, CourseStatus.INACTIVE));
        assertEquals("Algorithms", course.getCourseName());
        assertEquals(new BigDecimal("3.125"), course.getLocalCredit());
        assertEquals(1L, course.getDepartment().getId());
        assertEquals(CourseStatus.ACTIVE, course.getStatus());
        assertThrows(IllegalArgumentException.class, () -> course.updateDetails("Changed",
                BigDecimal.ONE, BigDecimal.TEN, Department.create("Unsaved"), CourseStatus.INACTIVE));
        assertEquals("Algorithms", course.getCourseName());
        course.updateDetails("Updated", BigDecimal.ONE, BigDecimal.TEN, nextDepartment, CourseStatus.INACTIVE);
        assertEquals("CS-é", course.getCourseCode());
        assertEquals("cs-é", course.getCourseCodeNormalized());
        assertEquals("Updated", course.getCourseName());
        assertEquals(2L, course.getDepartment().getId());
    }

    @Test
    void deactivationPreservesAcademicValuesAndReference() {
        var course = course();
        course.changeStatus(CourseStatus.INACTIVE);
        assertEquals(CourseStatus.INACTIVE, course.getStatus());
        assertEquals("CS-é", course.getCourseCode());
        assertEquals("Algorithms", course.getCourseName());
        assertEquals(new BigDecimal("3.125"), course.getLocalCredit());
        assertEquals(new BigDecimal("6.0001"), course.getEctsCredit());
        assertEquals(1L, course.getDepartment().getId());
        assertThrows(IllegalArgumentException.class, () -> course.changeStatus(null));
        assertEquals(CourseStatus.INACTIVE, course.getStatus());
    }

    @Test
    void noArbitraryLengthsMaximumCreditsOrScaleAreIntroduced() {
        var result = Course.create("x".repeat(1000), "Name".repeat(1000),
                new BigDecimal("9999999999999999999999.123456789"), new BigDecimal("0.000000001"),
                reference(1), CourseStatus.ACTIVE);
        assertEquals(1000, result.getCourseCode().length());
        assertEquals(4000, result.getCourseName().length());
        assertEquals("0.000000001", result.getEctsCredit().toPlainString());
    }
}

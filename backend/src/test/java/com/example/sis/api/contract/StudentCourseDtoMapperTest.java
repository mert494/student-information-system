package com.example.sis.api.contract;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.example.sis.course.domain.CourseStatus;
import com.example.sis.course.persistence.Course;
import com.example.sis.department.persistence.Department;
import com.example.sis.student.domain.StudentStatus;
import com.example.sis.student.persistence.Student;
import java.math.BigDecimal;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;

class StudentCourseDtoMapperTest {
    private final JsonMapper json = JsonMapper.builder().enable(JsonNodeFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();

    @Test
    void studentResponseContainsOnlyApprovedLogicalFieldsAndANumericLongId() {
        var student = mock(Student.class);
        when(student.getId()).thenReturn(42L);
        when(student.getStudentNumber()).thenReturn("S1");
        when(student.getFirstName()).thenReturn("Ada");
        when(student.getLastName()).thenReturn("Synthetic");
        when(student.getEmail()).thenReturn("ada@example.test");
        when(student.getStatus()).thenReturn(StudentStatus.ACTIVE);
        when(student.getEmailNormalized()).thenThrow(new AssertionError("Normalization key must not be projected"));
        var response = StudentCourseDtoMapper.student(student);
        var body = json.readTree(json.writeValueAsString(response));
        assertEquals(Set.of("id", "studentNumber", "firstName", "lastName", "email", "status"), Set.copyOf(body.propertyNames()));
        assertTrue(body.get("id").isIntegralNumber());
        assertEquals(42L, body.get("id").longValue());
        assertEquals("ada@example.test", body.get("email").stringValue());
        verify(student, never()).getEmailNormalized();
    }

    @Test
    void courseResponseContainsSeparateNumericCreditsAndOnlyTheDepartmentId() {
        var course = mock(Course.class);
        var department = mock(Department.class);
        when(course.getId()).thenReturn(7L);
        when(course.getCourseCode()).thenReturn("CS1");
        when(course.getCourseName()).thenReturn("Synthetic");
        var local = new BigDecimal("0.00000123456789123456789");
        var ects = new BigDecimal("123456789012345678901234567890.123456789");
        when(course.getLocalCredit()).thenReturn(local);
        when(course.getEctsCredit()).thenReturn(ects);
        when(course.getDepartment()).thenReturn(department);
        when(department.getId()).thenReturn(55L);
        when(department.getName()).thenThrow(new AssertionError("Relationship object must not be serialized"));
        when(course.getCourseCodeNormalized()).thenThrow(new AssertionError("Normalization key must not be projected"));
        when(course.getStatus()).thenReturn(CourseStatus.INACTIVE);
        var body = json.readTree(json.writeValueAsString(StudentCourseDtoMapper.course(course)));
        assertEquals(Set.of("id", "courseCode", "courseName", "localCredit", "ectsCredit", "departmentId", "status"),
                Set.copyOf(body.propertyNames()));
        assertEquals(55L, body.get("departmentId").longValue());
        assertTrue(body.get("localCredit").isNumber());
        assertTrue(body.get("ectsCredit").isNumber());
        assertEquals(0, local.compareTo(body.get("localCredit").decimalValue()));
        assertEquals(0, ects.compareTo(body.get("ectsCredit").decimalValue()));
        verify(course, never()).getCourseCodeNormalized();
        verify(department, never()).getName();
    }

    @Test
    void requestDtosRemainSeparateAndReuseValidationWithoutArbitraryLengthsOrScale() {
        var student = new StudentCreateRequest(" S-e\u0301 ", "A".repeat(1000), "B", " E\u0301@Example.test ", StudentStatus.ACTIVE);
        var course = new CourseCreateRequest(" CS-e\u0301 ", "C".repeat(1000),
                new BigDecimal("0.000000001"), new BigDecimal("999999999999999999999999.123456789"),
                Long.MAX_VALUE, CourseStatus.ACTIVE);
        var studentBody = json.readTree(json.writeValueAsString(student));
        var courseBody = json.readTree(json.writeValueAsString(course));
        assertFalse(studentBody.has("id"));
        assertFalse(studentBody.has("emailNormalized"));
        assertFalse(courseBody.has("id"));
        assertFalse(courseBody.has("department"));
        assertEquals("S-é", student.studentNumber());
        assertEquals("É@Example.test", student.email());
        assertEquals("CS-é", course.courseCode());
        assertThrows(IllegalArgumentException.class, () -> new CourseCreateRequest("CS", "Name",
                BigDecimal.ONE, BigDecimal.TEN, null, CourseStatus.ACTIVE));
    }
}

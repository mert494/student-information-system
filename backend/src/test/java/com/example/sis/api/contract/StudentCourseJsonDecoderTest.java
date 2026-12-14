package com.example.sis.api.contract;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.*;

import com.example.sis.course.domain.CourseStatus;
import com.example.sis.course.persistence.Course;
import com.example.sis.course.persistence.CoursePersistenceService;
import com.example.sis.course.persistence.CourseRepository;
import com.example.sis.department.persistence.Department;
import com.example.sis.department.persistence.DepartmentRepository;
import com.example.sis.student.domain.StudentStatus;
import com.example.sis.student.persistence.Student;
import com.example.sis.student.persistence.StudentPersistenceService;
import com.example.sis.student.persistence.StudentRepository;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Provisional wire names are tested locally; no controller or database PASS is implied. */
class StudentCourseJsonDecoderTest {
    private final StudentCourseJsonDecoder decoder = new StudentCourseJsonDecoder();

    @Test
    void studentCreateUsesApprovedFieldsAndExistingCanonicalization() {
        var request = decoder.studentCreate("""
                {"studentNumber":" S-e\\u0301 ","firstName":"Ada","lastName":"Synthetic",
                 "email":" E\\u0301leve@EXAMPLE.TEST ","status":"ACTIVE"}
                """);
        assertEquals("S-é", request.studentNumber());
        assertEquals("Ada", request.firstName());
        assertEquals("Synthetic", request.lastName());
        assertEquals("Éleve@EXAMPLE.TEST", request.email());
        assertEquals(StudentStatus.ACTIVE, request.status());
    }

    @Test
    void courseCreateKeepsLongReferenceAndIndependentExactBigDecimalValues() {
        var request = decoder.courseCreate("""
                {"courseCode":" CS-e\\u0301 ","courseName":"Synthetic","localCredit":0.000000123456789123456789,
                 "ectsCredit":123456789012345678901234567890.123456789,"departmentId":9223372036854775807,"status":"INACTIVE"}
                """);
        assertEquals("CS-é", request.courseCode());
        assertEquals(Long.MAX_VALUE, request.departmentId());
        assertEquals(new BigDecimal("0.000000123456789123456789"), request.localCredit());
        assertEquals(new BigDecimal("123456789012345678901234567890.123456789"), request.ectsCredit());
        assertEquals(CourseStatus.INACTIVE, request.status());
    }

    @Test
    void omittedPatchFieldsStayOmittedRatherThanBecomingNullUpdates() {
        var student = decoder.studentPatch("{}");
        var course = decoder.coursePatch("{}");
        assertFalse(student.hasChanges());
        assertFalse(student.firstName().provided());
        assertFalse(student.email().provided());
        assertFalse(student.status().provided());
        assertFalse(course.hasChanges());
        assertFalse(course.localCredit().provided());
        assertFalse(course.departmentId().provided());
    }

    @Test
    void decodedStudentPatchReusesExistingUpdatePartialWithoutChangingOmittedValues() {
        var repository = mock(StudentRepository.class);
        var student = Student.create("S1", "Ada", "Synthetic", "first@example.test", StudentStatus.ACTIVE);
        when(repository.findById(1L)).thenReturn(Optional.of(student));
        when(repository.saveAndFlush(student)).thenReturn(student);
        var service = new StudentPersistenceService(repository);
        var command = decoder.studentPatch("{\"firstName\":\"Changed\",\"email\":\" E\\u0301leve@EXAMPLE.TEST \"}");
        assertTrue(command.firstName().provided());
        assertFalse(command.lastName().provided());
        service.updatePartial(1L, command).orElseThrow();
        assertEquals("Changed", student.getFirstName());
        assertEquals("Synthetic", student.getLastName());
        assertEquals("S1", student.getStudentNumber());
        assertEquals("éleve@example.test", student.getEmailNormalized());
        assertEquals(StudentStatus.ACTIVE, student.getStatus());
        verify(repository).saveAndFlush(student);
    }

    @Test
    void decodedCoursePatchReusesExistingUpdatePartialAndDoesNotChangeOmittedCreditOrCode() {
        var repository = mock(CourseRepository.class);
        var departments = mock(DepartmentRepository.class);
        var department = mock(Department.class);
        when(department.getId()).thenReturn(5L);
        var course = Course.create("CS1", "Synthetic", new BigDecimal("3.125"),
                new BigDecimal("6.0001"), department, CourseStatus.ACTIVE);
        when(repository.findById(1L)).thenReturn(Optional.of(course));
        when(repository.saveAndFlush(course)).thenReturn(course);
        var service = new CoursePersistenceService(repository, departments);
        var command = decoder.coursePatch("{\"ectsCredit\":0.000000123456789}");
        assertTrue(command.ectsCredit().provided());
        assertFalse(command.localCredit().provided());
        service.updatePartial(1L, command).orElseThrow();
        assertEquals(new BigDecimal("3.125"), course.getLocalCredit());
        assertEquals(new BigDecimal("0.000000123456789"), course.getEctsCredit());
        assertEquals("CS1", course.getCourseCode());
        assertEquals(5L, course.getDepartment().getId());
        verifyNoInteractions(departments);
    }

    @ParameterizedTest
    @ValueSource(strings = {"firstName", "lastName", "email", "status"})
    void explicitStudentNullIsRejectedInsteadOfTreatedAsOmitted(String field) {
        var error = assertThrows(ApiFailure.class, () -> decoder.studentPatch("{\"" + field + "\":null}"));
        assertEquals(ApiFailure.Violation.REQUIRED_FIELD, error.violation());
    }

    @ParameterizedTest
    @ValueSource(strings = {"courseName", "localCredit", "ectsCredit", "departmentId", "status"})
    void explicitCourseNullIsRejectedInsteadOfTreatedAsOmitted(String field) {
        var error = assertThrows(ApiFailure.class, () -> decoder.coursePatch("{\"" + field + "\":null}"));
        assertEquals(ApiFailure.Violation.REQUIRED_FIELD, error.violation());
    }

    @ParameterizedTest
    @MethodSource("unsupportedFields")
    void unsupportedOrNormalizationFieldsAreRejected(boolean student, String json) {
        var error = assertThrows(ApiFailure.class,
                () -> { if (student) decoder.studentPatch(json); else decoder.coursePatch(json); });
        assertEquals(ApiFailure.Violation.UNKNOWN_FIELD, error.violation());
    }

    static Stream<Arguments> unsupportedFields() {
        return Stream.of(arguments(true, "{\"emailNormalized\":\"private\"}"),
                arguments(true, "{\"requestId\":\"untrusted\"}"),
                arguments(true, "{\"id\":1}"),
                arguments(false, "{\"courseCodeNormalized\":\"private\"}"),
                arguments(false, "{\"credits\":3}"));
    }

    @ParameterizedTest
    @MethodSource("immutableFields")
    void immutableFieldSubmissionRejectsNullEqualAndChangedValues(boolean student, String json) {
        var error = assertThrows(ApiFailure.class,
                () -> { if (student) decoder.studentPatch(json); else decoder.coursePatch(json); });
        assertEquals(ApiFailure.Violation.IMMUTABLE_FIELD, error.violation());
    }

    static Stream<Arguments> immutableFields() {
        return Stream.of(arguments(true, "{\"studentNumber\":null}"), arguments(true, "{\"studentNumber\":\"S1\"}"),
                arguments(true, "{\"studentNumber\":\"NEW\"}"), arguments(false, "{\"courseCode\":null}"),
                arguments(false, "{\"courseCode\":\"CS1\"}"), arguments(false, "{\"courseCode\":\"NEW\"}"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "{", "{}{}", "{\"firstName\":\"A\",\"firstName\":\"B\"}"})
    void malformedTrailingOrDuplicateJsonCannotBePartiallyDecoded(String json) {
        var error = assertThrows(ApiFailure.class, () -> decoder.studentPatch(json));
        assertEquals(ApiFailure.Violation.MALFORMED_JSON, error.violation());
    }

    @ParameterizedTest
    @ValueSource(strings = {"[]", "null", "1", "\"text\""})
    void bodyMustBeAnObject(String json) {
        assertEquals(ApiFailure.Violation.EXPECTED_OBJECT,
                assertThrows(ApiFailure.class, () -> decoder.coursePatch(json)).violation());
    }

    @ParameterizedTest
    @MethodSource("wrongTypes")
    void typesAreNotSilentlyCoercedOrTruncated(boolean student, String json) {
        var error = assertThrows(ApiFailure.class,
                () -> { if (student) decoder.studentPatch(json); else decoder.coursePatch(json); });
        assertEquals(ApiFailure.Violation.INVALID_TYPE, error.violation());
    }

    static Stream<Arguments> wrongTypes() {
        return Stream.of(arguments(true, "{\"firstName\":42}"),
                arguments(false, "{\"localCredit\":\"3\"}"),
                arguments(false, "{\"departmentId\":\"1\"}"),
                arguments(false, "{\"departmentId\":1.5}"),
                arguments(false, "{\"departmentId\":9223372036854775808}"));
    }

    @ParameterizedTest
    @MethodSource("invalidValues")
    void suppliedInvalidValuesAreRejectedBeforeAnApplicationUpdate(boolean student, String json) {
        var error = assertThrows(ApiFailure.class,
                () -> { if (student) decoder.studentPatch(json); else decoder.coursePatch(json); });
        assertEquals(ApiFailure.Kind.VALIDATION, error.kind());
    }

    static Stream<Arguments> invalidValues() {
        return Stream.of(arguments(true, "{\"email\":\"invalid\"}"), arguments(true, "{\"firstName\":\" \"}"),
                arguments(true, "{\"status\":\"active\"}"), arguments(false, "{\"localCredit\":0}"),
                arguments(false, "{\"ectsCredit\":-0.01}"), arguments(false, "{\"status\":\"DELETED\"}"));
    }

    @Test
    void invalidCompositeJsonNeverReachesEitherTransactionalUpdateService() {
        var students = mock(StudentRepository.class);
        var courses = mock(CourseRepository.class);
        var departments = mock(DepartmentRepository.class);
        var studentService = new StudentPersistenceService(students);
        var courseService = new CoursePersistenceService(courses, departments);
        assertThrows(ApiFailure.class, () -> studentService.updatePartial(1L,
                decoder.studentPatch("{\"firstName\":\"Changed\",\"email\":\"invalid\"}")));
        assertThrows(ApiFailure.class, () -> courseService.updatePartial(1L,
                decoder.coursePatch("{\"courseName\":\"Changed\",\"ectsCredit\":0}")));
        verifyNoInteractions(students, courses, departments);
    }

    @Test
    void createRequiresAllFieldsAndRejectsUnknownInput() {
        assertEquals(ApiFailure.Violation.REQUIRED_FIELD,
                assertThrows(ApiFailure.class, () -> decoder.studentCreate("{}")).violation());
        assertEquals(ApiFailure.Violation.REQUIRED_FIELD,
                assertThrows(ApiFailure.class, () -> decoder.courseCreate("{}")).violation());
        assertEquals(ApiFailure.Violation.UNKNOWN_FIELD,
                assertThrows(ApiFailure.class, () -> decoder.studentCreate("{\"id\":1}")).violation());
        assertThrows(ApiFailure.class, () -> decoder.studentCreate("""
                {"studentNumber":"S1","firstName":"A","lastName":"B","email":"invalid","status":"ACTIVE"}
                """));
        assertThrows(ApiFailure.class, () -> decoder.courseCreate("""
                {"courseCode":"CS","courseName":"Synthetic","localCredit":1,"ectsCredit":2,"departmentId":1,"status":"UNKNOWN"}
                """));
    }
}

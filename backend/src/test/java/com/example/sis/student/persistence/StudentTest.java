package com.example.sis.student.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.example.sis.student.domain.StudentStatus;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class StudentTest {
    private static Student student() {
        return Student.create(" S-1 ", "Ada", "Example", " Student@Example.TEST ", StudentStatus.ACTIVE);
    }

    @Test
    void canonicalizesApprovedFieldsAndUsesADatabaseGeneratedLongId() {
        var student = student();
        assertEquals("S-1", student.getStudentNumber());
        assertEquals("Student@Example.TEST", student.getEmail());
        assertEquals("student@example.test", student.getEmailNormalized());
        assertEquals("Ada", student.getFirstName());
        assertEquals("Example", student.getLastName());
        assertNull(student.getId());
    }

    @Test
    void unicodeNfcEquivalenceAndStudentNumberCaseSensitivity() {
        var first = Student.create(" S-e\u0301 ", "Ada", "Örnek", " E\u0301leve@E\u0301xample.test ", StudentStatus.ACTIVE);
        var second = Student.create("S-é", "Ada", "Örnek", "élEVE@éxample.test", StudentStatus.ACTIVE);
        assertEquals("S-é", first.getStudentNumber());
        assertEquals(first.getStudentNumber(), second.getStudentNumber());
        assertEquals(first.getEmailNormalized(), second.getEmailNormalized());
        assertEquals("Éleve@Éxample.test", first.getEmail());
        assertNotEquals(first.getStudentNumber(),
                Student.create("s-é", "Ada", "Örnek", "a@example.test", StudentStatus.ACTIVE).getStudentNumber());
    }

    @Test
    void deactivationChangesOnlyStatusWithoutDeletingDataOrIntroducingALoginRule() {
        var student = student();
        student.changeStatus(StudentStatus.INACTIVE);
        assertEquals(StudentStatus.INACTIVE, student.getStatus());
        assertEquals("S-1", student.getStudentNumber());
        assertEquals("Ada", student.getFirstName());
        assertEquals("Example", student.getLastName());
        assertEquals("Student@Example.TEST", student.getEmail());
        assertEquals("student@example.test", student.getEmailNormalized());
    }

    @Test
    void invalidCompositeUpdateDoesNotMutateAnyField() {
        var student = student();
        assertThrows(IllegalArgumentException.class,
                () -> student.updateDetails("Changed", "Changed", "invalid", StudentStatus.INACTIVE));
        assertEquals("Ada", student.getFirstName());
        assertEquals("Example", student.getLastName());
        assertEquals("Student@Example.TEST", student.getEmail());
        assertEquals("student@example.test", student.getEmailNormalized());
        assertEquals(StudentStatus.ACTIVE, student.getStatus());
        assertThrows(IllegalArgumentException.class, () -> student.changeStatus(null));
        assertEquals(StudentStatus.ACTIVE, student.getStatus());
    }

    @Test
    void validUpdateCanonicalizesEmailAndPreservesImmutableStudentNumber() {
        var student = student();
        student.updateDetails("New", "Örnek", " E\u0301leve@Example.TEST ", StudentStatus.INACTIVE);
        assertEquals("S-1", student.getStudentNumber());
        assertEquals("New", student.getFirstName());
        assertEquals("Örnek", student.getLastName());
        assertEquals("Éleve@Example.TEST", student.getEmail());
        assertEquals("éleve@example.test", student.getEmailNormalized());
    }

    @Test
    void nameCharactersArePreservedAndNoArbitraryLengthLimitIsIntroduced() {
        String number = "S".repeat(1000);
        var student = Student.create(number, " Ada ", "Örnek", "a@example.test", StudentStatus.INACTIVE);
        assertEquals(number, student.getStudentNumber());
        assertEquals(" Ada ", student.getFirstName());
        assertEquals(StudentStatus.INACTIVE, student.getStatus());
    }

    @ParameterizedTest
    @MethodSource("invalidRequiredValues")
    void rejectsRequiredNullOrBlankFieldsBeforePersistence(
            String number, String first, String last, String email, StudentStatus status) {
        assertThrows(IllegalArgumentException.class, () -> Student.create(number, first, last, email, status));
    }

    static Stream<Arguments> invalidRequiredValues() {
        var values = Stream.<Arguments>builder();
        for (String missing : new String[] {null, "", " ", "\t\r\n", "\u2003"}) {
            values.add(arguments(missing, "Ada", "Example", "a@example.test", StudentStatus.ACTIVE));
            values.add(arguments("S", missing, "Example", "a@example.test", StudentStatus.ACTIVE));
            values.add(arguments("S", "Ada", missing, "a@example.test", StudentStatus.ACTIVE));
            values.add(arguments("S", "Ada", "Example", missing, StudentStatus.ACTIVE));
        }
        values.add(arguments("S", "Ada", "Example", "a@example.test", null));
        return values.build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing-at", "a@@example.test", ".a@example.test", "a..b@example.test",
            "a@-example.test", "a@example-.test", "a b@example.test", "a\u00a0b@example.test", "a@.example"})
    void conservativeValidationRejectsClearlyMalformedInputs(String email) {
        assertThrows(IllegalArgumentException.class,
                () -> Student.create("S", "Ada", "Example", email, StudentStatus.ACTIVE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"a@example.test", "first.last+tag@example.test", "élève@éxample.test", "ö@example.test"})
    void unicodeEmailIsNotRejectedByAnAsciiOnlyPolicy(String email) {
        assertEquals(email, Student.create("S", "Ada", "Example", email, StudentStatus.ACTIVE).getEmail());
    }
}

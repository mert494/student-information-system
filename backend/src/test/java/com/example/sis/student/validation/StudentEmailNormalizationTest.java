package com.example.sis.student.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@ResourceLock("java.util.Locale.default")
class StudentEmailNormalizationTest {
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\r\n", "\u2003"})
    void rejectsMissingEmailBeforeProducingStorageValueOrKey(String value) {
        assertThrows(IllegalArgumentException.class, () -> StudentEmailNormalization.trimRequired(value));
        assertThrows(IllegalArgumentException.class, () -> StudentEmailNormalization.comparisonKey(value));
    }

    @Test
    void removesLeadingAndTrailingWhitespaceBeforeFurtherValidation() {
        assertEquals("student@example.test", StudentEmailNormalization.trimRequired(" student@example.test "));
        assertEquals("student@example.test", StudentEmailNormalization.trimRequired("\tstudent@example.test\r\n"));
        assertEquals("student@example.test", StudentEmailNormalization.trimRequired("\u2003student@example.test\u2003"));
    }

    @Test
    void trimmedValuePreservesSuppliedLetterCaseForLaterStorage() {
        assertEquals("Student@Example.TEST", StudentEmailNormalization.trimRequired(" Student@Example.TEST "));
    }

    @ParameterizedTest
    @CsvSource({
        "Student@Example.test, student@example.TEST",
        " SIS@example.test , sis@EXAMPLE.TEST",
        "STUDENT+TAG@example.test, student+tag@EXAMPLE.test"
    })
    void differentlyCasedValuesHaveTheSameComparisonKey(String first, String second) {
        assertEquals(StudentEmailNormalization.comparisonKey(first), StudentEmailNormalization.comparisonKey(second));
    }

    @Test
    void comparisonKeyIsStableUnderTurkishDefaultLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals("sis@example.test", StudentEmailNormalization.comparisonKey(" SIS@EXAMPLE.TEST "));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void repeatedNormalizationDoesNotChangeTheResult() {
        String trimmed = StudentEmailNormalization.trimRequired(" Student@Example.test ");
        assertEquals(trimmed, StudentEmailNormalization.trimRequired(trimmed));
        String key = StudentEmailNormalization.comparisonKey(trimmed);
        assertEquals(key, StudentEmailNormalization.comparisonKey(key));
    }

    @Test
    void normalizationDoesNotPretendToValidateFormatOrRemoveInternalWhitespace() {
        assertEquals("not an address", StudentEmailNormalization.trimRequired(" not an address "));
        assertEquals("not an address", StudentEmailNormalization.comparisonKey(" NOT AN ADDRESS "));
    }
}

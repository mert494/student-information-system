package com.example.sis.course.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@ResourceLock("java.util.Locale.default")
class CourseCodeRulesTest {
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\r\n", "\u2003"})
    void rejectsMissingCodeIncludingEitherComparisonOperand(String value) {
        assertThrows(IllegalArgumentException.class, () -> CourseCodeRules.comparisonKey(value));
        assertThrows(IllegalArgumentException.class, () -> CourseCodeRules.sameCode(value, "CS101"));
        assertThrows(IllegalArgumentException.class, () -> CourseCodeRules.sameCode("CS101", value));
    }

    @ParameterizedTest
    @CsvSource({"CS101,cs101", "Cs101,cS101", "SIS-101,sis-101"})
    void differentlyCasedCodesCompareEquallyWithTheSameKey(String first, String second) {
        assertTrue(CourseCodeRules.sameCode(first, second));
        assertTrue(CourseCodeRules.sameCode(second, first));
        assertEquals(CourseCodeRules.comparisonKey(first), CourseCodeRules.comparisonKey(second));
    }

    @Test
    void distinctCodesRemainDistinct() {
        assertFalse(CourseCodeRules.sameCode("CS101", "CS102"));
    }

    @Test
    void comparisonKeyIsStableUnderTurkishDefaultLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals("sis-101", CourseCodeRules.comparisonKey("SIS-101"));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void comparisonKeyIsIdempotent() {
        String key = CourseCodeRules.comparisonKey("Cs101");
        assertEquals(key, CourseCodeRules.comparisonKey(key));
    }

    @Test
    void requirednessAndComparisonDoNotInventSyntaxOrLengthLimits() {
        String value = "Code/".repeat(200) + "?";
        assertEquals("code/".repeat(200) + "?", CourseCodeRules.comparisonKey(value));
    }
}

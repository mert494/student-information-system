package com.example.sis.course.validation;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

@ResourceLock("java.util.Locale.default")
class CourseCodeNormalizationTest {
    @Test
    void trimsAndNormalizesNfcWhilePreservingDisplayCase() {
        assertEquals("ÉCS", CourseCodeRules.canonicalCode(" \tE\u0301CS\r\n"));
        assertEquals("écs", CourseCodeRules.comparisonKey(" \tE\u0301CS\r\n"));
        assertTrue(CourseCodeRules.sameCode(" E\u0301CS ", "éCs"));
    }

    @Test
    void comparisonKeyIsIdempotentAndDoesNotUseTheDefaultLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals("sis-é", CourseCodeRules.comparisonKey(" SIS-e\u0301 "));
            String key = CourseCodeRules.comparisonKey(" SIS-e\u0301 ");
            assertEquals(key, CourseCodeRules.comparisonKey(key));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void normalizationDoesNotAliasDifferentCodes() {
        assertFalse(CourseCodeRules.sameCode(" CS1 ", "CS2"));
    }
}

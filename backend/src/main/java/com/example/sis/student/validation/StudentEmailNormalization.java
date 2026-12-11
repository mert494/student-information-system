package com.example.sis.student.validation;

import java.util.Locale;
import java.text.Normalizer;

/**
 * Issue #57: email trimming and case-insensitive comparison, PO decision of
 * 8 December PO rules and Arda S3 (10 December, issuecomment-7568339459).
 * Trim before applying the separately approved format validator and storing.
 * These operations establish neither valid email syntax nor DB uniqueness.
 */
public final class StudentEmailNormalization {
    private StudentEmailNormalization() {
    }

    public static String trimRequired(String value) {
        if (!StudentEmailPresence.hasRequiredValue(value)) {
            throw new IllegalArgumentException("Email is required");
        }
        return Normalizer.normalize(value.strip(), Normalizer.Form.NFC);
    }

    /**
     * Locale-independent Java lowercase key. Database collation and Unicode
     * equivalence follows the approved NFC-then-ROOT-lowercase ordering.
     */
    public static String comparisonKey(String value) {
        return trimRequired(value).toLowerCase(Locale.ROOT);
    }
}

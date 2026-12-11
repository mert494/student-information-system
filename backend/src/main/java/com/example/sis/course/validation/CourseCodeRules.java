package com.example.sis.course.validation;

import java.util.Locale;
import java.text.Normalizer;

/**
 * Issue #58: required Course Code and case-insensitive comparison, PO decision
 * of 8 December 2026 (#52, issuecomment-7531655385).
 * Mert accepted trim/NFC/ROOT keys locally for AD-COURSE-01; Arda technical
 * acknowledgment remains pending. Syntax/length/curriculum are not invented here.
 */
public final class CourseCodeRules {
    private CourseCodeRules() {
    }

    public static String canonicalCode(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Course Code is required");
        }
        return Normalizer.normalize(value.strip(), Normalizer.Form.NFC);
    }

    public static String comparisonKey(String value) {
        return canonicalCode(value).toLowerCase(Locale.ROOT);
    }

    public static boolean sameCode(String first, String second) {
        return comparisonKey(first).equals(comparisonKey(second));
    }
}

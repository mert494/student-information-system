package com.example.sis.student.validation;

/**
 * Issue #57: the required-email prerequisite approved by the PO on 3 December.
 * True means only that a value is present, not that its email syntax is valid
 * or that it is unique. No wire format, normalization or length is selected.
 */
public final class StudentEmailPresence {
    private StudentEmailPresence() {
    }

    public static boolean hasRequiredValue(String value) {
        return value != null && !value.isBlank();
    }
}

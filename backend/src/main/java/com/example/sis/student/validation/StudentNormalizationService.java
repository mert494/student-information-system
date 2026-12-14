package com.example.sis.student.validation;

import com.example.sis.student.domain.StudentStatus;
import java.text.Normalizer;

/** Central pure-Java write normalization, approved #52 S1-S4 / issuecomment-7568339459. */
public final class StudentNormalizationService {
    private StudentNormalizationService() {
    }

    public static Values normalize(
            String number, String firstName, String lastName, String email, StudentStatus status) {
        requirePresent(number, "Student Number");
        requirePresent(firstName, "First Name");
        requirePresent(lastName, "Last Name");
        if (status == null) {
            throw new IllegalArgumentException("Student Status is required");
        }
        String canonicalNumber = Normalizer.normalize(number.strip(), Normalizer.Form.NFC);
        String canonicalEmail = normalizeEmail(email);
        return new Values(canonicalNumber, firstName, lastName, canonicalEmail,
                StudentEmailNormalization.comparisonKey(canonicalEmail), status);
    }

    /** Reuse the existing conservative format rule for supplied partial-update email values. */
    public static String normalizeEmail(String email) {
        String canonical = StudentEmailNormalization.trimRequired(email);
        ConservativeEmailValidation.requireWellFormed(canonical);
        return canonical;
    }

    private static void requirePresent(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " is required");
        }
    }

    /** Internal normalized state, not an external DTO or wire contract. */
    public record Values(String studentNumber, String firstName, String lastName,
                         String email, String emailNormalized, StudentStatus status) {
    }
}

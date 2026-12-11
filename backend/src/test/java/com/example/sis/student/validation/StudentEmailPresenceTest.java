package com.example.sis.student.validation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class StudentEmailPresenceTest {
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t", "\r\n", "\u2003"})
    void missingOrWhitespaceOnlyValueCannotSatisfyRequiredEmail(String value) {
        assertFalse(StudentEmailPresence.hasRequiredValue(value));
    }

    @ParameterizedTest
    @ValueSource(strings = {"student@example.test", "student+tag@example.test"})
    void suppliedEmailValuesSatisfyThePresencePrerequisite(String value) {
        assertTrue(StudentEmailPresence.hasRequiredValue(value));
    }

    @Test
    void presenceDoesNotClaimToValidateEmailSyntax() {
        assertTrue(StudentEmailPresence.hasRequiredValue("not-an-address"));
    }

    @Test
    void presenceDoesNotIntroduceAnUnapprovedEmailLengthLimit() {
        assertTrue(StudentEmailPresence.hasRequiredValue("x".repeat(1_000) + "@example.test"));
    }
}

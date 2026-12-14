package com.example.sis.course.validation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.math.BigDecimal;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class CourseCreditPairRulesTest {
    @ParameterizedTest
    @CsvSource({"3,6", "6,3", "0.0001,31.12345", "123456789012345678901234567890.1,0.001"})
    void separatePositiveValuesSatisfyOnlyRequirednessAndPositivity(BigDecimal local, BigDecimal ects) {
        // Mathematical test vectors, not approved academic curriculum values.
        assertTrue(CourseCreditRules.hasRequiredPositiveCredits(local, ects));
    }

    @ParameterizedTest
    @MethodSource("missingOrNonpositiveCreditPairs")
    void eitherMissingOrNonpositiveCreditRejectsThePair(BigDecimal local, BigDecimal ects) {
        assertFalse(CourseCreditRules.hasRequiredPositiveCredits(local, ects));
    }

    static Stream<Arguments> missingOrNonpositiveCreditPairs() {
        BigDecimal local = new BigDecimal("3");
        BigDecimal ects = new BigDecimal("6");
        return Stream.of(
                arguments(null, ects),
                arguments(local, null),
                arguments(null, null),
                arguments(BigDecimal.ZERO, ects),
                arguments(local, BigDecimal.ZERO),
                arguments(new BigDecimal("-1"), ects),
                arguments(local, new BigDecimal("-0.01")),
                arguments(BigDecimal.ZERO, BigDecimal.ZERO),
                arguments(new BigDecimal("-1"), new BigDecimal("-2")));
    }
}

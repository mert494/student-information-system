package com.example.sis.course.validation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CourseCreditRulesTest {
    @ParameterizedTest
    @ValueSource(strings = {"0.5", "1", "1.00", "0.0001", "31", "123456789012345678901234567890.0001"})
    void checksOnlyPositivityWithoutChoosingCurriculumBoundsOrScale(String number) {
        // Mathematical vectors, not examples of approved academic credit values.
        assertTrue(CourseCreditRules.isStrictlyPositive(new BigDecimal(number)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-0.00", "-1", "-0.01"})
    void zeroAndNegativeNumbersCannotSatisfyStrictPositivity(String number) {
        assertFalse(CourseCreditRules.isStrictlyPositive(new BigDecimal(number)));
    }

    @Test
    void anAbsentValueCannotSatisfyTheNumericPredicate() {
        assertFalse(CourseCreditRules.isStrictlyPositive(null));
    }
}

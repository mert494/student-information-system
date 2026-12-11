package com.example.sis.course.validation;

import java.math.BigDecimal;

/**
 * Issue #58: necessary positivity check from the PO's 3/7 December decisions.
 * This is not complete Course validation: a true result does not approve a
 * curriculum value, maximum, decimal precision or API shape.
 * BigDecimal is an internal exact-number argument, not a JSON or SQL contract.
 */
public final class CourseCreditRules {
    private CourseCreditRules() {
    }

    public static boolean isStrictlyPositive(BigDecimal value) {
        return value != null && value.signum() > 0;
    }

    /**
     * PO decision of 8 December (#52, issuecomment-7531655385): Local and ECTS
     * are separate required positive values. This checks only those necessary
     * conditions; approved academic curriculum validation is still separate.
     */
    public static boolean hasRequiredPositiveCredits(BigDecimal localCredit, BigDecimal ectsCredit) {
        return isStrictlyPositive(localCredit) && isStrictlyPositive(ectsCredit);
    }
}

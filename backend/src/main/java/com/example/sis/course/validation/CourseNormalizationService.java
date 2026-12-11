package com.example.sis.course.validation;

import com.example.sis.course.domain.CourseStatus;
import java.math.BigDecimal;

/** AD-COURSE-01 + Mert's local clarifications; not a DTO or complete curriculum validator. */
public final class CourseNormalizationService {
    private CourseNormalizationService() {
    }

    public static Values normalize(
            String code, String name, BigDecimal localCredit, BigDecimal ectsCredit, CourseStatus status) {
        String canonicalCode = CourseCodeRules.canonicalCode(code);
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Course name is required");
        }
        if (!CourseCreditRules.hasRequiredPositiveCredits(localCredit, ectsCredit)) {
            throw new IllegalArgumentException("Local Credit and ECTS Credit are both required and positive");
        }
        if (status == null) {
            throw new IllegalArgumentException("Course status is required");
        }
        return new Values(canonicalCode, CourseCodeRules.comparisonKey(canonicalCode),
                name, localCredit, ectsCredit, status);
    }

    public record Values(String code, String comparisonKey, String name,
                         BigDecimal localCredit, BigDecimal ectsCredit, CourseStatus status) {
    }
}

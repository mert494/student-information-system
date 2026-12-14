package com.example.sis.api.contract;

import com.example.sis.course.domain.CourseStatus;
import com.example.sis.course.validation.CourseNormalizationService;
import java.math.BigDecimal;

/** Approved logical fields/types; provisional camel-case wire names, no entity relationship payload. */
public record CourseCreateRequest(
        String courseCode, String courseName, BigDecimal localCredit, BigDecimal ectsCredit,
        Long departmentId, CourseStatus status) {
    public CourseCreateRequest {
        var values = CourseNormalizationService.normalize(courseCode, courseName, localCredit, ectsCredit, status);
        if (departmentId == null) {
            throw new IllegalArgumentException("Department reference is required");
        }
        courseCode = values.code();
        courseName = values.name();
        localCredit = values.localCredit();
        ectsCredit = values.ectsCredit();
        status = values.status();
        // Existence is checked by CoursePersistenceService, never fabricated by the DTO.
    }
}

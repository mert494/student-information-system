package com.example.sis.api.contract;

import com.example.sis.course.domain.CourseStatus;
import java.math.BigDecimal;

/** AD-API-01 projection; ID-only relationship, no normalized key. Wire names are provisional. */
public record CourseResponse(
        Long id, String courseCode, String courseName, BigDecimal localCredit, BigDecimal ectsCredit,
        Long departmentId, CourseStatus status) {
}

package com.example.sis.course.application;

import com.example.sis.application.FieldUpdate;
import com.example.sis.course.domain.CourseStatus;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * #58 internal partial update; no provisional JSON names or HTTP errors.
 * Any submitted Course Code is rejected as an immutable write attempt.
 * Unsupported HTTP fields must be rejected by the future approved boundary.
 */
public record CourseUpdateCommand(
        FieldUpdate<String> courseCode, FieldUpdate<String> name,
        FieldUpdate<BigDecimal> localCredit, FieldUpdate<BigDecimal> ectsCredit,
        FieldUpdate<Long> departmentId, FieldUpdate<CourseStatus> status) {
    public CourseUpdateCommand {
        Objects.requireNonNull(courseCode, "Course Code presence is required");
        Objects.requireNonNull(name, "Name presence is required");
        Objects.requireNonNull(localCredit, "Local Credit presence is required");
        Objects.requireNonNull(ectsCredit, "ECTS Credit presence is required");
        Objects.requireNonNull(departmentId, "Department presence is required");
        Objects.requireNonNull(status, "Status presence is required");
        if (courseCode.provided()) {
            throw new IllegalArgumentException("Course Code is immutable");
        }
    }

    public boolean hasChanges() {
        return name.provided() || localCredit.provided() || ectsCredit.provided()
                || departmentId.provided() || status.provided();
    }
}

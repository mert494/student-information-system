package com.example.sis.enrollment.application;

import java.util.Objects;

/**
 * #59 internal offering selection only. Student identity comes separately from
 * the trusted caller's authorized principal binding, never a target Student
 * field in this command. Generic reference chooses no SQL or public ID format.
 */
public record EnrollmentCommand<CourseOfferingReference>(CourseOfferingReference offering) {
    public EnrollmentCommand {
        Objects.requireNonNull(offering, "A resolved CourseOffering reference is required");
    }
}

package com.example.sis.enrollment.application;

import com.example.sis.enrollment.domain.RejectionReason;
import java.util.Objects;
import java.util.Set;

/** Internal orchestration outcome only; no HTTP schema or another Student's enrollment data. */
public record EnrollmentOutcome(Status status, Set<RejectionReason> rejections) {
    public enum Status {
        ENROLLED,
        INELIGIBLE,
        PERSISTENCE_CONFLICT
    }

    public EnrollmentOutcome {
        Objects.requireNonNull(status, "Outcome status is required");
        rejections = Set.copyOf(Objects.requireNonNull(rejections, "Rejections are required"));
        if ((status == Status.ENROLLED) != rejections.isEmpty()) {
            throw new IllegalArgumentException("Enrollment success has no rejection; unsuccessful outcomes require reasons");
        }
    }
}

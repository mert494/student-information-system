package com.example.sis.enrollment.domain;

import com.example.sis.student.domain.StudentStatus;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Objects;

/** #59 eligibility from #52 PO rules; no authentication, database write or concurrency guarantee. */
public final class EnrollmentPolicy {
    private EnrollmentPolicy() {
    }

    public static PolicyDecision evaluate(EnrollmentFacts facts, Instant now) {
        Objects.requireNonNull(facts, "Resolved enrollment facts are required");
        var reasons = EnumSet.noneOf(RejectionReason.class);
        reasons.addAll(CourseOfferingPolicy.evaluateForEnrollment(
                facts.courseStatus(), facts.offering(), now).rejections());
        if (facts.studentStatus() != StudentStatus.ACTIVE) {
            reasons.add(RejectionReason.STUDENT_NOT_ACTIVE);
        }
        if (facts.alreadyEnrolled()) {
            reasons.add(RejectionReason.ALREADY_ENROLLED);
        }
        return new PolicyDecision(reasons);
    }
}

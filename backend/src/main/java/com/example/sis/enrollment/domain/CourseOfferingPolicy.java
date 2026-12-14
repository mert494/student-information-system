package com.example.sis.enrollment.domain;

import com.example.sis.course.domain.CourseStatus;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Objects;

/** #52 PO 8 December sections 3/4; #58/#59. Pure rules, with no clock, I/O or persistence defaults. */
public final class CourseOfferingPolicy {
    private CourseOfferingPolicy() {
    }

    /**
     * Minimum new-offering definition constraints only. This does not create
     * an offering or establish enrollment availability: readiness additionally
     * requires status, resolved term/instructor, time and occupancy checks.
     */
    public static PolicyDecision validateNewOffering(
            CourseStatus courseStatus, CourseOfferingConfiguration configuration) {
        var reasons = EnumSet.noneOf(RejectionReason.class);
        requireActiveCourse(courseStatus, reasons);
        validateConfiguration(configuration, reasons);
        return new PolicyDecision(reasons);
    }

    /** Snapshot assessment only: a concurrent writer can invalidate an otherwise permitted result. */
    public static PolicyDecision evaluateForEnrollment(
            CourseStatus courseStatus, CourseOfferingState offering, Instant now) {
        Objects.requireNonNull(now, "An explicit evaluation Instant is required");
        var reasons = EnumSet.noneOf(RejectionReason.class);
        requireActiveCourse(courseStatus, reasons);
        if (offering == null) {
            reasons.add(RejectionReason.OFFERING_REQUIRED);
            return new PolicyDecision(reasons);
        }
        var configuration = offering.configuration();
        validateConfiguration(configuration, reasons);
        if (offering.status() != CourseOfferingStatus.ACTIVE) {
            reasons.add(RejectionReason.OFFERING_NOT_ACTIVE);
        }
        if (!offering.validAcademicTerm()) {
            reasons.add(RejectionReason.ACADEMIC_TERM_UNAVAILABLE);
        }
        if (!offering.validInstructorAssignment()) {
            reasons.add(RejectionReason.INSTRUCTOR_ASSIGNMENT_UNAVAILABLE);
        }
        if (offering.occupiedSeats() < 0) {
            reasons.add(RejectionReason.INVALID_OCCUPANCY);
        }
        if (configuration != null) {
            var start = configuration.enrollmentStart();
            var end = configuration.enrollmentEnd();
            if (start != null && end != null && end.isAfter(start)) {
                if (now.isBefore(start)) {
                    reasons.add(RejectionReason.ENROLLMENT_NOT_OPEN);
                } else if (!now.isBefore(end)) {
                    reasons.add(RejectionReason.ENROLLMENT_CLOSED);
                }
            }
            if (configuration.capacity() != null && configuration.capacity() > 0
                    && offering.occupiedSeats() >= configuration.capacity()) {
                reasons.add(RejectionReason.OFFERING_FULL);
            }
        }
        return new PolicyDecision(reasons);
    }

    private static void requireActiveCourse(CourseStatus status, EnumSet<RejectionReason> reasons) {
        if (status != CourseStatus.ACTIVE) {
            reasons.add(RejectionReason.COURSE_NOT_ACTIVE);
        }
    }

    private static void validateConfiguration(
            CourseOfferingConfiguration configuration, EnumSet<RejectionReason> reasons) {
        if (configuration == null) {
            reasons.add(RejectionReason.CONFIGURATION_REQUIRED);
            return;
        }
        if (configuration.capacity() == null) {
            reasons.add(RejectionReason.CAPACITY_REQUIRED);
        } else if (configuration.capacity() <= 0) {
            reasons.add(RejectionReason.CAPACITY_NOT_POSITIVE);
        }
        if (configuration.enrollmentStart() == null) {
            reasons.add(RejectionReason.ENROLLMENT_START_REQUIRED);
        }
        if (configuration.enrollmentEnd() == null) {
            reasons.add(RejectionReason.ENROLLMENT_END_REQUIRED);
        }
        if (configuration.enrollmentStart() != null && configuration.enrollmentEnd() != null
                && !configuration.enrollmentEnd().isAfter(configuration.enrollmentStart())) {
            reasons.add(RejectionReason.INVALID_ENROLLMENT_WINDOW);
        }
    }
}

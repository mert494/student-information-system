package com.example.sis.enrollment.application;

import com.example.sis.enrollment.domain.PolicyDecision;
import com.example.sis.enrollment.domain.RejectionReason;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;

/**
 * #59 atomic persistence boundary; PostgreSQL implementation is opt-in in the postgres profile.
 *
 * An approved adapter must resolve the actual Student/Offering references and
 * authoritative facts, enforce the unique pair and capacity atomically with the
 * insertion, and roll back all changes on failure. It must preserve historical
 * registrations on deactivation, including their occupancy contribution.
 *
 * A permitted EnrollmentPolicy result over an earlier snapshot is insufficient.
 * A simple check-then-insert or enrolledCount < capacity is not concurrency-safe.
 * AD-ENROLL-01 supplies the Offering row lock. Local READ COMMITTED/UTC/reference
 * addenda still require Arda confirmation and actual PostgreSQL race evidence. Authorization and
 * principal binding are separate required application boundaries.
 *
 * Generic reference parameters choose no database identifier representation.
 */
public interface AtomicEnrollmentPort<StudentReference, CourseOfferingReference> {
    /**
     * now must originate from the trusted server, not from a public request.
     * Report committed only after the atomic write actually commits; never
     * translate infrastructure failures into a successful policy assessment.
     */
    Result attempt(StudentReference student, CourseOfferingReference offering, Instant now);

    /** Distinct from a pure policy decision. This type alone provides no runtime integrity proof. */
    record Result(boolean created, Set<RejectionReason> rejections) {
        public Result {
            rejections = Set.copyOf(Objects.requireNonNull(rejections, "Rejections are required"));
            if (created != rejections.isEmpty()) {
                throw new IllegalArgumentException("Committed means no rejection; rejected requires a reason");
            }
        }

        public static Result committed() {
            return new Result(true, Set.of());
        }

        public static Result rejected(PolicyDecision decision) {
            return new Result(false, Objects.requireNonNull(decision, "Decision is required").rejections());
        }
    }
}

package com.example.sis.enrollment.application;

import com.example.sis.enrollment.domain.EnrollmentPolicy;
import java.time.Clock;
import java.util.Objects;

/**
 * #59 constructor-injected application orchestration. It deliberately opens no
 * transaction: AtomicEnrollmentPort owns final authoritative rule checks and
 * the write/commit boundary. No in-memory persistence or authentication fallback.
 */
public final class EnrollmentApplicationService<StudentReference, CourseOfferingReference> {
    private final EnrollmentFactsPort<StudentReference, CourseOfferingReference> facts;
    private final AtomicEnrollmentPort<StudentReference, CourseOfferingReference> atomic;
    private final Clock clock;

    public EnrollmentApplicationService(
            EnrollmentFactsPort<StudentReference, CourseOfferingReference> facts,
            AtomicEnrollmentPort<StudentReference, CourseOfferingReference> atomic, Clock clock) {
        this.facts = Objects.requireNonNull(facts, "Scoped facts port is required");
        this.atomic = Objects.requireNonNull(atomic, "Atomic persistence port is required");
        this.clock = Objects.requireNonNull(clock, "Trusted server clock is required");
    }

    /**
     * The caller MUST resolve and authorize student from the real principal
     * before calling. This method provides no authentication or role policy.
     * The command has no separate target Student and the result exposes no
     * enrollment record, conflicting owner or another Student's identifiers.
     */
    public EnrollmentOutcome enroll(
            StudentReference student, EnrollmentCommand<CourseOfferingReference> command) {
        Objects.requireNonNull(student, "Authorized Student reference is required");
        Objects.requireNonNull(command, "Enrollment command is required");
        var snapshot = Objects.requireNonNull(facts.load(student, command.offering()), "Resolved facts are required");
        // EnrollmentPolicy already reuses CourseOfferingPolicy; do not duplicate those rules.
        var decision = EnrollmentPolicy.evaluate(snapshot, clock.instant());
        if (!decision.permitted()) {
            return new EnrollmentOutcome(EnrollmentOutcome.Status.INELIGIBLE, decision.rejections());
        }
        // Use a fresh server instant, not the earlier snapshot's evaluation time.
        // The adapter still MUST recheck current facts and enforce concurrency.
        var result = Objects.requireNonNull(atomic.attempt(student, command.offering(), clock.instant()),
                "An actual atomic persistence result is required");
        return new EnrollmentOutcome(result.created() ? EnrollmentOutcome.Status.ENROLLED
                : EnrollmentOutcome.Status.PERSISTENCE_CONFLICT, result.rejections());
    }
}

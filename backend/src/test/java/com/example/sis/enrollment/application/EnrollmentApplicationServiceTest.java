package com.example.sis.enrollment.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.example.sis.course.domain.CourseStatus;
import com.example.sis.enrollment.domain.CourseOfferingConfiguration;
import com.example.sis.enrollment.domain.CourseOfferingState;
import com.example.sis.enrollment.domain.CourseOfferingStatus;
import com.example.sis.enrollment.domain.EnrollmentFacts;
import com.example.sis.enrollment.domain.PolicyDecision;
import com.example.sis.enrollment.domain.RejectionReason;
import com.example.sis.student.domain.StudentStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/** Scoped-port mocks verify orchestration only, never PostgreSQL or concurrency safety. */
@SuppressWarnings("unchecked")
class EnrollmentApplicationServiceTest {
    private static final Long BOUND_STUDENT = 42L;
    // Synthetic internal reference for this test only; not an Offering database/API ID decision.
    private static final String OFFERING = "synthetic-offering";
    private static final Instant START = Instant.parse("2026-12-14T09:00:00Z");
    private static final Instant NOW = START.plusSeconds(1);
    private static final Instant END = START.plusSeconds(3600);
    private final EnrollmentFactsPort<Long, String> facts = mock(EnrollmentFactsPort.class);
    private final AtomicEnrollmentPort<Long, String> atomic = mock(AtomicEnrollmentPort.class);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final EnrollmentCommand<String> command = new EnrollmentCommand<>(OFFERING);

    private static EnrollmentFacts eligible() {
        return new EnrollmentFacts(StudentStatus.ACTIVE, CourseStatus.ACTIVE,
                new CourseOfferingState(new CourseOfferingConfiguration(1, START, END),
                        CourseOfferingStatus.ACTIVE, true, true, 0), false);
    }

    private EnrollmentApplicationService<Long, String> service(Clock clock) {
        return new EnrollmentApplicationService<>(facts, atomic, clock);
    }

    @Test
    void explicitlyRegisteredSpringServiceUsesTheBoundPairAndRequiresACommittedPortResult() {
        when(facts.load(BOUND_STUDENT, OFFERING)).thenReturn(eligible());
        when(atomic.attempt(BOUND_STUDENT, OFFERING, NOW)).thenReturn(AtomicEnrollmentPort.Result.committed());
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(EnrollmentFactsPort.class, () -> facts);
            context.registerBean(AtomicEnrollmentPort.class, () -> atomic);
            context.registerBean(Clock.class, () -> clock);
            context.register(EnrollmentApplicationWiring.class);
            context.refresh();
            EnrollmentApplicationService<Long, String> service = context.getBean(EnrollmentApplicationService.class);
            var result = service.enroll(BOUND_STUDENT, command);
            assertEquals(EnrollmentOutcome.Status.ENROLLED, result.status());
            assertTrue(result.rejections().isEmpty());
        }
        var sequence = inOrder(facts, atomic);
        sequence.verify(facts).load(BOUND_STUDENT, OFFERING);
        sequence.verify(atomic).attempt(BOUND_STUDENT, OFFERING, NOW);
        verifyNoMoreInteractions(facts, atomic);
    }

    @Test
    void ineligibleStudentDoesNotReachTheAtomicWritePort() {
        var valid = eligible();
        when(facts.load(BOUND_STUDENT, OFFERING)).thenReturn(
                new EnrollmentFacts(StudentStatus.INACTIVE, valid.courseStatus(), valid.offering(), false));
        var result = service(clock).enroll(BOUND_STUDENT, command);
        assertEquals(EnrollmentOutcome.Status.INELIGIBLE, result.status());
        assertEquals(Set.of(RejectionReason.STUDENT_NOT_ACTIVE), result.rejections());
        verifyNoInteractions(atomic);
    }

    @ParameterizedTest
    @EnumSource(value = RejectionReason.class, names = {"OFFERING_FULL", "ALREADY_ENROLLED"})
    void finalCapacityOrDuplicateConflictIsPropagatedWithoutSuccess(RejectionReason reason) {
        when(facts.load(BOUND_STUDENT, OFFERING)).thenReturn(eligible());
        when(atomic.attempt(BOUND_STUDENT, OFFERING, NOW)).thenReturn(
                AtomicEnrollmentPort.Result.rejected(new PolicyDecision(Set.of(reason))));
        var result = service(clock).enroll(BOUND_STUDENT, command);
        assertEquals(EnrollmentOutcome.Status.PERSISTENCE_CONFLICT, result.status());
        assertEquals(Set.of(reason), result.rejections());
        verify(atomic).attempt(BOUND_STUDENT, OFFERING, NOW);
        verifyNoMoreInteractions(atomic);
    }

    @Test
    void initialPermissionDoesNotBypassALaterAtomicDenialOrReuseAnOldInstant() {
        var advancingClock = mock(Clock.class);
        when(advancingClock.instant()).thenReturn(NOW, END);
        when(facts.load(BOUND_STUDENT, OFFERING)).thenReturn(eligible());
        when(atomic.attempt(BOUND_STUDENT, OFFERING, END)).thenReturn(
                AtomicEnrollmentPort.Result.rejected(new PolicyDecision(Set.of(RejectionReason.ENROLLMENT_CLOSED))));
        var result = service(advancingClock).enroll(BOUND_STUDENT, command);
        assertEquals(EnrollmentOutcome.Status.PERSISTENCE_CONFLICT, result.status());
        assertEquals(Set.of(RejectionReason.ENROLLMENT_CLOSED), result.rejections());
        verify(atomic).attempt(BOUND_STUDENT, OFFERING, END);
        verify(advancingClock, times(2)).instant();
    }

    @Test
    void atomicPortFailureIsNeverConvertedIntoEnrollmentSuccess() {
        when(facts.load(BOUND_STUDENT, OFFERING)).thenReturn(eligible());
        var failure = new IllegalStateException("synthetic persistence failure");
        when(atomic.attempt(BOUND_STUDENT, OFFERING, NOW)).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service(clock).enroll(BOUND_STUDENT, command)));
        verify(atomic).attempt(BOUND_STUDENT, OFFERING, NOW);
    }

    @Test
    void missingAtomicReceiptCannotTurnAPermittedSnapshotIntoSuccess() {
        when(facts.load(BOUND_STUDENT, OFFERING)).thenReturn(eligible());
        assertThrows(NullPointerException.class, () -> service(clock).enroll(BOUND_STUDENT, command));
        verify(atomic).attempt(BOUND_STUDENT, OFFERING, NOW);
    }

    @Test
    void missingOrFailedScopedFactsDoNotAttemptAWrite() {
        assertThrows(NullPointerException.class, () -> service(clock).enroll(BOUND_STUDENT, command));
        var failure = new IllegalStateException("synthetic scoped read failure");
        when(facts.load(BOUND_STUDENT, OFFERING)).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service(clock).enroll(BOUND_STUDENT, command)));
        verifyNoInteractions(atomic);
    }
}

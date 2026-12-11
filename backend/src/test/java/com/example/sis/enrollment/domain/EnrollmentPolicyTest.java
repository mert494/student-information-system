package com.example.sis.enrollment.domain;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static com.example.sis.enrollment.domain.RejectionReason.*;

import com.example.sis.course.domain.CourseStatus;
import com.example.sis.student.domain.StudentStatus;
import java.time.Instant;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class EnrollmentPolicyTest {
    private static final Instant START = Instant.parse("2026-12-14T09:00:00Z");
    private static final Instant END = START.plusSeconds(3600);

    private static CourseOfferingState offering(int capacity, long occupied) {
        return new CourseOfferingState(new CourseOfferingConfiguration(capacity, START, END),
                CourseOfferingStatus.ACTIVE, true, true, occupied);
    }

    private static EnrollmentFacts facts(CourseOfferingState offering) {
        return new EnrollmentFacts(StudentStatus.ACTIVE, CourseStatus.ACTIVE, offering, false);
    }

    @Test
    void eligibleSnapshotIsPermittedWithoutMutatingOrReservingCapacity() {
        var offering = offering(10, 9);
        var facts = facts(offering);
        assertTrue(EnrollmentPolicy.evaluate(facts, START).permitted());
        assertEquals(9L, facts.offering().occupiedSeats());
        assertFalse(facts.alreadyEnrolled());
    }

    @ParameterizedTest
    @MethodSource("timeBoundaries")
    void enrollmentEvaluationKeepsTheApprovedOpeningAndClosingBoundaries(
            Instant now, Set<RejectionReason> expected) {
        assertEquals(expected, EnrollmentPolicy.evaluate(facts(offering(10, 0)), now).rejections());
    }

    static Stream<Arguments> timeBoundaries() {
        return Stream.of(arguments(START.minusNanos(1), Set.of(ENROLLMENT_NOT_OPEN)),
                arguments(START, Set.of()), arguments(START.plusNanos(1), Set.of()),
                arguments(END.minusNanos(1), Set.of()), arguments(END, Set.of(ENROLLMENT_CLOSED)),
                arguments(END.plusSeconds(1), Set.of(ENROLLMENT_CLOSED)));
    }

    @ParameterizedTest
    @MethodSource("inactiveStudents")
    void inactiveOrUnknownStudentStatusRejectsEnrollment(StudentStatus status) {
        var facts = new EnrollmentFacts(status, CourseStatus.ACTIVE, offering(10, 0), false);
        assertEquals(Set.of(STUDENT_NOT_ACTIVE), EnrollmentPolicy.evaluate(facts, START).rejections());
    }

    static Stream<Arguments> inactiveStudents() {
        return Stream.of(arguments(StudentStatus.INACTIVE), arguments((StudentStatus) null));
    }

    @ParameterizedTest
    @MethodSource("inactiveCourses")
    void inactiveOrUnknownCourseStatusRejectsEnrollment(CourseStatus status) {
        var facts = new EnrollmentFacts(StudentStatus.ACTIVE, status, offering(10, 0), false);
        assertEquals(Set.of(COURSE_NOT_ACTIVE), EnrollmentPolicy.evaluate(facts, START).rejections());
    }

    static Stream<Arguments> inactiveCourses() {
        return Stream.of(arguments(CourseStatus.INACTIVE), arguments((CourseStatus) null));
    }

    @ParameterizedTest
    @MethodSource("inactiveOfferings")
    void inactiveOrUnknownOfferingStatusRejectsNewEnrollment(CourseOfferingStatus status) {
        var active = offering(10, 0);
        var offering = new CourseOfferingState(active.configuration(), status, true, true, 0);
        assertEquals(Set.of(OFFERING_NOT_ACTIVE), EnrollmentPolicy.evaluate(facts(offering), START).rejections());
    }

    static Stream<Arguments> inactiveOfferings() {
        return Stream.of(arguments(CourseOfferingStatus.INACTIVE), arguments((CourseOfferingStatus) null));
    }

    @Test
    void existingEnrollmentForTheResolvedStudentOfferingPairIsRejected() {
        var facts = new EnrollmentFacts(StudentStatus.ACTIVE, CourseStatus.ACTIVE, offering(10, 0), true);
        assertEquals(Set.of(ALREADY_ENROLLED), EnrollmentPolicy.evaluate(facts, START).rejections());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 9, 10, 11})
    void fullOfferingsAreRejectedAndNonfullOfferingsPassTheSnapshotPolicy(long occupied) {
        var result = EnrollmentPolicy.evaluate(facts(offering(10, occupied)), START);
        assertEquals(occupied >= 10 ? Set.of(OFFERING_FULL) : Set.of(), result.rejections());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void nonpositiveCapacityCanNeverBecomeAValidEnrollmentSnapshot(int capacity) {
        assertEquals(Set.of(CAPACITY_NOT_POSITIVE),
                EnrollmentPolicy.evaluate(facts(offering(capacity, 0)), START).rejections());
    }

    @ParameterizedTest
    @MethodSource("unavailableReferences")
    void missingOrInvalidReferenceFactsMakeTheOfferingUnavailable(
            boolean term, boolean instructor, Set<RejectionReason> expected) {
        var valid = offering(10, 0);
        var offering = new CourseOfferingState(valid.configuration(), valid.status(), term, instructor, 0);
        assertEquals(expected, EnrollmentPolicy.evaluate(facts(offering), START).rejections());
    }

    static Stream<Arguments> unavailableReferences() {
        return Stream.of(arguments(false, true, Set.of(ACADEMIC_TERM_UNAVAILABLE)),
                arguments(true, false, Set.of(INSTRUCTOR_ASSIGNMENT_UNAVAILABLE)),
                arguments(false, false, Set.of(ACADEMIC_TERM_UNAVAILABLE, INSTRUCTOR_ASSIGNMENT_UNAVAILABLE)));
    }

    @Test
    void allIndependentRejectionsAreReturnedWithoutChoosingAnHttpErrorPriority() {
        var inactive = new CourseOfferingState(new CourseOfferingConfiguration(1, START, END),
                CourseOfferingStatus.INACTIVE, false, false, 1);
        var facts = new EnrollmentFacts(StudentStatus.INACTIVE, CourseStatus.INACTIVE, inactive, true);
        assertEquals(Set.of(STUDENT_NOT_ACTIVE, COURSE_NOT_ACTIVE, OFFERING_NOT_ACTIVE,
                ENROLLMENT_CLOSED, ACADEMIC_TERM_UNAVAILABLE, INSTRUCTOR_ASSIGNMENT_UNAVAILABLE,
                OFFERING_FULL, ALREADY_ENROLLED), EnrollmentPolicy.evaluate(facts, END).rejections());
        assertEquals(1L, inactive.occupiedSeats());
    }

    @Test
    void malformedDefinitionAndEligibilityFailuresAreReportedTogether() {
        var invalid = new CourseOfferingState(new CourseOfferingConfiguration(0, null, null),
                CourseOfferingStatus.INACTIVE, false, false, -1);
        var facts = new EnrollmentFacts(StudentStatus.INACTIVE, CourseStatus.INACTIVE, invalid, true);
        assertEquals(Set.of(STUDENT_NOT_ACTIVE, COURSE_NOT_ACTIVE, OFFERING_NOT_ACTIVE,
                CAPACITY_NOT_POSITIVE, ENROLLMENT_START_REQUIRED, ENROLLMENT_END_REQUIRED,
                ACADEMIC_TERM_UNAVAILABLE, INSTRUCTOR_ASSIGNMENT_UNAVAILABLE,
                INVALID_OCCUPANCY, ALREADY_ENROLLED), EnrollmentPolicy.evaluate(facts, START).rejections());
    }

    @Test
    void studentDeactivationDoesNotFreeSeatsOrEraseExistingRegistrationFacts() {
        var full = offering(1, 1);
        var inactiveStudent = new EnrollmentFacts(StudentStatus.INACTIVE, CourseStatus.ACTIVE, full, true);
        assertEquals(Set.of(STUDENT_NOT_ACTIVE, OFFERING_FULL, ALREADY_ENROLLED),
                EnrollmentPolicy.evaluate(inactiveStudent, START).rejections());
        assertEquals(1L, full.occupiedSeats());
        assertTrue(inactiveStudent.alreadyEnrolled());
    }

    @Test
    void deactivatedOfferingRejectsNewEnrollmentWhileRetainingOccupancy() {
        var inactive = offering(2, 1).deactivate();
        assertEquals(Set.of(OFFERING_NOT_ACTIVE), EnrollmentPolicy.evaluate(facts(inactive), START).rejections());
        assertEquals(1L, inactive.occupiedSeats());
    }

    @Test
    void twoAssessmentsOfTheSameLastSeatCanBothPassAndDoNotProvideConcurrencySafety() {
        var lastSeat = offering(1, 0);
        assertTrue(EnrollmentPolicy.evaluate(facts(lastSeat), START).permitted());
        assertTrue(EnrollmentPolicy.evaluate(facts(lastSeat), START).permitted());
        assertEquals(0L, lastSeat.occupiedSeats());
        // No write/seat reservation occurred. Only an approved atomic adapter can enforce this.
    }

    @Test
    void missingOfferingAndInactiveStudentAreBothRejected() {
        var facts = new EnrollmentFacts(StudentStatus.INACTIVE, CourseStatus.ACTIVE, null, false);
        assertEquals(Set.of(STUDENT_NOT_ACTIVE, OFFERING_REQUIRED), EnrollmentPolicy.evaluate(facts, START).rejections());
    }

    @Test
    void missingFactsOrEvaluationInstantCannotAcquireAnImplicitDefault() {
        assertThrows(NullPointerException.class, () -> EnrollmentPolicy.evaluate(null, START));
        assertThrows(NullPointerException.class, () -> EnrollmentPolicy.evaluate(facts(offering(10, 0)), null));
    }
}

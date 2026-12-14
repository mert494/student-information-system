package com.example.sis.enrollment.domain;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static com.example.sis.enrollment.domain.RejectionReason.*;

import com.example.sis.course.domain.CourseStatus;
import java.time.Instant;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class CourseOfferingPolicyTest {
    private static final Instant START = Instant.parse("2026-12-14T09:00:00Z");
    private static final Instant END = START.plusSeconds(3600);

    private static CourseOfferingConfiguration configuration(Integer capacity) {
        return new CourseOfferingConfiguration(capacity, START, END);
    }

    private static CourseOfferingState offering(CourseOfferingConfiguration configuration, long count) {
        return new CourseOfferingState(configuration, CourseOfferingStatus.ACTIVE, true, true, count);
    }

    @Test
    void activeCoursePositiveCapacityAndIncreasingInstantsPassNewOfferingDefinitionChecks() {
        assertTrue(CourseOfferingPolicy.validateNewOffering(CourseStatus.ACTIVE, configuration(10)).permitted());
    }

    @ParameterizedTest
    @MethodSource("invalidCapacities")
    void missingOrNonpositiveCapacityRejectsBothDefinitionAndEnrollment(
            Integer capacity, RejectionReason reason) {
        var configuration = configuration(capacity);
        assertEquals(Set.of(reason), CourseOfferingPolicy.validateNewOffering(CourseStatus.ACTIVE, configuration).rejections());
        assertEquals(Set.of(reason), CourseOfferingPolicy.evaluateForEnrollment(
                CourseStatus.ACTIVE, offering(configuration, 0), START).rejections());
    }

    static Stream<Arguments> invalidCapacities() {
        return Stream.of(arguments(null, CAPACITY_REQUIRED), arguments(0, CAPACITY_NOT_POSITIVE),
                arguments(-1, CAPACITY_NOT_POSITIVE), arguments(Integer.MIN_VALUE, CAPACITY_NOT_POSITIVE));
    }

    @Test
    void noAdditionalAcademicMaximumIsInventedWithinTheInternalIntegerInput() {
        var configuration = configuration(Integer.MAX_VALUE);
        assertTrue(CourseOfferingPolicy.validateNewOffering(CourseStatus.ACTIVE, configuration).permitted());
        assertTrue(CourseOfferingPolicy.evaluateForEnrollment(CourseStatus.ACTIVE,
                offering(configuration, Integer.MAX_VALUE - 1L), START).permitted());
    }

    @ParameterizedTest
    @MethodSource("invalidWindows")
    void missingOrNonincreasingTimestampsAreRejectedBeforeAvailability(
            Instant start, Instant end, Set<RejectionReason> expected) {
        var configuration = new CourseOfferingConfiguration(10, start, end);
        assertEquals(expected, CourseOfferingPolicy.validateNewOffering(CourseStatus.ACTIVE, configuration).rejections());
        assertEquals(expected, CourseOfferingPolicy.evaluateForEnrollment(
                CourseStatus.ACTIVE, offering(configuration, 0), START).rejections());
    }

    static Stream<Arguments> invalidWindows() {
        return Stream.of(
                arguments(null, END, Set.of(ENROLLMENT_START_REQUIRED)),
                arguments(START, null, Set.of(ENROLLMENT_END_REQUIRED)),
                arguments(null, null, Set.of(ENROLLMENT_START_REQUIRED, ENROLLMENT_END_REQUIRED)),
                arguments(START, START, Set.of(INVALID_ENROLLMENT_WINDOW)),
                arguments(START, START.minusNanos(1), Set.of(INVALID_ENROLLMENT_WINDOW)));
    }

    @ParameterizedTest
    @MethodSource("inactiveCourses")
    void newOfferingRequiresAnActiveCourse(CourseStatus status) {
        assertEquals(Set.of(COURSE_NOT_ACTIVE),
                CourseOfferingPolicy.validateNewOffering(status, configuration(10)).rejections());
    }

    static Stream<Arguments> inactiveCourses() {
        return Stream.of(arguments(CourseStatus.INACTIVE), arguments((CourseStatus) null));
    }

    @ParameterizedTest
    @MethodSource("timeBoundaries")
    void openingIsInclusiveAndClosingIsExclusiveAtNanosecondBoundaries(
            Instant now, Set<RejectionReason> expected) {
        var result = CourseOfferingPolicy.evaluateForEnrollment(
                CourseStatus.ACTIVE, offering(configuration(10), 0), now);
        assertEquals(expected, result.rejections());
        assertEquals(expected.isEmpty(), result.permitted());
    }

    static Stream<Arguments> timeBoundaries() {
        return Stream.of(arguments(START.minusNanos(1), Set.of(ENROLLMENT_NOT_OPEN)),
                arguments(START, Set.of()), arguments(START.plusNanos(1), Set.of()),
                arguments(END.minusNanos(1), Set.of()), arguments(END, Set.of(ENROLLMENT_CLOSED)),
                arguments(END.plusNanos(1), Set.of(ENROLLMENT_CLOSED)));
    }

    @ParameterizedTest
    @MethodSource("inactiveOfferings")
    void inactiveOrMissingStatusCannotBeAvailable(CourseOfferingStatus status) {
        var offering = new CourseOfferingState(configuration(10), status, true, true, 0);
        assertEquals(Set.of(OFFERING_NOT_ACTIVE),
                CourseOfferingPolicy.evaluateForEnrollment(CourseStatus.ACTIVE, offering, START).rejections());
    }

    static Stream<Arguments> inactiveOfferings() {
        return Stream.of(arguments(CourseOfferingStatus.INACTIVE), arguments((CourseOfferingStatus) null));
    }

    @ParameterizedTest
    @MethodSource("unavailableReferences")
    void availabilityRequiresAuthoritativelyValidTermAndInstructor(
            boolean term, boolean instructor, Set<RejectionReason> expected) {
        var offering = new CourseOfferingState(configuration(10), CourseOfferingStatus.ACTIVE, term, instructor, 0);
        assertEquals(expected, CourseOfferingPolicy.evaluateForEnrollment(CourseStatus.ACTIVE, offering, START).rejections());
    }

    static Stream<Arguments> unavailableReferences() {
        return Stream.of(arguments(false, true, Set.of(ACADEMIC_TERM_UNAVAILABLE)),
                arguments(true, false, Set.of(INSTRUCTOR_ASSIGNMENT_UNAVAILABLE)),
                arguments(false, false, Set.of(ACADEMIC_TERM_UNAVAILABLE, INSTRUCTOR_ASSIGNMENT_UNAVAILABLE)));
    }

    @ParameterizedTest
    @MethodSource("occupancyBoundaries")
    void capacityComparisonDistinguishesAvailableFullAndAlreadyOversubscribedSnapshots(
            long count, boolean full) {
        var decision = CourseOfferingPolicy.evaluateForEnrollment(
                CourseStatus.ACTIVE, offering(configuration(10), count), START);
        assertEquals(full ? Set.of(OFFERING_FULL) : Set.of(), decision.rejections());
    }

    static Stream<Arguments> occupancyBoundaries() {
        return Stream.of(arguments(0L, false), arguments(9L, false), arguments(10L, true),
                arguments(11L, true), arguments(Long.MAX_VALUE, true));
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, Long.MIN_VALUE})
    void negativeOccupancyIsNotTreatedAsAnAvailableSeat(long count) {
        assertEquals(Set.of(INVALID_OCCUPANCY), CourseOfferingPolicy.evaluateForEnrollment(
                CourseStatus.ACTIVE, offering(configuration(10), count), START).rejections());
    }

    @Test
    void deactivationChangesOnlyStatusAndNeverResetsHistoricalOccupancy() {
        var original = offering(configuration(10), 4);
        var inactive = original.deactivate();
        assertEquals(CourseOfferingStatus.ACTIVE, original.status());
        assertEquals(CourseOfferingStatus.INACTIVE, inactive.status());
        assertSame(original.configuration(), inactive.configuration());
        assertEquals(original.validAcademicTerm(), inactive.validAcademicTerm());
        assertEquals(original.validInstructorAssignment(), inactive.validInstructorAssignment());
        assertEquals(4L, inactive.occupiedSeats());
        assertEquals(Set.of(OFFERING_NOT_ACTIVE), CourseOfferingPolicy.evaluateForEnrollment(
                CourseStatus.ACTIVE, inactive, START).rejections());
        assertEquals(inactive, inactive.deactivate());
    }

    @Test
    void deactivationDoesNotInventOrRepairMissingReferenceFacts() {
        var original = new CourseOfferingState(configuration(10), CourseOfferingStatus.ACTIVE, false, false, 3);
        var inactive = original.deactivate();
        assertFalse(inactive.validAcademicTerm());
        assertFalse(inactive.validInstructorAssignment());
        assertEquals(3L, inactive.occupiedSeats());
    }

    @Test
    void missingOfferingOrConfigurationFailsClosedWithoutInventedDefaults() {
        assertEquals(Set.of(OFFERING_REQUIRED),
                CourseOfferingPolicy.evaluateForEnrollment(CourseStatus.ACTIVE, null, START).rejections());
        assertEquals(Set.of(CONFIGURATION_REQUIRED),
                CourseOfferingPolicy.validateNewOffering(CourseStatus.ACTIVE, null).rejections());
        assertEquals(Set.of(CONFIGURATION_REQUIRED), CourseOfferingPolicy.evaluateForEnrollment(
                CourseStatus.ACTIVE, offering(null, 0), START).rejections());
    }

    @Test
    void evaluationRequiresAnExplicitInstantInsteadOfReadingASystemClock() {
        assertThrows(NullPointerException.class,
                () -> CourseOfferingPolicy.evaluateForEnrollment(CourseStatus.ACTIVE, offering(configuration(10), 0), null));
    }

    @Test
    void offeringStatusUsesOnlyTheApprovedInternalValues() {
        assertEquals(Set.of(CourseOfferingStatus.ACTIVE, CourseOfferingStatus.INACTIVE),
                Set.of(CourseOfferingStatus.values()));
        assertThrows(IllegalArgumentException.class, () -> CourseOfferingStatus.valueOf("DELETED"));
    }
}

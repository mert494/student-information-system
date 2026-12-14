package com.example.sis.enrollment.domain;

/**
 * Trusted application snapshot, not a JPA entity. Reference facts must come
 * from authoritative term/instructor resolution, never unchecked client flags.
 * Occupied seats include existing registrations even if their Student becomes
 * inactive; no cancellation/withdrawal workflow is invented here.
 */
public record CourseOfferingState(
        CourseOfferingConfiguration configuration, CourseOfferingStatus status,
        boolean validAcademicTerm, boolean validInstructorAssignment, long occupiedSeats) {

    /**
     * Deactivation changes status only. It does not reset occupancy or provide
     * any history-deletion operation. Persisted record retention remains the
     * responsibility of the future reviewed persistence adapter.
     */
    public CourseOfferingState deactivate() {
        return new CourseOfferingState(configuration, CourseOfferingStatus.INACTIVE,
                validAcademicTerm, validInstructorAssignment, occupiedSeats);
    }
}

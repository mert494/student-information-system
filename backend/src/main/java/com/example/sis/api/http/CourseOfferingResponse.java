package com.example.sis.api.http;
import com.example.sis.enrollment.domain.CourseOfferingStatus;
import com.example.sis.enrollment.persistence.CourseOffering;
import java.time.Instant;
/** Proposed wire names; explicit ID/Instant projection, never a JPA response. */
public record CourseOfferingResponse(Long id,Long courseId,Long termId,Long instructorId,Integer capacity,
        Instant enrollmentStart,Instant enrollmentEnd,CourseOfferingStatus status) {
    static CourseOfferingResponse from(CourseOffering offering) {
        return new CourseOfferingResponse(offering.getId(),offering.getCourse().getId(),offering.getTerm().getId(),
                offering.getInstructor().getId(),offering.getCapacity(),offering.getEnrollmentStart(),offering.getEnrollmentEnd(),offering.getStatus());
    }
}

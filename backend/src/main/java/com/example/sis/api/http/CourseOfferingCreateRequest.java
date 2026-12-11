package com.example.sis.api.http;
import com.example.sis.enrollment.domain.CourseOfferingStatus;
import java.time.Instant;
import java.util.Objects;
/** Proposed Offering wire field names pending final architecture reconciliation. */
public record CourseOfferingCreateRequest(Long courseId,Long termId,Long instructorId,Integer capacity,
        Instant enrollmentStart,Instant enrollmentEnd,CourseOfferingStatus status) {
    public CourseOfferingCreateRequest {
        if(courseId==null || courseId<=0 || termId==null || termId<=0 || instructorId==null || instructorId<=0)
            throw new IllegalArgumentException("Positive existing references are required");
        if(capacity==null || capacity<=0)throw new IllegalArgumentException("Positive integer capacity is required");
        Objects.requireNonNull(enrollmentStart,"Enrollment start is required");
        Objects.requireNonNull(enrollmentEnd,"Enrollment end is required");
        Objects.requireNonNull(status,"Offering status is required");
        if(!enrollmentEnd.isAfter(enrollmentStart))throw new IllegalArgumentException("Enrollment end must be after start");
    }
}

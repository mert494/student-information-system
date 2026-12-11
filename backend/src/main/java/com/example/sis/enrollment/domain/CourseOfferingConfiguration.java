package com.example.sis.enrollment.domain;

import java.time.Instant;

/**
 * Immutable policy input for #58/#59. Invalid/missing values can be assessed
 * together by CourseOfferingPolicy. Integer is internal, not an API/SQL type
 * or an additional academic maximum. Instants require no assumed local timezone.
 */
public record CourseOfferingConfiguration(
        Integer capacity, Instant enrollmentStart, Instant enrollmentEnd) {
}

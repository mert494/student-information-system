package com.example.sis.enrollment.domain;

import com.example.sis.course.domain.CourseStatus;
import com.example.sis.student.domain.StudentStatus;

/**
 * Facts for one resolved Student/CourseOffering pair. The adapter must resolve
 * current statuses, authoritative occupancy and pair-specific duplication.
 * No Student/Offering/Instructor/Term identifier type or security binding is selected.
 */
public record EnrollmentFacts(
        StudentStatus studentStatus, CourseStatus courseStatus,
        CourseOfferingState offering, boolean alreadyEnrolled) {
}

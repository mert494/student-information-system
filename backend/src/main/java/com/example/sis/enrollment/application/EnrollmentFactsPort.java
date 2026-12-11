package com.example.sis.enrollment.application;

import com.example.sis.enrollment.domain.EnrollmentFacts;

/**
 * #59 read facts for exactly the already-authorized Student/Offering pair.
 * No cross-student listing, enrollment records or public request flags.
 * These preliminary facts cannot replace the atomic port's final rechecks.
 */
@FunctionalInterface
public interface EnrollmentFactsPort<StudentReference, CourseOfferingReference> {
    EnrollmentFacts load(StudentReference student, CourseOfferingReference offering);
}

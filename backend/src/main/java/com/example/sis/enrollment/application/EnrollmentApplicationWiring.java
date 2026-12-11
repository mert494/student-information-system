package com.example.sis.enrollment.application;

import java.time.Clock;
import org.springframework.context.annotation.Bean;

/**
 * #59 explicit Spring integration. Import/register this class only when real
 * facts/atomic adapters and a trusted Clock bean exist. It intentionally has
 * no component stereotype, so scanning cannot activate an unimplemented
 * persistence feature or break the current DB-free default profile.
 */
public final class EnrollmentApplicationWiring {
    @Bean
    public <StudentReference, CourseOfferingReference>
            EnrollmentApplicationService<StudentReference, CourseOfferingReference> enrollmentApplicationService(
                    EnrollmentFactsPort<StudentReference, CourseOfferingReference> facts,
                    AtomicEnrollmentPort<StudentReference, CourseOfferingReference> atomic, Clock clock) {
        return new EnrollmentApplicationService<>(facts, atomic, clock);
    }
}

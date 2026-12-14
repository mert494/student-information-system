package com.example.sis.enrollment.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;

/** No delete or detached update API. Capacity/status changes require the service row lock. */
public interface CourseOfferingRepository extends Repository<CourseOffering, Long> {
    CourseOffering saveAndFlush(CourseOffering offering);
    @EntityGraph(attributePaths = {"course", "term", "instructor"})
    java.util.List<CourseOffering> findAll();
    @EntityGraph(attributePaths = {"course", "term", "instructor"})
    Optional<CourseOffering> findById(Long id);
}

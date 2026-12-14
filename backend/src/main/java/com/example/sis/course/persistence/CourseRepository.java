package com.example.sis.course.persistence;

import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseRepository extends JpaRepository<Course, Long> {
    @Override
    @EntityGraph(attributePaths = "department")
    List<Course> findAll();

    @Override
    @EntityGraph(attributePaths = "department")
    Optional<Course> findById(Long id);
}

package com.example.sis.student.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/** Internal repository. Database constraints arbitrate duplicate races. */
public interface StudentRepository extends JpaRepository<Student, Long> {
}

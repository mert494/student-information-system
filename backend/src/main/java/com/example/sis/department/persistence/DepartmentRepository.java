package com.example.sis.department.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/** No name/code uniqueness query or policy is inferred. */
public interface DepartmentRepository extends JpaRepository<Department, Long> {
}

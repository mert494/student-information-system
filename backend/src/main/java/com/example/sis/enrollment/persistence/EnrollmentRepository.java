package com.example.sis.enrollment.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** No unrestricted listing, deleting or non-atomic save operation. */
public interface EnrollmentRepository extends Repository<Enrollment, Long> {
    Optional<Enrollment> findByIdAndStudent_Id(Long id, Long studentId);
    List<Enrollment> findAllByStudent_Id(Long studentId);
}

package com.example.sis.enrollment.persistence;

import java.util.Optional;
import org.springframework.data.repository.Repository;

/** Lookup only. Academic provisioning and identity/account mapping are separate decisions. */
public interface AcademicTermRepository extends Repository<AcademicTerm, Long> {
    Optional<AcademicTerm> findById(Long id);
}

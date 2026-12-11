package com.example.sis.department.persistence;

import java.util.Objects;
import java.util.Optional;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Minimal internal provisioning/read; no public HTTP or delete operation. */
@Service
@Profile("postgres")
public class DepartmentPersistenceService {
    private final DepartmentRepository repository;

    public DepartmentPersistenceService(DepartmentRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public Department create(String name) {
        return repository.saveAndFlush(Department.create(name));
    }

    /** Internal lookup catalog; no name/code uniqueness, ordering or public DTO policy. */
    @Transactional(readOnly = true)
    public List<Department> list() {
        return List.copyOf(repository.findAll());
    }

    @Transactional(readOnly = true)
    public Optional<Department> find(Long id) {
        return repository.findById(Objects.requireNonNull(id, "Department ID is required"));
    }
}

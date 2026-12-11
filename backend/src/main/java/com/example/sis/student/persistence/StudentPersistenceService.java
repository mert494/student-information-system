package com.example.sis.student.persistence;

import com.example.sis.student.domain.StudentStatus;
import com.example.sis.student.application.StudentUpdateCommand;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Approved persistence only. Authorization and HTTP remain separate contracts. */
@Service
@Profile("postgres")
public class StudentPersistenceService {
    private final StudentRepository repository;

    public StudentPersistenceService(StudentRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public Student create(String number, String first, String last, String email, StudentStatus status) {
        return repository.saveAndFlush(Student.create(number, first, last, email, status));
    }

    @Transactional(readOnly = true)
    public Optional<Student> find(Long id) {
        return repository.findById(Objects.requireNonNull(id, "Student ID is required"));
    }

    /** Internal persisted list, including inactive records; no API ordering/paging policy. */
    @Transactional(readOnly = true)
    public List<Student> list() {
        return List.copyOf(repository.findAll());
    }

    /** Resolve omission first, then reuse the entity's all-fields-before-mutation validation. */
    @Transactional
    public Optional<Student> updatePartial(Long id, StudentUpdateCommand command) {
        Objects.requireNonNull(id, "Student ID is required");
        Objects.requireNonNull(command, "Student update command is required");
        return repository.findById(id).map(student -> {
            if (!command.hasChanges()) {
                return student;
            }
            student.updateDetails(command.firstName().orElse(student.getFirstName()),
                    command.lastName().orElse(student.getLastName()),
                    command.email().orElse(student.getEmail()),
                    command.status().orElse(student.getStatus()));
            return repository.saveAndFlush(student);
        });
    }

    @Transactional
    public Optional<Student> updateDetails(Long id, String first, String last, String email, StudentStatus status) {
        return repository.findById(Objects.requireNonNull(id, "Student ID is required")).map(student -> {
            student.updateDetails(first, last, email, status);
            return repository.saveAndFlush(student);
        });
    }

    @Transactional
    public Optional<Student> updateStatus(Long id, StudentStatus status) {
        return repository.findById(Objects.requireNonNull(id, "Student ID is required")).map(student -> {
            student.changeStatus(status);
            return repository.saveAndFlush(student);
        });
    }
}

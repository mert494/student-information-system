package com.example.sis.student.application;

import com.example.sis.application.FieldUpdate;
import com.example.sis.student.domain.StudentStatus;
import java.util.Objects;

/**
 * #57 internal partial update. An immutable field is never a writable slot,
 * even when its submitted value equals the current value. Future HTTP binding
 * must whitelist fields and reject unknown names under Arda's approved contract.
 */
public record StudentUpdateCommand(
        FieldUpdate<String> studentNumber, FieldUpdate<String> firstName,
        FieldUpdate<String> lastName, FieldUpdate<String> email, FieldUpdate<StudentStatus> status) {
    public StudentUpdateCommand {
        Objects.requireNonNull(studentNumber, "Student Number presence is required");
        Objects.requireNonNull(firstName, "First Name presence is required");
        Objects.requireNonNull(lastName, "Last Name presence is required");
        Objects.requireNonNull(email, "Email presence is required");
        Objects.requireNonNull(status, "Status presence is required");
        if (studentNumber.provided()) {
            throw new IllegalArgumentException("Student Number is immutable");
        }
    }

    public boolean hasChanges() {
        return firstName.provided() || lastName.provided() || email.provided() || status.provided();
    }
}

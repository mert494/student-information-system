package com.example.sis.api.contract;

import com.example.sis.student.domain.StudentStatus;

/** AD-API-01 projection; no JPA entity or email comparison key. Wire names are provisional. */
public record StudentResponse(
        Long id, String studentNumber, String firstName, String lastName, String email, StudentStatus status) {
}

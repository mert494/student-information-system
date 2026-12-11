package com.example.sis.api.contract;

import com.example.sis.student.domain.StudentStatus;
import com.example.sis.student.validation.StudentNormalizationService;

/** AD-API-01 request only. Camel-case wire names/status spelling remain provisional. */
public record StudentCreateRequest(
        String studentNumber, String firstName, String lastName, String email, StudentStatus status) {
    public StudentCreateRequest {
        var values = StudentNormalizationService.normalize(studentNumber, firstName, lastName, email, status);
        studentNumber = values.studentNumber();
        firstName = values.firstName();
        lastName = values.lastName();
        email = values.email();
        status = values.status();
    }
}

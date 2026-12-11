package com.example.sis.api.contract;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import tools.jackson.core.JacksonException;

/**
 * Reusable but not registered as global advice. Future approved controllers must
 * translate known application validation/not-found/business failures to ApiFailure.
 * Unknown exceptions are 500; their messages, causes and traces are never serialized.
 */
public final class ApiExceptionMapper {
    public ResponseEntity<ApiErrorResponse> map(Exception failure, UUID trustedRequestId) {
        Objects.requireNonNull(failure, "Failure is required");
        UUID id = trustedRequestId == null ? UUID.randomUUID() : trustedRequestId;
        ApiFailure.Kind kind = ApiFailure.Kind.UNEXPECTED;
        List<String> details = List.of();
        if (failure instanceof ApiFailure typed) {
            kind = typed.kind();
            if (typed.violation() != null) {
                details = List.of(typed.violation().name());
            }
        } else if (failure instanceof JacksonException || failure instanceof HttpMessageNotReadableException) {
            kind = ApiFailure.Kind.VALIDATION;
        } else if (failure instanceof DataIntegrityViolationException integrity
                && integrity.getMostSpecificCause() instanceof SQLException sql
                && "23505".equals(sql.getSQLState())) {
            kind = ApiFailure.Kind.CONFLICT;
        }
        var body = new ApiErrorResponse(kind.code(), kind.safeMessage(), details, id.toString());
        return ResponseEntity.status(kind.status()).body(body);
    }
}

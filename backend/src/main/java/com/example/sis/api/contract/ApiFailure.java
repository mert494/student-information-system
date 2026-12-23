package com.example.sis.api.contract;

import java.util.Objects;

/**
 * Typed boundary failure. Status categories are AD-API-01 approved; code values,
 * safe messages and detail tokens are provisional local choices, not a final public schema.
 */
public final class ApiFailure extends RuntimeException {
    public enum Kind {
        VALIDATION(400, "VALIDATION_ERROR", "Request validation failed"),
        UNAUTHENTICATED(401, "UNAUTHENTICATED", "Authentication is required"),
        FORBIDDEN(403, "FORBIDDEN", "Access is forbidden"),
        NOT_FOUND(404, "NOT_FOUND", "Resource was not found"),
        CONFLICT(409, "CONFLICT", "Request conflicts with existing state"),
        INVALID_STATE(409, "INVALID_STATE", "Operation is invalid in the current state"),
        PRECONDITION_REQUIRED(428, "PRECONDITION_REQUIRED", "Current Grade version is required"),
        UNEXPECTED(500, "INTERNAL_ERROR", "An unexpected error occurred");

        private final int status;
        private final String code;
        private final String safeMessage;

        Kind(int status, String code, String safeMessage) {
            this.status = status;
            this.code = code;
            this.safeMessage = safeMessage;
        }

        public int status() { return status; }
        public String code() { return code; }
        public String safeMessage() { return safeMessage; }
    }

    public enum Violation {
        MALFORMED_JSON,
        EXPECTED_OBJECT,
        UNKNOWN_FIELD,
        IMMUTABLE_FIELD,
        REQUIRED_FIELD,
        INVALID_TYPE,
        INVALID_VALUE
    }

    private final Kind kind;
    private final Violation violation;

    public ApiFailure(Kind kind) {
        this(kind, null);
    }

    private ApiFailure(Kind kind, Violation violation) {
        super(Objects.requireNonNull(kind, "Failure kind is required").safeMessage());
        this.kind = kind;
        this.violation = violation;
    }

    public static ApiFailure invalid(Violation violation) {
        return new ApiFailure(Kind.VALIDATION, Objects.requireNonNull(violation, "Violation is required"));
    }

    public Kind kind() { return kind; }
    public Violation violation() { return violation; }
}

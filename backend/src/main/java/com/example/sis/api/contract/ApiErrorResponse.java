package com.example.sis.api.contract;

import java.util.List;
import java.util.Objects;

/**
 * AD-API-01 fields. List-of-safe-tokens details and UUID-shaped requestId are
 * provisional representations. No exception, SQL constraint name or entity is included.
 */
public record ApiErrorResponse(String code, String message, List<String> details, String requestId) {
    public ApiErrorResponse {
        Objects.requireNonNull(code, "Code is required");
        Objects.requireNonNull(message, "Message is required");
        details = List.copyOf(Objects.requireNonNull(details, "Details are required"));
        Objects.requireNonNull(requestId, "Request ID is required");
    }
}

package com.example.sis.api.contract;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.mock;

import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageNotReadableException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

class ApiExceptionMapperTest {
    private final ApiExceptionMapper mapper = new ApiExceptionMapper();
    private final JsonMapper json = JsonMapper.builder().build();
    private static final UUID REQUEST = UUID.fromString("6e18a2aa-fb7c-4b9c-8be8-859cc53be5c3");

    @ParameterizedTest
    @MethodSource("approvedStatuses")
    void typedFailuresMapOnlyToTheApprovedStatusCategory(ApiFailure.Kind kind, int expected) {
        var response = mapper.map(new ApiFailure(kind), REQUEST);
        assertEquals(expected, response.getStatusCode().value());
        assertEquals(REQUEST.toString(), response.getBody().requestId());
        assertEquals(kind.code(), response.getBody().code());
        assertTrue(response.getBody().details().isEmpty());
    }

    static Stream<Arguments> approvedStatuses() {
        return Stream.of(arguments(ApiFailure.Kind.VALIDATION, 400), arguments(ApiFailure.Kind.UNAUTHENTICATED, 401),
                arguments(ApiFailure.Kind.FORBIDDEN, 403), arguments(ApiFailure.Kind.NOT_FOUND, 404),
                arguments(ApiFailure.Kind.CONFLICT, 409), arguments(ApiFailure.Kind.INVALID_STATE,409),
                arguments(ApiFailure.Kind.PRECONDITION_REQUIRED,428), arguments(ApiFailure.Kind.UNEXPECTED, 500));
    }

    @Test
    void validationDetailsAreSafeImmutableTokensAndRequestContextIdIsStable() {
        var first = mapper.map(ApiFailure.invalid(ApiFailure.Violation.UNKNOWN_FIELD), REQUEST).getBody();
        var second = mapper.map(ApiFailure.invalid(ApiFailure.Violation.REQUIRED_FIELD), REQUEST).getBody();
        assertEquals(REQUEST.toString(), first.requestId());
        assertEquals(first.requestId(), second.requestId());
        assertEquals(List.of("UNKNOWN_FIELD"), first.details());
        assertThrows(UnsupportedOperationException.class, () -> first.details().clear());
        var body = json.readTree(json.writeValueAsString(first));
        assertEquals(Set.of("code", "message", "details", "requestId"), Set.copyOf(body.propertyNames()));
    }

    @Test
    void unexpectedFailuresExposeNeitherMessagesCausesStackTracesNorCredentials() {
        var error = new IllegalArgumentException("PRIVATE jdbc:postgresql://host/db password=DO_NOT_LEAK",
                new RuntimeException("SQL_TRACE_AND_TOKEN"));
        var response = mapper.map(error, REQUEST);
        assertEquals(500, response.getStatusCode().value());
        String body = json.writeValueAsString(response.getBody());
        for (String unsafe : List.of("PRIVATE", "jdbc:", "password", "DO_NOT_LEAK", "SQL_TRACE", "stackTrace")) {
            assertFalse(body.contains(unsafe));
        }
        assertEquals("INTERNAL_ERROR", response.getBody().code());
    }

    @Test
    void realUniqueSqlStateGetsGeneric409WithoutLeakingConstraintOrOwnerDetails() {
        var error = new DataIntegrityViolationException("PRIVATE owner=other-student",
                new SQLException("password=DO_NOT_LEAK constraint uq_student_email_normalized", "23505"));
        var response = mapper.map(error, REQUEST);
        assertEquals(409, response.getStatusCode().value());
        String body = json.writeValueAsString(response.getBody());
        assertFalse(body.contains("PRIVATE"));
        assertFalse(body.contains("other-student"));
        assertFalse(body.contains("uq_student_email_normalized"));
        assertFalse(body.contains("DO_NOT_LEAK"));
    }

    @Test
    void unrecognizedIntegrityFailureRemains500RatherThanInventingABusinessConflict() {
        var error = new DataIntegrityViolationException("PRIVATE", new SQLException("password=PRIVATE", "23502"));
        var response = mapper.map(error, REQUEST);
        assertEquals(500, response.getStatusCode().value());
        assertFalse(json.writeValueAsString(response.getBody()).contains("PRIVATE"));
    }

    @Test
    void malformedJsonAndMvcInputFailuresMapTo400WithoutEchoingInput() {
        var parserFailure = assertThrows(JacksonException.class, () -> json.readTree("{PRIVATE_INPUT"));
        var inputFailure = new HttpMessageNotReadableException("PRIVATE_INPUT", mock(HttpInputMessage.class));
        for (var error : List.of(parserFailure, inputFailure)) {
            var response = mapper.map(error, REQUEST);
            assertEquals(400, response.getStatusCode().value());
            assertFalse(json.writeValueAsString(response.getBody()).contains("PRIVATE_INPUT"));
        }
    }

    @Test
    void absentServerCorrelationIdGeneratesFreshOpaqueIdsWithoutUsingExceptionText() {
        var first = mapper.map(new RuntimeException("untrusted-request-id"), null).getBody();
        var second = mapper.map(new RuntimeException("untrusted-request-id"), null).getBody();
        assertNotNull(UUID.fromString(first.requestId()));
        assertNotEquals(first.requestId(), second.requestId());
        assertFalse(first.requestId().contains("untrusted"));
    }
}

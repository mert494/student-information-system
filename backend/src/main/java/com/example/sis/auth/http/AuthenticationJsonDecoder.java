package com.example.sis.auth.http;
import com.example.sis.api.contract.ApiFailure;
import java.util.Set;
import tools.jackson.core.*;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;
/** Strict JSON boundary: no coercion, duplicates, trailing values, extra roles/IDs or aliases. */
public final class AuthenticationJsonDecoder {
    private final JsonMapper mapper=JsonMapper.builder(JsonFactory.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    public LoginRequest login(String body) {
        if(body==null || body.isBlank()) throw ApiFailure.invalid(ApiFailure.Violation.REQUIRED_FIELD);
        JsonNode node;
        try {node=mapper.readTree(body);} catch(JacksonException invalid) {
            throw ApiFailure.invalid(ApiFailure.Violation.MALFORMED_JSON);
        }
        if(node==null || !node.isObject()) throw ApiFailure.invalid(ApiFailure.Violation.EXPECTED_OBJECT);
        for(String name:node.propertyNames()) if(!Set.of("username","password").contains(name))
            throw ApiFailure.invalid(ApiFailure.Violation.UNKNOWN_FIELD);
        return new LoginRequest(required(node,"username"),required(node,"password"));
    }
    private String required(JsonNode node,String name) {
        var value=node.get(name);
        if(value==null || value.isNull()) throw ApiFailure.invalid(ApiFailure.Violation.REQUIRED_FIELD);
        if(!value.isString()) throw ApiFailure.invalid(ApiFailure.Violation.INVALID_TYPE);
        if(value.stringValue().isBlank()) throw ApiFailure.invalid(ApiFailure.Violation.REQUIRED_FIELD);
        // Never trim/normalize a password. Username canonicalization belongs to the existing service.
        return value.stringValue();
    }
}

package com.example.sis.api.http;
import com.example.sis.api.contract.ApiFailure;
import tools.jackson.core.*;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;
public final class EnrollmentJsonDecoder {
    private final JsonMapper mapper=JsonMapper.builder(JsonFactory.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    public EnrollmentCreateRequest create(String body) {
        if(body==null || body.isBlank())throw ApiFailure.invalid(ApiFailure.Violation.REQUIRED_FIELD);
        JsonNode node;
        try{node=mapper.readTree(body);}catch(JacksonException malformed){throw ApiFailure.invalid(ApiFailure.Violation.MALFORMED_JSON);}
        if(node==null || !node.isObject())throw ApiFailure.invalid(ApiFailure.Violation.EXPECTED_OBJECT);
        for(String name:node.propertyNames())if(!"courseOfferingId".equals(name))throw ApiFailure.invalid(ApiFailure.Violation.UNKNOWN_FIELD);
        var value=node.get("courseOfferingId");
        if(value==null || value.isNull())throw ApiFailure.invalid(ApiFailure.Violation.REQUIRED_FIELD);
        if(!value.isIntegralNumber() || !value.canConvertToLong())throw ApiFailure.invalid(ApiFailure.Violation.INVALID_TYPE);
        if(value.longValue()<=0)throw ApiFailure.invalid(ApiFailure.Violation.INVALID_VALUE);
        return new EnrollmentCreateRequest(value.longValue());
    }
}

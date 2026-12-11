package com.example.sis.api.http;
import com.example.sis.api.contract.ApiFailure;
import com.example.sis.enrollment.domain.CourseOfferingStatus;
import java.time.*;
import java.util.Set;
import tools.jackson.core.*;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;
/** Strict create boundary. No id/role/account flags or implicit timezone/coercion. */
public final class CourseOfferingJsonDecoder {
    private static final Set<String> FIELDS=Set.of("courseId","termId","instructorId","capacity","enrollmentStart","enrollmentEnd","status");
    private final JsonMapper mapper=JsonMapper.builder(JsonFactory.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    public CourseOfferingCreateRequest create(String body) {
        if(body==null || body.isBlank())throw invalid(ApiFailure.Violation.REQUIRED_FIELD);
        JsonNode node;
        try{node=mapper.readTree(body);}catch(JacksonException malformed){throw invalid(ApiFailure.Violation.MALFORMED_JSON);}
        if(node==null || !node.isObject())throw invalid(ApiFailure.Violation.EXPECTED_OBJECT);
        for(String name:node.propertyNames())if(!FIELDS.contains(name))throw invalid(ApiFailure.Violation.UNKNOWN_FIELD);
        try {
            return new CourseOfferingCreateRequest(identifier(node,"courseId"),identifier(node,"termId"),identifier(node,"instructorId"),
                    capacity(node),instant(node,"enrollmentStart"),instant(node,"enrollmentEnd"),CourseOfferingStatus.valueOf(text(node,"status")));
        }catch(IllegalArgumentException|DateTimeException error){throw invalid(ApiFailure.Violation.INVALID_VALUE);}
    }
    private static ApiFailure invalid(ApiFailure.Violation violation){return ApiFailure.invalid(violation);}
    private static JsonNode required(JsonNode node,String name) {
        var value=node.get(name);if(value==null || value.isNull())throw invalid(ApiFailure.Violation.REQUIRED_FIELD);return value;
    }
    private static String text(JsonNode node,String name) {
        var value=required(node,name);if(!value.isString())throw invalid(ApiFailure.Violation.INVALID_TYPE);
        if(value.stringValue().isBlank())throw invalid(ApiFailure.Violation.REQUIRED_FIELD);return value.stringValue();
    }
    private static Long identifier(JsonNode node,String name) {
        var value=required(node,name);
        if(!value.isIntegralNumber() || !value.canConvertToLong())throw invalid(ApiFailure.Violation.INVALID_TYPE);
        if(value.longValue()<=0)throw invalid(ApiFailure.Violation.INVALID_VALUE);return value.longValue();
    }
    private static Integer capacity(JsonNode node) {
        var value=required(node,"capacity");
        if(!value.isIntegralNumber() || !value.canConvertToInt())throw invalid(ApiFailure.Violation.INVALID_TYPE);
        if(value.intValue()<=0)throw invalid(ApiFailure.Violation.INVALID_VALUE);return value.intValue();
    }
    private static Instant instant(JsonNode node,String name){return Instant.parse(text(node,name));}
}

package com.example.sis.grade.http;

import com.example.sis.api.contract.ApiFailure;
import com.example.sis.grade.domain.GradeValue;
import java.util.Set;
import tools.jackson.core.*;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;
import static com.example.sis.grade.http.GradeDtos.*;

public final class GradeJsonDecoder {
    private final JsonMapper mapper=JsonMapper.builder(JsonFactory.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
    private JsonNode object(String body,Set<String> fields) {
        JsonNode node;
        try {node=mapper.readTree(body==null?"":body);}catch(JacksonException error){throw invalid();}
        if(node==null || !node.isObject())throw invalid();
        for(String name:node.propertyNames())if(!fields.contains(name))throw invalid();
        return node;
    }
    private Integer version(JsonNode node,boolean required) {
        var value=node.get("version");
        if(value==null && !required)return null;
        if(value==null || !value.isIntegralNumber() || !value.canConvertToInt() || value.intValue()<0)throw invalid();
        return value.intValue();
    }
    public GradeUpsertRequest upsert(String body) {
        var node=object(body,Set.of("value","version","reason"));var value=node.get("value");
        if(value==null || !value.isNumber())throw invalid();
        java.math.BigDecimal number=value.decimalValue();
        try {new GradeValue(number);}catch(IllegalArgumentException error){throw invalid();}
        String reason=null;
        if(node.has("reason")) {if(!node.get("reason").isString())throw invalid();reason=node.get("reason").stringValue();if(reason.indexOf(0)>=0)throw invalid();}
        return new GradeUpsertRequest(number,version(node,false),reason);
    }
    public GradePublicationRequest publication(String body) {var node=object(body,Set.of("version"));return new GradePublicationRequest(version(node,true));}
    private static ApiFailure invalid(){return ApiFailure.invalid(ApiFailure.Violation.INVALID_VALUE);}
}

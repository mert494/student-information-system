package com.example.sis.api.contract;

import com.example.sis.application.FieldUpdate;
import com.example.sis.course.application.CourseUpdateCommand;
import com.example.sis.course.domain.CourseStatus;
import com.example.sis.course.validation.CourseCreditRules;
import com.example.sis.student.application.StudentUpdateCommand;
import com.example.sis.student.domain.StudentStatus;
import com.example.sis.student.validation.StudentNormalizationService;
import java.math.BigDecimal;
import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * AD-API-01 boundary foundation, no routes/controllers. The camel-case property
 * names and exact status spelling are provisional pending Arda reconciliation.
 * Controllers must use this explicit decoder, not permissive entity/Map binding.
 */
public final class StudentCourseJsonDecoder {
    private static final Set<String> STUDENT_CREATE = Set.of("studentNumber", "firstName", "lastName", "email", "status");
    private static final Set<String> STUDENT_PATCH = Set.of("firstName", "lastName", "email", "status");
    private static final Set<String> COURSE_CREATE = Set.of("courseCode", "courseName", "localCredit", "ectsCredit", "departmentId", "status");
    private static final Set<String> COURSE_PATCH = Set.of("courseName", "localCredit", "ectsCredit", "departmentId", "status");
    private final JsonMapper mapper = JsonMapper.builder(JsonFactory.builder()
                    .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .enable(JsonNodeFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .disable(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
            .build();

    public StudentCreateRequest studentCreate(String json) {
        var root = object(json, STUDENT_CREATE, Set.of());
        try {
            return new StudentCreateRequest(text(root, "studentNumber"), text(root, "firstName"),
                    text(root, "lastName"), text(root, "email"), status(root, StudentStatus.class));
        } catch (IllegalArgumentException invalid) {
            throw ApiFailure.invalid(ApiFailure.Violation.INVALID_VALUE);
        }
    }

    public CourseCreateRequest courseCreate(String json) {
        var root = object(json, COURSE_CREATE, Set.of());
        try {
            return new CourseCreateRequest(text(root, "courseCode"), text(root, "courseName"),
                    credit(root, "localCredit"), credit(root, "ectsCredit"),
                    identifier(root, "departmentId"), status(root, CourseStatus.class));
        } catch (IllegalArgumentException invalid) {
            throw ApiFailure.invalid(ApiFailure.Violation.INVALID_VALUE);
        }
    }

    public StudentUpdateCommand studentPatch(String json) {
        var root = object(json, STUDENT_PATCH, Set.of("studentNumber"));
        var email = textUpdate(root, "email");
        if (email.provided()) {
            try {
                email = FieldUpdate.provided(StudentNormalizationService.normalizeEmail(email.value()));
            } catch (IllegalArgumentException invalid) {
                throw ApiFailure.invalid(ApiFailure.Violation.INVALID_VALUE);
            }
        }
        return new StudentUpdateCommand(FieldUpdate.omitted(), textUpdate(root, "firstName"),
                textUpdate(root, "lastName"), email,
                root.has("status") ? FieldUpdate.provided(status(root, StudentStatus.class)) : FieldUpdate.omitted());
    }

    public CourseUpdateCommand coursePatch(String json) {
        var root = object(json, COURSE_PATCH, Set.of("courseCode"));
        return new CourseUpdateCommand(FieldUpdate.omitted(), textUpdate(root, "courseName"),
                creditUpdate(root, "localCredit"), creditUpdate(root, "ectsCredit"),
                root.has("departmentId") ? FieldUpdate.provided(identifier(root, "departmentId")) : FieldUpdate.omitted(),
                root.has("status") ? FieldUpdate.provided(status(root, CourseStatus.class)) : FieldUpdate.omitted());
    }

    private JsonNode object(String json, Set<String> allowed, Set<String> immutable) {
        if (json == null || json.isBlank()) {
            throw ApiFailure.invalid(ApiFailure.Violation.MALFORMED_JSON);
        }
        final JsonNode node;
        try {
            node = mapper.readTree(json);
        } catch (JacksonException invalid) {
            throw ApiFailure.invalid(ApiFailure.Violation.MALFORMED_JSON);
        }
        if (node == null || !node.isObject()) {
            throw ApiFailure.invalid(ApiFailure.Violation.EXPECTED_OBJECT);
        }
        for (String name : node.propertyNames()) {
            if (immutable.contains(name)) {
                throw ApiFailure.invalid(ApiFailure.Violation.IMMUTABLE_FIELD);
            }
            if (!allowed.contains(name)) {
                throw ApiFailure.invalid(ApiFailure.Violation.UNKNOWN_FIELD);
            }
        }
        return node;
    }

    private static JsonNode required(JsonNode root, String name) {
        var value = root.get(name);
        if (value == null || value.isNull()) {
            throw ApiFailure.invalid(ApiFailure.Violation.REQUIRED_FIELD);
        }
        return value;
    }

    private static String text(JsonNode root, String name) {
        var value = required(root, name);
        if (!value.isString()) {
            throw ApiFailure.invalid(ApiFailure.Violation.INVALID_TYPE);
        }
        String result = value.stringValue();
        if (result.isBlank()) {
            throw ApiFailure.invalid(ApiFailure.Violation.REQUIRED_FIELD);
        }
        return result;
    }

    private static BigDecimal credit(JsonNode root, String name) {
        var value = required(root, name);
        if (!value.isNumber()) {
            throw ApiFailure.invalid(ApiFailure.Violation.INVALID_TYPE);
        }
        BigDecimal result = value.decimalValue();
        if (!CourseCreditRules.isStrictlyPositive(result)) {
            throw ApiFailure.invalid(ApiFailure.Violation.INVALID_VALUE);
        }
        return result;
    }

    private static Long identifier(JsonNode root, String name) {
        var value = required(root, name);
        if (!value.isIntegralNumber() || !value.canConvertToLong()) {
            throw ApiFailure.invalid(ApiFailure.Violation.INVALID_TYPE);
        }
        return value.longValue();
    }

    private static <T extends Enum<T>> T status(JsonNode root, Class<T> type) {
        try {
            return Enum.valueOf(type, text(root, "status"));
        } catch (IllegalArgumentException invalid) {
            throw ApiFailure.invalid(ApiFailure.Violation.INVALID_VALUE);
        }
    }

    private static FieldUpdate<String> textUpdate(JsonNode root, String name) {
        return root.has(name) ? FieldUpdate.provided(text(root, name)) : FieldUpdate.omitted();
    }

    private static FieldUpdate<BigDecimal> creditUpdate(JsonNode root, String name) {
        return root.has(name) ? FieldUpdate.provided(credit(root, name)) : FieldUpdate.omitted();
    }
}

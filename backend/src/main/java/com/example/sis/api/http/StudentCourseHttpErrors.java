package com.example.sis.api.http;
import com.example.sis.api.contract.*;
import com.example.sis.auth.AuthenticationFailed;
import java.sql.SQLException;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
/** Common sanitized error model scoped to these controllers; SQL/cause/input text is never serialized. */
@RestControllerAdvice(assignableTypes={StudentHttpController.class,CourseHttpController.class,CourseOfferingHttpController.class,EnrollmentHttpController.class,RuntimeLookupController.class})
public class StudentCourseHttpErrors {
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> error(Exception failure) {
        Exception safe=failure;
        if(failure instanceof AuthenticationFailed)safe=new ApiFailure(ApiFailure.Kind.UNAUTHENTICATED);
        else if(failure instanceof com.example.sis.enrollment.persistence.EnrollmentReferenceMissing)safe=new ApiFailure(ApiFailure.Kind.NOT_FOUND);
        else if(failure instanceof AccessDeniedException)safe=new ApiFailure(ApiFailure.Kind.FORBIDDEN);
        else if(failure instanceof MethodArgumentTypeMismatchException)safe=ApiFailure.invalid(ApiFailure.Violation.INVALID_TYPE);
        else if(failure instanceof DataIntegrityViolationException integrity
                && integrity.getMostSpecificCause() instanceof SQLException sql
                && "23503".equals(sql.getSQLState()) && sql.getMessage()!=null && java.util.Set.of("fk_course_department","fk_offering_course","fk_offering_term","fk_offering_instructor").stream().anyMatch(sql.getMessage()::contains))
            safe=ApiFailure.invalid(ApiFailure.Violation.INVALID_VALUE);
        var mapped=new ApiExceptionMapper().map(safe,UUID.randomUUID());
        return ResponseEntity.status(mapped.getStatusCode()).cacheControl(CacheControl.noStore()).body(mapped.getBody());
    }
}

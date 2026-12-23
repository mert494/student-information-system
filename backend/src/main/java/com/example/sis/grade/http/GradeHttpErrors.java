package com.example.sis.grade.http;
import com.example.sis.api.contract.*;
import com.example.sis.auth.AuthenticationFailed;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice(assignableTypes=GradeController.class)
public class GradeHttpErrors {
    @ExceptionHandler(Exception.class) public ResponseEntity<ApiErrorResponse> error(Exception error) {
        Exception safe=error;
        if(error instanceof AuthenticationFailed)safe=new ApiFailure(ApiFailure.Kind.UNAUTHENTICATED);
        else if(error instanceof AccessDeniedException)safe=new ApiFailure(ApiFailure.Kind.FORBIDDEN);
        else if(error instanceof org.springframework.web.method.annotation.MethodArgumentTypeMismatchException || error instanceof org.springframework.web.HttpMediaTypeNotSupportedException)safe=ApiFailure.invalid(ApiFailure.Violation.INVALID_TYPE);
        var mapped=new ApiExceptionMapper().map(safe,UUID.randomUUID());
        return ResponseEntity.status(mapped.getStatusCode()).cacheControl(CacheControl.noStore()).body(mapped.getBody());
    }
}

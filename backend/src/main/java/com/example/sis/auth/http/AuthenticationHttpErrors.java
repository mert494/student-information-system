package com.example.sis.auth.http;
import com.example.sis.auth.AuthenticationFailed;
import com.example.sis.api.contract.*;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
/** Scope sanitization to authentication controllers. Never return request/exception text. */
@RestControllerAdvice(assignableTypes=AuthenticationHttpController.class)
public class AuthenticationHttpErrors {
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> error(Exception failure) {
        Exception safe=failure instanceof AuthenticationFailed?new ApiFailure(ApiFailure.Kind.UNAUTHENTICATED):failure;
        var mapped=new ApiExceptionMapper().map(safe,UUID.randomUUID());
        return ResponseEntity.status(mapped.getStatusCode()).cacheControl(CacheControl.noStore()).body(mapped.getBody());
    }
}

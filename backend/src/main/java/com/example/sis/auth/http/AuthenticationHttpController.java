package com.example.sis.auth.http;
import com.example.sis.auth.*;
import com.example.sis.api.contract.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
/** Approved AD-AUTH-06 HTTP contract; #52 AD-API-01/AD-AUTH-02.
 * Controller exists only with enabled, successfully configured real authentication.
 * No frontend integration, self-registration or business-route permission is supplied.
 */
@RestController
@RequestMapping("/api/v1/auth")
@ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class AuthenticationHttpController {
    private final AccountAuthenticationService authentication;
    private final AuthenticationJsonDecoder decoder=new AuthenticationJsonDecoder();
    public AuthenticationHttpController(AccountAuthenticationService authentication) {this.authentication=authentication;}
    @PostMapping(value="/login",consumes=MediaType.APPLICATION_JSON_VALUE,produces=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<LoginResponse> login(@RequestBody(required=false) String body) {
        var request=decoder.login(body);
        // Existing service creates and commits a persisted Session before returning this JWT.
        var result=authentication.loginSession(request.username(),request.password());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header(HttpHeaders.PRAGMA,"no-cache")
                .body(new LoginResponse(result.accessToken(),"Bearer",AccessTokens.LIFETIME.toSeconds(),
                        new LoginResponse.Account(result.principal().accountId(),result.principal().role())));
    }
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(Authentication principal,
            @RequestHeader(value=HttpHeaders.AUTHORIZATION,required=false) String header,
            @RequestBody(required=false) String body) {
        if(principal==null || !(principal.getPrincipal() instanceof AccountPrincipal)
                || header==null || !header.startsWith("Bearer ")) throw new AuthenticationFailed();
        if(body!=null && !body.isBlank()) throw ApiFailure.invalid(ApiFailure.Violation.UNKNOWN_FIELD);
        // sid/account come from the verified JWT; body/sessionId/Student ID cannot select a target.
        authentication.logout(header.substring(7));
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}

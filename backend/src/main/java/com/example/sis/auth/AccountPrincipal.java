package com.example.sis.auth;
import java.util.Objects;
/** Trusted current database identity, not a role claim copied from a JWT. */
public record AccountPrincipal(Long accountId,Long sessionId,Long studentId,AccountRole role,Long instructorId) {
    public AccountPrincipal {Objects.requireNonNull(role,"Persisted Account role is required");}
}

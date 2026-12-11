package com.example.sis.auth;
/** Same failure for unknown user, wrong password, inactive account and invalid credentials. */
public final class AuthenticationFailed extends RuntimeException {
    public AuthenticationFailed() { super("Authentication failed"); }
}

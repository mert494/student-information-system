package com.example.sis.auth.http;
/** Approved AD-AUTH-06 username/password wire names; frontend integration remains separate. */
public record LoginRequest(String username,String password) {
    @Override public String toString() {return "LoginRequest[REDACTED]";}
}

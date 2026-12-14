package com.example.sis.auth.http;
import com.example.sis.auth.AccountRole;
/** Approved AD-AUTH-06 wire response. No hashes, session credentials or private Account fields. */
public record LoginResponse(String accessToken,String tokenType,long expiresIn,Account account) {
    public record Account(Long id,AccountRole role) {}
    @Override public String toString(){return "LoginResponse[REDACTED]";}
}

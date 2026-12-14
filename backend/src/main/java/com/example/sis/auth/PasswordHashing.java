package com.example.sis.auth;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
/** Argon2id via Spring Security/Bouncy Castle; OWASP minimum m=19MiB,t=2,p=1.
 * Operational cost and password enrollment policy still require security review.
 */
public final class PasswordHashing {
    private final Argon2PasswordEncoder encoder=new Argon2PasswordEncoder(16,32,1,19456,2);
    private final String dummy=encoder.encode(java.util.UUID.randomUUID().toString());
    public String hash(String password) {
        if(password==null || password.isBlank()) throw new IllegalArgumentException("Password is required");
        return encoder.encode(password);
    }
    public boolean matches(String password,String hash) {
        String target=hash!=null && hash.startsWith("$argon2id$")?hash:dummy;
        boolean valid;
        try { valid=encoder.matches(password==null?"":password,target); }
        catch(RuntimeException invalid) { encoder.matches(password==null?"":password,dummy); return false; }
        return hash!=null && hash.startsWith("$argon2id$") && valid;
    }
}

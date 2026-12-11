package com.example.sis.auth;
import java.text.Normalizer;
import java.util.Locale;
/** Local technical policy pending Arda confirmation; no public JSON contract. */
public final class UsernameNormalization {
    private UsernameNormalization() {}
    public static String normalize(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Username is required");
        String result=Normalizer.normalize(value.trim(),Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        if(result.isBlank()) throw new IllegalArgumentException("Username is required");
        return result;
    }
}

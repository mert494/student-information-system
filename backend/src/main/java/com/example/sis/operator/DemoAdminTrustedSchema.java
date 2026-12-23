package com.example.sis.operator;

import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Only a reviewed classpath source can define expected catalog content. No target
 * database, environment variable, CLI argument or generated receipt can enroll it.
 * This candidate is NOT an accepted deployment fingerprint. CLI remains closed.
 */
public final class DemoAdminTrustedSchema {
    public static final List<String> V7_HISTORY=List.of("1:1542557277:true","2:-582323256:true","3:-599654467:true","4:577016984:true","5:768145596:true","6:991656864:true","7:-1841633285:true");
    private final String manifest;
    private DemoAdminTrustedSchema(String manifest){this.manifest=manifest;}
    public static DemoAdminTrustedSchema candidate() {
        try(var bytes=DemoAdminTrustedSchema.class.getResourceAsStream("/demo-admin/security-metadata-v2.txt");
            var digest=DemoAdminTrustedSchema.class.getResourceAsStream("/demo-admin/security-metadata-v2.sha256")) {
            if(bytes==null || digest==null)throw denied();
            String text=new String(bytes.readAllBytes(),StandardCharsets.UTF_8);
            String sha=new String(digest.readAllBytes(),StandardCharsets.US_ASCII).strip();
            if(text.contains("\r") || !text.startsWith("sis-pg18-security-metadata-v2\n") || !sha.matches("[0-9a-f]{64}") || !DemoAdminMetadata.sha256(text).equals(sha))throw denied();
            return new DemoAdminTrustedSchema(text);
        }catch(java.io.IOException error){throw denied();}
    }
    public void validate(JdbcClient jdbc) {
        if(!jdbc.sql("select version||':'||checksum||':'||success::text from public.flyway_schema_history order by installed_rank").query(String.class).list().equals(V7_HISTORY))throw denied();
        if(!DemoAdminSecurityMetadata.canonical(jdbc).equals(manifest))throw denied();
    }
    public String fingerprint(){return DemoAdminMetadata.sha256(manifest);}
    static IllegalArgumentException denied(){return new IllegalArgumentException("S404_TRUSTED_SCHEMA_DENIED");}
}

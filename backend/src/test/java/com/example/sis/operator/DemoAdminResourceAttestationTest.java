package com.example.sis.operator;

import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import java.util.*;
import java.security.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

/** Signature/wire verification unit evidence, not PostgreSQL/Docker acceptance. */
class DemoAdminResourceAttestationTest {
    final Instant now=Instant.parse("2026-12-24T00:00:00Z");final JsonMapper json=JsonMapper.builder().build();
    final KeyPair key=key();
    final DemoAdminResourceAttestation.Identity id=new DemoAdminResourceAttestation.Identity("jdbc:postgresql://postgres:5432/sis_candidate","sis_candidate","123456",180007,false,"test-project","a".repeat(64),"test-volume","2026-12-23T00:00:00Z","b".repeat(64),"sha256:"+"c".repeat(64),"postgres@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328");
    static KeyPair key(){try{return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();}catch(GeneralSecurityException e){throw new IllegalStateException(e);}}
    Map<String,Object> fields() throws Exception {
        var m=new LinkedHashMap<String,Object>();for(var c:id.getClass().getRecordComponents())m.put(c.getName(),c.getAccessor().invoke(id));
        m.put("schemaVersion",1);m.put("nonce","d".repeat(32));m.put("issuedAt",now.minusSeconds(1).toString());m.put("expiresAt",now.plusSeconds(60).toString());m.put("postgresPublished",false);m.put("mountDestination","/var/lib/postgresql");return m;
    }
    byte[] sign(byte[] body) throws Exception {var s=Signature.getInstance("Ed25519");s.initSign(key.getPrivate());s.update(body);return s.sign();}
    DemoAdminResourceAttestation verifier(PublicKey publicKey,String nonce){return new DemoAdminResourceAttestation(id,publicKey,Clock.fixed(now,ZoneOffset.UTC),nonce);}
    @Test void exactIndependentSignatureAndFreshChallengePass() throws Exception {byte[] b=json.writeValueAsBytes(fields());assertEquals(id,verifier(key.getPublic(),"d".repeat(32)).verify(b,sign(b)));}
    @Test void wrongSigningAuthorityIsDenied() throws Exception {byte[] b=json.writeValueAsBytes(fields());assertThrows(IllegalArgumentException.class,()->verifier(key().getPublic(),"d".repeat(32)).verify(b,sign(b)));}
    @Test void staleChallengeIsDenied() throws Exception {byte[] b=json.writeValueAsBytes(fields());assertThrows(IllegalArgumentException.class,()->verifier(key.getPublic(),"e".repeat(32)).verify(b,sign(b)));}
    @Test void alteredPayloadAndMalformedSignatureAreDenied() throws Exception {byte[] b=json.writeValueAsBytes(fields()),s=sign(b);b[5]^=1;assertThrows(IllegalArgumentException.class,()->verifier(key.getPublic(),"d".repeat(32)).verify(b,s));assertThrows(IllegalArgumentException.class,()->verifier(key.getPublic(),"d".repeat(32)).verify(b,new byte[65]));}
    @ParameterizedTest @ValueSource(strings={"expired","future","long","unknown","missing","duplicate","published","mount","version","recovery","volume","container","project","network","digest"})
    void evenValidSignatureCannotAuthorizeWrongOrIncompleteIdentity(String mutation) throws Exception {
        var m=fields();switch(mutation){
            case "expired"->m.put("expiresAt",now.toString());case "future"->m.put("issuedAt",now.plusSeconds(1).toString());case "long"->m.put("expiresAt",now.plusSeconds(400).toString());
            case "unknown"->m.put("autoEnroll",true);case "missing"->m.remove("volumeName");case "published"->m.put("postgresPublished",true);case "mount"->m.put("mountDestination","/copied");
            case "version"->m.put("serverVersion",180008);case "recovery"->m.put("recovery",true);case "volume"->m.put("volumeName","copy");case "container"->m.put("containerId","e".repeat(64));case "project"->m.put("project","copy");case "network"->m.put("networkId","e".repeat(64));case "digest"->m.put("imageDigest","postgres@sha256:"+"e".repeat(64));
            case "duplicate"->{ }default->throw new AssertionError();
        }
        byte[] b=json.writeValueAsBytes(m);if(mutation.equals("duplicate"))b=(new String(b,java.nio.charset.StandardCharsets.UTF_8).replace("\"schemaVersion\":1","\"schemaVersion\":1,\"schemaVersion\":1")).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] body=b;assertThrows(IllegalArgumentException.class,()->verifier(key.getPublic(),"d".repeat(32)).verify(body,sign(body)));
    }
}

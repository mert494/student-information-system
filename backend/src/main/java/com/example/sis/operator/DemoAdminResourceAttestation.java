package com.example.sis.operator;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import tools.jackson.core.*;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;

/** Independently signed, short-lived control-plane witness. The trust key and
 * expected identity belong to a separately reviewed registry, never to this JDBC
 * target or its operator. No production registry/key/resource is enrolled here.
 */
public final class DemoAdminResourceAttestation {
    public record Identity(String jdbcTarget,String database,String systemIdentifier,int serverVersion,boolean recovery,
            String project,String containerId,String volumeName,String volumeCreatedAt,String networkId,String imageId,String imageDigest) {
        public Identity {
            DemoAdminPreflight.canonicalTarget(jdbcTarget);
            for(String value:List.of(database,systemIdentifier,project,containerId,volumeName,volumeCreatedAt,networkId,imageId,imageDigest))if(value.isBlank())throw denied();
            if(!systemIdentifier.matches("[0-9]+") || serverVersion!=180007 || recovery || !containerId.matches("[0-9a-f]{64}") || !networkId.matches("[0-9a-f]{64}")
                || !imageId.matches("sha256:[0-9a-f]{64}") || !imageDigest.equals("postgres@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328"))throw denied();
        }
    }
    private final Identity expected;private final PublicKey authority;private final Clock clock;private final String nonce;
    private final JsonMapper mapper=JsonMapper.builder(JsonFactory.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build()).enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    public DemoAdminResourceAttestation(Identity expected,PublicKey authority,Clock clock,String nonce) {
        this.expected=Objects.requireNonNull(expected);this.authority=Objects.requireNonNull(authority);this.clock=Objects.requireNonNull(clock);
        if(nonce==null || !nonce.matches("[0-9a-f]{32}"))throw denied();this.nonce=nonce;
    }
    public Identity verify(byte[] payload,byte[] signature) {
        try {
            if(payload.length>16384 || signature.length!=64)throw denied();
            var verifier=Signature.getInstance("Ed25519");verifier.initVerify(authority);verifier.update(payload);if(!verifier.verify(signature))throw denied();
            var n=mapper.readTree(payload);
            if(!n.isObject() || !Set.copyOf(n.propertyNames()).equals(Set.of("schemaVersion","nonce","issuedAt","expiresAt","jdbcTarget","database","systemIdentifier","serverVersion","recovery","project","containerId","volumeName","volumeCreatedAt","networkId","imageId","imageDigest","postgresPublished","mountDestination")))throw denied();
            if(!n.get("schemaVersion").isIntegralNumber() || n.get("schemaVersion").intValue()!=1 || !text(n,"nonce").equals(nonce)
                || !n.get("postgresPublished").isBoolean() || n.get("postgresPublished").booleanValue()
                || !text(n,"mountDestination").equals("/var/lib/postgresql"))throw denied();
            Instant issued=Instant.parse(text(n,"issuedAt")),expires=Instant.parse(text(n,"expiresAt")),now=clock.instant();
            if(issued.isAfter(now) || !expires.isAfter(now) || !expires.isAfter(issued) || Duration.between(issued,expires).compareTo(Duration.ofMinutes(5))>0)throw denied();
            if(!n.get("serverVersion").isIntegralNumber() || !n.get("serverVersion").canConvertToInt() || !n.get("recovery").isBoolean())throw denied();
            var actual=new Identity(text(n,"jdbcTarget"),text(n,"database"),text(n,"systemIdentifier"),n.get("serverVersion").intValue(),n.get("recovery").booleanValue(),
                text(n,"project"),text(n,"containerId"),text(n,"volumeName"),text(n,"volumeCreatedAt"),text(n,"networkId"),text(n,"imageId"),text(n,"imageDigest"));
            if(!expected.equals(actual))throw denied();return actual;
        }catch(GeneralSecurityException | JacksonException | java.time.format.DateTimeParseException error){throw denied();}
    }
    private static String text(JsonNode n,String name){var v=n.get(name);if(v==null || !v.isString())throw denied();return v.stringValue();}
    private static IllegalArgumentException denied(){return new IllegalArgumentException("S404_RESOURCE_ATTESTATION_DENIED");}
}

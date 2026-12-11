package com.example.sis.auth;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.time.*;
import java.util.Base64;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
/** AD-AUTH-02: HS256 allowlist, sid/account binding, exact 15-minute lifetime, no refresh.
 * sid is numeric and sub is decimal account ID; local token encoding choices.
 */
public final class AccessTokens {
    public static final Duration LIFETIME=Duration.ofMinutes(15);
    private final NimbusJwtEncoder encoder;
    private final NimbusJwtDecoder decoder;
    private final Clock clock;
    public AccessTokens(String base64,Clock clock) {
        byte[] bytes;
        try { bytes=Base64.getDecoder().decode(base64==null?"":base64); }
        catch(IllegalArgumentException invalid) { throw new IllegalStateException("Valid signing configuration is required"); }
        if(bytes.length<32) throw new IllegalStateException("At least 256 bits of random signing material are required");
        var key=new SecretKeySpec(bytes,"HmacSHA256"); this.clock=clock;
        encoder=new NimbusJwtEncoder(new ImmutableSecret<>(key));
        decoder=NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        var time=new JwtTimestampValidator(Duration.ZERO); time.setClock(clock);
        decoder.setJwtValidator(time);
    }
    public String issue(Long account,Long sid,Instant created) {
        var claims=JwtClaimsSet.builder().subject(account.toString()).claim("sid",sid)
                .issuedAt(created).expiresAt(created.plus(LIFETIME)).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),claims)).getTokenValue();
    }
    public record Claims(Long account,Long sid,Instant created,Instant expires) {}
    public Claims verify(String token) {
        try {
            var jwt=decoder.decode(token);
            long account=Long.parseLong(jwt.getSubject());
            long sid=new java.math.BigDecimal(jwt.getClaim("sid").toString()).longValueExact();
            Instant created=jwt.getIssuedAt(),expires=jwt.getExpiresAt(),now=clock.instant();
            if(account<=0 || sid<=0 || created==null || expires==null || created.isAfter(now)
                    || !expires.equals(created.plus(LIFETIME)) || !now.isBefore(expires)) throw new AuthenticationFailed();
            return new Claims(account,sid,created,expires);
        } catch(RuntimeException invalid) { throw new AuthenticationFailed(); }
    }
}

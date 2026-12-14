package com.example.sis.auth;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.transaction.*;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.access.AccessDeniedException;
/** Focused service/crypto tests; mocked store is NOT PostgreSQL evidence. */
class AuthenticationUnitTest {
    static final Instant NOW=Instant.parse("2026-12-10T12:00:00Z");
    static final Clock CLOCK=Clock.fixed(NOW,ZoneOffset.UTC);
    static final PasswordHashing PASSWORDS=new PasswordHashing();
    static String key() {byte[] b=new byte[32];new java.security.SecureRandom().nextBytes(b);return Base64.getEncoder().encodeToString(b);}
    private final AccountSessionStore store=mock(AccountSessionStore.class,withSettings().mockMaker(org.mockito.MockMakers.INLINE));
    private final PlatformTransactionManager manager=mock(PlatformTransactionManager.class);
    private final AccessTokens tokens=new AccessTokens(key(),CLOCK);
    private AccountAuthenticationService service() {
        when(manager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        return new AccountAuthenticationService(store,PASSWORDS,tokens,CLOCK,manager);
    }
    @Test void argon2idHashesWithFreshSaltAndVerifiesWithoutPlaintextStorage() {
        String hash=PASSWORDS.hash("synthetic-password");
        assertTrue(hash.startsWith("$argon2id$v=19$m=19456,t=2,p=1$"));
        assertNotEquals(hash,PASSWORDS.hash("synthetic-password"));
        assertTrue(PASSWORDS.matches("synthetic-password",hash));assertFalse(PASSWORDS.matches("wrong",hash));
        assertFalse(PASSWORDS.matches("wrong",null));assertFalse(PASSWORDS.matches("wrong","invalid"));
        assertFalse(PASSWORDS.matches(null,hash));assertThrows(IllegalArgumentException.class,()->PASSWORDS.hash(" "));
    }
    @Test void usernameNormalizationIsConsistentNfcAndCaseInsensitive() {
        assertEquals(UsernameNormalization.normalize(" ÉXAMPLE "),UsernameNormalization.normalize("e\u0301xample"));
    }
    @ParameterizedTest @NullAndEmptySource @ValueSource(strings={" ","\t"})
    void emptyUsernameRejected(String username) {assertThrows(IllegalArgumentException.class,()->UsernameNormalization.normalize(username));}
    @Test void loginCreatesSessionBeforeReturningSignedSidBoundToken() {
        var service=service();when(store.account("ada")).thenReturn(Optional.of(new AccountSessionStore.Account(1L,PASSWORDS.hash("secret"),"ACTIVE",5L,AccountRole.STUDENT)));
        when(store.createSession(1L,NOW,NOW.plusSeconds(900))).thenReturn(2L);
        String token=service.login(" ADA ","secret");var claims=tokens.verify(token);
        assertEquals(1L,claims.account());assertEquals(2L,claims.sid());assertEquals(NOW.plusSeconds(900),claims.expires());
        verify(manager).commit(any());
    }
    @ParameterizedTest @ValueSource(strings={"unknown","wrong","inactive"})
    void credentialFailuresHaveIdenticalSafeErrorAndCreateNoSession(String variant) {
        var service=service();
        when(store.account("ada")).thenReturn(variant.equals("unknown")?Optional.empty():
                Optional.of(new AccountSessionStore.Account(1L,PASSWORDS.hash("correct"),variant.equals("inactive")?"INACTIVE":"ACTIVE",null,AccountRole.STUDENT)));
        assertEquals("Authentication failed",assertThrows(AuthenticationFailed.class,()->service.login("ada","wrong")).getMessage());
        verify(store,never()).createSession(any(),any(),any());
    }
    @Test void inactiveAccountRejectedEvenWithCorrectPassword() {
        var service=service();when(store.account("ada")).thenReturn(Optional.of(new AccountSessionStore.Account(1L,PASSWORDS.hash("correct"),"INACTIVE",null,AccountRole.STUDENT)));
        assertThrows(AuthenticationFailed.class,()->service.login("ada","correct"));verify(store,never()).createSession(any(),any(),any());
    }
    @Test void noTokenEscapesACommitFailure() {
        var service=service();when(store.account("ada")).thenReturn(Optional.of(new AccountSessionStore.Account(1L,PASSWORDS.hash("secret"),"ACTIVE",null,AccountRole.STUDENT)));
        when(store.createSession(any(),any(),any())).thenReturn(2L);
        doThrow(new IllegalStateException("commit failed")).when(manager).commit(any());
        assertThrows(IllegalStateException.class,()->service.login("ada","secret"));
    }
    @Test void verifiesLiveSessionAndLogoutRevokesExactlyTheVerifiedIdentity() {
        var service=service();var token=tokens.issue(1L,2L,NOW);var claims=tokens.verify(token);
        var principal=new AccountPrincipal(1L,2L,5L,AccountRole.STUDENT,null);when(store.live(claims,NOW)).thenReturn(Optional.of(principal));
        assertEquals(principal,service.authenticate(token));service.logout(token);verify(store).revoke(principal,NOW);
        when(store.live(claims,NOW)).thenReturn(Optional.empty());
        assertThrows(AuthenticationFailed.class,()->service.authenticate(token));
        assertThrows(AuthenticationFailed.class,()->service.logout(token));
    }
    @Test void forgedMalformedAndExpiredJwtAreRejected() {
        var token=tokens.issue(1L,2L,NOW);
        assertThrows(AuthenticationFailed.class,()->tokens.verify("not-a-token"));
        assertThrows(AuthenticationFailed.class,()->new AccessTokens(key(),CLOCK).verify(token));
        assertThrows(AuthenticationFailed.class,()->new AccessTokens(key(),CLOCK).verify("eyJhbGciOiJub25lIn0.e30."));
        var signingKey=key();var issued=new AccessTokens(signingKey,CLOCK).issue(1L,2L,NOW);
        assertThrows(AuthenticationFailed.class,()->new AccessTokens(signingKey,Clock.fixed(NOW.plusSeconds(900),ZoneOffset.UTC)).verify(issued));
    }
    @ParameterizedTest @NullAndEmptySource @ValueSource(strings={"not-base64","c2hvcnQ="})
    void missingInvalidOrShortKeyFailsClosed(String key) {assertThrows(IllegalStateException.class,()->new AccessTokens(key,CLOCK));}
    @Test void provisioningRequiresExplicitAuthenticatedContextAndAuthorizer() {
        var provision=new AccountProvisioningService(context->{throw new AccessDeniedException("Denied");},store,PASSWORDS,manager);
        assertThrows(AccessDeniedException.class,()->provision.provision(null,"user","secret",null,AccountRole.STUDENT,null));
        var principal=new UsernamePasswordAuthenticationToken("test-only",null,List.of());
        assertThrows(AccessDeniedException.class,()->provision.provision(principal,"user","secret",null,AccountRole.STUDENT,null));
        verifyNoInteractions(store);
    }
    @Test void correctSignatureWithWrongAlgorithmOrMissingClaimsIsRejected() throws Exception {
        byte[] secret=new byte[64];new java.security.SecureRandom().nextBytes(secret);
        String key=Base64.getEncoder().encodeToString(secret);var verifier=new AccessTokens(key,CLOCK);
        for(var algorithm:List.of(com.nimbusds.jose.JWSAlgorithm.HS512,com.nimbusds.jose.JWSAlgorithm.HS256)) {
            var jwt=new com.nimbusds.jwt.SignedJWT(new com.nimbusds.jose.JWSHeader(algorithm),
                    new com.nimbusds.jwt.JWTClaimsSet.Builder().subject("1").claim("sid",algorithm.equals(com.nimbusds.jose.JWSAlgorithm.HS512)?2L:null).issueTime(Date.from(NOW))
                            .expirationTime(Date.from(NOW.plusSeconds(900))).build());
            jwt.sign(new com.nimbusds.jose.crypto.MACSigner(secret));
            assertThrows(AuthenticationFailed.class,()->verifier.verify(jwt.serialize()));
        }
    }
    @Test void provisioningWritesOnlyAfterTheExplicitAdministrativeGatePermits() {
        when(manager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        var authorizer=mock(AccountProvisioningService.AdministrativeAuthorizer.class);
        var provision=new AccountProvisioningService(authorizer,store,PASSWORDS,manager);
        var context=new UsernamePasswordAuthenticationToken("unit-test-only",null,List.of());
        when(store.provision(eq("ada"),anyString(),eq(5L),eq(AccountRole.STUDENT))).thenReturn(8L);
        assertEquals(8L,provision.provision(context," ADA ","secret",5L,AccountRole.STUDENT,null));
        verify(authorizer).requireAuthorized(context);verify(manager).commit(any());
    }
}

package com.example.sis.auth.http;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.sis.auth.*;
import com.example.sis.auth.AuthenticationSecurity;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.*;
import org.springframework.transaction.*;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.*;
import tools.jackson.databind.node.ObjectNode;

/** Real HTTP server, security chain, Argon2/JWT and EXISTING application service.
 * Only persistence/transaction manager are isolated test doubles. NOT PostgreSQL evidence.
 */
class AuthenticationHttpTest {
    static ConfigurableApplicationContext context;static HttpClient client;static String base;
    static final Instant START=Instant.parse("2026-12-10T12:00:00Z");
    static final AtomicReference<Instant> NOW=new AtomicReference<>(START);
    static final Clock CLOCK=new Clock() {
        public ZoneId getZone(){return ZoneOffset.UTC;} public Clock withZone(ZoneId zone){return Clock.fixed(NOW.get(),zone);}
        public Instant instant(){return NOW.get();}
    };
    static final String KEY=key();static final AccessTokens TOKENS=new AccessTokens(KEY,CLOCK);
    static final PasswordHashing PASSWORDS=new PasswordHashing();static final String HASH=PASSWORDS.hash("test password");
    static final AtomicLong IDS=new AtomicLong();static final AtomicBoolean ACTIVE=new AtomicBoolean(true);
    static final Map<Long,AccessTokens.Claims> SESSIONS=new ConcurrentHashMap<>();
    static final Set<Long> REVOKED=ConcurrentHashMap.newKeySet();
    static final AccountSessionStore STORE=mock(AccountSessionStore.class,withSettings().mockMaker(org.mockito.MockMakers.INLINE));
    static final PlatformTransactionManager MANAGER=mock(PlatformTransactionManager.class);
    static final ObjectMapper JSON=new ObjectMapper();
    static String key(){byte[] b=new byte[32];new java.security.SecureRandom().nextBytes(b);return Base64.getEncoder().encodeToString(b);}
    @Configuration(proxyBeanMethods=false) @EnableAutoConfiguration
    @Import({AuthenticationSecurity.class,AuthenticationHttpController.class,AuthenticationHttpErrors.class,com.example.sis.health.HealthController.class,com.example.sis.health.HealthService.class})
    static class WebApplication {
        @Bean java.lang.management.RuntimeMXBean runtime() {return java.lang.management.ManagementFactory.getRuntimeMXBean();}
        @Bean AccountAuthenticationService realAuthenticationService(){
            return new AccountAuthenticationService(STORE,PASSWORDS,TOKENS,CLOCK,MANAGER);
        }
    }
    @BeforeAll static void start() {
        context=new SpringApplicationBuilder(WebApplication.class).run("--spring.profiles.active=default","--server.port=0","--sis.auth.enabled=true");
        base="http://127.0.0.1:"+((WebServerApplicationContext)context).getWebServer().getPort();
        client=HttpClient.newHttpClient();
    }
    @AfterAll static void close(){if(client!=null)client.close();if(context!=null)context.close();}
    @BeforeEach void resetOnlyTestDoubles() {
        reset(STORE,MANAGER);SESSIONS.clear();REVOKED.clear();ACTIVE.set(true);NOW.set(START);
        when(MANAGER.getTransaction(any())).thenAnswer(invocation->new SimpleTransactionStatus());
        when(STORE.account(anyString())).thenAnswer(invocation->"ada".equals(invocation.getArgument(0))?
                Optional.of(new AccountSessionStore.Account(1L,HASH,ACTIVE.get()?"ACTIVE":"INACTIVE",5L,AccountRole.STUDENT)):Optional.empty());
        when(STORE.createSession(anyLong(),any(),any())).thenAnswer(invocation->{
            long id=IDS.incrementAndGet();
            SESSIONS.put(id,new AccessTokens.Claims(invocation.getArgument(0),id,invocation.getArgument(1),invocation.getArgument(2)));
            return id;
        });
        when(STORE.live(any(),any())).thenAnswer(invocation->{
            AccessTokens.Claims claims=invocation.getArgument(0);Instant now=invocation.getArgument(1);
            return ACTIVE.get() && !REVOKED.contains(claims.sid()) && claims.equals(SESSIONS.get(claims.sid())) && now.isBefore(claims.expires())?
                    Optional.of(new AccountPrincipal(claims.account(),claims.sid(),5L,AccountRole.STUDENT,null)):Optional.empty();
        });
        doAnswer(invocation->{AccountPrincipal principal=invocation.getArgument(0);REVOKED.add(principal.sessionId());return null;}).when(STORE).revoke(any(),any());
    }
    static HttpResponse<String> post(String path,String body,String token) throws Exception {
        var request=HttpRequest.newBuilder(URI.create(base+path)).header("Content-Type","application/json");
        if(token!=null)request.header("Authorization","Bearer "+token);
        return client.send(request.POST(HttpRequest.BodyPublishers.ofString(body==null?"":body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    static String login() throws Exception {
        var response=post("/api/v1/auth/login","{\"username\":\" ADA \",\"password\":\"test password\"}",null);
        assertEquals(200,response.statusCode());return JSON.readTree(response.body()).get("accessToken").stringValue();
    }
    @Test void validLoginReturnsOnlyProvisionalTokenPayloadAfterSessionCommit() throws Exception {
        var response=post("/api/v1/auth/login","{\"username\":\" ADA \",\"password\":\"test password\"}",null);
        assertEquals(200,response.statusCode());var body=JSON.readTree(response.body());
        assertEquals(Set.of("accessToken","tokenType","expiresIn","account"),Set.copyOf(body.propertyNames()));
        assertEquals(Set.of("id","role"),Set.copyOf(body.get("account").propertyNames()));
        assertEquals(1L,body.get("account").get("id").longValue());assertEquals("STUDENT",body.get("account").get("role").stringValue());
        assertEquals("Bearer",body.get("tokenType").stringValue());assertEquals(900,body.get("expiresIn").longValue());
        var claims=TOKENS.verify(body.get("accessToken").stringValue());assertTrue(SESSIONS.containsKey(claims.sid()));
        assertTrue(response.headers().firstValue("Cache-Control").orElseThrow().contains("no-store"));
        verify(MANAGER).commit(any());assertFalse(response.body().contains("password"));
    }
    @ParameterizedTest
    @ValueSource(strings={"","{}","null","[]","{","{\"username\":null,\"password\":\"x\"}","{\"username\":\"ada\",\"password\":2}",
            "{\"username\":\" \",\"password\":\"x\"}","{\"username\":\"ada\",\"password\":\" \"}",
            "{\"username\":\"ada\",\"password\":\"x\",\"role\":\"admin\"}",
            "{\"username\":\"ada\",\"password\":\"x\",\"studentId\":1}",
            "{\"identifier\":\"ada\",\"password\":\"x\"}",
            "{\"username\":\"ada\",\"username\":\"other\",\"password\":\"x\"}","{}{}"})
    void invalidJsonOrUnsupportedFieldsRejectBeforeServiceMutation(String body) throws Exception {
        var response=post("/api/v1/auth/login",body,null);assertEquals(400,response.statusCode());
        var error=JSON.readTree(response.body());assertEquals(Set.of("code","message","details","requestId"),Set.copyOf(error.propertyNames()));
        UUID.fromString(error.get("requestId").stringValue());verifyNoInteractions(STORE);
    }
    @Test void unknownAndWrongCredentialsHaveIdenticalSafeResponseExceptFreshRequestId() throws Exception {
        var unknown=post("/api/v1/auth/login","{\"username\":\"unknown\",\"password\":\"secret-input\"}",null);
        var wrong=post("/api/v1/auth/login","{\"username\":\"ada\",\"password\":\"secret-input\"}",null);
        assertEquals(401,unknown.statusCode());assertEquals(401,wrong.statusCode());
        var a=(ObjectNode)JSON.readTree(unknown.body());var b=(ObjectNode)JSON.readTree(wrong.body());
        assertNotEquals(a.get("requestId"),b.get("requestId"));a.remove("requestId");b.remove("requestId");assertEquals(a,b);
        assertFalse(unknown.body().contains("unknown"));assertFalse(wrong.body().contains("secret-input"));
        verify(STORE,never()).createSession(any(),any(),any());
    }
    @Test void logoutRevokesCurrentSidAndReusingTheJwtIsRejected() throws Exception {
        String token=login();long sid=TOKENS.verify(token).sid();
        assertEquals(204,post("/api/v1/auth/logout","",token).statusCode());assertTrue(REVOKED.contains(sid));
        assertEquals(401,post("/api/v1/auth/logout","",token).statusCode());
        assertEquals(401,post("/students","{}",token).statusCode());
    }
    @ParameterizedTest @ValueSource(strings={"malformed","forged","expired","revoked"})
    void invalidJwtIsRejectedOnEveryProtectedRequest(String kind) throws Exception {
        String token=login();var claims=TOKENS.verify(token);
        switch(kind) {
            case "malformed"->token="not-a-jwt";
            case "forged"->token=new AccessTokens(key(),CLOCK).issue(1L,claims.sid(),START);
            case "expired"->NOW.set(START.plusSeconds(900));
            case "revoked"->REVOKED.add(claims.sid());
        }
        assertEquals(401,post("/api/v1/auth/logout","",token).statusCode());
    }
    @Test void logoutCannotTargetAnotherSessionViaBody() throws Exception {
        String token=login();var response=post("/api/v1/auth/logout","{\"sessionId\":999}",token);
        assertEquals(400,response.statusCode());assertTrue(REVOKED.isEmpty());
    }
    @Test void protectedBusinessOperationsDenyAnonymousAndAuthenticatedUsers() throws Exception {
        String token=login();
        for(String route:new String[]{"/students","/courses","/enrollments"}) {
            assertEquals(401,post(route,"{}",null).statusCode());assertEquals(403,post(route,"{}",token).statusCode());
        }
        var health=client.send(HttpRequest.newBuilder(URI.create(base+"/health")).GET().build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(200,health.statusCode());
        assertEquals("UP",JSON.readTree(health.body()).get("status").stringValue());
    }
    @Test void inactiveAccountStopsLoginAndExistingToken() throws Exception {
        String token=login();ACTIVE.set(false);
        assertEquals(401,post("/api/v1/auth/login","{\"username\":\"ada\",\"password\":\"test password\"}",null).statusCode());
        assertEquals(401,post("/api/v1/auth/logout","",token).statusCode());
    }
    @Test void commitFailureProducesSanitized500WithoutToken() throws Exception {
        doThrow(new IllegalStateException("jdbc:private password=secret")).when(MANAGER).commit(any());
        var response=post("/api/v1/auth/login","{\"username\":\"ada\",\"password\":\"test password\"}",null);
        assertEquals(500,response.statusCode());assertFalse(response.body().contains("accessToken"));
        assertFalse(response.body().contains("jdbc:"));assertFalse(response.body().contains("secret"));
    }
    @Test void credentialDtosDoNotPrintSecrets() {
        assertFalse(new LoginRequest("ada","secret").toString().contains("secret"));
        assertFalse(new LoginResponse("bearer-secret","Bearer",900,new LoginResponse.Account(1L,AccountRole.STUDENT)).toString().contains("bearer-secret"));
    }
}

package com.example.sis.auth;
import static org.junit.jupiter.api.Assertions.*;
import com.example.sis.SisFoundationApplication;
import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
class AuthenticationSecurityTest {
    @Test void defaultProfileHealthIsPublicAndBusinessOperationsRemainDenied() throws Exception {
        try(var context=new SpringApplicationBuilder(SisFoundationApplication.class).run("--spring.profiles.active=default","--server.port=0")) {
            int port=((WebServerApplicationContext)context).getWebServer().getPort();
            try(var client=HttpClient.newHttpClient()) {
                String base="http://127.0.0.1:"+port;
                assertEquals(200,client.send(HttpRequest.newBuilder(URI.create(base+"/health")).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
                for(String route:new String[]{"/students","/courses","/enrollments","/auth/login","/auth/logout","/api/v1/auth/login","/api/v1/auth/logout","/api/v1/course-offerings","/api/v1/enrollments","/api/v1/students/1/enrollments"}) {
                    var response=client.send(HttpRequest.newBuilder(URI.create(base+route)).POST(HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.ofString());
                    assertEquals(401,response.statusCode());assertFalse(response.body().contains("password_hash"));
                    assertFalse(response.body().contains("jdbc:"));
                }
                var forged=client.send(HttpRequest.newBuilder(URI.create(base+"/students")).header("Authorization","Bearer forged").GET().build(),HttpResponse.BodyHandlers.ofString());
                assertEquals(401,forged.statusCode());
                assertTrue(context.getBeansOfType(AccountAuthenticationService.class).isEmpty());
            }
        }
    }
    @Test void enabledAuthenticationWithoutPostgresCannotStart() {
        new ApplicationContextRunner().withUserConfiguration(AuthenticationConfiguration.class)
                .withPropertyValues("sis.auth.enabled=true").run(context->assertNotNull(context.getStartupFailure()));
    }
    @org.springframework.boot.test.context.TestConfiguration(proxyBeanMethods=false)
    static class TestLiveSession {
        static final java.time.Clock CLOCK=java.time.Clock.systemUTC();
        static final AccessTokens TOKENS=new AccessTokens(AuthenticationUnitTest.key(),CLOCK);
        @org.springframework.context.annotation.Bean
        AccountAuthenticationService testSessionService() {
            var store=org.mockito.Mockito.mock(AccountSessionStore.class,org.mockito.Mockito.withSettings().mockMaker(org.mockito.MockMakers.INLINE));
            org.mockito.Mockito.when(store.live(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any()))
                .thenReturn(java.util.Optional.of(new AccountPrincipal(1L,2L,null,AccountRole.STUDENT,null)));
            var manager=org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class);
            org.mockito.Mockito.when(manager.getTransaction(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new org.springframework.transaction.support.SimpleTransactionStatus());
            return new AccountAuthenticationService(store,new PasswordHashing(),TOKENS,CLOCK,manager);
        }
    }
    @Test void authenticatedIdentityStillGetsNoUnapprovedBusinessPermission() throws Exception {
        // Test-only live-store stub proves security orchestration, NOT real PostgreSQL session validity.
        try(var context=new SpringApplicationBuilder(SisFoundationApplication.class,TestLiveSession.class)
                .run("--spring.profiles.active=default","--server.port=0")) {
            int port=((WebServerApplicationContext)context).getWebServer().getPort();
            String jwt=TestLiveSession.TOKENS.issue(1L,2L,java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
            try(var client=HttpClient.newHttpClient()) {
                var response=client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/students"))
                        .header("Authorization","Bearer "+jwt).POST(HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.ofString());
                assertEquals(403,response.statusCode());
            }
        }
    }
}

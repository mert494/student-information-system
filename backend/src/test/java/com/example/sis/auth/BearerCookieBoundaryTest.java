package com.example.sis.auth;

import static org.junit.jupiter.api.Assertions.*;
import com.example.sis.SisFoundationApplication;
import java.net.URI;
import java.net.http.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;

/** Regression of the existing bearer-only premise; does not change or close the Sonar CSRF finding. */
class BearerCookieBoundaryTest {
    @Test void aValidBearerInCookiesDoesNotAuthenticateOrCreateAnAmbientSession() throws Exception {
        try(var context=new SpringApplicationBuilder(SisFoundationApplication.class,AuthenticationSecurityTest.TestLiveSession.class)
                .run("--spring.profiles.active=default","--server.port=0")) {
            int port=((WebServerApplicationContext)context).getWebServer().getPort();
            var uri=URI.create("http://127.0.0.1:"+port+"/students");
            String jwt=AuthenticationSecurityTest.TestLiveSession.TOKENS.issue(1L,2L,Instant.now().truncatedTo(ChronoUnit.SECONDS));
            try(var client=HttpClient.newHttpClient()) {
                var cookie=client.send(HttpRequest.newBuilder(uri).header("Cookie","JSESSIONID=synthetic; accessToken="+jwt)
                    .POST(HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.ofString());
                assertEquals(401,cookie.statusCode());assertTrue(cookie.headers().allValues("set-cookie").isEmpty());
                var bearer=client.send(HttpRequest.newBuilder(uri).header("Authorization","Bearer "+jwt)
                    .POST(HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.ofString());
                assertEquals(403,bearer.statusCode(),"Authenticated, but default profile still denies business operations");
                assertTrue(bearer.headers().allValues("set-cookie").isEmpty());
            }
        }
    }
}

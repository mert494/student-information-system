package com.example.sis.persistence;

import static org.junit.jupiter.api.Assertions.*;

import com.example.sis.SisFoundationApplication;
import jakarta.persistence.EntityManagerFactory;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import tools.jackson.databind.ObjectMapper;

class FoundationProfileTest {
    @Test
    void defaultProfileServesOnlyProcessHealthWithoutDatabaseInfrastructure() throws Exception {
        // The default profile must remain usable with DB libraries on the classpath.
        try (var context = new SpringApplicationBuilder(SisFoundationApplication.class)
                .run("--server.port=0", "--spring.profiles.active=default")) {
            assertTrue(context.getBeansOfType(DataSource.class).isEmpty());
            assertTrue(context.getBeansOfType(EntityManagerFactory.class).isEmpty());
            assertTrue(context.getBeansOfType(Flyway.class).isEmpty());
            int port = ((WebServerApplicationContext) context).getWebServer().getPort();
            try (var client = HttpClient.newHttpClient()) {
                var response = client.send(HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + port + "/health")).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                assertEquals(200, response.statusCode());
                var body = new ObjectMapper().readTree(response.body());
                assertEquals(3, body.size());
                assertEquals("UP", body.get("status").asString());
                assertEquals("sis-foundation", body.get("service").asString());
                assertTrue(body.get("uptimeSeconds").asLong() >= 0);
                var diagnostics = client.send(HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + port + "/actuator/health")).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                assertEquals(404, diagnostics.statusCode());
                assertFalse(diagnostics.body().contains("jdbc:"));
                assertFalse(diagnostics.body().contains("password"));
                assertFalse(diagnostics.body().contains("stackTrace"));
            }
        }
    }
}

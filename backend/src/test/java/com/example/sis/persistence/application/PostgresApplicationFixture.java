package com.example.sis.persistence.application;

import static org.junit.jupiter.api.Assertions.*;

import com.example.sis.SisFoundationApplication;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.function.Executable;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * #57/#58 integration support, real PostgreSQL only. Each suite owns a different
 * fresh database on a disposable cluster of its own. No test-wide transaction, reset, mocks or H2.
 * This class deletes nothing. PostgresTestAccounts.useOnly may remove a database, but only one
 * that this test run provably created on this cluster; it stops before any removal otherwise.
 */
public final class PostgresApplicationFixture implements AutoCloseable {
    private static final AtomicLong TOKENS = new AtomicLong(System.nanoTime());
    private final ConfigurableApplicationContext context;
    private final JdbcClient jdbc;

    private PostgresApplicationFixture(ConfigurableApplicationContext context) {
        this.context = context;
        jdbc = JdbcClient.create(context.getBean(DataSource.class));
    }

    public static PostgresApplicationFixture open(String urlVariable, String databasePrefix) throws Exception {
        assertEquals("yes", System.getenv("SIS_APPLICATION_PERSISTENCE_DISPOSABLE"),
                "Explicit ownership of newly provisioned disposable databases is required");
        String url = System.getenv(urlVariable);
        assertNotNull(url, "Supply " + urlVariable + " for this suite's own fresh database");
        assertTrue(url.startsWith("jdbc:postgresql://"), "Actual PostgreSQL JDBC URL is required");
        String user = System.getenv("SPRING_DATASOURCE_USERNAME");
        String password = System.getenv("SPRING_DATASOURCE_PASSWORD");
        assertNotNull(user);
        assertNotNull(password);
        com.example.sis.persistence.PostgresTestAccounts.useOnly(url,user,password);
        // Inspect before Flyway can write. Never clean or reuse an existing schema.
        try (var connection = DriverManager.getConnection(url, user, password);
             var statement = connection.createStatement()) {
            try (var result = statement.executeQuery(
                    "select current_database(), current_setting('server_encoding'), current_setting('server_version')")) {
                assertTrue(result.next());
                assertTrue(result.getString(1).startsWith(databasePrefix), "Wrong dedicated database prefix");
                assertEquals("UTF8", result.getString(2));
                assertEquals("18.7", result.getString(3).split(" ")[0]);
            }
            try (var result = statement.executeQuery("""
                    select count(*) from information_schema.tables
                    where table_schema not in ('pg_catalog','information_schema')
                    """)) {
                assertTrue(result.next());
                assertEquals(0L, result.getLong(1), "Use a fresh empty database; an existing schema is never reset");
            }
        }
        // Per-suite URL explicitly overrides any caller's generic datasource URL.
        var context = com.example.sis.persistence.PostgresTestAccounts.application(SisFoundationApplication.class)
                .web(WebApplicationType.NONE).profiles("postgres").run("--spring.datasource.url=" + url);
        var fixture = new PostgresApplicationFixture(context);
        try {
            fixture.assertV1ThroughV4();
            return fixture;
        } catch (RuntimeException | Error failure) {
            fixture.close();
            throw failure;
        }
    }

    public void assertV1ThroughV4() {
        assertEquals(List.of("1", "2", "3", "4", "5", "6", "7"), Arrays.stream(context.getBean(Flyway.class).info().applied())
                .map(migration -> migration.getVersion().getVersion()).toList());
        assertEquals("7", context.getBean(Flyway.class).info().current().getVersion().getVersion());
        assertEquals(7L, com.example.sis.persistence.PostgresTestAccounts.bootstrapJdbc(context.getEnvironment().getRequiredProperty("spring.datasource.url")).sql("select count(*) from flyway_schema_history where success")
                .query(Long.class).single());
        assertEquals("validate", context.getEnvironment().getProperty("spring.jpa.hibernate.ddl-auto"));
    }

    public static String token() {
        return Long.toUnsignedString(TOKENS.incrementAndGet());
    }

    public <T> T bean(Class<T> type) {
        return context.getBean(type);
    }

    public JdbcClient jdbc() {
        return jdbc;
    }

    public static void assertSqlFailure(String constraint, String state, Executable operation) {
        var error = assertThrows(DataIntegrityViolationException.class, operation);
        var sql = assertInstanceOf(SQLException.class, error.getMostSpecificCause());
        assertEquals(state, sql.getSQLState());
        assertTrue(sql.getMessage().contains(constraint), "Expected database constraint " + constraint);
    }

    @Override
    public void close() {
        context.close();
    }
}

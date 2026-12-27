package com.example.sis.persistence;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.flyway.autoconfigure.FlywayProperties;
import org.springframework.boot.hibernate.autoconfigure.HibernateProperties;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.core.env.SystemEnvironmentPropertySource;

class PostgresConfigurationTest {
    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties({DataSourceProperties.class, HibernateProperties.class, FlywayProperties.class})
    static class PropertiesBinding { }

    @Test
    void postgresProfileBindsEnvironmentAndLeavesSchemaOwnershipWithFlyway() {
        new ApplicationContextRunner()
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("fixture-systemEnvironment", Map.of(
                                "SPRING_PROFILES_ACTIVE", "postgres",
                                "SPRING_DATASOURCE_URL", "jdbc:postgresql://127.0.0.1:65432/fixture",
                                "SPRING_DATASOURCE_USERNAME", "fixture-user",
                                "SPRING_DATASOURCE_PASSWORD", "fixture-dummy-password",
                                "SPRING_FLYWAY_USER", "fixture-migrator",
                                "SPRING_FLYWAY_PASSWORD", "fixture-dummy-migration-password",
                                "SPRING_FLYWAY_INITSQLS_0", "SET ROLE sis_s404_schema_owner"))))
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(PropertiesBinding.class)
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    var datasource = context.getBean(DataSourceProperties.class);
                    assertEquals("jdbc:postgresql://127.0.0.1:65432/fixture", datasource.getUrl());
                    assertEquals("fixture-user", datasource.getUsername());
                    assertEquals("fixture-dummy-password", datasource.getPassword());
                    assertEquals("validate", context.getBean(HibernateProperties.class).getDdlAuto());
                    var flyway = context.getBean(FlywayProperties.class);
                    assertTrue(flyway.isEnabled());
                    assertEquals(datasource.getUrl(), flyway.getUrl());
                    assertEquals("fixture-migrator", flyway.getUser());
                    assertEquals("fixture-dummy-migration-password", flyway.getPassword());
                    assertEquals(java.util.List.of("SET ROLE sis_s404_schema_owner"), flyway.getInitSqls());
                    assertTrue(flyway.isValidateOnMigrate());
                    assertTrue(flyway.isCleanDisabled());
                    assertFalse(flyway.isBaselineOnMigrate());
                    assertEquals(0, flyway.getConnectRetries());
                    assertNull(context.getEnvironment().getProperty("spring.autoconfigure.exclude"));
                    assertEquals("never", context.getEnvironment().getProperty("spring.sql.init.mode"));
                });
    }
}

package com.example.sis.persistence;

import static org.junit.jupiter.api.Assertions.*;

import com.example.sis.SisFoundationApplication;
import com.example.sis.student.persistence.Student;
import com.example.sis.course.persistence.Course;
import com.example.sis.enrollment.persistence.CourseOffering;
import com.example.sis.department.persistence.Department;
import com.example.sisdrift.InvalidSchemaInfo;
import com.example.sisfixture.SchemaInfo;
import jakarta.persistence.EntityManagerFactory;
import java.time.Instant;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.hibernate.tool.schema.spi.SchemaManagementException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Explicit -Ppostgres-it only, with an externally supplied disposable PostgreSQL. */
class PostgresPersistenceIT {
    @TestConfiguration(proxyBeanMethods = false)
    @EntityScan(basePackageClasses = {SchemaInfo.class, Student.class, Department.class, Course.class, CourseOffering.class})
    static class FixtureMapping { }

    @TestConfiguration(proxyBeanMethods = false)
    @EntityScan(basePackageClasses = {InvalidSchemaInfo.class, Student.class, Department.class, Course.class, CourseOffering.class})
    static class InvalidMapping { }

    private SpringApplicationBuilder application(Class<?> mapping) {
        return com.example.sis.persistence.PostgresTestAccounts.application(SisFoundationApplication.class, mapping)
                .web(WebApplicationType.NONE).profiles("postgres");
    }

    private void assertMigrated(ConfigurableApplicationContext context) {
        assertEquals("validate", context.getEnvironment().getProperty("spring.jpa.hibernate.ddl-auto"));
        assertEquals("7", context.getBean(Flyway.class).info().current().getVersion().getVersion());
        var jdbc = PostgresTestAccounts.bootstrapJdbc(context.getEnvironment().getRequiredProperty("spring.datasource.url"));
        assertEquals(1L, jdbc.sql("select count(*) from flyway_schema_history where success and version = '1'")
                .query(Long.class).single());
        assertEquals("PostgreSQL", jdbc.sql("select split_part(version(), ' ', 1)").query(String.class).single());
        assertEquals("18.7", jdbc.sql("show server_version").query(String.class).single().split(" ")[0]);
    }

    @Test
    void jpaWritesCommitAndSurviveACompleteApplicationRestart() {
        String marker = "jpa-" + UUID.randomUUID();
        Long departmentId;
        try (var context = application(FixtureMapping.class).run()) {
            assertMigrated(context);
            try (var entityManager = context.getBean(EntityManagerFactory.class).createEntityManager()) {
                entityManager.getTransaction().begin();
                var row = Department.create(marker);
                entityManager.persist(row);
                entityManager.getTransaction().commit();
                departmentId=row.getId();
            }
        }
        try (var context = application(FixtureMapping.class).run()) {
            assertMigrated(context);
            assertEquals(0, context.getBean(Flyway.class).migrate().migrationsExecuted);
            try (var entityManager = context.getBean(EntityManagerFactory.class).createEntityManager()) {
                var row = entityManager.find(Department.class, departmentId);
                assertNotNull(row);
                assertEquals(marker, row.getName());
            }
        }
    }

    @Test
    void hibernateRejectsAMappingWithAMissingColumnWithoutCreatingIt() {
        var error = assertThrows(RuntimeException.class, () -> {
            try (var ignored = application(InvalidMapping.class).run()) {
                fail("Hibernate must reject the missing column");
            }
        });
        Throwable cause = error;
        while (cause.getCause() != null && !(cause instanceof SchemaManagementException)) {
            cause = cause.getCause();
        }
        assertInstanceOf(SchemaManagementException.class, cause);
        assertTrue(cause.getMessage().contains("missing_column"));
    }
}

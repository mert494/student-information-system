package com.example.sis.enrollment.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.sis.enrollment.application.*;
import java.time.Clock;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/** Bean construction only. No PostgreSQL execution or concurrency claim. */
class EnrollmentPersistenceWiringTest {
    @Test
    void postgresProfileWiresExistingApplicationServiceToActualAdapterTypesAndUtcClock() {
        try (var context = new AnnotationConfigApplicationContext()) {
            var jdbc = mock(JdbcClient.class);
            var manager = mock(PlatformTransactionManager.class);
            context.getEnvironment().setActiveProfiles("postgres");
            context.registerBean(JdbcClient.class, () -> jdbc);
            context.registerBean(PlatformTransactionManager.class, () -> manager);
            context.register(EnrollmentPersistenceConfiguration.class);
            context.refresh();
            assertNotNull(context.getBean(EnrollmentApplicationService.class));
            assertInstanceOf(PostgresAtomicEnrollmentAdapter.class, context.getBean(AtomicEnrollmentPort.class));
            assertInstanceOf(PostgresEnrollmentFactsAdapter.class, context.getBean(EnrollmentFactsPort.class));
            assertEquals(ZoneOffset.UTC, context.getBean(Clock.class).getZone());
            verifyNoInteractions(jdbc, manager);
        }
    }
}

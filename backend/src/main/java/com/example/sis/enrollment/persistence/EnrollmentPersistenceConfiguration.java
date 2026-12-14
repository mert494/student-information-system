package com.example.sis.enrollment.persistence;

import com.example.sis.enrollment.application.*;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/** Real adapters only in postgres profile. Default process-health startup stays database-free. */
@Configuration(proxyBeanMethods = false)
@Profile("postgres")
@Import(EnrollmentApplicationWiring.class)
public class EnrollmentPersistenceConfiguration {
    @Bean
    @ConditionalOnMissingBean(Clock.class)
    Clock enrollmentClock() { return Clock.systemUTC(); }
    @Bean
    PostgresAtomicEnrollmentAdapter atomicEnrollmentPort(JdbcClient jdbc, PlatformTransactionManager manager, Clock clock) {
        return new PostgresAtomicEnrollmentAdapter(jdbc, manager, clock);
    }
    @Bean
    PostgresEnrollmentFactsAdapter enrollmentFactsPort(JdbcClient jdbc, PlatformTransactionManager manager) {
        return new PostgresEnrollmentFactsAdapter(jdbc, manager);
    }
}

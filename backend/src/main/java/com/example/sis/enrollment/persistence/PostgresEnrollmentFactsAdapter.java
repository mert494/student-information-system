package com.example.sis.enrollment.persistence;

import com.example.sis.enrollment.application.EnrollmentFactsPort;
import com.example.sis.enrollment.domain.EnrollmentFacts;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Preliminary pair-scoped persisted snapshot, never a concurrency guarantee. */
public final class PostgresEnrollmentFactsAdapter implements EnrollmentFactsPort<Long, Long> {
    private final EnrollmentStateReader reader;
    private final TransactionTemplate transactions;
    public PostgresEnrollmentFactsAdapter(JdbcClient jdbc, PlatformTransactionManager manager) {
        reader = new EnrollmentStateReader(jdbc);
        transactions = EnrollmentTransactions.write(manager);
        transactions.setReadOnly(true);
    }
    @Override
    public EnrollmentFacts load(Long student, Long offering) {
        return transactions.execute(tx -> reader.facts(student, reader.offering(offering, false), false));
    }
}

package com.example.sis.enrollment.persistence;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Local technical addendum: own READ COMMITTED transaction, never a stale outer snapshot.
 * PostgreSQL row locks serialize all writes affecting an Offering's occupied seats/capacity.
 * Each statement after a lock wait sees newly committed rows. REQUIRES_NEW also ensures
 * the caller only receives success after this transaction commits. Lock/commit failures propagate.
 */
final class EnrollmentTransactions {
    private EnrollmentTransactions() { }
    static TransactionTemplate write(PlatformTransactionManager manager) {
        var tx = new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        return tx;
    }
}

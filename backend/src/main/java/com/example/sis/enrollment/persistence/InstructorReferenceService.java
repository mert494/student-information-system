package com.example.sis.enrollment.persistence;

import com.example.sis.auth.AccountAuthorizationService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;

/** [TODO] Instructor preparation: existing ADMIN-only identity lookup, no new permissions. */
@Service
@Profile("postgres")
@ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class InstructorReferenceService {
    private final InstructorRepository instructors;
    private final AccountAuthorizationService authorization;
    private final TransactionTemplate tx;
    public InstructorReferenceService(InstructorRepository instructors,AccountAuthorizationService authorization,PlatformTransactionManager manager) {
        this.instructors=instructors;this.authorization=authorization;tx=new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public List<Long> listIds(Authentication actor) {
        return tx.execute(status->{authorization.requireAdmin(actor);
            return instructors.findAll().stream().map(Instructor::getId).toList();});
    }
}

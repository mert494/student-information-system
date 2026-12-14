package com.example.sis.enrollment.persistence;
import com.example.sis.auth.AccountAuthorizationService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.security.core.Authentication;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
/** AD-TERM-01 controlled internal setup only; no public endpoint, catalog attributes or bootstrap identity.
 * Obtain Authentication from the real authenticated server context; the live Admin gate rechecks it in this transaction.
 * Returned generated IDs can be used in the Offering request. Instructor Account linkage uses the existing
 * AccountProvisioningService separately; this service invents no account/role assignment.
 */
@Service
@Profile("postgres")
@ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class AcademicReferenceProvisioningService {
    private final AccountAuthorizationService authorization;private final JdbcClient jdbc;private final TransactionTemplate tx;
    public AcademicReferenceProvisioningService(AccountAuthorizationService authorization,JdbcClient jdbc,PlatformTransactionManager manager) {
        this.authorization=authorization;this.jdbc=jdbc;tx=new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public Long createAcademicTerm(Authentication admin) {
        return tx.execute(status->{authorization.requireAdmin(admin);
            return jdbc.sql("insert into public.academic_term default values returning id").query(Long.class).single();});
    }
    public Long createInstructor(Authentication admin) {
        return tx.execute(status->{authorization.requireAdmin(admin);
            return jdbc.sql("insert into public.instructor default values returning id").query(Long.class).single();});
    }
}

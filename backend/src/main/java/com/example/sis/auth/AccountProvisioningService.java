package com.example.sis.auth;
import java.util.Objects;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
/** Internal Admin-only provisioning. Explicit role; no signup, bootstrap, default role or self-promotion. */
public final class AccountProvisioningService {
    @FunctionalInterface public interface AdministrativeAuthorizer {void requireAuthorized(Authentication context);}
    private final AdministrativeAuthorizer authorizer;private final AccountSessionStore store;
    private final PasswordHashing passwords;private final TransactionTemplate tx;private final TransactionTemplate participating;
    public AccountProvisioningService(AdministrativeAuthorizer authorizer,AccountSessionStore store,PasswordHashing passwords,PlatformTransactionManager manager) {
        this.authorizer=authorizer;this.store=store;this.passwords=passwords;tx=new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        participating=new TransactionTemplate(manager);participating.setPropagationBehavior(TransactionDefinition.PROPAGATION_MANDATORY);
    }
    public Long provision(Authentication context,String username,String password,Long student,AccountRole role,Long instructor) {
        if(context==null || !context.isAuthenticated())throw new AccessDeniedException("Access denied");
        return tx.execute(status->provisionRow(context,username,password,student,role,instructor));
    }
    /** Atomically joins controlled Student+Account provisioning; cannot run without an outer transaction. */
    public Long provisionInCurrentTransaction(Authentication context,String username,String password,Long student,AccountRole role,Long instructor) {
        if(context==null || !context.isAuthenticated())throw new AccessDeniedException("Access denied");
        return participating.execute(status->provisionRow(context,username,password,student,role,instructor));
    }
    private Long provisionRow(Authentication context,String username,String password,Long student,AccountRole role,Long instructor) {
            authorizer.requireAuthorized(context); // Production gate re-reads/locks live Account+Session in THIS transaction.
            Objects.requireNonNull(role,"Explicit approved role is required");
            if((role==AccountRole.INSTRUCTOR)!=(instructor!=null))throw new IllegalArgumentException("Instructor provisioning requires an explicit Instructor binding");
            String normalized=UsernameNormalization.normalize(username),hash=passwords.hash(password);
            Long account=store.provision(normalized,hash,student,role);
            if(instructor!=null)store.bindInstructor(account,instructor); // failure rolls the new Account back
            return account;
    }
}

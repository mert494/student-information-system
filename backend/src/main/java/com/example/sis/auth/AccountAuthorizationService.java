package com.example.sis.auth;
import java.time.Clock;
import java.util.Objects;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
/** AD-AUTH-03 PO-approved policy foundation. Invoke INSIDE the protected write transaction
 * so authorization locks and writes share a transaction; standalone checks grant no future capability.
 * No permission derives from client role/Student fields or a JWT role claim.
 */
public final class AccountAuthorizationService {
    private final AccountSessionStore store;private final Clock clock;private final TransactionTemplate tx;
    public AccountAuthorizationService(AccountSessionStore store,Clock clock,PlatformTransactionManager manager) {
        this.store=store;this.clock=clock;tx=new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
    }
    private AccountPrincipal current(Authentication context) {
        if(context==null || !context.isAuthenticated() || !(context.getPrincipal() instanceof AccountPrincipal reference))throw new AuthenticationFailed();
        return store.current(reference,clock.instant()).orElseThrow(AuthenticationFailed::new);
    }
    /** Internal server-side role resolution for authorized discovery; never a client role claim. */
    public AccountPrincipal requireCurrent(Authentication context) {
        return tx.execute(status->current(context));
    }
    public AccountPrincipal requireAdmin(Authentication context) {
        return tx.execute(status->{var current=current(context);if(current.role()!=AccountRole.ADMIN)throw denied();return current;});
    }
    /** Student can select only their own record; Admin may act for an explicitly selected owner.
     * Enrollment business rules still execute separately and cannot be bypassed by Admin.
     */
    public Long requireStudentOwner(Authentication context,Long owner) {
        return tx.execute(status->{var current=current(context);
            if(owner==null || (current.role()!=AccountRole.ADMIN &&
                    (current.role()!=AccountRole.STUDENT || !Objects.equals(current.studentId(),owner))))throw denied();
            return owner;});
    }
    public Long ownStudent(Authentication context) {
        return tx.execute(status->{var current=current(context);
            if(current.role()!=AccountRole.STUDENT || current.studentId()==null)throw denied();return current.studentId();});
    }
    public Long requireAssignedOffering(Authentication context,Long offering) {
        return tx.execute(status->{var current=current(context);
            if(current.role()!=AccountRole.INSTRUCTOR || current.instructorId()==null || offering==null
                    || !store.assignedOffering(offering,current.instructorId()))throw denied();return current.instructorId();});
    }
    private static AccessDeniedException denied(){return new AccessDeniedException("Access denied");}
}

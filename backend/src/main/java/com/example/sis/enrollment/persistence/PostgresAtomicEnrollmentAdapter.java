package com.example.sis.enrollment.persistence;
import com.example.sis.enrollment.application.AtomicEnrollmentPort;
import com.example.sis.enrollment.domain.*;
import com.example.sis.auth.AccountAuthorizationService;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.dao.DataIntegrityViolationException;
/** AD-ENROLL-01, PO AD-AUTH-03. ONE insert engine for legacy trusted internal and authorized HTTP callers. */
public final class PostgresAtomicEnrollmentAdapter implements AtomicEnrollmentPort<Long, Long> {
    private final JdbcClient jdbc;private final EnrollmentStateReader reader;
    private final TransactionTemplate transactions;private final Clock clock;
    public PostgresAtomicEnrollmentAdapter(JdbcClient jdbc,PlatformTransactionManager manager,Clock clock) {
        this.jdbc=jdbc;reader=new EnrollmentStateReader(jdbc);transactions=EnrollmentTransactions.write(manager);this.clock=clock;
    }
    /** Receipt is returned only after execute commits. No rejected result exposes private record metadata. */
    public record Attempt(Result result,Long enrollmentId,Long studentId) {
        public Attempt {
            Objects.requireNonNull(result);
            if(result.created()?(enrollmentId==null || studentId==null):(enrollmentId!=null || studentId!=null))
                throw new IllegalArgumentException("Only a committed insertion has a receipt");
        }
    }
    @Override public Result attempt(Long student,Long offering,Instant snapshotTime) {
        return execute(()->Objects.requireNonNull(student,"Student reference is required"),offering).result();
    }
    public Attempt attemptSelf(Authentication actor,Long offering,AccountAuthorizationService authorization) {
        return execute(()->authorization.ownStudent(actor),offering);
    }
    public Attempt attemptForStudent(Authentication actor,Long owner,Long offering,AccountAuthorizationService authorization) {
        return execute(()->{authorization.requireAdmin(actor);return Objects.requireNonNull(owner,"Target Student is required");},offering);
    }
    private Attempt execute(Supplier<Long> authorizedOwner,Long offering) {
        try {
            return transactions.execute(tx->{
                // Account/Session FOR SHARE locks protect role, Student binding and revocation through commit.
                Long owner=authorizedOwner.get();
                var locked=reader.offering(offering,true);
                var facts=reader.facts(owner,locked,true);
                // Recheck live session/role/owner AFTER potentially waiting on Offering/Student/Course locks.
                if(!Objects.equals(owner,authorizedOwner.get()))throw new AccessDeniedException("Access denied");
                var decision=EnrollmentPolicy.evaluate(facts,clock.instant());
                if(!decision.permitted())return rejected(decision);
                Long id=jdbc.sql("""
                        insert into public.enrollment(student_id, course_offering_id)
                        values (:student, :offering) returning id
                        """).param("student",owner).param("offering",offering).query(Long.class).single();
                return new Attempt(Result.committed(),id,owner);
            }); // callback receipt is not externally visible until actual commit succeeds
        } catch(DataIntegrityViolationException failure) {
            if(failure.getMostSpecificCause() instanceof SQLException sql && "23505".equals(sql.getSQLState())
                    && sql.getMessage()!=null && sql.getMessage().contains("uq_enrollment_student_offering"))
                return rejected(new PolicyDecision(Set.of(RejectionReason.ALREADY_ENROLLED)));
            throw failure;
        }
    }
    private static Attempt rejected(PolicyDecision decision){return new Attempt(Result.rejected(decision),null,null);}
}

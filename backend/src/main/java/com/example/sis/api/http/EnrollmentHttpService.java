package com.example.sis.api.http;
import com.example.sis.api.contract.ApiFailure;
import com.example.sis.auth.AccountAuthorizationService;
import com.example.sis.enrollment.application.*;
import com.example.sis.enrollment.persistence.*;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
/** Actor-scoped orchestration through the EXISTING EnrollmentApplicationService and real facts/atomic adapters.
 * Preliminary authorization is not trusted for writes: the atomic adapter re-resolves owner inside its transaction.
 */
@Service
@Profile("postgres")
@ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class EnrollmentHttpService {
    private final AccountAuthorizationService authorization;private final PostgresEnrollmentFactsAdapter facts;
    private final PostgresAtomicEnrollmentAdapter atomic;private final EnrollmentRecordService records;
    private final TransactionTemplate scoped;private final Clock clock;private final JdbcClient jdbc;
    private final EnrollmentJsonDecoder decoder=new EnrollmentJsonDecoder();
    private record Actor(Authentication caller,Long adminTarget) {}
    public EnrollmentHttpService(AccountAuthorizationService authorization,PostgresEnrollmentFactsAdapter facts,
            PostgresAtomicEnrollmentAdapter atomic,EnrollmentRecordService records,PlatformTransactionManager manager,Clock clock,JdbcClient jdbc) {
        this.authorization=authorization;this.facts=facts;this.atomic=atomic;this.records=records;this.clock=clock;this.jdbc=jdbc;
        scoped=new TransactionTemplate(manager);scoped.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        scoped.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    private Long owner(Actor actor) {
        if(actor.adminTarget()==null)return authorization.ownStudent(actor.caller());
        authorization.requireAdmin(actor.caller());return actor.adminTarget();
    }
    public EnrollmentResponse createSelf(Authentication caller,String json){return create(new Actor(caller,null),json);}
    public EnrollmentResponse createForStudent(Authentication caller,Long target,String json){
        if(target==null || target<=0)throw ApiFailure.invalid(ApiFailure.Violation.INVALID_VALUE);
        return create(new Actor(caller,target),json);
    }
    private EnrollmentResponse create(Actor actor,String json) {
        // Only request-local receipt state; no in-memory enrollment store or fake adapter.
        var receipt=new AtomicReference<PostgresAtomicEnrollmentAdapter.Attempt>();
        var request=scoped.execute(tx->{owner(actor);return decoder.create(json);});
        var application=new EnrollmentApplicationService<Actor,Long>(
            (authorizedActor,offering)->scoped.execute(tx->facts.load(owner(authorizedActor),offering)),
            (authorizedActor,offering,now)->{
                var committed=authorizedActor.adminTarget()==null?
                    atomic.attemptSelf(authorizedActor.caller(),offering,authorization):
                    atomic.attemptForStudent(authorizedActor.caller(),authorizedActor.adminTarget(),offering,authorization);
                receipt.set(committed);return committed.result();
            },clock);
        var outcome=application.enroll(actor,new EnrollmentCommand<>(request.courseOfferingId()));
        if(outcome.status()!=EnrollmentOutcome.Status.ENROLLED)throw new ApiFailure(ApiFailure.Kind.CONFLICT);
        var committed=receipt.get();
        if(committed==null || !committed.result().created())throw new IllegalStateException("Committed Enrollment receipt is required");
        return new EnrollmentResponse(committed.enrollmentId(),committed.studentId(),request.courseOfferingId());
    }
    public List<EnrollmentResponse> listSelf(Authentication caller) {
        return scoped.execute(tx->{Long owner=authorization.ownStudent(caller);
            return records.listOwn(owner).stream().map(row->new EnrollmentResponse(row.id(),owner,row.offeringId())).toList();});
    }
    public EnrollmentResponse findSelf(Authentication caller,Long id) {
        return scoped.execute(tx->{
            Long owner=authorization.ownStudent(caller);
            // Narrow ownership classification returns NO foreign Student ID or private Enrollment data.
            boolean owned=jdbc.sql("select student_id=:owner from public.enrollment where id=:id")
                    .param("owner",owner).param("id",id).query(Boolean.class).optional()
                    .orElseThrow(()->new ApiFailure(ApiFailure.Kind.NOT_FOUND));
            if(!owned)throw new AccessDeniedException("Access denied");
            var row=records.findOwn(owner,id).orElseThrow(()->new ApiFailure(ApiFailure.Kind.NOT_FOUND));
            return new EnrollmentResponse(row.id(),owner,row.offeringId());
        });
    }
}

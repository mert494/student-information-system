package com.example.sis.grade.persistence;

import com.example.sis.api.contract.ApiFailure;
import com.example.sis.auth.*;
import com.example.sis.grade.domain.*;
import static com.example.sis.grade.http.GradeDtos.*;
import java.sql.Types;
import java.time.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;

/** Authorization, stable locks, optimistic comparison, value write and durable
 * audit all share the caller-owned physical transaction. #60/8005720596. */
@Service @Profile("postgres") @ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class GradeService {
    public record Mutation(InstructorGradeResponse grade,boolean created) { }
    private final JdbcClient jdbc;private final AccountAuthorizationService authorization;
    private final TransactionTemplate tx,read;private final Clock clock=Clock.systemUTC();
    public GradeService(JdbcClient jdbc,AccountAuthorizationService authorization,PlatformTransactionManager manager) {
        this.jdbc=jdbc;this.authorization=authorization;
        tx=new TransactionTemplate(manager);tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        read=new TransactionTemplate(manager);read.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);read.setReadOnly(true);read.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    }
    private AccountPrincipal scope(Authentication actor,Long offering,boolean mutation) {
        jdbc.sql("SET LOCAL ROLE sis_grade_runtime").update();
        var current=authorization.requireCurrent(actor);
        if(current.role()!=AccountRole.INSTRUCTOR || current.instructorId()==null)throw denied();
        String status=jdbc.sql("select status from public.course_offering where id=:offering and instructor_id=:instructor for share")
                .param("offering",offering).param("instructor",current.instructorId()).query(String.class).optional().orElseThrow(GradeService::denied);
        // #60/8046418822. The same row lock blocks concurrent status/assignment
        // changes until this transaction ends; check before Registration/Grade writes.
        if(mutation && !"ACTIVE".equals(status))throw denied();
        return current;
    }
    private void registration(Long offering,Long registration,boolean lock) {
        Long actual;
        var query=lock?jdbc.sql("select course_offering_id from public.enrollment where id=:id for update")
                :jdbc.sql("select course_offering_id from public.enrollment where id=:id");
        actual=query.param("id",registration).query(Long.class).optional().orElse(null);
        if(actual==null)throw failure(ApiFailure.Kind.NOT_FOUND);
        if(!actual.equals(offering))throw denied();
    }
    private InstructorGradeResponse grade(Long registration,boolean lock) {
        var query=lock?jdbc.sql("""
                select g.*,s.id student_id,s.student_number,s.first_name,s.last_name
                from public.grade g join public.enrollment e on e.id=g.registration_id
                join public.student s on s.id=e.student_id where g.registration_id=:id for update of g
                """):jdbc.sql("""
                select g.*,s.id student_id,s.student_number,s.first_name,s.last_name
                from public.grade g join public.enrollment e on e.id=g.registration_id
                join public.student s on s.id=e.student_id where g.registration_id=:id
                """);
        return query.param("id",registration).query((rs,n)->new InstructorGradeResponse(
                    rs.getLong("id"),rs.getLong("registration_id"),rs.getLong("student_id"),rs.getString("student_number"),rs.getString("first_name"),rs.getString("last_name"),
                    rs.getBigDecimal("draft_value"),rs.getBigDecimal("published_value"),rs.getString("status"),rs.getInt("version"),
                    rs.getTimestamp("created_at").toInstant(),rs.getTimestamp("updated_at").toInstant(),rs.getTimestamp("published_at")==null?null:rs.getTimestamp("published_at").toInstant())).optional().orElse(null);
    }
    public InstructorGradeResponse get(Authentication actor,Long offering,Long registration) {
        return tx.execute(s->{scope(actor,offering,false);registration(offering,registration,false);var result=grade(registration,false);
            if(result==null)throw failure(ApiFailure.Kind.NOT_FOUND);return result;});
    }
    public Mutation upsert(Authentication actor,Long offering,Long registration,GradeUpsertRequest request) {
        return tx.execute(s->{
            var current=scope(actor,offering,true);
            // Nonlocking intent observation only, AFTER authorized Offering scope.
            // Authoritative absence/version checks and all writes remain below the
            // Registration lock. Existing-Grade requests never become create intent
            // merely because they wait for a lock (Arda's F94-6 final disposition).
            boolean createIntent=!jdbc.sql("select exists(select 1 from public.grade g join public.enrollment e on e.id=g.registration_id where e.id=:id and e.course_offering_id=:offering)")
                    .param("id",registration).param("offering",offering).query(Boolean.class).single();
            registration(offering,registration,true);
            var before=grade(registration,true);var now=clock.instant();Grade next;
            var value=new GradeValue(request.value());
            // Another initial create won after our authorized absence observation.
            // This remains a create conflict even if the request supplied version0.
            if(createIntent && before!=null)throw failure(ApiFailure.Kind.CONFLICT);
            if(before==null) {
                if(request.version()!=null)throw failure(ApiFailure.Kind.CONFLICT);
                if(request.reason()!=null)throw invalid();
                next=Grade.create(registration,value,current.accountId(),now);
                jdbc.sql("insert into public.grade(registration_id,draft_value,status,version,created_at,updated_at) values (:id,:value,'DRAFT',0,:now,:now)")
                    .param("id",registration).param("value",value.value()).param("now",now.atOffset(ZoneOffset.UTC)).update();
            } else {
                if(request.version()==null)throw failure(ApiFailure.Kind.PRECONDITION_REQUIRED);
                checkVersion(before,request.version());
                if(before.publishedValue()==null && request.reason()!=null)throw invalid();
                try {next=restore(before).revise(value,request.version(),request.reason(),current.accountId(),now);}
                catch(IllegalArgumentException error){throw invalid();}
                update(before,next,now);
            }
            var after=grade(registration,false);audit(current.accountId(),before,after,before==null?"CREATE":"UPDATE",next.history().getLast().reason(),now);
            return new Mutation(after,before==null);
        });
    }
    public InstructorGradeResponse publish(Authentication actor,Long offering,Long registration,GradePublicationRequest request) {
        return tx.execute(s->{var current=scope(actor,offering,true);registration(offering,registration,true);var before=grade(registration,true);
            if(before==null)throw failure(ApiFailure.Kind.NOT_FOUND);checkVersion(before,request.version());
            if(before.status().equals("PUBLISHED"))throw failure(ApiFailure.Kind.INVALID_STATE);
            var now=clock.instant();var next=restore(before).publish(request.version(),current.accountId(),now);update(before,next,now);
            var after=grade(registration,false);audit(current.accountId(),before,after,"PUBLISH",null,now);return after;});
    }
    private Grade restore(InstructorGradeResponse row) {
        return Grade.restore(row.registrationId(),row.version(),new GradeValue(row.draftValue()),
            row.publishedValue()==null?null:new Grade.Publication(new GradeValue(row.publishedValue()),row.publishedAt()));
    }
    private void update(InstructorGradeResponse before,Grade next,Instant now) {
        var publication=next.published().orElse(null);
        String state=publication==null?"DRAFT":next.hasUnpublishedChanges()?"CORRECTION_PENDING":"PUBLISHED";
        int changed=jdbc.sql("""
                update public.grade set draft_value=:draft,published_value=:published,status=:state,version=:next,
                updated_at=:now,published_at=:at where id=:id and version=:expected
                """).param("draft",next.draftValue().value()).param("published",publication==null?null:publication.value().value(),Types.NUMERIC)
                .param("state",state).param("next",Math.toIntExact(next.version())).param("now",now.atOffset(ZoneOffset.UTC))
                .param("at",publication==null?null:publication.at().atOffset(ZoneOffset.UTC),Types.TIMESTAMP_WITH_TIMEZONE)
                .param("id",before.id()).param("expected",before.version()).update();
        if(changed!=1)throw failure(ApiFailure.Kind.CONFLICT);
    }
    private void audit(Long actor,InstructorGradeResponse before,InstructorGradeResponse after,String action,String reason,Instant now) {
        jdbc.sql("""
                insert into public.grade_audit(grade_id,actor_account_id,action,old_draft_value,new_draft_value,
                old_published_value,new_published_value,old_status,new_status,reason,occurred_at)
                values (:id,:actor,:action,:oldDraft,:newDraft,:oldPublished,:newPublished,:oldState,:newState,:reason,:now)
                """).param("id",after.id()).param("actor",actor).param("action",action)
                .param("oldDraft",before==null?null:before.draftValue(),Types.NUMERIC).param("newDraft",after.draftValue())
                .param("oldPublished",before==null?null:before.publishedValue(),Types.NUMERIC).param("newPublished",after.publishedValue(),Types.NUMERIC)
                .param("oldState",before==null?null:before.status(),Types.VARCHAR).param("newState",after.status())
                .param("reason",reason==null?null:reason.strip(),Types.VARCHAR).param("now",now.atOffset(ZoneOffset.UTC)).update();
    }
    public StudentPublishedGradeListResponse published(Authentication actor) {
        return read.execute(s->{
            jdbc.sql("SET LOCAL ROLE sis_grade_runtime").update();
            if(actor==null || !actor.isAuthenticated() || !(actor.getPrincipal() instanceof AccountPrincipal reference))throw new AuthenticationFailed();
            // One read-only transaction; live account/session and published snapshot
            // are selected together. No FOR SHARE is legal in a read-only transaction.
            var current=jdbc.sql("""
                    select a.role,a.student_id from public.account a join public.session s on s.account_id=a.id
                    where a.id=:account and s.id=:session and a.status='ACTIVE' and s.revoked_at is null
                    and s.created_at<=CURRENT_TIMESTAMP and s.expires_at>CURRENT_TIMESTAMP
                    """).param("account",reference.accountId()).param("session",reference.sessionId())
                    .query((rs,n)->new Object[]{rs.getString(1),rs.getObject(2,Long.class)}).optional().orElseThrow(AuthenticationFailed::new);
            if(!"STUDENT".equals(current[0]) || current[1]==null)throw denied();
            return new StudentPublishedGradeListResponse(jdbc.sql("""
                    select o.id,c.course_code,c.course_name,o.term_id,g.published_value,g.published_at
                    from public.grade g join public.enrollment e on e.id=g.registration_id
                    join public.course_offering o on o.id=e.course_offering_id join public.course c on c.id=o.course_id
                    where e.student_id=:student and g.published_value IS NOT NULL order by o.id
                    """).param("student",current[1]).query((rs,n)->new StudentPublishedGrade(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getLong(4),rs.getBigDecimal(5),rs.getTimestamp(6).toInstant())).list());
        });
    }
    private static void checkVersion(InstructorGradeResponse row,Integer version) {if(version==null || !row.version().equals(version) || version==Integer.MAX_VALUE)throw failure(ApiFailure.Kind.CONFLICT);}
    private static AccessDeniedException denied(){return new AccessDeniedException("Access denied");}
    private static ApiFailure invalid(){return ApiFailure.invalid(ApiFailure.Violation.INVALID_VALUE);}
    private static ApiFailure failure(ApiFailure.Kind kind){return new ApiFailure(kind);}
}

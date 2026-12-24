package com.example.sis.api.http;

import com.example.sis.auth.*;
import com.example.sis.department.persistence.DepartmentPersistenceService;
import com.example.sis.enrollment.domain.EnrollmentPolicy;
import com.example.sis.enrollment.persistence.*;
import java.time.Clock;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;

/** AD-RUNTIME-03 minimum read projections. DTO names remain subject to final reconciliation. */
@Service
@Profile("postgres")
@ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class RuntimeLookupService {
    public record DepartmentLookup(Long id,String name) { }
    public record ReferenceLookup(Long id) { }
    private final AccountAuthorizationService authorization;private final DepartmentPersistenceService departments;
    private final CourseOfferingRepository offerings;private final PostgresEnrollmentFactsAdapter facts;
    private final JdbcClient jdbc;private final Clock clock;private final TransactionTemplate tx;
    private final InstructorReferenceService instructorReferences;
    public RuntimeLookupService(AccountAuthorizationService authorization,DepartmentPersistenceService departments,
            CourseOfferingRepository offerings,PostgresEnrollmentFactsAdapter facts,JdbcClient jdbc,Clock clock,PlatformTransactionManager manager,InstructorReferenceService instructorReferences) {
        this.authorization=authorization;this.departments=departments;this.offerings=offerings;this.facts=facts;this.jdbc=jdbc;this.clock=clock;
        this.instructorReferences=instructorReferences;
        tx=new TransactionTemplate(manager);tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED); // live authorization takes SHARE locks
    }
    public List<DepartmentLookup> departments(Authentication actor) {
        return tx.execute(status->{authorization.requireAdmin(actor);return departments.list().stream().map(d->new DepartmentLookup(d.getId(),d.getName())).toList();});
    }
    public List<ReferenceLookup> terms(Authentication actor) {return references(actor,"academic_term");}
    public List<ReferenceLookup> instructors(Authentication actor) {return instructorReferences.listIds(actor).stream().map(ReferenceLookup::new).toList();}
    private List<ReferenceLookup> references(Authentication actor,String table) {
        return tx.execute(status->{authorization.requireAdmin(actor);
            return jdbc.sql("select id from public."+table).query(Long.class).list().stream().map(ReferenceLookup::new).toList();});
    }
    public List<CourseOfferingResponse> offerings(Authentication actor) {
        return tx.execute(status->{
            var current=authorization.requireCurrent(actor);
            if(current.role()!=AccountRole.ADMIN && (current.role()!=AccountRole.STUDENT || current.studentId()==null))
                throw new AccessDeniedException("Access denied");
            return offerings.findAll().stream()
                    .filter(row->current.role()==AccountRole.ADMIN || EnrollmentPolicy.evaluate(facts.load(current.studentId(),row.getId()),clock.instant()).permitted())
                    .map(CourseOfferingResponse::from).toList();
        }); // discovery is a snapshot, never an atomic capacity reservation
    }
}

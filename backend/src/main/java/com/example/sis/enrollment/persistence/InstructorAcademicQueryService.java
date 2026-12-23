package com.example.sis.enrollment.persistence;

import com.example.sis.auth.*;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;

/** #60 common assigned-offering/registered-student contract, no public route yet. */
@Service @Profile("postgres") @ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class InstructorAcademicQueryService {
    public record AssignedOffering(Long id,Long courseId,Long termId,String courseCode,String courseName) { }
    public record RegisteredStudent(Long registrationId,Long studentId,String studentNumber,String firstName,String lastName) { }
    private final JdbcClient jdbc;
    private final AccountAuthorizationService authorization;
    private final TransactionTemplate tx;
    public InstructorAcademicQueryService(JdbcClient jdbc,AccountAuthorizationService authorization,PlatformTransactionManager manager) {
        this.jdbc=jdbc;this.authorization=authorization;tx=new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public List<AssignedOffering> assignedOfferings(Authentication actor) {
        return tx.execute(status->{
            var current=authorization.requireCurrent(actor);
            if(current.role()!=AccountRole.INSTRUCTOR || current.instructorId()==null)throw new AccessDeniedException("Access denied");
            return jdbc.sql("select o.id,o.course_id,o.term_id,c.course_code,c.course_name from public.course_offering o join public.course c on c.id=o.course_id where o.instructor_id=:instructor order by o.id for share of o")
                    .param("instructor",current.instructorId()).query((rs,n)->new AssignedOffering(rs.getLong(1),rs.getLong(2),rs.getLong(3),rs.getString(4),rs.getString(5))).list();
        });
    }
    public List<RegisteredStudent> registeredStudents(Authentication actor,Long offeringId) {
        return tx.execute(status->{
            authorization.requireAssignedOffering(actor,offeringId);
            return jdbc.sql("""
                    select e.id,s.id,s.student_number,s.first_name,s.last_name
                    from public.enrollment e join public.student s on s.id=e.student_id
                    where e.course_offering_id=:offering order by e.id
                    """).param("offering",offeringId).query((rs,n)->new RegisteredStudent(rs.getLong(1),rs.getLong(2),rs.getString(3),rs.getString(4),rs.getString(5))).list();
        });
    }
}

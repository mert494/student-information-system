package com.example.sis.auth;

import com.example.sis.department.persistence.DepartmentPersistenceService;
import com.example.sis.enrollment.persistence.AcademicReferenceProvisioningService;
import com.example.sis.student.domain.StudentStatus;
import com.example.sis.student.persistence.StudentPersistenceService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;

/** Internal operator operations, not public provisioning endpoints. AD-RUNTIME-03. */
@Service
@Profile("postgres")
@ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class OperatorProvisioningService {
    public record StudentAccount(Long studentId,Long accountId) { }
    private final AccountAuthorizationService authorization;
    private final AccountProvisioningService accounts;
    private final StudentPersistenceService students;
    private final DepartmentPersistenceService departments;
    private final AcademicReferenceProvisioningService references;
    private final TransactionTemplate tx;
    public OperatorProvisioningService(AccountAuthorizationService authorization,AccountProvisioningService accounts,
            StudentPersistenceService students,DepartmentPersistenceService departments,
            AcademicReferenceProvisioningService references,PlatformTransactionManager manager) {
        this.authorization=authorization;this.accounts=accounts;this.students=students;
        this.departments=departments;this.references=references;tx=new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public StudentAccount student(Authentication admin,String number,String first,String last,String email,String username,String password) {
        return tx.execute(status->{
            authorization.requireAdmin(admin);
            Long student=students.create(number,first,last,email,StudentStatus.ACTIVE).getId();
            Long account=accounts.provisionInCurrentTransaction(admin,username,password,student,AccountRole.STUDENT,null);
            return new StudentAccount(student,account);
        });
    }
    public Long department(Authentication admin,String name) {
        return tx.execute(status->{authorization.requireAdmin(admin);return departments.create(name).getId();});
    }
    public Long term(Authentication admin) {return references.createAcademicTerm(admin);}
    public Long instructor(Authentication admin) {return references.createInstructor(admin);}
}

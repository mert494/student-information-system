package com.example.sis.api.http;
import com.example.sis.api.contract.*;
import com.example.sis.auth.AccountAuthorizationService;
import com.example.sis.enrollment.domain.CourseOfferingConfiguration;
import com.example.sis.enrollment.persistence.CourseOfferingPersistenceService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
/** Owns fresh transaction: live Admin guard, reference resolution, domain policy, insert/read and DTO projection.
 * Persistence create/find join this transaction. No 201 escapes before successful commit.
 */
@Service
@Profile("postgres")
@ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class CourseOfferingHttpService {
    private final AccountAuthorizationService authorization;private final CourseOfferingPersistenceService offerings;
    private final TransactionTemplate tx;private final CourseOfferingJsonDecoder decoder=new CourseOfferingJsonDecoder();
    public CourseOfferingHttpService(AccountAuthorizationService authorization,CourseOfferingPersistenceService offerings,PlatformTransactionManager manager) {
        this.authorization=authorization;this.offerings=offerings;tx=new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public CourseOfferingResponse create(Authentication caller,String json) {
        return tx.execute(status->{
            authorization.requireAdmin(caller);var request=decoder.create(json);
            try {
                return CourseOfferingResponse.from(offerings.createInCurrentTransaction(request.courseId(),request.termId(),request.instructorId(),
                        new CourseOfferingConfiguration(request.capacity(),request.enrollmentStart(),request.enrollmentEnd()),request.status()));
            }catch(IllegalArgumentException invalid){throw ApiFailure.invalid(ApiFailure.Violation.INVALID_VALUE);}
        });
    }
    public CourseOfferingResponse find(Authentication caller,Long id) {
        return tx.execute(status->{authorization.requireAdmin(caller);
            return CourseOfferingResponse.from(offerings.findInCurrentTransaction(id).orElseThrow(()->new ApiFailure(ApiFailure.Kind.NOT_FOUND)));});
    }
}

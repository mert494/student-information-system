package com.example.sis.api.http;
import com.example.sis.api.contract.*;
import com.example.sis.auth.AccountAuthorizationService;
import com.example.sis.student.persistence.StudentPersistenceService;
import com.example.sis.course.persistence.CoursePersistenceService;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
/** Transaction owner for approved HTTP operations. Guards run INSIDE the same transaction
 * that persistence services join. DTO mapping happens before lazy references detach.
 * execute returns only after commit, including for create/partial update responses.
 */
@Service
@Profile("postgres")
@ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class StudentCourseHttpService {
    private final StudentPersistenceService students;private final CoursePersistenceService courses;
    private final AccountAuthorizationService authorization;private final TransactionTemplate tx;
    private final StudentCourseJsonDecoder decoder=new StudentCourseJsonDecoder();
    public StudentCourseHttpService(StudentPersistenceService students,CoursePersistenceService courses,
            AccountAuthorizationService authorization,PlatformTransactionManager manager) {
        this.students=students;this.courses=courses;this.authorization=authorization;
        tx=new TransactionTemplate(manager);tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    private <T> T execute(Supplier<T> operation) {
        return tx.execute(status->{
            try{return operation.get();}
            catch(IllegalArgumentException invalid){throw ApiFailure.invalid(ApiFailure.Violation.INVALID_VALUE);}
        });
    }
    public List<StudentResponse> students(Authentication caller) {
        return execute(()->{authorization.requireAdmin(caller);return students.list().stream().map(StudentCourseDtoMapper::student).toList();});
    }
    public StudentResponse student(Authentication caller,Long id) {
        return execute(()->{authorization.requireStudentOwner(caller,id);return StudentCourseDtoMapper.student(
                students.find(id).orElseThrow(()->new ApiFailure(ApiFailure.Kind.NOT_FOUND)));});
    }
    public StudentResponse createStudent(Authentication caller,String json) {
        return execute(()->{
            authorization.requireAdmin(caller);var request=decoder.studentCreate(json);
            return StudentCourseDtoMapper.student(students.create(request.studentNumber(),request.firstName(),request.lastName(),request.email(),request.status()));
        });
    }
    public StudentResponse updateStudent(Authentication caller,Long id,String json) {
        return execute(()->{
            authorization.requireAdmin(caller);var command=decoder.studentPatch(json);
            return StudentCourseDtoMapper.student(students.updatePartial(id,command).orElseThrow(()->new ApiFailure(ApiFailure.Kind.NOT_FOUND)));
        });
    }
    public List<CourseResponse> courses(Authentication caller) {
        return execute(()->{authorization.requireAdmin(caller);return courses.list().stream().map(StudentCourseDtoMapper::course).toList();});
    }
    public CourseResponse course(Authentication caller,Long id) {
        return execute(()->{authorization.requireAdmin(caller);return StudentCourseDtoMapper.course(
                courses.find(id).orElseThrow(()->new ApiFailure(ApiFailure.Kind.NOT_FOUND)));});
    }
    public CourseResponse createCourse(Authentication caller,String json) {
        return execute(()->{
            authorization.requireAdmin(caller);var request=decoder.courseCreate(json);
            return StudentCourseDtoMapper.course(courses.create(request.courseCode(),request.courseName(),request.localCredit(),
                    request.ectsCredit(),request.departmentId(),request.status()));
        });
    }
    public CourseResponse updateCourse(Authentication caller,Long id,String json) {
        return execute(()->{
            authorization.requireAdmin(caller);var command=decoder.coursePatch(json);
            return StudentCourseDtoMapper.course(courses.updatePartial(id,command).orElseThrow(()->new ApiFailure(ApiFailure.Kind.NOT_FOUND)));
        });
    }
}

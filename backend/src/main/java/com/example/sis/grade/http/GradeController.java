package com.example.sis.grade.http;

import com.example.sis.enrollment.persistence.InstructorAcademicQueryService;
import com.example.sis.grade.persistence.GradeService;
import static com.example.sis.grade.http.GradeDtos.*;
import java.net.URI;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController @Profile("postgres") @ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class GradeController {
    public static final String BASE="/api/v1/instructor/course-offerings";
    public static final String GRADE=BASE+"/{offeringId}/registrations/{registrationId}/grade";
    private final GradeService grades;private final InstructorAcademicQueryService queries;
    private final GradeJsonDecoder decoder=new GradeJsonDecoder();
    public GradeController(GradeService grades,InstructorAcademicQueryService queries){this.grades=grades;this.queries=queries;}
    @GetMapping(BASE) public ResponseEntity<InstructorCourseOfferingListResponse> offerings(Authentication actor) {
        return ok(new InstructorCourseOfferingListResponse(queries.assignedOfferings(actor).stream()
            .map(o->new AssignedOffering(o.id(),o.courseId(),o.courseCode(),o.courseName(),o.termId())).toList()));
    }
    @GetMapping(BASE+"/{offeringId}/students") public ResponseEntity<InstructorStudentListResponse> students(Authentication actor,@PathVariable Long offeringId) {
        return ok(new InstructorStudentListResponse(queries.registeredStudents(actor,id(offeringId)).stream()
            .map(s->new InstructorStudent(s.registrationId(),s.studentId(),s.studentNumber(),s.firstName(),s.lastName())).toList()));
    }
    @GetMapping(GRADE) public ResponseEntity<InstructorGradeResponse> get(Authentication actor,@PathVariable Long offeringId,@PathVariable Long registrationId) {return ok(grades.get(actor,id(offeringId),id(registrationId)));}
    @PutMapping(value=GRADE,consumes=MediaType.APPLICATION_JSON_VALUE) public ResponseEntity<InstructorGradeResponse> upsert(Authentication actor,@PathVariable Long offeringId,@PathVariable Long registrationId,@RequestBody String body) {
        var result=grades.upsert(actor,id(offeringId),id(registrationId),decoder.upsert(body));
        return result.created()?ResponseEntity.created(URI.create(BASE+"/"+offeringId+"/registrations/"+registrationId+"/grade")).cacheControl(CacheControl.noStore()).body(result.grade()):ok(result.grade());
    }
    @PostMapping(value=GRADE+"/publication",consumes=MediaType.APPLICATION_JSON_VALUE) public ResponseEntity<InstructorGradeResponse> publish(Authentication actor,@PathVariable Long offeringId,@PathVariable Long registrationId,@RequestBody String body) {return ok(grades.publish(actor,id(offeringId),id(registrationId),decoder.publication(body)));}
    @GetMapping("/api/v1/me/grades") public ResponseEntity<StudentPublishedGradeListResponse> own(Authentication actor) {return ok(grades.published(actor));}
    private static <T> ResponseEntity<T> ok(T body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
    private static Long id(Long value){if(value==null || value<1)throw com.example.sis.api.contract.ApiFailure.invalid(com.example.sis.api.contract.ApiFailure.Violation.INVALID_VALUE);return value;}
}

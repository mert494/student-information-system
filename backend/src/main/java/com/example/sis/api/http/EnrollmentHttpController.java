package com.example.sis.api.http;
import java.net.URI;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
/** Proposed minimal Enrollment routes/payloads, pending final Arda contract approval.
 * No cancellation, Instructor operations or unrestricted administrative queries.
 */
@RestController
@ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class EnrollmentHttpController {
    private final EnrollmentHttpService service;
    public EnrollmentHttpController(EnrollmentHttpService service){this.service=service;}
    private ResponseEntity<EnrollmentResponse> created(EnrollmentResponse response){
        return ResponseEntity.created(URI.create("/api/v1/enrollments/"+response.id())).cacheControl(CacheControl.noStore()).body(response);
    }
    @PostMapping(value="/api/v1/enrollments",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<EnrollmentResponse> self(Authentication caller,@RequestBody(required=false) String body){
        return created(service.createSelf(caller,body));
    }
    @PostMapping(value="/api/v1/students/{studentId}/enrollments",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<EnrollmentResponse> admin(Authentication caller,@PathVariable Long studentId,@RequestBody(required=false) String body){
        return created(service.createForStudent(caller,studentId,body));
    }
    @GetMapping("/api/v1/enrollments")
    public ResponseEntity<List<EnrollmentResponse>> list(Authentication caller){
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.listSelf(caller));
    }
    @GetMapping("/api/v1/enrollments/{id}")
    public ResponseEntity<EnrollmentResponse> find(Authentication caller,@PathVariable Long id){
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.findSelf(caller,id));
    }
}

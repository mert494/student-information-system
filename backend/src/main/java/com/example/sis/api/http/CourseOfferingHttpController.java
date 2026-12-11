package com.example.sis.api.http;
import java.net.URI;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
/** Proposed minimal Offering routes, pending final architecture review. ADMIN-only service enforcement. */
@RestController
@RequestMapping("/api/v1/course-offerings")
@ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class CourseOfferingHttpController {
    private final CourseOfferingHttpService service;
    public CourseOfferingHttpController(CourseOfferingHttpService service){this.service=service;}
    @PostMapping(consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CourseOfferingResponse> create(Authentication caller,@RequestBody(required=false) String body) {
        var response=service.create(caller,body);
        return ResponseEntity.created(URI.create("/api/v1/course-offerings/"+response.id())).cacheControl(CacheControl.noStore()).body(response);
    }
    @GetMapping("/{id}")
    public ResponseEntity<CourseOfferingResponse> find(Authentication caller,@PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.find(caller,id));
    }
}

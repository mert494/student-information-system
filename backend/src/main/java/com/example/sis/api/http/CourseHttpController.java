package com.example.sis.api.http;
import com.example.sis.api.contract.CourseResponse;
import java.net.URI;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
/** Approved Issue #52 HTTP boundary; no entity serialization, DELETE or client-supplied authority. */
@RestController
@RequestMapping("/api/v1/courses")
@ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class CourseHttpController {
    private final StudentCourseHttpService service;
    public CourseHttpController(StudentCourseHttpService service){this.service=service;}
    @GetMapping public ResponseEntity<List<CourseResponse>> list(Authentication caller) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.courses(caller));
    }
    @GetMapping("/{id}") public ResponseEntity<CourseResponse> read(Authentication caller,@PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.course(caller,id));
    }
    @PostMapping(consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CourseResponse> create(Authentication caller,@RequestBody(required=false) String body) {
        var result=service.createCourse(caller,body);
        return ResponseEntity.created(URI.create("/api/v1/courses/"+result.id())).cacheControl(CacheControl.noStore()).body(result);
    }
    @PatchMapping(value="/{id}",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CourseResponse> update(Authentication caller,@PathVariable Long id,@RequestBody(required=false) String body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.updateCourse(caller,id,body));
    }
}

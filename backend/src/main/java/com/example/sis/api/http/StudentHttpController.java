package com.example.sis.api.http;
import com.example.sis.api.contract.StudentResponse;
import java.net.URI;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
/** Approved Issue #52 HTTP boundary; no entity serialization, DELETE or client-supplied authority. */
@RestController
@RequestMapping("/api/v1/students")
@ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class StudentHttpController {
    private final StudentCourseHttpService service;
    public StudentHttpController(StudentCourseHttpService service){this.service=service;}
    @GetMapping public ResponseEntity<List<StudentResponse>> list(Authentication caller) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.students(caller));
    }
    @GetMapping("/{id}") public ResponseEntity<StudentResponse> read(Authentication caller,@PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.student(caller,id));
    }
    @PostMapping(consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<StudentResponse> create(Authentication caller,@RequestBody(required=false) String body) {
        var result=service.createStudent(caller,body);
        return ResponseEntity.created(URI.create("/api/v1/students/"+result.id())).cacheControl(CacheControl.noStore()).body(result);
    }
    @PatchMapping(value="/{id}",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<StudentResponse> update(Authentication caller,@PathVariable Long id,@RequestBody(required=false) String body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.updateStudent(caller,id,body));
    }
}

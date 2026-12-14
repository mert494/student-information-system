package com.example.sis.api.http;

import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Minimal AD-RUNTIME-03 reads only; no reference creation or public registration. */
@RestController
@ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class RuntimeLookupController {
    private final RuntimeLookupService service;
    public RuntimeLookupController(RuntimeLookupService service){this.service=service;}
    @GetMapping("/api/v1/departments")
    public ResponseEntity<List<RuntimeLookupService.DepartmentLookup>> departments(Authentication actor){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.departments(actor));}
    @GetMapping("/api/v1/academic-terms")
    public ResponseEntity<List<RuntimeLookupService.ReferenceLookup>> terms(Authentication actor){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.terms(actor));}
    @GetMapping("/api/v1/instructors")
    public ResponseEntity<List<RuntimeLookupService.ReferenceLookup>> instructors(Authentication actor){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.instructors(actor));}
    @GetMapping("/api/v1/course-offerings")
    public ResponseEntity<List<CourseOfferingResponse>> offerings(Authentication actor){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.offerings(actor));}
}

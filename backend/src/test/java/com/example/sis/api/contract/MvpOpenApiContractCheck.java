package com.example.sis.api.contract;

import static org.junit.jupiter.api.Assertions.*;
import com.example.sis.api.http.*;
import com.example.sis.auth.http.*;
import com.example.sis.grade.http.GradeController;
import com.example.sis.grade.http.GradeDtos;
import com.example.sis.auth.AccountRole;
import com.example.sis.course.domain.CourseStatus;
import com.example.sis.student.domain.StudentStatus;
import com.example.sis.enrollment.domain.CourseOfferingStatus;
import com.example.sis.health.*;
import java.lang.reflect.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import tools.jackson.databind.json.JsonMapper;

/** #52 / Arda review6304236739. Separate conformance checks, NOT unit/HTTP/PG runtime evidence.
 * Uses existing Boot SnakeYAML only. No new project dependency or relaxed product assertion.
 */
class MvpOpenApiContractCheck {
    private static final Path ROOT=Path.of("..");
    private static final Map<String,Object> DOC=load();
    @SuppressWarnings("unchecked") private static Map<String,Object> map(Object v){return (Map<String,Object>)v;}
    private static Map<String,Object> load(){
        assertEquals("true",System.getProperty("mvp.contract.checks"),"Run in the separate verify execution");
        try(var reader=Files.newBufferedReader(ROOT.resolve("api/openapi.yaml"))){
            var options=new LoaderOptions();options.setAllowDuplicateKeys(false);
            return new Yaml(new SafeConstructor(options)).load(reader);
        }catch(Exception error){throw new IllegalStateException("OpenAPI must parse without duplicate keys",error);}
    }
    private static Map<String,Object> schemas(){return map(map(DOC.get("components")).get("schemas"));}
    private static Map<String,Object> schema(String name){return map(schemas().get(name));}
    private static Map<String,Object> resolve(Object value){var v=map(value);return v.containsKey("$ref")?schema(v.get("$ref").toString().substring("#/components/schemas/".length())):v;}
    private static Set<String> fields(String schema){return map(schema(schema).get("properties")).keySet();}
    private static String source(String path) throws Exception {return Files.readString(ROOT.resolve(path));}
    private static Map<String,Map<String,Object>> operations(){
        var all=new TreeMap<String,Map<String,Object>>();
        map(DOC.get("paths")).forEach((path,value)->map(value).forEach((method,op)->all.put(method.toUpperCase()+" "+path,map(op))));return all;
    }
    @Test void controllerRoutesMethodsAndNumericPathIdsExactlyMatchOpenApi() throws Exception {
        var routes=new TreeSet<String>();
        for(Class<?> type:List.of(HealthController.class,AuthenticationHttpController.class,StudentHttpController.class,
                CourseHttpController.class,CourseOfferingHttpController.class,EnrollmentHttpController.class,RuntimeLookupController.class,GradeController.class)){
            var base=AnnotatedElementUtils.findMergedAnnotation(type,RequestMapping.class);
            String prefix=base==null?"":base.value()[0];
            for(Method method:type.getDeclaredMethods()){
                var mapping=AnnotatedElementUtils.findMergedAnnotation(method,RequestMapping.class);if(mapping==null)continue;
                String[] paths=mapping.value().length==0?new String[]{""}:mapping.value();
                for(String path:paths)for(var verb:mapping.method())routes.add(verb+" "+prefix+path);
            }
        }
        assertEquals(routes,operations().keySet());assertEquals(27,routes.size());
        assertFalse(map(DOC.get("paths")).containsKey("/sessions"));assertFalse(map(DOC.get("paths")).containsKey("/registrations"));
        for(var operation:operations().values())if(operation.get("parameters") instanceof List<?> params)
            for(Object p:params){var parameter=map(p);assertEquals(true,parameter.get("required"));var id=resolve(parameter.get("schema"));assertEquals("integer",id.get("type"));assertEquals("int64",id.get("format"));}
        var scope=map(DOC.get("x-scope"));assertTrue(scope.get("deferred").toString().contains("Enrollment cancellation"));
        assertTrue(scope.get("out_of_mvp").toString().contains("Section"));
    }
    @Test void recordDtoNamesRequirednessTypesAndSerializedExamplesMatchSchemas() throws Exception {
        Map<String,Class<?>> records=Map.ofEntries(
            Map.entry("StudentCreateRequest",StudentCreateRequest.class),Map.entry("StudentResponse",StudentResponse.class),
            Map.entry("CourseCreateRequest",CourseCreateRequest.class),Map.entry("CourseResponse",CourseResponse.class),
            Map.entry("CourseOfferingCreateRequest",CourseOfferingCreateRequest.class),Map.entry("CourseOfferingResponse",CourseOfferingResponse.class),
            Map.entry("EnrollmentCreateRequest",EnrollmentCreateRequest.class),Map.entry("EnrollmentResponse",EnrollmentResponse.class),
            Map.entry("LoginRequest",LoginRequest.class),Map.entry("LoginResponse",LoginResponse.class),Map.entry("LoginAccount",LoginResponse.Account.class),
            Map.entry("DepartmentLookup",RuntimeLookupService.DepartmentLookup.class),Map.entry("ReferenceLookup",RuntimeLookupService.ReferenceLookup.class),
            Map.entry("Error",ApiErrorResponse.class),Map.entry("HealthResponse",HealthResponse.class));
        for(var entry:records.entrySet()){
            var components=entry.getValue().getRecordComponents();var expected=Arrays.stream(components).map(RecordComponent::getName).collect(Collectors.toSet());
            assertEquals(expected,fields(entry.getKey()),entry.getKey());assertEquals(expected,new HashSet<>((List<?>)schema(entry.getKey()).get("required")));assertEquals(false,schema(entry.getKey()).get("additionalProperties"));
            for(var component:components){var value=resolve(map(schema(entry.getKey()).get("properties")).get(component.getName()));Class<?> type=component.getType();
                if(type==Long.class || type==long.class){assertEquals("integer",value.get("type"));assertEquals("int64",value.get("format"));}
                if(type==Integer.class){assertEquals("integer",value.get("type"));assertEquals("int32",value.get("format"));}
                if(type==BigDecimal.class){assertEquals("number",value.get("type"));assertEquals(true,value.get("exclusiveMinimum"));assertFalse(value.containsKey("maximum"));assertFalse(value.containsKey("multipleOf"));}
                if(type==Instant.class){assertEquals("string",value.get("type"));assertEquals("date-time",value.get("format"));}
                if(type.isEnum())assertEquals(Arrays.stream(type.getEnumConstants()).map(Object::toString).collect(Collectors.toSet()),new HashSet<>((List<?>)value.get("enum")));
            }
        }
        var examples=new LinkedHashMap<String,Object>();
        examples.put("StudentResponse",new StudentResponse(1L,"DEMO-001","Demo","Student","demo.student@example.test",StudentStatus.ACTIVE));
        examples.put("CourseResponse",new CourseResponse(1L,"DEMO-CS-001","Demo Programming",new BigDecimal("3.5"),new BigDecimal("6"),1L,CourseStatus.ACTIVE));
        examples.put("CourseOfferingResponse",new CourseOfferingResponse(2L,1L,1L,1L,2,Instant.parse("2026-12-10T21:00:00Z"),Instant.parse("2026-12-14T21:00:00Z"),CourseOfferingStatus.ACTIVE));
        examples.put("EnrollmentResponse",new EnrollmentResponse(1L,1L,2L));examples.put("LoginResponse",new LoginResponse("<redacted contract fixture>","Bearer",900,new LoginResponse.Account(1L,AccountRole.STUDENT)));
        examples.put("Error",new ApiExceptionMapper().map(new ApiFailure(ApiFailure.Kind.VALIDATION),UUID.fromString("d05b30d6-8ca6-45d3-bb9c-707f53dc91cf")).getBody());
        examples.put("DepartmentLookup",new RuntimeLookupService.DepartmentLookup(1L,"Demo Department"));examples.put("ReferenceLookup",new RuntimeLookupService.ReferenceLookup(1L));
        examples.put("HealthResponse",new HealthResponse("UP","sis-foundation",12));
        Files.writeString(Path.of("target/mvp-contract-examples.json"),JsonMapper.builder().findAndAddModules().build().writeValueAsString(examples));
    }
    @Test void strictCreateAndPatchWhitelistsAndOmittedNullImmutableSemanticsAgree() throws Exception {
        for(var entry:Map.of("STUDENT_CREATE","StudentCreateRequest","STUDENT_PATCH","StudentPatch","COURSE_CREATE","CourseCreateRequest","COURSE_PATCH","CoursePatch").entrySet()){
            var field=StudentCourseJsonDecoder.class.getDeclaredField(entry.getKey());field.setAccessible(true);assertEquals(field.get(null),fields(entry.getValue()));assertEquals(false,schema(entry.getValue()).get("additionalProperties"));
            if(entry.getValue().endsWith("Patch"))assertFalse(schema(entry.getValue()).containsKey("required"));
            else assertEquals(fields(entry.getValue()),new HashSet<>((List<?>)schema(entry.getValue()).get("required")));
        }
        var d=new StudentCourseJsonDecoder();assertFalse(d.studentPatch("{}").hasChanges());assertFalse(d.coursePatch("{}").hasChanges());
        for(String body:List.of("{\"firstName\":null}","{\"studentNumber\":\"same\"}","{\"unknown\":1}","{\"firstName\":\"A\",\"firstName\":\"B\"}"))assertThrows(ApiFailure.class,()->d.studentPatch(body));
        for(String body:List.of("{\"ectsCredit\":null}","{\"courseCode\":\"same\"}","{\"ectsCredit\":0}","{\"unknown\":1}"))assertThrows(ApiFailure.class,()->d.coursePatch(body));
        assertEquals(Set.of("courseOfferingId"),fields("EnrollmentCreateRequest"));
        assertThrows(ApiFailure.class,()->new EnrollmentJsonDecoder().create("{\"courseOfferingId\":1,\"studentId\":2}"));
        var error=new ApiExceptionMapper().map(new IllegalStateException("private SQL/credential/stack details"),null).getBody();
        assertEquals(Set.of("code","message","details","requestId"),fields("Error"));assertEquals("uuid",map(map(schema("Error").get("properties")).get("requestId")).get("format"));
        assertNotNull(UUID.fromString(error.requestId()));assertTrue(error.details().isEmpty());assertFalse(error.message().contains("private"));
    }
    @Test void bearerRolesFrontendRoutesAndLocationHeadersDoNotDrift() throws Exception {
        assertEquals(List.of(Map.of("bearerAuth",List.of())),DOC.get("security"));
        var auth=map(map(map(DOC.get("components")).get("securitySchemes")).get("bearerAuth"));assertEquals("http",auth.get("type"));assertEquals("bearer",auth.get("scheme"));
        var expectedRoles=Map.ofEntries(Map.entry("GET /api/v1/students/{id}",Set.of("ADMIN","STUDENT")),Map.entry("GET /api/v1/course-offerings",Set.of("ADMIN","STUDENT")),Map.entry("POST /api/v1/enrollments",Set.of("STUDENT")),Map.entry("GET /api/v1/enrollments",Set.of("STUDENT")),Map.entry("GET /api/v1/enrollments/{id}",Set.of("STUDENT")),Map.entry("POST /api/v1/auth/logout",Set.of("ADMIN","INSTRUCTOR","STUDENT")));
        for(var entry:operations().entrySet()){
            if(Set.of("GET /health","POST /api/v1/auth/login").contains(entry.getKey()))assertEquals(List.of(),entry.getValue().get("security"));
            else {assertFalse(entry.getValue().containsKey("security"));var roles=entry.getKey().contains("/instructor/")?Set.of("INSTRUCTOR"):entry.getKey().equals("GET /api/v1/me/grades")?Set.of("STUDENT"):expectedRoles.getOrDefault(entry.getKey(),Set.of("ADMIN"));assertEquals(roles,new HashSet<>((List<?>)entry.getValue().get("x-roles")));}
        }
        String security=source("backend/src/main/java/com/example/sis/auth/AuthenticationSecurity.java");assertTrue(security.contains("requests.anyRequest().denyAll()"));assertTrue(security.contains("service.authenticate(header.substring(7))"));
        String adapter=source("frontend/src/api/sis.ts")+source("frontend/src/api/gradeContract.ts");
        for(String path:map(DOC.get("paths")).keySet())if(path.startsWith("/api/"))assertTrue(adapter.contains(path.split("\\{")[0]),path);
        assertTrue(adapter.contains("headers.Authorization = 'Bearer '"));assertTrue(adapter.contains("credentials: 'omit'"));assertTrue(adapter.contains("error.requestId"));assertFalse(adapter.contains("error.details"));
        for(String name:List.of("Student","Course","CourseOffering")){
            String controller=source("backend/src/main/java/com/example/sis/api/http/"+name+"HttpController.java");
            String path="/api/v1/"+(name.equals("Student")?"students":name.equals("Course")?"courses":"course-offerings");
            var response=map(map(operations().get("POST "+path).get("responses")).get("201"));assertNotNull(map(response.get("headers")).get("Location"));assertTrue(controller.contains("ResponseEntity.created(URI.create(\""+path+"/\""));
        }
        assertFalse(operations().get("POST /api/v1/auth/logout").containsKey("requestBody"));assertTrue(map(operations().get("POST /api/v1/auth/logout").get("responses")).containsKey("204"));
    }
    @Test void equivalentIstanbulAndUtcInputsNormalizeToTheSameInstant() {
        String body="{\"courseId\":1,\"termId\":1,\"instructorId\":1,\"capacity\":2,\"enrollmentStart\":\"2026-12-11T00:00:00+03:00\",\"enrollmentEnd\":\"2026-12-15T00:00:00+03:00\",\"status\":\"ACTIVE\"}";
        var d=new CourseOfferingJsonDecoder();var offset=d.create(body);var utc=d.create(body.replace("2026-12-11T00:00:00+03:00","2026-12-10T21:00:00Z").replace("2026-12-15T00:00:00+03:00","2026-12-14T21:00:00Z"));
        assertEquals(offset,utc);assertEquals(Instant.parse("2026-12-10T21:00:00Z"),offset.enrollmentStart());
        assertThrows(ApiFailure.class,()->d.create(body.replace("2026-12-11T00:00:00+03:00","2026-12-11T00:00:00")));
        assertEquals("date-time",map(map(schema("CourseOfferingCreateRequest").get("properties")).get("enrollmentStart")).get("format"));
        assertTrue(schema("CourseOfferingCreateRequest").get("description").toString().contains("No Section"));
    }
    @Test void canonicalGradeDtosWrappersNullabilityAndVersionsHaveExactParity() throws Exception {
        for(Class<?> type:List.of(GradeDtos.AssignedOffering.class,GradeDtos.InstructorStudent.class,
                GradeDtos.GradeUpsertRequest.class,GradeDtos.GradePublicationRequest.class,GradeDtos.InstructorGradeResponse.class,
                GradeDtos.StudentPublishedGrade.class,GradeDtos.InstructorCourseOfferingListResponse.class,
                GradeDtos.InstructorStudentListResponse.class,GradeDtos.StudentPublishedGradeListResponse.class)) {
            String name=type.getSimpleName();var names=Arrays.stream(type.getRecordComponents()).map(RecordComponent::getName).collect(Collectors.toSet());
            assertEquals(names,fields(name),name);assertEquals(false,schema(name).get("additionalProperties"));
            assertEquals(name.equals("GradeUpsertRequest")?Set.of("value"):names,new HashSet<>((List<?>)schema(name).get("required")));
        }
        var properties=map(schema("InstructorGradeResponse").get("properties"));
        for(String name:List.of("publishedValue","publishedAt"))assertEquals(true,map(properties.get(name)).get("nullable"));
        assertEquals(Set.of("DRAFT","PUBLISHED","CORRECTION_PENDING"),new HashSet<>((List<?>)map(properties.get("status")).get("enum")));
        assertEquals(2,map(map(schema("GradeUpsertRequest").get("properties")).get("value")).get("x-maximum-scale"));
        assertFalse(fields("AssignedOffering").contains("termName"));
        var put=operations().get("PUT "+GradeController.GRADE);assertNotNull(map(map(put.get("responses")).get("201")).get("headers"));assertTrue(map(put.get("responses")).containsKey("428"));
        assertFalse(operations().containsKey("POST "+GradeController.GRADE));assertFalse(operations().containsKey("PATCH "+GradeController.GRADE));
        assertFalse(operations().containsKey("POST "+GradeController.GRADE+"/publish"));
        var examples=new LinkedHashMap<String,Object>();var at=Instant.parse("2026-12-23T00:00:00Z");
        examples.put("InstructorGradeResponse",new GradeDtos.InstructorGradeResponse(1L,1L,1L,"Synthetic","First","Last",BigDecimal.TEN,null,"DRAFT",0,at,at,null));
        examples.put("GradeUpsertRequest",Map.of("value",BigDecimal.TEN));examples.put("GradePublicationRequest",new GradeDtos.GradePublicationRequest(0));
        var mapper=JsonMapper.builder().findAndAddModules().build();var json=mapper.readTree(mapper.writeValueAsString(examples.get("InstructorGradeResponse")));
        assertTrue(json.has("publishedValue") && json.get("publishedValue").isNull());assertTrue(json.has("publishedAt") && json.get("publishedAt").isNull());
        Files.writeString(Path.of("target/grade-contract-examples.json"),mapper.writeValueAsString(examples));
    }
    @Test void errorCodesExactlyMatchEveryApiFailureKind() {
        var declared=(List<?>)map(map(schema("Error").get("properties")).get("code")).get("enum");
        var expected=Arrays.stream(ApiFailure.Kind.values()).map(ApiFailure.Kind::code).collect(Collectors.toSet());
        assertEquals(expected,new HashSet<>(declared),"Every controller error code must validate against active OpenAPI");
        assertEquals(expected.size(),declared.size(),"No duplicate error codes");
    }
}

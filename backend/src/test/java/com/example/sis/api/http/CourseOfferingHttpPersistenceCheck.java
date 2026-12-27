package com.example.sis.api.http;
import static org.junit.jupiter.api.Assertions.*;
import static com.example.sis.persistence.application.PostgresApplicationFixture.*;
import com.example.sis.SisFoundationApplication;
import com.example.sis.auth.*;
import com.example.sis.course.domain.CourseStatus;
import com.example.sis.course.persistence.CoursePersistenceService;
import com.example.sis.department.persistence.DepartmentPersistenceService;
import com.example.sis.enrollment.persistence.AcademicReferenceProvisioningService;
import com.example.sis.persistence.application.PostgresApplicationFixture;
import java.net.URI;
import java.net.http.*;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.*;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.*;
/** Actual PostgreSQL 18.7 and production HTTP/security/provisioning. Dedicated fresh sis_offering_http_* database.
 * No doubles or pre-existing academic IDs. Every case owns generated references/course/Account rows.
 */
class CourseOfferingHttpPersistenceCheck {
    static PostgresApplicationFixture db;static ConfigurableApplicationContext web;static HttpClient client;static String base;
    static final ObjectMapper JSON=new ObjectMapper();static PasswordHashing passwords;
    @BeforeAll static void start() throws Exception {
        assertNotNull(System.getenv("SIS_AUTH_JWT_SECRET_BASE64"));
        db=PostgresApplicationFixture.open("SIS_OFFERING_HTTP_URL","sis_offering_http_");
        web=com.example.sis.persistence.PostgresTestAccounts.application(SisFoundationApplication.class).run("--spring.profiles.active=postgres","--sis.auth.enabled=true",
                "--spring.datasource.url="+System.getenv("SIS_OFFERING_HTTP_URL"),"--server.port=0");
        base="http://127.0.0.1:"+((WebServerApplicationContext)web).getWebServer().getPort();
        client=HttpClient.newHttpClient();passwords=new PasswordHashing();
    }
    @AfterAll static void close(){if(client!=null)client.close();if(web!=null)web.close();if(db!=null)db.close();}
    static String account(AccountRole role) throws Exception {
        String name="off-http-"+token();
        // Explicit synthetic account fixture ONLY in this owned integration database. No production bootstrap.
        db.jdbc().sql("insert into public.account(username_normalized,password_hash,status,role) values (:name,:hash,'ACTIVE',:role)")
                .param("name",name).param("hash",passwords.hash("synthetic-test-password")).param("role",role.name()).update();
        var response=request("POST","/api/v1/auth/login","{\"username\":\""+name+"\",\"password\":\"synthetic-test-password\"}",null);
        assertEquals(200,response.statusCode());return JSON.readTree(response.body()).get("accessToken").stringValue();
    }
    static UsernamePasswordAuthenticationToken context(String jwt){
        var principal=web.getBean(AccountAuthenticationService.class).authenticate(jwt);
        return new UsernamePasswordAuthenticationToken(principal,null,List.of());
    }
    record References(Long course,Long term,Long instructor) {}
    static References references(String admin){
        var provisioning=web.getBean(AcademicReferenceProvisioningService.class);var caller=context(admin);
        Long term=provisioning.createAcademicTerm(caller),instructor=provisioning.createInstructor(caller);
        Long department=db.bean(DepartmentPersistenceService.class).create("Synthetic Offering HTTP "+token()).getId();
        Long course=db.bean(CoursePersistenceService.class).create("OFF-HTTP-"+token(),"Synthetic course",BigDecimal.ONE,BigDecimal.TEN,department,CourseStatus.ACTIVE).getId();
        return new References(course,term,instructor);
    }
    static String body(References r){return "{\"courseId\":"+r.course()+",\"termId\":"+r.term()+",\"instructorId\":"+r.instructor()+",\"capacity\":2,\"enrollmentStart\":\"2026-12-11T00:00:00Z\",\"enrollmentEnd\":\"2026-12-12T00:00:00Z\",\"status\":\"ACTIVE\"}";}
    static HttpResponse<String> request(String method,String path,String body,String jwt) throws Exception {
        var b=HttpRequest.newBuilder(URI.create(base+path));if(jwt!=null)b.header("Authorization","Bearer "+jwt);
        if(body!=null)b.header("Content-Type","application/json");
        return client.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    static long count(Long course){return db.jdbc().sql("select count(*) from public.course_offering where course_id=:id").param("id",course).query(Long.class).single();}
    @Test void adminProvisionsReferencesCreatesAndReadsPersistedOfferingDto() throws Exception {
        String admin=account(AccountRole.ADMIN);var refs=references(admin);
        var created=request("POST","/api/v1/course-offerings",body(refs),admin);assertEquals(201,created.statusCode());
        var dto=JSON.readTree(created.body());long id=dto.get("id").longValue();
        assertEquals("/api/v1/course-offerings/"+id,created.headers().firstValue("Location").orElseThrow());
        assertEquals(java.util.Set.of("id","courseId","termId","instructorId","capacity","enrollmentStart","enrollmentEnd","status"),java.util.Set.copyOf(dto.propertyNames()));
        assertEquals(refs.term().longValue(),dto.get("termId").longValue());assertEquals(refs.instructor().longValue(),dto.get("instructorId").longValue());
        assertEquals(1,count(refs.course()));var read=request("GET","/api/v1/course-offerings/"+id,null,admin);
        assertEquals(200,read.statusCode());assertEquals(dto,JSON.readTree(read.body()));
        assertFalse(read.body().contains("accountId"));assertFalse(read.body().contains("password"));
        assertEquals(404,request("GET","/api/v1/course-offerings/9223372036854775807",null,admin).statusCode());
    }
    @Test void invalidReferencesCapacityAndWindowLeaveNoPartialOffering() throws Exception {
        String admin=account(AccountRole.ADMIN);var refs=references(admin);
        for(String json:List.of(body(new References(Long.MAX_VALUE,refs.term(),refs.instructor())),
                body(new References(refs.course(),Long.MAX_VALUE,refs.instructor())),
                body(new References(refs.course(),refs.term(),Long.MAX_VALUE)),
                body(refs).replace("\"capacity\":2","\"capacity\":0"),
                body(refs).replace("2026-12-12T00:00:00Z","2026-12-10T00:00:00Z"))) {
            assertEquals(400,request("POST","/api/v1/course-offerings",json,admin).statusCode());
            assertEquals(0,count(refs.course()));
        }
    }
    @Test void inactiveCourseRejectedWhileInactiveOfferingHistoryIsRetained() throws Exception {
        String admin=account(AccountRole.ADMIN);var refs=references(admin);
        db.bean(CoursePersistenceService.class).updateStatus(refs.course(),CourseStatus.INACTIVE);
        assertEquals(400,request("POST","/api/v1/course-offerings",body(refs),admin).statusCode());
        assertEquals(0,count(refs.course()));db.bean(CoursePersistenceService.class).updateStatus(refs.course(),CourseStatus.ACTIVE);
        var created=request("POST","/api/v1/course-offerings",body(refs).replace("\"ACTIVE\"","\"INACTIVE\""),admin);
        assertEquals(201,created.statusCode());long id=JSON.readTree(created.body()).get("id").longValue();
        assertEquals("INACTIVE",JSON.readTree(request("GET","/api/v1/course-offerings/"+id,null,admin).body()).get("status").stringValue());
        assertEquals(1,count(refs.course()));
    }
    @Test void nonAdminReferenceProvisioningReadWriteAndDemotedOrRevokedAdminAreDenied() throws Exception {
        String admin=account(AccountRole.ADMIN);var refs=references(admin);
        var created=request("POST","/api/v1/course-offerings",body(refs),admin);assertEquals(201,created.statusCode());
        long id=JSON.readTree(created.body()).get("id").longValue();
        for(AccountRole role:List.of(AccountRole.STUDENT,AccountRole.INSTRUCTOR)) {
            String jwt=account(role);
            assertEquals(403,request("POST","/api/v1/course-offerings",body(refs),jwt).statusCode());
            assertEquals(403,request("GET","/api/v1/course-offerings/"+id,null,jwt).statusCode());
            assertThrows(AccessDeniedException.class,()->web.getBean(AcademicReferenceProvisioningService.class).createAcademicTerm(context(jwt)));
        }
        var principal=web.getBean(AccountAuthenticationService.class).authenticate(admin);
        db.jdbc().sql("update public.account set role='STUDENT' where id=:id").param("id",principal.accountId()).update();
        assertEquals(403,request("POST","/api/v1/course-offerings",body(refs),admin).statusCode());
        web.getBean(AccountAuthenticationService.class).logout(admin);
        assertEquals(401,request("POST","/api/v1/course-offerings",body(refs),admin).statusCode());assertEquals(1,count(refs.course()));
    }
    @Test void deferredDatabaseCommitFailureRollsBackAndNeverReturns201() throws Exception {
        String admin=account(AccountRole.ADMIN);var refs=references(admin);
        String name="reject_offering_"+token();
        // Test-only deferred constraint, restricted to this case's Course, in this fresh owned database.
        com.example.sis.persistence.PostgresTestAccounts.bootstrapJdbc(System.getenv("SIS_OFFERING_HTTP_URL")).sql("create function public."+name+"() returns trigger language plpgsql as $$ begin if NEW.course_id="+refs.course()+
                " then raise exception 'synthetic commit failure' using errcode='23514'; end if; return NEW; end; $$").update();
        try {
            com.example.sis.persistence.PostgresTestAccounts.bootstrapJdbc(System.getenv("SIS_OFFERING_HTTP_URL")).sql("create constraint trigger "+name+" after insert on public.course_offering deferrable initially deferred for each row execute function public."+name+"()").update();
            try {
                var response=request("POST","/api/v1/course-offerings",body(refs),admin);
                assertEquals(500,response.statusCode());assertFalse(response.body().contains("synthetic commit failure"));assertFalse(response.body().contains("jdbc:"));
                assertEquals(0,count(refs.course()),"Failed outer commit must roll the persisted Offering back");
            } finally {com.example.sis.persistence.PostgresTestAccounts.bootstrapJdbc(System.getenv("SIS_OFFERING_HTTP_URL")).sql("drop trigger "+name+" on public.course_offering").update();}
        } finally {com.example.sis.persistence.PostgresTestAccounts.bootstrapJdbc(System.getenv("SIS_OFFERING_HTTP_URL")).sql("drop function public."+name+"()").update();}
    }
}

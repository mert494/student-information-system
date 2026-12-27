package com.example.sis.api.http;
import static org.junit.jupiter.api.Assertions.*;
import static com.example.sis.persistence.application.PostgresApplicationFixture.*;
import com.example.sis.SisFoundationApplication;
import com.example.sis.persistence.application.PostgresApplicationFixture;
import com.example.sis.auth.*;
import com.example.sis.student.persistence.StudentPersistenceService;
import com.example.sis.student.domain.StudentStatus;
import com.example.sis.department.persistence.DepartmentPersistenceService;
import java.net.URI;
import java.net.http.*;
import java.util.List;
import org.junit.jupiter.api.*;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.*;
/** Actual PostgreSQL 18.7 and production HTTP/security/services. No repositories or transaction mocks.
 * Own fresh sis_crud_http_* database, unique per-case records; no test order/reset assumptions.
 */
class StudentCourseHttpPersistenceCheck {
    static PostgresApplicationFixture db;static ConfigurableApplicationContext web;static HttpClient client;static String base;
    static final ObjectMapper JSON=new ObjectMapper();static PasswordHashing passwords;
    @BeforeAll static void start() throws Exception {
        assertNotNull(System.getenv("SIS_AUTH_JWT_SECRET_BASE64"),"Provide random CI/test signing material through environment");
        db=PostgresApplicationFixture.open("SIS_CRUD_HTTP_URL","sis_crud_http_");
        web=com.example.sis.persistence.PostgresTestAccounts.application(SisFoundationApplication.class).run("--spring.profiles.active=postgres","--sis.auth.enabled=true",
                "--spring.datasource.url="+System.getenv("SIS_CRUD_HTTP_URL"),"--server.port=0");
        base="http://127.0.0.1:"+((WebServerApplicationContext)web).getWebServer().getPort();
        client=HttpClient.newHttpClient();passwords=new PasswordHashing();
    }
    @AfterAll static void close(){if(client!=null)client.close();if(web!=null)web.close();if(db!=null)db.close();}
    static String account(AccountRole role,Long student) throws Exception {
        String name="http-"+token();
        // Explicit synthetic test fixture only, NOT application bootstrap/admin provisioning.
        db.jdbc().sql("insert into public.account(username_normalized,password_hash,status,role,student_id) values (:name,:hash,'ACTIVE',:role,:student)")
                .param("name",name).param("hash",passwords.hash("synthetic-test-password")).param("role",role.name()).param("student",student,java.sql.Types.BIGINT).update();
        var response=request("POST","/api/v1/auth/login","{\"username\":\""+name+"\",\"password\":\"synthetic-test-password\"}",null);
        assertEquals(200,response.statusCode());return JSON.readTree(response.body()).get("accessToken").stringValue();
    }
    static HttpResponse<String> request(String method,String path,String body,String jwt) throws Exception {
        var b=HttpRequest.newBuilder(URI.create(base+path));if(jwt!=null)b.header("Authorization","Bearer "+jwt);
        if(body!=null)b.header("Content-Type","application/json");
        return client.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    static String student(String number,String email){return "{\"studentNumber\":\""+number+"\",\"firstName\":\"Synthetic\",\"lastName\":\"Student\",\"email\":\""+email+"\",\"status\":\"ACTIVE\"}";}
    static JsonNode createStudent(String admin,String number,String email) throws Exception {
        var response=request("POST","/api/v1/students",student(number,email),admin);assertEquals(201,response.statusCode());
        var json=JSON.readTree(response.body());assertEquals("/api/v1/students/"+json.get("id").longValue(),response.headers().firstValue("Location").orElseThrow());return json;
    }
    static String course(String code,Long department){return "{\"courseCode\":\""+code+"\",\"courseName\":\"Synthetic course\",\"localCredit\":3.125,\"ectsCredit\":6.0001,\"departmentId\":"+department+",\"status\":\"ACTIVE\"}";}
    @Test void actualAdminStudentCreateReadListAndUpdateAreCommitted() throws Exception {
        String admin=account(AccountRole.ADMIN,null),suffix=token();
        long id=createStudent(admin,"HTTP-"+suffix,"http-"+suffix+"@example.test").get("id").longValue();
        assertEquals(200,request("GET","/api/v1/students/"+id,null,admin).statusCode());
        assertTrue(JSON.readTree(request("GET","/api/v1/students",null,admin).body()).isArray());
        var response=request("PATCH","/api/v1/students/"+id,"{\"firstName\":\"Updated\",\"status\":\"INACTIVE\"}",admin);
        assertEquals(200,response.statusCode());assertFalse(response.body().contains("emailNormalized"));
        assertEquals("Updated|INACTIVE",db.jdbc().sql("select first_name||'|'||status from public.student where id=:id").param("id",id).query(String.class).single());
    }
    @Test void actualAdminCourseCrudKeepsDepartmentAndSeparateCredits() throws Exception {
        String admin=account(AccountRole.ADMIN,null),code="HTTP-"+token();
        Long dept=db.bean(DepartmentPersistenceService.class).create("Synthetic HTTP "+token()).getId();
        var created=request("POST","/api/v1/courses",course(code,dept),admin);assertEquals(201,created.statusCode());
        long id=JSON.readTree(created.body()).get("id").longValue();
        assertEquals("/api/v1/courses/"+id,created.headers().firstValue("Location").orElseThrow());
        assertEquals(200,request("GET","/api/v1/courses/"+id,null,admin).statusCode());
        assertTrue(JSON.readTree(request("GET","/api/v1/courses",null,admin).body()).isArray());
        var response=request("PATCH","/api/v1/courses/"+id,"{\"localCredit\":4.00000000001}",admin);assertEquals(200,response.statusCode());
        assertEquals("4.00000000001|6.0001",db.jdbc().sql("select local_credit::text||'|'||ects_credit::text from public.course where id=:id").param("id",id).query(String.class).single());
        assertFalse(response.body().contains("courseCodeNormalized"));
        assertEquals(409,request("POST","/api/v1/courses",course(code.toLowerCase(java.util.Locale.ROOT),dept),admin).statusCode());
    }
    @Test void inactiveStudentCanReadOwnRecordButCrossRecordListAndWritesAreDenied() throws Exception {
        String admin=account(AccountRole.ADMIN,null),suffix=token();
        long own=createStudent(admin,"HTTP-OWN-"+suffix,"own-"+suffix+"@example.test").get("id").longValue();
        long other=createStudent(admin,"HTTP-OTHER-"+suffix,"other-"+suffix+"@example.test").get("id").longValue();
        assertEquals(200,request("PATCH","/api/v1/students/"+own,"{\"status\":\"INACTIVE\"}",admin).statusCode());
        String student=account(AccountRole.STUDENT,own);
        assertEquals(200,request("GET","/api/v1/students/"+own,null,student).statusCode());
        assertEquals(403,request("GET","/api/v1/students/"+other,null,student).statusCode());
        assertEquals(403,request("GET","/api/v1/students",null,student).statusCode());
        assertEquals(403,request("POST","/api/v1/students","{}",student).statusCode());
        String instructor=account(AccountRole.INSTRUCTOR,null);
        assertEquals(403,request("POST","/api/v1/courses","{}",instructor).statusCode());
        assertEquals(403,request("GET","/api/v1/courses",null,student).statusCode());
    }
    @Test void duplicateAndInvalidPatchRollbackCompletelyInPostgres() throws Exception {
        String admin=account(AccountRole.ADMIN,null),suffix=token();
        String email="unique-"+suffix+"@example.test";
        long first=createStudent(admin,"HTTP-A-"+suffix,"first-"+suffix+"@example.test").get("id").longValue();
        createStudent(admin,"HTTP-B-"+suffix,email);
        var before=request("GET","/api/v1/students/"+first,null,admin).body();
        assertEquals(409,request("PATCH","/api/v1/students/"+first,"{\"firstName\":\"MustRollback\",\"email\":\""+email+"\"}",admin).statusCode());
        assertEquals(JSON.readTree(before),JSON.readTree(request("GET","/api/v1/students/"+first,null,admin).body()));
        assertEquals(409,request("POST","/api/v1/students",student("HTTP-A-"+suffix,"different-"+suffix+"@example.test"),admin).statusCode());
        assertEquals(409,request("POST","/api/v1/students",student("HTTP-C-"+suffix,email.toUpperCase(java.util.Locale.ROOT)),admin).statusCode());
        Long dept=db.bean(DepartmentPersistenceService.class).create("Synthetic "+token()).getId();
        var created=request("POST","/api/v1/courses",course("HTTP-"+token(),dept),admin);assertEquals(201,created.statusCode());
        long id=JSON.readTree(created.body()).get("id").longValue();
        assertEquals(400,request("PATCH","/api/v1/courses/"+id,"{\"courseName\":\"MustRollback\",\"departmentId\":9223372036854775807}",admin).statusCode());
        assertEquals(JSON.readTree(created.body()),JSON.readTree(request("GET","/api/v1/courses/"+id,null,admin).body()));
        assertEquals(400,request("PATCH","/api/v1/students/"+first,"{\"id\":99,\"firstName\":\"MustRollback\"}",admin).statusCode());
    }
    @Test void staleAdminContextCannotWriteAfterRoleChangeOrRevocation() throws Exception {
        String admin=account(AccountRole.ADMIN,null);var authentication=web.getBean(AccountAuthenticationService.class);
        var principal=authentication.authenticate(admin);
        var stale=new UsernamePasswordAuthenticationToken(principal,null,List.of());
        var operations=web.getBean(StudentCourseHttpService.class);
        db.jdbc().sql("update public.account set role='STUDENT' where id=:id").param("id",principal.accountId()).update();
        String suffix=token();
        assertThrows(AccessDeniedException.class,()->operations.createStudent(stale,student("STALE-"+suffix,"stale-"+suffix+"@example.test")));
        assertEquals(403,request("POST","/api/v1/students",student("STALE-"+suffix,"stale-"+suffix+"@example.test"),admin).statusCode());
        db.jdbc().sql("update public.session set revoked_at=now() where id=:id").param("id",principal.sessionId()).update();
        assertThrows(AuthenticationFailed.class,()->operations.createStudent(stale,student("STALE-"+suffix,"stale-"+suffix+"@example.test")));
        assertEquals(401,request("POST","/api/v1/students","{}",admin).statusCode());
        assertEquals(0L,db.jdbc().sql("select count(*) from public.student where student_number=:number").param("number","STALE-"+suffix).query(Long.class).single());
    }
}

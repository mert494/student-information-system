package com.example.sis.api.http;

import static org.junit.jupiter.api.Assertions.*;
import static com.example.sis.persistence.application.PostgresApplicationFixture.token;
import com.example.sis.SisFoundationApplication;
import com.example.sis.auth.*;
import com.example.sis.course.domain.CourseStatus;
import com.example.sis.course.persistence.CoursePersistenceService;
import com.example.sis.department.persistence.DepartmentPersistenceService;
import com.example.sis.enrollment.persistence.AcademicReferenceProvisioningService;
import com.example.sis.persistence.application.PostgresApplicationFixture;
import com.example.sis.student.domain.StudentStatus;
import com.example.sis.student.persistence.StudentPersistenceService;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import javax.sql.DataSource;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import tools.jackson.databind.*;

/** Real PostgreSQL 18.7, production HTTP, auth, policy and atomic adapters; no mocks.
 * Own fresh sis_enrollment_http_* database. Every test owns generated rows, including race fixtures.
 * Test-only constraint trigger is always removed; no cleanup of databases, volumes or historical rows.
 */
class EnrollmentHttpPersistenceCheck {
    static PostgresApplicationFixture db;
    static ConfigurableApplicationContext web;
    static HttpClient client;
    static String base;
    static final ObjectMapper JSON=new ObjectMapper();
    static final PasswordHashing PASSWORDS=new PasswordHashing();
    record Actor(String jwt,AccountPrincipal principal) {}

    @BeforeAll static void start() throws Exception {
        assertNotNull(System.getenv("SIS_AUTH_JWT_SECRET_BASE64"));
        db=PostgresApplicationFixture.open("SIS_ENROLLMENT_HTTP_URL","sis_enrollment_http_");
        web=com.example.sis.persistence.PostgresTestAccounts.application(SisFoundationApplication.class).run("--spring.profiles.active=postgres",
                "--sis.auth.enabled=true","--spring.datasource.url="+System.getenv("SIS_ENROLLMENT_HTTP_URL"),"--server.port=0");
        base="http://127.0.0.1:"+((WebServerApplicationContext)web).getWebServer().getPort();
        client=HttpClient.newHttpClient();
    }
    @AfterAll static void close() {
        if(client!=null)client.close();if(web!=null)web.close();if(db!=null)db.close();
    }
    static HttpResponse<String> request(String method,String path,String body,Actor actor) throws Exception {
        var builder=HttpRequest.newBuilder(URI.create(base+path)).timeout(Duration.ofSeconds(20));
        if(actor!=null)builder.header("Authorization","Bearer "+actor.jwt());
        if(body!=null)builder.header("Content-Type","application/json");
        return client.send(builder.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    static Long student() {
        String suffix=token();
        return db.bean(StudentPersistenceService.class).create("ENR-HTTP-"+suffix,"Synthetic","Student",
                "enr-http-"+suffix+"@example.test",StudentStatus.ACTIVE).getId();
    }
    static Actor account(AccountRole role,Long owner) throws Exception {
        String name="enr-http-"+token();
        // Explicit synthetic test rows in this owned disposable database, never production provisioning.
        db.jdbc().sql("insert into public.account(username_normalized,password_hash,status,role,student_id) values (:name,:hash,'ACTIVE',:role,:student)")
                .param("name",name).param("hash",PASSWORDS.hash("synthetic-test-password"))
                .param("role",role.name()).param("student",owner,Types.BIGINT).update();
        var login=request("POST","/api/v1/auth/login","{\"username\":\""+name+"\",\"password\":\"synthetic-test-password\"}",null);
        assertEquals(200,login.statusCode());String jwt=JSON.readTree(login.body()).get("accessToken").stringValue();
        return new Actor(jwt,web.getBean(AccountAuthenticationService.class).authenticate(jwt));
    }
    static Long offering(Actor admin,int capacity) throws Exception {
        var actor=new UsernamePasswordAuthenticationToken(admin.principal(),null,List.of());
        var references=web.getBean(AcademicReferenceProvisioningService.class);
        Long term=references.createAcademicTerm(actor),instructor=references.createInstructor(actor);
        Long dept=db.bean(DepartmentPersistenceService.class).create("Synthetic Enrollment HTTP "+token()).getId();
        Long course=db.bean(CoursePersistenceService.class).create("ENR-HTTP-"+token(),"Synthetic course",BigDecimal.ONE,BigDecimal.TEN,dept,CourseStatus.ACTIVE).getId();
        Instant now=Instant.now();
        String body="{\"courseId\":"+course+",\"termId\":"+term+",\"instructorId\":"+instructor+",\"capacity\":"+capacity+
                ",\"enrollmentStart\":\""+now.minusSeconds(3600)+"\",\"enrollmentEnd\":\""+now.plusSeconds(3600)+"\",\"status\":\"ACTIVE\"}";
        var created=request("POST","/api/v1/course-offerings",body,admin);assertEquals(201,created.statusCode());
        return JSON.readTree(created.body()).get("id").longValue();
    }
    static String body(Long offering){return "{\"courseOfferingId\":"+offering+"}";}
    static String adminRoute(Long owner){return "/api/v1/students/"+owner+"/enrollments";}
    static long count(Long offering) {
        return db.jdbc().sql("select count(*) from public.enrollment where course_offering_id=:id").param("id",offering).query(Long.class).single();
    }
    static void deniedBoth(Actor student,Actor admin,Long owner,Long offering) throws Exception {
        long before=count(offering);
        assertEquals(409,request("POST","/api/v1/enrollments",body(offering),student).statusCode());
        assertEquals(409,request("POST",adminRoute(owner),body(offering),admin).statusCode());
        assertEquals(before,count(offering));
    }
    @Test void studentCreateReadAndListUseOnlyPersistedOwnerAndSafeDto() throws Exception {
        Actor admin=account(AccountRole.ADMIN,null);Long owner=student(),other=student();
        Actor first=account(AccountRole.STUDENT,owner),second=account(AccountRole.STUDENT,other);
        Long offering=offering(admin,2);
        var response=request("POST","/api/v1/enrollments",body(offering),first);assertEquals(201,response.statusCode());
        var dto=JSON.readTree(response.body());long id=dto.get("id").longValue();
        assertEquals(Set.of("id","studentId","courseOfferingId"),Set.copyOf(dto.propertyNames()));
        assertEquals(owner.longValue(),dto.get("studentId").longValue());assertEquals(offering.longValue(),dto.get("courseOfferingId").longValue());
        assertEquals("/api/v1/enrollments/"+id,response.headers().firstValue("Location").orElseThrow());
        assertEquals(dto,JSON.readTree(request("GET","/api/v1/enrollments/"+id,null,first).body()));
        var list=request("GET","/api/v1/enrollments",null,first);assertEquals(200,list.statusCode());
        assertEquals(JSON.readTree("["+response.body()+"]"),JSON.readTree(list.body()));
        var foreign=request("GET","/api/v1/enrollments/"+id,null,second);assertEquals(403,foreign.statusCode());
        assertFalse(foreign.body().contains("studentId"));assertFalse(foreign.body().contains("courseOfferingId"));
        assertEquals(0,JSON.readTree(request("GET","/api/v1/enrollments",null,second).body()).size());
        assertEquals(404,request("GET","/api/v1/enrollments/9223372036854775807",null,first).statusCode());
        assertEquals(1,count(offering));
    }
    @Test void adminPreservesTargetIdentityAndNoOtherRoleCanSelectAnOwner() throws Exception {
        Actor admin=account(AccountRole.ADMIN,null);Long owner=student(),other=student();Long offering=offering(admin,3);
        Actor student=account(AccountRole.STUDENT,owner),instructor=account(AccountRole.INSTRUCTOR,null),unbound=account(AccountRole.STUDENT,null);
        var response=request("POST",adminRoute(other),body(offering),admin);assertEquals(201,response.statusCode());
        assertEquals(other.longValue(),JSON.readTree(response.body()).get("studentId").longValue());
        assertEquals(other,db.jdbc().sql("select student_id from public.enrollment where course_offering_id=:id").param("id",offering).query(Long.class).single());
        for(Actor denied:List.of(student,instructor,unbound))assertEquals(403,request("POST",adminRoute(other),body(offering),denied).statusCode());
        for(Actor denied:List.of(instructor,unbound))assertEquals(403,request("POST","/api/v1/enrollments",body(offering),denied).statusCode());
        assertEquals(403,request("GET","/api/v1/enrollments",null,admin).statusCode());
        assertEquals(400,request("POST","/api/v1/enrollments","{\"courseOfferingId\":"+offering+",\"studentId\":"+other+"}",student).statusCode());
        assertEquals(404,request("POST",adminRoute(Long.MAX_VALUE),body(offering),admin).statusCode());
        assertEquals(404,request("POST","/api/v1/enrollments",body(Long.MAX_VALUE),student).statusCode());
        assertEquals(1,count(offering));
    }
    @Test void allBusinessPoliciesApplyEquallyToStudentAndAdminWithoutPartialWrites() throws Exception {
        Actor admin=account(AccountRole.ADMIN,null);Long owner=student();Actor actor=account(AccountRole.STUDENT,owner);
        Long offering=offering(admin,1);
        db.bean(StudentPersistenceService.class).updateStatus(owner,StudentStatus.INACTIVE);deniedBoth(actor,admin,owner,offering);
        db.bean(StudentPersistenceService.class).updateStatus(owner,StudentStatus.ACTIVE);
        db.jdbc().sql("update public.course set status='INACTIVE' where id=(select course_id from public.course_offering where id=:id)").param("id",offering).update();
        deniedBoth(actor,admin,owner,offering);
        db.jdbc().sql("update public.course set status='ACTIVE' where id=(select course_id from public.course_offering where id=:id)").param("id",offering).update();
        db.jdbc().sql("update public.course_offering set status='INACTIVE' where id=:id").param("id",offering).update();deniedBoth(actor,admin,owner,offering);
        db.jdbc().sql("update public.course_offering set status='ACTIVE',enrollment_start=now()+interval '1 hour',enrollment_end=now()+interval '2 hours' where id=:id").param("id",offering).update();
        deniedBoth(actor,admin,owner,offering);
        db.jdbc().sql("update public.course_offering set enrollment_start=now()-interval '2 hours',enrollment_end=now()-interval '1 hour' where id=:id").param("id",offering).update();
        deniedBoth(actor,admin,owner,offering);
        db.jdbc().sql("update public.course_offering set enrollment_start=now()-interval '1 hour',enrollment_end=now()+interval '1 hour' where id=:id").param("id",offering).update();
        assertEquals(201,request("POST","/api/v1/enrollments",body(offering),actor).statusCode());
        deniedBoth(actor,admin,owner,offering); // Duplicate, including Admin on behalf of the same owner.
        Long another=student();deniedBoth(account(AccountRole.STUDENT,another),admin,another,offering); // Full, not duplicate.
        assertEquals(1,count(offering));
    }
    @Test void liveBindingRoleAndSessionOverrideTheEarlierToken() throws Exception {
        Actor admin=account(AccountRole.ADMIN,null);Long original=student(),current=student();
        Actor actor=account(AccountRole.STUDENT,original);Long offering=offering(admin,2);
        db.jdbc().sql("update public.account set student_id=:student where id=:id").param("student",current).param("id",actor.principal().accountId()).update();
        var created=request("POST","/api/v1/enrollments",body(offering),actor);assertEquals(201,created.statusCode());
        assertEquals(current.longValue(),JSON.readTree(created.body()).get("studentId").longValue());
        db.jdbc().sql("update public.account set role='INSTRUCTOR' where id=:id").param("id",actor.principal().accountId()).update();
        assertEquals(403,request("POST","/api/v1/enrollments",body(offering),actor).statusCode());
        web.getBean(AccountAuthenticationService.class).logout(actor.jwt());
        assertEquals(401,request("GET","/api/v1/enrollments",null,actor).statusCode());
        assertEquals(1,count(offering));
    }
    @Test void twoConcurrentHttpRequestsForOneSeatCommitExactlyOneEnrollment() throws Exception {
        Actor admin=account(AccountRole.ADMIN,null);Long offering=offering(admin,1);
        Actor first=account(AccountRole.STUDENT,student()),second=account(AccountRole.STUDENT,student());
        var ready=new CountDownLatch(2);var start=new CountDownLatch(1);
        try(var executor=Executors.newVirtualThreadPerTaskExecutor()) {
            var futures=new ArrayList<Future<Integer>>();
            for(Actor actor:List.of(first,second))futures.add(executor.submit(()->{ready.countDown();assertTrue(start.await(5,TimeUnit.SECONDS));return request("POST","/api/v1/enrollments",body(offering),actor).statusCode();}));
            assertTrue(ready.await(5,TimeUnit.SECONDS));start.countDown();
            var statuses=new ArrayList<Integer>();for(var future:futures)statuses.add(future.get(25,TimeUnit.SECONDS));
            Collections.sort(statuses);assertEquals(List.of(201,409),statuses);assertEquals(1,count(offering));
        }
    }
    @ParameterizedTest @ValueSource(strings={"role","session","binding"})
    void actorMutationWaitsForEnrollmentTransactionAndAppliesToNextRequest(String mutation) throws Exception {
        Actor admin=account(AccountRole.ADMIN,null);Long owner=student();Actor actor=account(AccountRole.STUDENT,owner);
        Long offering=offering(admin,2);
        var source=db.bean(DataSource.class);
        try(var holder=source.getConnection();var executor=Executors.newVirtualThreadPerTaskExecutor()) {
            holder.setAutoCommit(false);int holderPid;
            try(var query=holder.createStatement();var result=query.executeQuery("select pg_backend_pid()")){assertTrue(result.next());holderPid=result.getInt(1);}
            try(var query=holder.prepareStatement("select id from public.course_offering where id=? for update")){query.setLong(1,offering);query.executeQuery().close();}
            var pending=executor.submit(()->request("POST","/api/v1/enrollments",body(offering),actor));
            try {
                long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);boolean waiting=false;
                while(System.nanoTime()<deadline) {
                    waiting=db.jdbc().sql("select exists(select 1 from pg_stat_activity where :pid=any(pg_blocking_pids(pid)) and lower(query) like '%course_offering%' and lower(query) like '%for update%')")
                            .param("pid",holderPid).query(Boolean.class).single();
                    if(waiting)break;Thread.sleep(25);
                }
                assertTrue(waiting,"The actual atomic transaction must be waiting on this Offering row");
                try(var editor=source.getConnection()) {
                    editor.setAutoCommit(false);
                    try(var statement=editor.createStatement()) {
                        statement.execute("set local lock_timeout='500ms'");
                        String sql=switch(mutation) {
                            case "role"->"update public.account set role='INSTRUCTOR' where id="+actor.principal().accountId();
                            case "binding"->"update public.account set student_id=null where id="+actor.principal().accountId();
                            default->"update public.session set revoked_at=now() where id="+actor.principal().sessionId();
                        };
                        var blocked=assertThrows(SQLException.class,()->statement.executeUpdate(sql));assertEquals("55P03",blocked.getSQLState());
                    } finally {editor.rollback();}
                }
            } finally {holder.rollback();}
            assertEquals(201,pending.get(25,TimeUnit.SECONDS).statusCode());assertEquals(1,count(offering));
        }
        String sql=switch(mutation) {
            case "role"->"update public.account set role='INSTRUCTOR' where id=:id";
            case "binding"->"update public.account set student_id=null where id=:id";
            default->"update public.session set revoked_at=now() where id=:id";
        };
        db.jdbc().sql(sql).param("id",mutation.equals("session")?actor.principal().sessionId():actor.principal().accountId()).update();
        assertEquals(mutation.equals("session")?401:403,request("POST","/api/v1/enrollments",body(offering),actor).statusCode());
        assertEquals(1,count(offering));
    }
    @Test void deferredCommitFailureNeverReturns201AndLeavesNoEnrollment() throws Exception {
        Actor admin=account(AccountRole.ADMIN,null);Actor actor=account(AccountRole.STUDENT,student());Long offering=offering(admin,1);
        String name="reject_enrollment_http_"+token();
        com.example.sis.persistence.PostgresTestAccounts.bootstrapJdbc(System.getenv("SIS_ENROLLMENT_HTTP_URL")).sql("create function public."+name+"() returns trigger language plpgsql as $$ begin if NEW.course_offering_id="+offering+
                " then raise exception 'synthetic commit failure' using errcode='23514'; end if; return NEW; end; $$").update();
        try {
            com.example.sis.persistence.PostgresTestAccounts.bootstrapJdbc(System.getenv("SIS_ENROLLMENT_HTTP_URL")).sql("create constraint trigger "+name+" after insert on public.enrollment deferrable initially deferred for each row execute function public."+name+"()").update();
            try {
                var response=request("POST","/api/v1/enrollments",body(offering),actor);assertEquals(500,response.statusCode());
                assertFalse(response.body().contains("synthetic commit failure"));assertFalse(response.body().contains("jdbc:"));
                assertEquals(0,count(offering),"Real commit failure must roll back, not become a successful HTTP response");
            } finally {com.example.sis.persistence.PostgresTestAccounts.bootstrapJdbc(System.getenv("SIS_ENROLLMENT_HTTP_URL")).sql("drop trigger "+name+" on public.enrollment").update();}
        } finally {com.example.sis.persistence.PostgresTestAccounts.bootstrapJdbc(System.getenv("SIS_ENROLLMENT_HTTP_URL")).sql("drop function public."+name+"()").update();}
    }
}

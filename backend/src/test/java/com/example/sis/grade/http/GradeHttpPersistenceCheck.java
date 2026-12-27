package com.example.sis.grade.http;

import static org.junit.jupiter.api.Assertions.*;
import com.example.sis.SisFoundationApplication;
import com.example.sis.auth.*;
import com.example.sis.persistence.application.PostgresApplicationFixture;
import java.sql.*;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import javax.sql.DataSource;
import org.junit.jupiter.api.*;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.*;

/** Real PostgreSQL18.7 and production HTTP/runtime role. No mocked services or security. */
class GradeHttpPersistenceCheck {
    static PostgresApplicationFixture db;static ConfigurableApplicationContext web;static HttpClient http;
    static String base,hash;static final String PASSWORD="Synthetic-grade-test-only";
    static final ObjectMapper JSON=new ObjectMapper();
    static final List<Map<String,Object>> ERROR_RESPONSES=Collections.synchronizedList(new ArrayList<>());
    static final Instant STARTED=Instant.now();
    long offering,foreignOffering,registration,foreignRegistration,owner,other,actorAccount;
    String instructor,student,otherStudent,admin,unassigned,unbound;
    static String token(){return PostgresApplicationFixture.token();}
    static JdbcClient jdbc(){return db.jdbc();}
    static JdbcClient bootstrap(){return com.example.sis.persistence.PostgresTestAccounts.bootstrapJdbc(System.getenv("SIS_GRADE_HTTP_URL"));}
    @BeforeAll static void start() throws Exception {
        db=PostgresApplicationFixture.open("SIS_GRADE_HTTP_URL","sis_grade_http_");
        web=new SpringApplicationBuilder(SisFoundationApplication.class).run("--spring.profiles.active=postgres","--sis.auth.enabled=true",
            "--spring.datasource.url="+System.getenv("SIS_GRADE_HTTP_URL"),"--server.port=0",
            "--spring.datasource.username=sis_app_runtime","--spring.datasource.password="+System.getenv("SIS_APP_RUNTIME_PASSWORD"));
        base="http://127.0.0.1:"+((WebServerApplicationContext)web).getWebServer().getPort();http=HttpClient.newHttpClient();hash=new PasswordHashing().hash(PASSWORD);
    }
    @AfterAll static void stop() throws Exception {
        try {
            java.nio.file.Files.writeString(java.nio.file.Path.of("target/grade-http-error-examples.json"),JSON.writeValueAsString(Map.of(
                "scope","REAL_HTTP_POSTGRESQL","runId",UUID.randomUUID().toString(),"startedAt",STARTED.toString(),"finishedAt",Instant.now().toString(),"responses",ERROR_RESPONSES)),java.nio.file.StandardOpenOption.CREATE_NEW);
        } finally {if(http!=null)http.close();if(web!=null)web.close();if(db!=null)db.close();}
    }
    long studentRow(){String suffix=token();return jdbc().sql("insert into student(student_number,first_name,last_name,email,email_normalized,status) values (:n,'Synthetic','Student',:e,:e,'ACTIVE') returning id").param("n",suffix).param("e",suffix+"@example.test").query(Long.class).single();}
    String account(String role,Long student) throws Exception {
        String name="grade-"+token();jdbc().sql("insert into account(username_normalized,password_hash,status,role,student_id) values (:n,:h,'ACTIVE',:r,:s)").param("n",name).param("h",hash).param("r",role).param("s",student,Types.BIGINT).update();
        var response=request("POST","/api/v1/auth/login","{\"username\":\""+name+"\",\"password\":\""+PASSWORD+"\"}",null);assertEquals(200,response.statusCode(),response.body());return JSON.readTree(response.body()).get("accessToken").stringValue();
    }
    long accountId(String jwt){return web.getBean(AccountAuthenticationService.class).authenticate(jwt).accountId();}
    long offering(long instructorId){
        long department=jdbc().sql("insert into department(name) values ('Synthetic grade') returning id").query(Long.class).single();
        String code="GRADE-"+token();long course=jdbc().sql("insert into course(course_code,course_code_normalized,course_name,local_credit,ects_credit,department_id,status) values (:c,:n,'Synthetic grade course',1,1,:d,'ACTIVE') returning id").param("c",code).param("n",code.toLowerCase(Locale.ROOT)).param("d",department).query(Long.class).single();
        long term=jdbc().sql("insert into academic_term default values returning id").query(Long.class).single();
        return jdbc().sql("insert into course_offering(course_id,term_id,instructor_id,capacity,enrollment_start,enrollment_end,status) values (:c,:t,:i,10,now()-interval '1 hour',now()+interval '1 day','ACTIVE') returning id").param("c",course).param("t",term).param("i",instructorId).query(Long.class).single();
    }
    long register(long student,long offering){return jdbc().sql("insert into enrollment(student_id,course_offering_id) values (:s,:o) returning id").param("s",student).param("o",offering).query(Long.class).single();}
    @BeforeEach void fixture() throws Exception {
        owner=studentRow();other=studentRow();student=account("STUDENT",owner);otherStudent=account("STUDENT",other);admin=account("ADMIN",null);
        instructor=account("INSTRUCTOR",null);unassigned=account("INSTRUCTOR",null);unbound=account("INSTRUCTOR",null);actorAccount=accountId(instructor);
        long instructorId=jdbc().sql("insert into instructor(account_id) values (:a) returning id").param("a",actorAccount).query(Long.class).single();
        long foreignId=jdbc().sql("insert into instructor(account_id) values (:a) returning id").param("a",accountId(unassigned)).query(Long.class).single();
        offering=offering(instructorId);foreignOffering=offering(foreignId);registration=register(owner,offering);foreignRegistration=register(other,foreignOffering);
    }
    static HttpResponse<String> request(String method,String path,String body,String actor) throws Exception {
        var b=HttpRequest.newBuilder(URI.create(base+path)).timeout(Duration.ofSeconds(25));if(actor!=null)b.header("Authorization","Bearer "+actor);if(body!=null)b.header("Content-Type","application/json");
        var response=http.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
        if(response.statusCode()>=400)ERROR_RESPONSES.add(Map.of("method",method,"path",path,"status",response.statusCode(),"body",JSON.readTree(response.body())));
        return response;
    }
    String path(){return "/api/v1/instructor/course-offerings/"+offering+"/registrations/"+registration+"/grade";}
    HttpResponse<String> put(String body) throws Exception{return request("PUT",path(),body,instructor);}
    HttpResponse<String> publish(int version) throws Exception{return request("POST",path()+"/publication","{\"version\":"+version+"}",instructor);}
    JsonNode json(HttpResponse<String> response,int code) throws Exception {assertEquals(code,response.statusCode(),response.body());return JSON.readTree(response.body());}
    void create() throws Exception {json(put("{\"value\":70}"),201);}
    long audits(){return jdbc().sql("select count(*) from grade_audit a join grade g on g.id=a.grade_id where g.registration_id=:r").param("r",registration).query(Long.class).single();}
    JsonNode get() throws Exception{return json(request("GET",path(),null,instructor),200);}
    JsonNode own(String jwt) throws Exception{return json(request("GET","/api/v1/me/grades",null,jwt),200).get("items");}
    @Test void firstCreateHasLocationVersionZeroAndExplicitNulls() throws Exception {
        var response=put("{\"value\":70}");var row=json(response,201);assertEquals(path(),response.headers().firstValue("Location").orElseThrow());assertEquals(0,row.get("version").intValue());assertEquals("DRAFT",row.get("status").stringValue());
        assertTrue(row.has("publishedValue") && row.get("publishedValue").isNull());assertTrue(row.has("publishedAt") && row.get("publishedAt").isNull());
        assertEquals(Set.of("id","registrationId","studentId","studentNumber","firstName","lastName","draftValue","publishedValue","status","version","createdAt","updatedAt","publishedAt"),Set.copyOf(row.propertyNames()));assertEquals(1,audits());
    }
    @Test void existingPutRequiresVersionAndStaleOrDuplicateCreateCannotWrite() throws Exception {
        create();assertEquals(List.of(428,428),race("{\"value\":80}","{\"value\":90}"));
        assertEquals(0,get().get("version").intValue());assertEquals(1,audits());
        assertEquals("PRECONDITION_REQUIRED",json(put("{\"value\":80}"),428).get("code").stringValue());json(put("{\"value\":80,\"version\":9}"),409);json(put("{\"value\":80,\"version\":0}"),200);
        json(put("{\"value\":90,\"version\":0}"),409);assertEquals(1,get().get("version").intValue());assertEquals(2,audits());
    }
    @Test void noGradeWithVersionIsConflictAndDoesNotCreate() throws Exception {json(put("{\"value\":70,\"version\":0}"),409);assertEquals(0,audits());}
    @Test void reasonIsRejectedOnEveryNeverPublishedOperation() throws Exception {
        json(put("{\"value\":70,\"reason\":\"x\"}"),400);create();for(String r:List.of("x","","  "))json(put("{\"value\":80,\"version\":0,\"reason\":\""+r+"\"}"),400);assertEquals(1,audits());
    }
    @Test void publicationHasRequiredVersionAndRejectsStaleAndRepeatWithoutMutation() throws Exception {
        create();json(request("POST",path()+"/publication","{}",instructor),400);json(publish(9),409);var published=json(publish(0),200);assertEquals(1,published.get("version").intValue());assertEquals("PUBLISHED",published.get("status").stringValue());
        var repeated=json(publish(1),409);assertEquals("INVALID_STATE",repeated.get("code").stringValue());assertEquals(published,get());assertEquals(2,audits());
    }
    @Test void correctionsRequireReasonAndStudentSeesOnlyPreviousPublishedSnapshot() throws Exception {
        create();assertEquals(0,own(student).size());json(publish(0),200);
        for(String body:List.of("{\"value\":80,\"version\":1}","{\"value\":80,\"version\":1,\"reason\":\"  \"}"))json(put(body),400);
        for(String blank:List.of("\u00a0","\u202f\u2007","\u0085\u3000","\u2028\u2029"))
            json(put(JSON.writeValueAsString(Map.of("value",80,"version",1,"reason",blank))),400);
        assertEquals(2,audits());assertEquals(1,get().get("version").intValue());
        var unchanged=get();
        String auditSnapshot=jdbc().sql("select coalesce(jsonb_agg(to_jsonb(a) order by a.id),'[]'::jsonb)::text from grade_audit a join grade g on g.id=a.grade_id where g.registration_id=:r").param("r",registration).query(String.class).single();
        for(String reason:List.of("before"+(char)0+"after", ""+(char)0, "prefix"+(char)0, (char)0+"suffix")) {
            var error=json(put(JSON.writeValueAsString(Map.of("value",80,"version",1,"reason",reason))),400);
            assertEquals("VALIDATION_ERROR",error.get("code").stringValue());assertEquals(unchanged,get());assertEquals(2,audits());
            assertEquals(auditSnapshot,jdbc().sql("select coalesce(jsonb_agg(to_jsonb(a) order by a.id),'[]'::jsonb)::text from grade_audit a join grade g on g.id=a.grade_id where g.registration_id=:r").param("r",registration).query(String.class).single());
        }
        var pending=json(put(JSON.writeValueAsString(Map.of("value",80,"version",1,"reason"," 修正📌 e\u0301\u200b\u0001 "))),200);assertEquals("CORRECTION_PENDING",pending.get("status").stringValue());assertEquals(70,own(student).get(0).get("value").intValue());
        assertEquals(Set.of("courseOfferingId","courseCode","courseName","termId","value","publishedAt"),Set.copyOf(own(student).get(0).propertyNames()));assertEquals(0,own(otherStudent).size());
        assertEquals("修正📌 e\u0301\u200b\u0001",jdbc().sql("select reason from grade_audit where grade_id=:id order by id desc limit 1").param("id",pending.get("id").longValue()).query(String.class).single());
        json(publish(2),200);assertEquals(80,own(student).get(0).get("value").intValue());
    }
    @Test void secondPendingCorrectionRetainsLastPublishedValueAndTimestamp() throws Exception {
        create();var first=json(publish(0),200);json(put("{\"value\":80,\"version\":1,\"reason\":\"first\"}"),200);
        var second=json(put("{\"value\":90,\"version\":2,\"reason\":\"second\"}"),200);assertEquals(first.get("publishedValue"),second.get("publishedValue"));assertEquals(first.get("publishedAt"),second.get("publishedAt"));assertEquals(70,own(student).get(0).get("value").intValue());
        json(publish(3),200);assertEquals(90,own(student).get(0).get("value").intValue());
    }
    @Test void correctionBackToPublishedValueHasCoherentStateAndRepeatPublishIsRejected() throws Exception {
        create();json(publish(0),200);json(put("{\"value\":80,\"version\":1,\"reason\":\"first\"}"),200);
        assertEquals("PUBLISHED",json(put("{\"value\":70,\"version\":2,\"reason\":\"revert\"}"),200).get("status").stringValue());json(publish(3),409);assertEquals(4,audits());
    }
    @Test void assignedOfferingAndRosterHaveExactWrappersAndFields() throws Exception {
        var rows=json(request("GET","/api/v1/instructor/course-offerings",null,instructor),200);assertEquals(Set.of("items"),Set.copyOf(rows.propertyNames()));assertEquals(1,rows.get("items").size());
        assertEquals(Set.of("offeringId","courseId","courseCode","courseName","termId"),Set.copyOf(rows.get("items").get(0).propertyNames()));
        var roster=json(request("GET","/api/v1/instructor/course-offerings/"+offering+"/students",null,instructor),200);assertEquals(1,roster.get("items").size());assertEquals(registration,roster.get("items").get(0).get("registrationId").longValue());
        assertEquals(Set.of("registrationId","studentId","studentNumber","firstName","lastName"),Set.copyOf(roster.get("items").get(0).propertyNames()));
    }
    @Test void adminStudentUnboundAndUnassignedCannotReadOrMutateGrades() throws Exception {
        create();for(String jwt:List.of(admin,student,unbound,unassigned))for(String method:List.of("GET","PUT","POST")){
            var response=request(method,path()+(method.equals("POST")?"/publication":""),method.equals("GET")?null:method.equals("PUT")?"{\"value\":80,\"version\":0}":"{\"version\":0}",jwt);json(response,403);
        }for(String jwt:List.of(admin,instructor))json(request("GET","/api/v1/me/grades",null,jwt),403);assertEquals(1,audits());
    }
    @Test void crossOfferingDenialPrecedesGradeExistenceAndAuthorizedMissingIs404() throws Exception {
        String root="/api/v1/instructor/course-offerings/";
        json(request("GET",root+foreignOffering+"/registrations/"+foreignRegistration+"/grade",null,instructor),403);
        json(request("PUT",root+offering+"/registrations/"+foreignRegistration+"/grade","{\"value\":70}",instructor),403);
        json(request("GET",path(),null,instructor),404);json(request("GET",root+offering+"/registrations/9223372036854775807/grade",null,instructor),404);
        json(request("GET",root+foreignOffering+"/registrations/9223372036854775807/grade",null,instructor),403);
    }
    @Test void liveRoleBindingAssignmentAndSessionChangesInvalidateAccess() throws Exception {
        create();jdbc().sql("update account set role='ADMIN' where id=:a").param("a",actorAccount).update();json(request("GET",path(),null,instructor),403);
        jdbc().sql("update account set role='INSTRUCTOR' where id=:a").param("a",actorAccount).update();jdbc().sql("update instructor set account_id=null where account_id=:a").param("a",actorAccount).update();json(request("GET",path(),null,instructor),403);
        web.getBean(AccountAuthenticationService.class).logout(student);json(request("GET","/api/v1/me/grades",null,student),401);assertEquals(1,audits());
    }
    @Test void revokedInactiveAndMissingSessionsAre401() throws Exception {
        json(request("GET",path(),null,null),401);web.getBean(AccountAuthenticationService.class).logout(instructor);json(request("GET",path(),null,instructor),401);
        jdbc().sql("update account set status='INACTIVE' where id=:a").param("a",accountId(admin)).update();json(request("GET","/api/v1/me/grades",null,admin),401);
    }
    @Test void unknownAndMalformedFieldsAre400AndErrorDtoIsSanitized() throws Exception {
        for(String body:List.of("{\"value\":70,\"actorAccountId\":1}","{\"value\":70,\"draftValue\":0}","{\"value\":70,\"reason\":null}","{\"value\":70,\"version\":1.5}","{\"value\":70,\"value\":80}")) {
            var error=json(put(body),400);assertEquals(Set.of("code","message","details","requestId"),Set.copyOf(error.propertyNames()));assertNotNull(UUID.fromString(error.get("requestId").stringValue()));
        }
        json(request("GET","/api/v1/instructor/course-offerings/0/students",null,instructor),400);
        json(request("GET",path().replace("/registrations/"+registration,"/registrations/0"),null,instructor),400);
        assertEquals(0,audits());
    }
    @Test void httpRangeAndScaleBoundariesRejectWithoutRounding() throws Exception {
        for(String value:List.of("-0.01","100.01","1.001","1.230","0.000"))json(put("{\"value\":"+value+"}"),400);
        json(put("{\"value\":0.00}"),201);json(put("{\"value\":100.00,\"version\":0}"),200);assertEquals(100,get().get("draftValue").intValue());
    }
    @Test void databaseRangeScaleVersionStateAndUniqueConstraintsRejectInvalidRows() throws Exception {
        create();for(String value:List.of("-0.01","100.01","1.001","1.230","0.000"))assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->jdbc().sql("update grade set draft_value="+value+" where registration_id=:r").param("r",registration).update());
        for(String assignment:List.of("version=-1","status='OTHER'","status='PUBLISHED'","published_value=1","published_at=now()"))assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->jdbc().sql("update grade set "+assignment+" where registration_id=:r").param("r",registration).update());
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->jdbc().sql("insert into grade(registration_id,draft_value,status,created_at,updated_at) values (:r,10,'DRAFT',now(),now())").param("r",registration).update());assertEquals(70,get().get("draftValue").intValue());
    }
    @Test void gradeAndAuditForeignKeysRestrictDeletesAndNoArtificialGradesExist() throws Exception {
        assertEquals(0,audits());assertEquals(0,jdbc().sql("select count(*) from grade where registration_id=:r").param("r",registration).query(Long.class).single());create();
        for(String sql:List.of("delete from enrollment where id=:r","delete from grade where registration_id=:r"))assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->jdbc().sql(sql).param("r",registration).update());
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->jdbc().sql("delete from account where id=:a").param("a",actorAccount).update());
    }
    @Test void auditRecordsActorValuesStatesAndSamePhysicalTransaction() throws Exception {
        createWhileCheckingAuthorizationLocks();var row=get();long id=row.get("id").longValue();
        String gradeXmin=jdbc().sql("select xmin::text from grade where id=:g").param("g",id).query(String.class).single();
        assertEquals(gradeXmin,jdbc().sql("select xmin::text from grade_audit where grade_id=:g").param("g",id).query(String.class).single());
        assertEquals(actorAccount,jdbc().sql("select actor_account_id from grade_audit where grade_id=:g").param("g",id).query(Long.class).single());
        json(publish(0),200);json(put("{\"value\":80,\"version\":1,\"reason\":\"corrected\"}"),200);
        var audit=jdbc().sql("select old_draft_value,new_draft_value,old_published_value,new_published_value,old_status,new_status,reason from grade_audit where grade_id=:g order by id desc limit 1").param("g",id).query((r,n)->List.of(r.getBigDecimal(1).intValue(),r.getBigDecimal(2).intValue(),r.getBigDecimal(3).intValue(),r.getBigDecimal(4).intValue(),r.getString(5),r.getString(6),r.getString(7))).single();
        assertEquals(List.of(70,80,70,70,"PUBLISHED","CORRECTION_PENDING","corrected"),audit);
        assertEquals(jdbc().sql("select xmin::text from grade where id=:g").param("g",id).query(String.class).single(),jdbc().sql("select xmin::text from grade_audit where grade_id=:g order by id desc limit 1").param("g",id).query(String.class).single());
    }
    void createWhileCheckingAuthorizationLocks() throws Exception {
        long session=web.getBean(AccountAuthenticationService.class).authenticate(instructor).sessionId();
        try(var block=db.bean(DataSource.class).getConnection();var sql=block.createStatement();var pool=Executors.newFixedThreadPool(3)) {
            block.setAutoCommit(false);sql.executeQuery("select id from enrollment where id="+registration+" for update").close();
            var create=pool.submit(()->put("{\"value\":70}"));
            awaitLockCount(1);
            var sessionWrite=pool.submit(()->jdbc().sql("update session set expires_at=expires_at where id=:id").param("id",session).update());
            var assignmentWrite=pool.submit(()->jdbc().sql("update course_offering set instructor_id=instructor_id where id=:id").param("id",offering).update());
            awaitLockCount(3); // live Session and assignment locks survive the Registration wait
            block.commit();json(create.get(20,TimeUnit.SECONDS),201);assertEquals(1,sessionWrite.get(20,TimeUnit.SECONDS));assertEquals(1,assignmentWrite.get(20,TimeUnit.SECONDS));
        }
    }
    static void awaitLockCount(int count) {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
        while(jdbc().sql("select count(*) from pg_stat_activity where datname=current_database() and wait_event_type='Lock' and pid<>pg_backend_pid()").query(Long.class).single()<count) {
            if(System.nanoTime()>deadline)fail("Expected protected transaction locks: "+count);
            Thread.onSpinWait();
        }
    }
    @Test void auditInsertFailureRollsBackCreateUpdateAndPublication() throws Exception {
        String name="grade_fault_"+token();
        // Fault injection is scoped to this test's registration and removed in finally.
        bootstrap().sql("create function public."+name+"() returns trigger language plpgsql as $$ begin if exists(select 1 from grade where id=NEW.grade_id and registration_id="+registration+") then raise exception 'test audit fault'; end if; return NEW; end $$").update();
        bootstrap().sql("create trigger "+name+" before insert on grade_audit for each row execute function public."+name+"()").update();
        try {json(put("{\"value\":70}"),500);assertEquals(0,audits());json(request("GET",path(),null,instructor),404);}
        finally {bootstrap().sql("drop trigger "+name+" on grade_audit").update();}
        create();var before=get();bootstrap().sql("create trigger "+name+" before insert on grade_audit for each row execute function public."+name+"()").update();
        try {json(put("{\"value\":80,\"version\":0}"),500);json(publish(0),500);assertEquals(before,get());assertEquals(1,audits());}
        finally {bootstrap().sql("drop trigger "+name+" on grade_audit").update();bootstrap().sql("drop function public."+name+"()").update();}
    }
    @Test void runtimeAuditPrivilegesAndOwnerDefenseRejectMutation() throws Exception {
        create();var runtime=JdbcClient.create(web.getBean(DataSource.class));assertEquals("sis_app_runtime",runtime.sql("select current_user").query(String.class).single());
        assertEquals(List.of("sis_grade_runtime"),runtime.sql("select roleid::regrole::text from pg_auth_members where member=current_user::regrole").query(String.class).list());
        assertEquals(List.of(true,true,false,false),jdbc().sql("select has_table_privilege('sis_grade_runtime','grade_audit','SELECT'),has_table_privilege('sis_grade_runtime','grade_audit','INSERT'),has_table_privilege('sis_grade_runtime','grade_audit','UPDATE'),has_table_privilege('sis_grade_runtime','grade_audit','DELETE')").query((r,n)->List.of(r.getBoolean(1),r.getBoolean(2),r.getBoolean(3),r.getBoolean(4))).single());
        for(var client:List.of(runtime,bootstrap()))for(String sql:List.of("update grade_audit set reason='tamper' where false","delete from grade_audit where false","truncate grade_audit"))assertThrows(org.springframework.dao.DataAccessException.class,()->client.sql(sql).update());assertEquals(1,audits());
    }
    @Test void auditValueChecksRejectExcessScale() throws Exception {
        create();long id=get().get("id").longValue();for(String column:List.of("old_draft_value","new_draft_value","old_published_value","new_published_value"))assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->jdbc().sql("insert into grade_audit(grade_id,actor_account_id,action,new_status,occurred_at,"+column+") values (:g,:a,'UPDATE','DRAFT',now(),1.001)").param("g",id).param("a",actorAccount).update());
    }
    List<Integer> race(String first,String second) throws Exception {
        try(var block=db.bean(DataSource.class).getConnection();var statement=block.createStatement();var pool=Executors.newFixedThreadPool(2)) {
            block.setAutoCommit(false);statement.executeQuery("select id from enrollment where id="+registration+" for update").close();
            var start=new CountDownLatch(1);var ready=new CountDownLatch(2);
            var a=pool.submit(()->{ready.countDown();start.await();return put(first).statusCode();});var b=pool.submit(()->{ready.countDown();start.await();return put(second).statusCode();});
            assertTrue(ready.await(5,TimeUnit.SECONDS));start.countDown();
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
            while(jdbc().sql("select count(*) from pg_stat_activity where datname=current_database() and wait_event_type='Lock' and query like '%enrollment%' and pid<>pg_backend_pid()").query(Long.class).single()<2) {
                if(System.nanoTime()>deadline)fail("Both real HTTP transactions must reach the Registration lock; completed="+a.isDone()+","+b.isDone()+" codes="+(a.isDone()?a.get():"pending")+","+(b.isDone()?b.get():"pending")+" activity="+jdbc().sql("select state||':'||coalesce(wait_event,'')||':'||query from pg_stat_activity where datname=current_database() and pid<>pg_backend_pid()").query(String.class).list());
                Thread.onSpinWait();
            }
            block.commit();return List.of(a.get(20,TimeUnit.SECONDS),b.get(20,TimeUnit.SECONDS));
        }
    }
    @Test void concurrentFirstCreatesSerializeToOne201AndOne409() throws Exception {
        var codes=new ArrayList<>(race("{\"value\":70}","{\"value\":80}"));Collections.sort(codes);assertEquals(List.of(201,409),codes);assertEquals(1,audits());assertEquals(0,get().get("version").intValue());
        // Both observe absence. Queue a version-supplied request behind the real
        // creator: the winning version0 must not turn this initial request into an update.
        registration=register(other,offering);
        try(var block=db.bean(DataSource.class).getConnection();var sql=block.createStatement();var pool=Executors.newFixedThreadPool(2)) {
            block.setAutoCommit(false);sql.executeQuery("select id from enrollment where id="+registration+" for update").close();
            var first=pool.submit(()->put("{\"value\":70}"));awaitLockCount(1);
            var versioned=pool.submit(()->put("{\"value\":90,\"version\":0}"));awaitLockCount(2);
            block.commit();json(first.get(20,TimeUnit.SECONDS),201);
            assertEquals("CONFLICT",json(versioned.get(20,TimeUnit.SECONDS),409).get("code").stringValue());
        }
        assertEquals(1,audits());assertEquals(0,get().get("version").intValue());assertEquals(70,get().get("draftValue").intValue());
    }
    @Test void concurrentStaleWritersCannotSilentlyOverwrite() throws Exception {create();var codes=new ArrayList<>(race("{\"value\":80,\"version\":0}","{\"value\":90,\"version\":0}"));Collections.sort(codes);assertEquals(List.of(200,409),codes);assertEquals(2,audits());assertEquals(1,get().get("version").intValue());}
    @Test void aliasesRemainUnimplementedAndSecurityHeadersAreNoStore() throws Exception {
        for(String method:List.of("POST","PATCH"))json(request(method,path(),"{\"value\":70}",instructor),403);
        json(request("POST",path()+"/publish","{\"version\":0}",instructor),403);var response=put("{\"value\":70}");json(response,201);assertEquals("no-store",response.headers().firstValue("Cache-Control").orElseThrow());
    }
    void deactivate() {
        assertEquals(1,jdbc().sql("update course_offering set status='INACTIVE' where id=:id").param("id",offering).update());
    }
    List<String> stored() {
        return List.of(
            jdbc().sql("select coalesce(jsonb_agg(to_jsonb(g) order by g.id),'[]'::jsonb)::text from grade g where registration_id=:r").param("r",registration).query(String.class).single(),
            jdbc().sql("select coalesce(jsonb_agg(to_jsonb(a) order by a.id),'[]'::jsonb)::text from grade_audit a join grade g on g.id=a.grade_id where g.registration_id=:r").param("r",registration).query(String.class).single());
    }
    void unchangedDenial(List<String> before,HttpResponse<String> response) {
        assertAll("INACTIVE mutation must return403 and preserve all Grade/version/audit fields",
            ()->assertEquals(403,response.statusCode(),response.body()),
            ()->assertEquals("FORBIDDEN",JSON.readTree(response.body()).get("code").stringValue()),
            ()->assertEquals(before,stored()));
    }
    @Test void inactiveOfferingCreateMustReturn403WithoutWrites() throws Exception {
        var before=stored();deactivate();unchangedDenial(before,put("{\"value\":70}"));
    }
    @Test void inactiveOfferingUpdateMustReturn403WithoutWrites() throws Exception {
        create();var before=stored();deactivate();unchangedDenial(before,put("{\"value\":80,\"version\":0}"));
    }
    @Test void inactiveOfferingPublishMustReturn403WithoutWrites() throws Exception {
        create();var before=stored();deactivate();unchangedDenial(before,publish(0));
    }
    @Test void inactiveOfferingRepublishMustReturn403WithoutWrites() throws Exception {
        create();json(publish(0),200);json(put("{\"value\":80,\"version\":1,\"reason\":\"Synthetic PO correction\"}"),200);
        var before=stored();deactivate();unchangedDenial(before,publish(2));
    }
    @Test void inactiveOfferingKeepsPublishedSnapshotAndAllGradeAuditHistory() throws Exception {
        create();json(publish(0),200);json(put("{\"value\":80,\"version\":1,\"reason\":\"Synthetic PO correction\"}"),200);
        var before=stored();var visible=own(student);assertEquals(70,visible.get(0).get("value").intValue());
        deactivate();assertEquals(visible,own(student));assertEquals(0,own(otherStudent).size());assertEquals(before,stored());assertEquals(3,audits());
    }
    int waitingOn(int blocker,String query) {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
        while(true) {
            var pid=jdbc().sql("select pid from pg_stat_activity where datname=current_database() and :blocker=any(pg_blocking_pids(pid)) and query like :query")
                .param("blocker",blocker).param("query",query).query(Integer.class).optional();
            if(pid.isPresent())return pid.get();
            if(System.nanoTime()>deadline)throw new AssertionError("Expected real PostgreSQL lock wait: "+query);
            Thread.onSpinWait();
        }
    }
    @Test void committedDeactivationWhileGradeWaitsIsRecheckedBeforeMutation() throws Exception {
        create();json(publish(0),200);var before=stored();
        try(var pool=Executors.newVirtualThreadPerTaskExecutor();var block=db.bean(DataSource.class).getConnection();var statement=block.createStatement()) {
            block.setAutoCommit(false);
            try {
                var result=statement.executeQuery("select pg_backend_pid()");assertTrue(result.next());int pid=result.getInt(1);result.close();
                statement.executeUpdate("update course_offering set status='INACTIVE' where id="+offering);
                var write=pool.submit(()->put("{\"value\":80,\"version\":1,\"reason\":\"Synthetic concurrent correction\"}"));
                waitingOn(pid,"select status from public.course_offering%");
                block.commit();unchangedDenial(before,write.get(15,TimeUnit.SECONDS));assertEquals(70,own(student).get(0).get("value").intValue());
            } finally {block.rollback();}
        }
    }
    @Test void gradeOfferingLockSerializesConcurrentDeactivationUntilMutationCommits() throws Exception {
        create();
        try(var pool=Executors.newVirtualThreadPerTaskExecutor();var block=db.bean(DataSource.class).getConnection();var statement=block.createStatement()) {
            block.setAutoCommit(false);
            try {
                var result=statement.executeQuery("select pg_backend_pid()");assertTrue(result.next());int pid=result.getInt(1);result.close();
                statement.executeQuery("select id from enrollment where id="+registration+" for update").close();
                var write=pool.submit(()->put("{\"value\":80,\"version\":0}"));
                int gradePid=waitingOn(pid,"select course_offering_id from public.enrollment%");
                var deactivate=pool.submit(()->jdbc().sql("update course_offering set status='INACTIVE' where id=:id").param("id",offering).update());
                waitingOn(gradePid,"update course_offering set status=%");
                block.commit();json(write.get(15,TimeUnit.SECONDS),200);assertEquals(1,deactivate.get(15,TimeUnit.SECONDS));
                assertEquals(2,audits());var before=stored();unchangedDenial(before,publish(1));assertEquals(80,get().get("draftValue").intValue());
            } finally {block.rollback();}
        }
    }
}

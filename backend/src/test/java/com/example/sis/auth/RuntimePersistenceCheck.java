package com.example.sis.auth;
import static org.junit.jupiter.api.Assertions.*;
import static com.example.sis.persistence.application.PostgresApplicationFixture.*;
import com.example.sis.SisFoundationApplication;
import com.example.sis.persistence.application.PostgresApplicationFixture;
import com.example.sis.course.domain.CourseStatus;
import com.example.sis.course.persistence.CoursePersistenceService;
import com.example.sis.enrollment.domain.*;
import com.example.sis.enrollment.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.net.URI;
import java.net.http.*;
import java.util.List;
import org.junit.jupiter.api.*;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.*;
/** Real PostgreSQL + HTTP. Production bootstrap/provisioning only; unique rows per case, no cleanup SQL. */
class RuntimePersistenceCheck {
 static PostgresApplicationFixture db;static ConfigurableApplicationContext web;static HttpClient http;
 static String base,admin;static OperatorProvisioningService operator;static AccountAuthenticationService auth;
 static final ObjectMapper JSON=new ObjectMapper();static final String PASSWORD=java.util.UUID.randomUUID().toString();
 @BeforeAll static void start() throws Exception {
  db=PostgresApplicationFixture.open("SIS_RUNTIME_PERSISTENCE_URL","sis_runtime_");
  new InitialAdminBootstrap(db.jdbc(),new AccountSessionStore(db.jdbc()),new PasswordHashing(),db.bean(PlatformTransactionManager.class)).create("runtime-admin",PASSWORD);
  web=com.example.sis.persistence.PostgresTestAccounts.application(SisFoundationApplication.class).run("--spring.profiles.active=postgres","--sis.auth.enabled=true","--spring.datasource.url="+System.getenv("SIS_RUNTIME_PERSISTENCE_URL"),"--server.port=0");
  base="http://127.0.0.1:"+((WebServerApplicationContext)web).getWebServer().getPort();http=HttpClient.newHttpClient();
  auth=web.getBean(AccountAuthenticationService.class);operator=web.getBean(OperatorProvisioningService.class);admin=auth.login("runtime-admin",PASSWORD);
 }
 @AfterAll static void close(){if(http!=null)http.close();if(web!=null)web.close();if(db!=null)db.close();}
 static UsernamePasswordAuthenticationToken actor(String jwt){return new UsernamePasswordAuthenticationToken(auth.authenticate(jwt),null,List.of());}
 static OperatorProvisioningService.StudentAccount student(String name){return operator.student(actor(admin),"S-"+token(),"Demo","Student",name+"@example.test",name,PASSWORD);}
 static HttpResponse<String> get(String path,String jwt) throws Exception {
  var request=HttpRequest.newBuilder(URI.create(base+"/api/v1/"+path));if(jwt!=null)request.header("Authorization","Bearer "+jwt);
  return http.send(request.GET().build(),HttpResponse.BodyHandlers.ofString());
 }
 @Test void studentAndAccountAreCommittedTogetherWithApprovedCanonicalization() {
  String name="student-"+token();var created=operator.student(actor(admin),"  N-"+token()+"  "," Demo "," Student ","  "+name.toUpperCase(java.util.Locale.ROOT)+"@EXAMPLE.TEST  ",name,PASSWORD);
  var principal=auth.authenticate(auth.login(name,PASSWORD));assertEquals(created.studentId(),principal.studentId());
  assertEquals(name+"@example.test",db.jdbc().sql("select email_normalized from public.student where id=:id").param("id",created.studentId()).query(String.class).single());
  assertEquals(created.studentId(),db.jdbc().sql("select student_id from public.account where id=:id").param("id",created.accountId()).query(Long.class).single());
 }
 @Test void duplicateAccountRollsBackNewStudent() {
  String name="duplicate-"+token();student(name);String number="ROLLBACK-"+token();
  assertThrows(RuntimeException.class,()->operator.student(actor(admin),number,"Demo","Student","new-"+token()+"@example.test",name,PASSWORD));
  assertEquals(0L,db.jdbc().sql("select count(*) from public.student where student_number=:n").param("n",number).query(Long.class).single());
 }
 @Test void onlyLiveAdminCanProvisionReferences() {
  var caller=actor(admin);assertNotNull(operator.department(caller,"Synthetic "+token()));assertNotNull(operator.term(caller));assertNotNull(operator.instructor(caller));
  String name="denied-"+token();student(name);var denied=actor(auth.login(name,PASSWORD));
  long before=db.jdbc().sql("select count(*) from public.academic_term").query(Long.class).single();
  assertThrows(AccessDeniedException.class,()->operator.term(denied));assertThrows(AccessDeniedException.class,()->operator.instructor(denied));
  assertEquals(before,db.jdbc().sql("select count(*) from public.academic_term").query(Long.class).single());
 }
 @Test void protectedLookupsExposeOnlyMinimalFields() throws Exception {
  var caller=actor(admin);operator.department(caller,"Lookup "+token());operator.term(caller);operator.instructor(caller);
  String name="lookup-"+token();student(name);String jwt=auth.login(name,PASSWORD);
  for(String path:List.of("departments","academic-terms","instructors")) {
   var response=get(path,admin);assertEquals(200,response.statusCode());var rows=JSON.readTree(response.body());assertTrue(rows.isArray());assertFalse(rows.isEmpty());
   for(var row:rows)assertEquals(path.equals("departments")?java.util.Set.of("id","name"):java.util.Set.of("id"),java.util.Set.copyOf(row.propertyNames()));
   assertEquals(403,get(path,jwt).statusCode());assertEquals(401,get(path,null).statusCode());
  }
 }
 static Long offering(CourseOfferingStatus status,int capacity,Instant start,Instant end) {
  var caller=actor(admin);Long dept=operator.department(caller,"Discovery "+token());
  Long course=web.getBean(CoursePersistenceService.class).create("DISC-"+token(),"Synthetic",BigDecimal.ONE,BigDecimal.TEN,dept,CourseStatus.ACTIVE).getId();
  return web.getBean(CourseOfferingPersistenceService.class).create(course,operator.term(caller),operator.instructor(caller),new CourseOfferingConfiguration(capacity,start,end),status).getId();
 }
 @Test void studentDiscoveryUsesEligibilityWhileAdminRetainsHistory() throws Exception {
  Instant now=Instant.now();Long open=offering(CourseOfferingStatus.ACTIVE,1,now.minusSeconds(60),now.plusSeconds(600));
  Long inactive=offering(CourseOfferingStatus.INACTIVE,1,now.minusSeconds(60),now.plusSeconds(600));
  Long future=offering(CourseOfferingStatus.ACTIVE,1,now.plusSeconds(60),now.plusSeconds(600));
  String name="discovery-"+token();var owner=student(name);String jwt=auth.login(name,PASSWORD);
  var visible=JSON.readTree(get("course-offerings",jwt).body());assertTrue(has(visible,open));assertFalse(has(visible,inactive));assertFalse(has(visible,future));
  var port=web.getBean(com.example.sis.enrollment.application.AtomicEnrollmentPort.class);
  // Use the existing authenticated HTTP enrollment path: no direct enrollment fixture writes.
  var request=HttpRequest.newBuilder(URI.create(base+"/api/v1/enrollments")).header("Authorization","Bearer "+jwt).header("Content-Type","application/json")
   .POST(HttpRequest.BodyPublishers.ofString("{\"courseOfferingId\":"+open+"}")).build();
  assertEquals(201,http.send(request,HttpResponse.BodyHandlers.ofString()).statusCode());
  assertFalse(has(JSON.readTree(get("course-offerings",jwt).body()),open));
  String other="full-"+token();student(other);assertFalse(has(JSON.readTree(get("course-offerings",auth.login(other,PASSWORD)).body()),open));
  var history=JSON.readTree(get("course-offerings",admin).body());assertTrue(has(history,inactive));assertTrue(has(history,open));
  assertEquals(1L,db.jdbc().sql("select count(*) from public.enrollment where student_id=:s and course_offering_id=:o").param("s",owner.studentId()).param("o",open).query(Long.class).single());
 }
 static boolean has(JsonNode rows,Long id){for(var row:rows)if(row.get("id").longValue()==id)return true;return false;}
 @Test void revokedSessionAndUnboundInstructorCannotDiscover() throws Exception {
  String ephemeral=auth.login("runtime-admin",PASSWORD);auth.logout(ephemeral);assertEquals(401,get("course-offerings",ephemeral).statusCode());
  // Existing guarded provisioning rejects instructor assignment without a valid binding.
  assertThrows(IllegalArgumentException.class,()->web.getBean(AccountProvisioningService.class).provision(actor(admin),"unbound-"+token(),PASSWORD,null,AccountRole.INSTRUCTOR,null));
 }
 @Test void linkedInstructorCannotReadAdminReferencesOrUndeclaredDiscovery() throws Exception {
  Long instructor=operator.instructor(actor(admin));String name="instructor-"+token();
  web.getBean(AccountProvisioningService.class).provision(actor(admin),name,PASSWORD,null,AccountRole.INSTRUCTOR,instructor);
  String jwt=auth.login(name,PASSWORD);
  assertEquals(403,get("instructors",jwt).statusCode());
  assertEquals(403,get("academic-terms",jwt).statusCode());
  assertEquals(403,get("course-offerings",jwt).statusCode());
  assertEquals(401,get("instructors",null).statusCode());
  var rows=JSON.readTree(get("instructors",admin).body());
  for(var row:rows)assertEquals(java.util.Set.of("id"),java.util.Set.copyOf(row.propertyNames()));
 }
 @Test void unauthorizedStudentProvisioningCannotMutateEitherTable() {
  String name="unauthorized-"+token();student(name);var denied=actor(auth.login(name,PASSWORD));String number="DENIED-"+token();
  assertThrows(AccessDeniedException.class,()->operator.student(denied,number,"Demo","Student","denied-"+token()+"@example.test","denied-"+token(),PASSWORD));
  assertEquals(0L,db.jdbc().sql("select count(*) from public.student where student_number=:n").param("n",number).query(Long.class).single());
  assertThrows(AccessDeniedException.class,()->operator.department(denied,"Denied"));
 }
}

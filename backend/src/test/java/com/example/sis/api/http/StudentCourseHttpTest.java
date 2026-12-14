package com.example.sis.api.http;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.sis.api.contract.*;
import com.example.sis.auth.*;
import com.example.sis.auth.http.*;
import com.example.sis.student.persistence.*;
import com.example.sis.student.domain.StudentStatus;
import com.example.sis.course.persistence.*;
import com.example.sis.course.domain.CourseStatus;
import com.example.sis.department.persistence.*;
import java.net.URI;
import java.net.http.*;
import java.math.BigDecimal;
import java.time.*;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.*;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.*;
/** Real socket HTTP, security, DTOs, domain rules, existing persistence services and live-role guard.
 * Repositories/store/transaction manager are TEST DOUBLES. No PostgreSQL or conflict rollback claim.
 */
class StudentCourseHttpTest {
    static final Instant START=Instant.parse("2026-12-11T00:00:00Z");
    static final AtomicReference<Instant> NOW=new AtomicReference<>(START);
    static final Clock CLOCK=new Clock(){public ZoneId getZone(){return ZoneOffset.UTC;}
        public Clock withZone(ZoneId zone){return Clock.fixed(NOW.get(),zone);}public Instant instant(){return NOW.get();}};
    static final AccessTokens TOKENS=new AccessTokens(key(),CLOCK);
    static final AccountSessionStore STORE=mock(AccountSessionStore.class,withSettings().mockMaker(org.mockito.MockMakers.INLINE));
    static final PlatformTransactionManager MANAGER=mock(PlatformTransactionManager.class);
    static final StudentRepository STUDENTS=mock(StudentRepository.class);static final CourseRepository COURSES=mock(CourseRepository.class);
    static final DepartmentRepository DEPARTMENTS=mock(DepartmentRepository.class);
    static final Map<Long,Student> studentRows=new ConcurrentHashMap<>();static final Map<Long,Course> courseRows=new ConcurrentHashMap<>();
    static final Set<Long> revoked=ConcurrentHashMap.newKeySet();static final Map<Long,AccountRole> roles=new ConcurrentHashMap<>();
    static final AtomicBoolean revokeAtGuard=new AtomicBoolean(),demoteAtGuard=new AtomicBoolean();
    static final AtomicLong ids=new AtomicLong(20);static final ObjectMapper JSON=new ObjectMapper();
    static ConfigurableApplicationContext context;static HttpClient client;static String base;
    static String key(){byte[] b=new byte[32];new java.security.SecureRandom().nextBytes(b);return Base64.getEncoder().encodeToString(b);}
    static <T> T id(T entity,Long id){ReflectionTestUtils.setField(entity,"id",id);return entity;}
    @Configuration(proxyBeanMethods=false) @EnableAutoConfiguration
    @Import({AuthenticationSecurity.class,StudentHttpController.class,CourseHttpController.class,StudentCourseHttpErrors.class,
        com.example.sis.health.HealthController.class,com.example.sis.health.HealthService.class})
    static class WebApplication {
        @Bean java.lang.management.RuntimeMXBean runtime(){return java.lang.management.ManagementFactory.getRuntimeMXBean();}
        @Bean AccountAuthenticationService authentication(){return new AccountAuthenticationService(STORE,new PasswordHashing(),TOKENS,CLOCK,MANAGER);}
        @Bean StudentCourseHttpService operations(){
            return new StudentCourseHttpService(new StudentPersistenceService(STUDENTS),new CoursePersistenceService(COURSES,DEPARTMENTS),
                    new AccountAuthorizationService(STORE,CLOCK,MANAGER),MANAGER);
        }
    }
    @BeforeAll static void start(){
        context=new SpringApplicationBuilder(WebApplication.class).run("--spring.profiles.active=default","--server.port=0","--sis.auth.enabled=true");
        base="http://127.0.0.1:"+((WebServerApplicationContext)context).getWebServer().getPort();client=HttpClient.newHttpClient();
    }
    @AfterAll static void close(){if(client!=null)client.close();if(context!=null)context.close();}
    static AccountPrincipal principal(Long account){
        return new AccountPrincipal(account,account*100,account==2L?1L:null,roles.get(account),account==3L?7L:null);
    }
    @BeforeEach void setup(){
        reset(STORE,MANAGER,STUDENTS,COURSES,DEPARTMENTS);NOW.set(START);roles.clear();
        roles.put(1L,AccountRole.ADMIN);roles.put(2L,AccountRole.STUDENT);roles.put(3L,AccountRole.INSTRUCTOR);
        revoked.clear();revokeAtGuard.set(false);demoteAtGuard.set(false);studentRows.clear();courseRows.clear();
        studentRows.put(1L,id(Student.create("S-1","Ada","One","ada@example.test",StudentStatus.INACTIVE),1L));
        studentRows.put(2L,id(Student.create("S-2","Other","Two","other@example.test",StudentStatus.ACTIVE),2L));
        var department=id(Department.create("Synthetic"),7L);
        courseRows.put(3L,id(Course.create("CS-100","Existing",new BigDecimal("3.125"),new BigDecimal("6.0001"),department,CourseStatus.ACTIVE),3L));
        when(MANAGER.getTransaction(any())).thenAnswer(i->new SimpleTransactionStatus());
        when(STORE.live(any(),any())).thenAnswer(i->{AccessTokens.Claims claims=i.getArgument(0);
            return revoked.contains(claims.sid())||!roles.containsKey(claims.account())?Optional.empty():Optional.of(principal(claims.account()));});
        when(STORE.current(any(),any())).thenAnswer(i->{AccountPrincipal p=i.getArgument(0);
            if(revokeAtGuard.get()||revoked.contains(p.sessionId()))return Optional.empty();
            if(demoteAtGuard.get())roles.put(p.accountId(),AccountRole.STUDENT);
            return Optional.of(principal(p.accountId()));});
        when(STUDENTS.findById(anyLong())).thenAnswer(i->Optional.ofNullable(studentRows.get(i.getArgument(0))));
        when(STUDENTS.findAll()).thenAnswer(i->new ArrayList<>(studentRows.values()));
        when(STUDENTS.saveAndFlush(any())).thenAnswer(i->{Student row=i.getArgument(0);
            if(studentRows.values().stream().anyMatch(old->!Objects.equals(old.getId(),row.getId()) &&
                (old.getStudentNumber().equals(row.getStudentNumber())||old.getEmailNormalized().equals(row.getEmailNormalized()))))throw duplicate();
            if(row.getId()==null)id(row,ids.incrementAndGet());studentRows.put(row.getId(),row);return row;});
        when(COURSES.findById(anyLong())).thenAnswer(i->Optional.ofNullable(courseRows.get(i.getArgument(0))));
        when(COURSES.findAll()).thenAnswer(i->new ArrayList<>(courseRows.values()));
        when(COURSES.saveAndFlush(any())).thenAnswer(i->{Course row=i.getArgument(0);
            if(courseRows.values().stream().anyMatch(old->!Objects.equals(old.getId(),row.getId())&&old.getCourseCodeNormalized().equals(row.getCourseCodeNormalized())))throw duplicate();
            if(row.getId()==null)id(row,ids.incrementAndGet());courseRows.put(row.getId(),row);return row;});
        when(DEPARTMENTS.findById(7L)).thenReturn(Optional.of(department));
    }
    static DataIntegrityViolationException duplicate(){return new DataIntegrityViolationException("private SQL",new SQLException("constraint details password=private","23505"));}
    static String token(long account){return TOKENS.issue(account,account*100,START);}
    static HttpResponse<String> request(String method,String path,String body,String token) throws Exception {
        var b=HttpRequest.newBuilder(URI.create(base+path));
        if(token!=null)b.header("Authorization","Bearer "+token);
        if(body!=null)b.header("Content-Type","application/json");
        return client.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    static String student(String number,String email){return "{\"studentNumber\":\""+number+"\",\"firstName\":\"New\",\"lastName\":\"Student\",\"email\":\""+email+"\",\"status\":\"ACTIVE\"}";}
    static String course(String code,long dept){return "{\"courseCode\":\""+code+"\",\"courseName\":\"New course\",\"localCredit\":3.125,\"ectsCredit\":6.0001,\"departmentId\":"+dept+",\"status\":\"ACTIVE\"}";}
    @Test void adminStudentCreateReadListAndPartialUpdateUseDtosAndLocation() throws Exception {
        var created=request("POST","/api/v1/students",student(" S-3 ","NEW@example.test"),token(1));
        assertEquals(201,created.statusCode());var body=JSON.readTree(created.body());long id=body.get("id").longValue();
        assertEquals("/api/v1/students/"+id,created.headers().firstValue("Location").orElseThrow());
        assertEquals(Set.of("id","studentNumber","firstName","lastName","email","status"),Set.copyOf(body.propertyNames()));
        assertEquals("S-3",body.get("studentNumber").stringValue());assertFalse(created.body().contains("emailNormalized"));
        assertEquals(200,request("GET","/api/v1/students/"+id,null,token(1)).statusCode());
        assertEquals(3,JSON.readTree(request("GET","/api/v1/students",null,token(1)).body()).size());
        var changed=request("PATCH","/api/v1/students/"+id,"{\"firstName\":\"Changed\"}",token(1));
        assertEquals(200,changed.statusCode());assertEquals("Changed",JSON.readTree(changed.body()).get("firstName").stringValue());
        assertEquals("Student",JSON.readTree(changed.body()).get("lastName").stringValue());
        var ordered=inOrder(MANAGER,STORE,STUDENTS);
        ordered.verify(MANAGER).getTransaction(argThat(d->d.getPropagationBehavior()==TransactionDefinition.PROPAGATION_REQUIRES_NEW));
        ordered.verify(STORE).current(any(),any());ordered.verify(STUDENTS).saveAndFlush(any());
    }
    @Test void adminCourseCrudPreservesIndependentBigDecimalsAndDepartmentIdOnly() throws Exception {
        var created=request("POST","/api/v1/courses",course(" CS-200 ",7),token(1));assertEquals(201,created.statusCode());
        var body=JSON.readTree(created.body());long id=body.get("id").longValue();
        assertEquals("/api/v1/courses/"+id,created.headers().firstValue("Location").orElseThrow());
        assertEquals(Set.of("id","courseCode","courseName","localCredit","ectsCredit","departmentId","status"),Set.copyOf(body.propertyNames()));
        assertEquals(7,body.get("departmentId").longValue());assertFalse(created.body().contains("courseCodeNormalized"));
        assertEquals(200,request("GET","/api/v1/courses/"+id,null,token(1)).statusCode());
        assertEquals(2,JSON.readTree(request("GET","/api/v1/courses",null,token(1)).body()).size());
        var changed=request("PATCH","/api/v1/courses/"+id,"{\"localCredit\":4.00000000001}",token(1));assertEquals(200,changed.statusCode());
        assertEquals(0,new BigDecimal("4.00000000001").compareTo(JSON.readTree(changed.body()).get("localCredit").decimalValue()));
        assertEquals(0,new BigDecimal("6.0001").compareTo(JSON.readTree(changed.body()).get("ectsCredit").decimalValue()));
    }
    @Test void studentReadsOnlyOwnInactiveRecordAndCannotListOrReadCourses() throws Exception {
        assertEquals(200,request("GET","/api/v1/students/1",null,token(2)).statusCode());
        assertEquals("INACTIVE",JSON.readTree(request("GET","/api/v1/students/1",null,token(2)).body()).get("status").stringValue());
        for(String path:new String[]{"/api/v1/students/2","/api/v1/students","/api/v1/courses","/api/v1/courses/3"})
            assertEquals(403,request("GET",path,null,token(2)).statusCode());
    }
    @ParameterizedTest @ValueSource(longs={2,3})
    void nonAdminWritesAreDeniedBeforeParsingOrRepositoryMutation(long account) throws Exception {
        for(String path:new String[]{"/api/v1/students","/api/v1/courses"})
            assertEquals(403,request("POST",path,"{}",token(account)).statusCode());
        assertEquals(403,request("PATCH","/api/v1/students/1","{}",token(account)).statusCode());
        assertEquals(403,request("PATCH","/api/v1/courses/3","{}",token(account)).statusCode());
        verify(STUDENTS,never()).saveAndFlush(any());verify(COURSES,never()).saveAndFlush(any());
    }
    @ParameterizedTest @ValueSource(strings={"{\"firstName\":null}","{\"firstName\":\" \"}","{\"role\":\"ADMIN\"}","{\"studentNumber\":\"S-9\"}","{\"id\":2}","{\"firstName\":\"changed\",\"email\":\"invalid\"}"})
    void invalidStudentPatchCannotPartiallyMutateTheEntity(String json) throws Exception {
        var before=studentRows.get(1L).getFirstName();assertEquals(400,request("PATCH","/api/v1/students/1",json,token(1)).statusCode());
        assertEquals(before,studentRows.get(1L).getFirstName());verify(STUDENTS,never()).saveAndFlush(any());
    }
    @ParameterizedTest @ValueSource(strings={"{\"courseCode\":\"OTHER\"}","{\"id\":9}","{\"localCredit\":0}","{\"ectsCredit\":-1}","{\"courseName\":null}","{\"courseName\":\"Changed\",\"departmentId\":999}"})
    void invalidCoursePatchCannotPartiallyMutateTheEntity(String json) throws Exception {
        assertEquals(400,request("PATCH","/api/v1/courses/3",json,token(1)).statusCode());
        assertEquals("Existing",courseRows.get(3L).getCourseName());verify(COURSES,never()).saveAndFlush(any());
    }
    @Test void duplicateStudentNumberEmailAndCourseCodeHaveSanitized409() throws Exception {
        for(var response:List.of(request("POST","/api/v1/students",student("S-1","unique@example.test"),token(1)),
                request("POST","/api/v1/students",student("S-9","ADA@example.test"),token(1)),
                request("POST","/api/v1/courses",course("cs-100",7),token(1)))) {
            assertEquals(409,response.statusCode());assertFalse(response.body().contains("private"));
            assertEquals(Set.of("code","message","details","requestId"),Set.copyOf(JSON.readTree(response.body()).propertyNames()));
        }
    }
    @Test void invalidDepartmentAndUnknownResourceHave400And404() throws Exception {
        assertEquals(400,request("POST","/api/v1/courses",course("CS-300",999),token(1)).statusCode());
        assertEquals(404,request("GET","/api/v1/students/999",null,token(1)).statusCode());
        assertEquals(404,request("PATCH","/api/v1/courses/999","{}",token(1)).statusCode());
        assertEquals(400,request("GET","/api/v1/students/not-a-long",null,token(1)).statusCode());
    }
    @ParameterizedTest @ValueSource(strings={"missing","forged","revoked","expired"})
    void invalidBearerNeverReachesCrud(String kind) throws Exception {
        String bearer=token(1);
        switch(kind){case "missing"->bearer=null;case "forged"->bearer=new AccessTokens(key(),CLOCK).issue(1L,100L,START);
            case "revoked"->revoked.add(100L);case "expired"->NOW.set(START.plusSeconds(900));}
        assertEquals(401,request("POST","/api/v1/students",student("S-3","third@example.test"),bearer).statusCode());
        verifyNoInteractions(STUDENTS);
    }
    @Test void roleChangedOrSessionRevokedAfterFilterIsRecheckedInsideMutationTransaction() throws Exception {
        demoteAtGuard.set(true);assertEquals(403,request("POST","/api/v1/students",student("S-3","third@example.test"),token(1)).statusCode());
        roles.put(1L,AccountRole.ADMIN);demoteAtGuard.set(false);revokeAtGuard.set(true);
        assertEquals(401,request("POST","/api/v1/courses",course("CS-300",7),token(1)).statusCode());
        verify(STUDENTS,never()).saveAndFlush(any());verify(COURSES,never()).saveAndFlush(any());
    }
    @Test void commitFailureNeverReturnsCreatedResource() throws Exception {
        var current=new AtomicInteger();var facade=new AtomicReference<TransactionStatus>();
        when(MANAGER.getTransaction(any())).thenAnswer(i->{var status=new SimpleTransactionStatus();TransactionDefinition definition=i.getArgument(0);
            if(definition.getPropagationBehavior()==TransactionDefinition.PROPAGATION_REQUIRES_NEW && current.incrementAndGet()==2)facade.set(status);return status;});
        doAnswer(i->{if(i.getArgument(0)==facade.get())throw new IllegalStateException("private commit failure");return null;}).when(MANAGER).commit(any());
        var response=request("POST","/api/v1/students",student("S-3","third@example.test"),token(1));
        assertEquals(500,response.statusCode());assertFalse(response.body().contains("private"));
        // Test double does not emulate PostgreSQL rollback; that is checked by the real DB suite.
    }
}

package com.example.sis.api.http;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.sis.auth.*;
import com.example.sis.course.persistence.*;
import com.example.sis.course.domain.CourseStatus;
import com.example.sis.department.persistence.Department;
import com.example.sis.enrollment.persistence.*;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.BeanUtils;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.*;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.*;
/** Actual socket HTTP/security/domain/Offering persistence service. Repositories/JDBC/manager are unit doubles.
 * No PostgreSQL or transactional rollback evidence is inferred from this fixture.
 */
class CourseOfferingHttpTest {
    static final Instant START=Instant.parse("2026-12-11T00:00:00Z");
    static final AtomicReference<Instant> NOW=new AtomicReference<>(START);
    static final Clock CLOCK=new Clock(){public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId zone){return Clock.fixed(NOW.get(),zone);}public Instant instant(){return NOW.get();}};
    static final AccessTokens TOKENS=new AccessTokens(key(),CLOCK);
    static final AccountSessionStore ACCOUNTS=mock(AccountSessionStore.class,withSettings().mockMaker(org.mockito.MockMakers.INLINE));
    static final PlatformTransactionManager MANAGER=mock(PlatformTransactionManager.class);
    static final CourseRepository COURSES=mock(CourseRepository.class);
    static final AcademicTermRepository TERMS=mock(AcademicTermRepository.class);static final InstructorRepository INSTRUCTORS=mock(InstructorRepository.class);
    static final CourseOfferingRepository OFFERINGS=mock(CourseOfferingRepository.class);
    static final JdbcClient JDBC=mock(JdbcClient.class,RETURNS_DEEP_STUBS);
    static final Map<Long,CourseOffering> rows=new ConcurrentHashMap<>();
    static final Map<Long,AccountRole> roles=new ConcurrentHashMap<>();static final Set<Long> revoked=ConcurrentHashMap.newKeySet();
    static final AtomicBoolean demoteInGuard=new AtomicBoolean();static final AtomicLong ids=new AtomicLong(20);
    static final List<Integer> propagation=new CopyOnWriteArrayList<>();
    static final ObjectMapper JSON=new ObjectMapper();
    static ConfigurableApplicationContext context;static HttpClient client;static String base;static Course course;
    static String key(){byte[] b=new byte[32];new java.security.SecureRandom().nextBytes(b);return Base64.getEncoder().encodeToString(b);}
    static <T> T id(T entity,Long id){ReflectionTestUtils.setField(entity,"id",id);return entity;}
    @Configuration(proxyBeanMethods=false) @EnableAutoConfiguration
    @Import({AuthenticationSecurity.class,CourseOfferingHttpController.class,StudentCourseHttpErrors.class,
        com.example.sis.health.HealthController.class,com.example.sis.health.HealthService.class})
    static class WebApplication {
        @Bean java.lang.management.RuntimeMXBean runtime(){return java.lang.management.ManagementFactory.getRuntimeMXBean();}
        @Bean AccountAuthenticationService authentication(){return new AccountAuthenticationService(ACCOUNTS,new PasswordHashing(),TOKENS,CLOCK,MANAGER);}
        @Bean CourseOfferingHttpService operations(){
            return new CourseOfferingHttpService(new AccountAuthorizationService(ACCOUNTS,CLOCK,MANAGER),
                new CourseOfferingPersistenceService(COURSES,TERMS,INSTRUCTORS,OFFERINGS,JDBC,MANAGER),MANAGER);
        }
    }
    @BeforeAll static void start(){
        context=new SpringApplicationBuilder(WebApplication.class).run("--spring.profiles.active=default","--server.port=0","--sis.auth.enabled=true");
        base="http://127.0.0.1:"+((WebServerApplicationContext)context).getWebServer().getPort();client=HttpClient.newHttpClient();
    }
    @AfterAll static void close(){if(client!=null)client.close();if(context!=null)context.close();}
    static AccountPrincipal principal(Long account){return new AccountPrincipal(account,account*100,account==2?7L:null,roles.get(account),account==3?3L:null);}
    @BeforeEach void setup() throws Exception {
        reset(ACCOUNTS,MANAGER,COURSES,TERMS,INSTRUCTORS,OFFERINGS,JDBC);
        NOW.set(START);rows.clear();revoked.clear();roles.clear();demoteInGuard.set(false);propagation.clear();
        roles.put(1L,AccountRole.ADMIN);roles.put(2L,AccountRole.STUDENT);roles.put(3L,AccountRole.INSTRUCTOR);
        var dept=id(Department.create("Synthetic"),7L);
        course=id(Course.create("HTTP-TEST","Synthetic",BigDecimal.ONE,BigDecimal.TEN,dept,CourseStatus.ACTIVE),1L);
        var term=id(BeanUtils.instantiateClass(AcademicTerm.class.getDeclaredConstructor()),2L);
        var instructor=id(BeanUtils.instantiateClass(Instructor.class.getDeclaredConstructor()),3L);
        when(COURSES.findById(1L)).thenReturn(Optional.of(course));when(TERMS.findById(2L)).thenReturn(Optional.of(term));
        when(INSTRUCTORS.findById(3L)).thenReturn(Optional.of(instructor));
        when(JDBC.sql("select id from public.course where id=:id for share").param("id",1L).query(Long.class).optional()).thenReturn(Optional.of(1L));
        when(MANAGER.getTransaction(any())).thenAnswer(i->{TransactionDefinition d=i.getArgument(0);propagation.add(d.getPropagationBehavior());return new SimpleTransactionStatus();});
        when(ACCOUNTS.live(any(),any())).thenAnswer(i->{AccessTokens.Claims c=i.getArgument(0);return revoked.contains(c.sid())?Optional.empty():Optional.of(principal(c.account()));});
        when(ACCOUNTS.current(any(),any())).thenAnswer(i->{AccountPrincipal p=i.getArgument(0);
            if(demoteInGuard.get())roles.put(p.accountId(),AccountRole.STUDENT);
            return revoked.contains(p.sessionId())?Optional.empty():Optional.of(principal(p.accountId()));});
        when(OFFERINGS.saveAndFlush(any())).thenAnswer(i->{CourseOffering row=i.getArgument(0);id(row,ids.incrementAndGet());rows.put(row.getId(),row);return row;});
        when(OFFERINGS.findById(anyLong())).thenAnswer(i->Optional.ofNullable(rows.get(i.getArgument(0))));
    }
    static String body(){return "{\"courseId\":1,\"termId\":2,\"instructorId\":3,\"capacity\":2,\"enrollmentStart\":\"2026-12-11T03:00:00+03:00\",\"enrollmentEnd\":\"2026-12-12T00:00:00Z\",\"status\":\"ACTIVE\"}";}
    static String token(long account){return TOKENS.issue(account,account*100,START);}
    static HttpResponse<String> request(String method,String path,String body,String jwt) throws Exception {
        var b=HttpRequest.newBuilder(URI.create(base+path));if(jwt!=null)b.header("Authorization","Bearer "+jwt);
        if(body!=null)b.header("Content-Type","application/json");
        return client.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    @Test void adminCreatesAndReadsDtoWithLocationAndUtcInstantsInOneGuardedTransaction() throws Exception {
        var response=request("POST","/api/v1/course-offerings",body(),token(1));assertEquals(201,response.statusCode());
        var dto=JSON.readTree(response.body());long id=dto.get("id").longValue();
        assertEquals("/api/v1/course-offerings/"+id,response.headers().firstValue("Location").orElseThrow());
        assertEquals(Set.of("id","courseId","termId","instructorId","capacity","enrollmentStart","enrollmentEnd","status"),Set.copyOf(dto.propertyNames()));
        assertEquals(START,Instant.parse(dto.get("enrollmentStart").stringValue()));
        assertFalse(response.body().contains("accountId"));assertFalse(response.body().contains("courseCode"));
        assertEquals(List.of(TransactionDefinition.PROPAGATION_REQUIRES_NEW,TransactionDefinition.PROPAGATION_REQUIRES_NEW,
            TransactionDefinition.PROPAGATION_REQUIRED,TransactionDefinition.PROPAGATION_MANDATORY),propagation);
        var order=inOrder(ACCOUNTS,OFFERINGS);order.verify(ACCOUNTS).current(any(),any());order.verify(OFFERINGS).saveAndFlush(any());
        assertEquals(dto,JSON.readTree(request("GET","/api/v1/course-offerings/"+id,null,token(1)).body()));
    }
    @ParameterizedTest @ValueSource(longs={2,3})
    void nonAdminReadAndCreateDeniedBeforePersistence(long account) throws Exception {
        assertEquals(403,request("POST","/api/v1/course-offerings",body(),token(account)).statusCode());
        assertEquals(403,request("GET","/api/v1/course-offerings/1",null,token(account)).statusCode());
        verifyNoInteractions(COURSES,TERMS,INSTRUCTORS,OFFERINGS);
    }
    @ParameterizedTest @ValueSource(strings={"course","term","instructor"})
    void missingRealReferenceIsValidationFailure(String reference) throws Exception {
        String json=body().replace("\""+reference+"Id\":"+(reference.equals("course")?1:reference.equals("term")?2:3),"\""+reference+"Id\":999");
        assertEquals(400,request("POST","/api/v1/course-offerings",json,token(1)).statusCode());verify(OFFERINGS,never()).saveAndFlush(any());
    }
    @ParameterizedTest @ValueSource(strings={"unknown","duplicate","null","missing","stringId","zeroId","idOverflow","zero","negative","fractional","capacityOverflow","invalidTime","localTime","range","status"})
    void strictJsonRejectsInvalidInputs(String kind) throws Exception {
        String json=switch(kind) {
            case "unknown"->body().replace("\"capacity\":2","\"role\":\"ADMIN\",\"capacity\":2");
            case "duplicate"->body().replace("\"capacity\":2","\"capacity\":2,\"capacity\":3");
            case "null"->body().replace("\"termId\":2","\"termId\":null");
            case "missing"->body().replace("\"termId\":2,","");
            case "stringId"->body().replace("\"courseId\":1","\"courseId\":\"1\"");
            case "zeroId"->body().replace("\"courseId\":1","\"courseId\":0");
            case "idOverflow"->body().replace("\"courseId\":1","\"courseId\":9223372036854775808");
            case "zero"->body().replace("\"capacity\":2","\"capacity\":0");
            case "negative"->body().replace("\"capacity\":2","\"capacity\":-1");
            case "fractional"->body().replace("\"capacity\":2","\"capacity\":1.5");
            case "capacityOverflow"->body().replace("\"capacity\":2","\"capacity\":2147483648");
            case "invalidTime"->body().replace("2026-12-11T03:00:00+03:00","not-a-time");
            case "localTime"->body().replace("2026-12-11T03:00:00+03:00","2026-12-11T03:00:00");
            case "range"->body().replace("2026-12-12T00:00:00Z","2026-12-10T00:00:00Z");
            default->body().replace("\"ACTIVE\"","\"DELETED\"");
        };
        var response=request("POST","/api/v1/course-offerings",json,token(1));assertEquals(400,response.statusCode());
        assertEquals(Set.of("code","message","details","requestId"),Set.copyOf(JSON.readTree(response.body()).propertyNames()));
        verifyNoInteractions(COURSES,TERMS,INSTRUCTORS,OFFERINGS);
    }
    @Test void inactiveCourseCannotCreateButInactiveOfferingCanBeStoredAndRead() throws Exception {
        course.changeStatus(CourseStatus.INACTIVE);
        assertEquals(400,request("POST","/api/v1/course-offerings",body(),token(1)).statusCode());
        course.changeStatus(CourseStatus.ACTIVE);
        var response=request("POST","/api/v1/course-offerings",body().replace("\"ACTIVE\"","\"INACTIVE\""),token(1));assertEquals(201,response.statusCode());
        assertEquals("INACTIVE",JSON.readTree(response.body()).get("status").stringValue());
    }
    @ParameterizedTest @ValueSource(strings={"missing","invalid","forged","expired","revoked"})
    void invalidJwtCannotAccessOfferings(String kind) throws Exception {
        String jwt=token(1);
        switch(kind){case "missing"->jwt=null;case "invalid"->jwt="not-a-jwt";case "forged"->jwt=new AccessTokens(key(),CLOCK).issue(1L,100L,START);
            case "expired"->NOW.set(START.plusSeconds(900));case "revoked"->revoked.add(100L);}
        assertEquals(401,request("POST","/api/v1/course-offerings",body(),jwt).statusCode());verifyNoInteractions(OFFERINGS);
    }
    @Test void adminRoleDemotionAtGuardPreventsCreation() throws Exception {
        demoteInGuard.set(true);assertEquals(403,request("POST","/api/v1/course-offerings",body(),token(1)).statusCode());
        verifyNoInteractions(OFFERINGS);
    }
    @Test void missingOfferingIs404AndHealthRemainsPublic() throws Exception {
        assertEquals(404,request("GET","/api/v1/course-offerings/999",null,token(1)).statusCode());
        assertEquals(200,request("GET","/health",null,null).statusCode());
    }
    @Test void commitFailureNeverProduces201OrSensitiveError() throws Exception {
        var count=new AtomicInteger();var owner=new AtomicReference<TransactionStatus>();
        doAnswer(i->{TransactionDefinition d=i.getArgument(0);var status=new SimpleTransactionStatus();
            if(d.getPropagationBehavior()==TransactionDefinition.PROPAGATION_REQUIRES_NEW && count.incrementAndGet()==2)owner.set(status);return status;}).when(MANAGER).getTransaction(any());
        doAnswer(i->{if(i.getArgument(0)==owner.get())throw new IllegalStateException("private SQL credentials");return null;}).when(MANAGER).commit(any());
        var response=request("POST","/api/v1/course-offerings",body(),token(1));assertEquals(500,response.statusCode());assertFalse(response.body().contains("private"));
        // Test double does not emulate rollback; PostgreSQL HTTP suite verifies retained database state.
    }
    @Test void internalReferenceProvisioningRequiresLiveAdminAndReturnsGeneratedIds() {
        var service=new AcademicReferenceProvisioningService(new AccountAuthorizationService(ACCOUNTS,CLOCK,MANAGER),JDBC,MANAGER);
        when(JDBC.sql("insert into public.academic_term default values returning id").query(Long.class).single()).thenReturn(41L);
        when(JDBC.sql("insert into public.instructor default values returning id").query(Long.class).single()).thenReturn(42L);
        clearInvocations(JDBC); // Discard deep-stub setup calls, not production invocations.
        var admin=new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(principal(1L),null,List.of());
        assertEquals(41L,service.createAcademicTerm(admin));assertEquals(42L,service.createInstructor(admin));
        var student=new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(principal(2L),null,List.of());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->service.createAcademicTerm(student));
        verify(JDBC,times(1)).sql("insert into public.academic_term default values returning id");
    }
}

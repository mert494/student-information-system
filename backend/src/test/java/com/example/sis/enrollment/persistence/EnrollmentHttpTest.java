package com.example.sis.enrollment.persistence;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.sis.api.http.*;
import com.example.sis.auth.*;
import com.example.sis.enrollment.domain.CourseOfferingStatus;
import com.example.sis.student.domain.StudentStatus;
import com.example.sis.student.persistence.Student;
import java.net.URI;
import java.net.http.*;
import java.time.*;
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
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.*;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.*;
/** Real HTTP/security/application/policies/atomic adapter; JDBC/store/repository/manager are unit doubles.
 * No PostgreSQL locking, persistence or rollback PASS is claimed here.
 */
class EnrollmentHttpTest {
    static final Instant BASE=Instant.parse("2026-12-11T00:00:00Z");
    static final Clock AUTH_CLOCK=Clock.fixed(BASE,ZoneOffset.UTC);
    static final AtomicReference<Instant> NOW=new AtomicReference<>(BASE);
    static final Clock DOMAIN_CLOCK=new Clock(){public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId zone){return Clock.fixed(NOW.get(),zone);}public Instant instant(){return NOW.get();}};
    static final String KEY=key();static final AccessTokens TOKENS=new AccessTokens(KEY,AUTH_CLOCK);
    static final AccountSessionStore ACCOUNTS=mock(AccountSessionStore.class,withSettings().mockMaker(org.mockito.MockMakers.INLINE));
    static final PlatformTransactionManager MANAGER=mock(PlatformTransactionManager.class);
    static final EnrollmentRepository RECORDS=mock(EnrollmentRepository.class);
    static final JdbcClient JDBC=mock(JdbcClient.class,RETURNS_DEEP_STUBS);
    static final Map<Long,AccountRole> roles=new ConcurrentHashMap<>();
    static final AtomicBoolean revoked=new AtomicBoolean(),duplicate=new AtomicBoolean(),missing=new AtomicBoolean(),locked=new AtomicBoolean();
    static final AtomicReference<String> changedAfterLock=new AtomicReference<>("");
    static final AtomicLong occupancy=new AtomicLong();static final AtomicReference<StudentStatus> studentStatus=new AtomicReference<>(StudentStatus.ACTIVE);
    static final ObjectMapper JSON=new ObjectMapper();
    static ConfigurableApplicationContext context;static HttpClient client;static String base;
    static String key(){byte[] b=new byte[32];new java.security.SecureRandom().nextBytes(b);return Base64.getEncoder().encodeToString(b);}
    static AccountPrincipal principal(long account){
        Long owner=null;if(account==1)owner=11L;else if(account==2)owner=22L;
        return new AccountPrincipal(account,account*100,owner,roles.get(account),null);
    }
    @Configuration(proxyBeanMethods=false) @EnableAutoConfiguration
    @Import({AuthenticationSecurity.class,EnrollmentHttpController.class,StudentCourseHttpErrors.class})
    static class WebApplication {
        @Bean AccountAuthenticationService authentication(){return new AccountAuthenticationService(ACCOUNTS,new PasswordHashing(),TOKENS,AUTH_CLOCK,MANAGER);}
        @Bean EnrollmentHttpService enrollment(){
            return new EnrollmentHttpService(new AccountAuthorizationService(ACCOUNTS,AUTH_CLOCK,MANAGER),
                new PostgresEnrollmentFactsAdapter(JDBC,MANAGER),new PostgresAtomicEnrollmentAdapter(JDBC,MANAGER,DOMAIN_CLOCK),
                new EnrollmentRecordService(RECORDS),MANAGER,DOMAIN_CLOCK,JDBC);
        }
    }
    @BeforeAll static void start(){
        context=new SpringApplicationBuilder(WebApplication.class).run("--spring.profiles.active=default","--server.port=0","--sis.auth.enabled=true");
        base="http://127.0.0.1:"+((WebServerApplicationContext)context).getWebServer().getPort();client=HttpClient.newHttpClient();
    }
    @AfterAll static void close(){if(client!=null)client.close();if(context!=null)context.close();}
    static Enrollment entity(long id,long owner){
        var entity=new Enrollment();var student=mock(Student.class);when(student.getId()).thenReturn(owner);
        var offering=mock(CourseOffering.class);when(offering.getId()).thenReturn(5L);
        ReflectionTestUtils.setField(entity,"id",id);ReflectionTestUtils.setField(entity,"student",student);ReflectionTestUtils.setField(entity,"offering",offering);
        return entity;
    }
    static EnrollmentStateReader.Offering offering(){return new EnrollmentStateReader.Offering(5L,7L,8L,9L,2,BASE.minusSeconds(60),BASE.plusSeconds(60),CourseOfferingStatus.ACTIVE);}
    @BeforeEach void setup(){
        reset(ACCOUNTS,MANAGER,RECORDS,JDBC);roles.clear();roles.put(1L,AccountRole.STUDENT);roles.put(2L,AccountRole.STUDENT);
        roles.put(3L,AccountRole.ADMIN);roles.put(4L,AccountRole.INSTRUCTOR);roles.put(5L,AccountRole.STUDENT);
        revoked.set(false);duplicate.set(false);missing.set(false);locked.set(false);changedAfterLock.set("");occupancy.set(0);studentStatus.set(StudentStatus.ACTIVE);NOW.set(BASE);
        when(MANAGER.getTransaction(any())).thenAnswer(i->new SimpleTransactionStatus());
        when(ACCOUNTS.live(any(),any())).thenAnswer(i->{AccessTokens.Claims c=i.getArgument(0);return revoked.get()?Optional.empty():Optional.of(principal(c.account()));});
        when(ACCOUNTS.current(any(),any())).thenAnswer(i->{
            AccountPrincipal p=i.getArgument(0);
            if(locked.get() && changedAfterLock.get().equals("revoke"))return Optional.empty();
            if(locked.get() && changedAfterLock.get().equals("role"))roles.put(p.accountId(),AccountRole.INSTRUCTOR);
            return revoked.get()?Optional.empty():Optional.of(principal(p.accountId()));
        });
        when(JDBC.sql(contains("from public.course_offering")).param(eq("id"),any())
                .query(org.mockito.ArgumentMatchers.<RowMapper<EnrollmentStateReader.Offering>>any()).optional())
                .thenAnswer(i->missing.get()?Optional.empty():Optional.of(offering()));
        when(JDBC.sql(contains("for update")).param(eq("id"),any())
                .query(org.mockito.ArgumentMatchers.<RowMapper<EnrollmentStateReader.Offering>>any()).optional())
                .thenAnswer(i->{locked.set(true);return missing.get()?Optional.empty():Optional.of(offering());});
        when(JDBC.sql(startsWith("select status from public.student")).param(eq("id"),any()).query(String.class).optional())
                .thenAnswer(i->Optional.of(studentStatus.get().name()));
        when(JDBC.sql(startsWith("select status from public.course")).param(eq("id"),any()).query(String.class).single()).thenReturn("ACTIVE");
        when(JDBC.sql(contains("from public.academic_term")).param(eq("id"),any()).query(Boolean.class).single()).thenReturn(true);
        when(JDBC.sql(contains("from public.instructor")).param(eq("id"),any()).query(Boolean.class).single()).thenReturn(true);
        when(JDBC.sql(startsWith("select exists(select 1 from public.enrollment")).param(eq("student"),any()).param(eq("offering"),any()).query(Boolean.class).single()).thenAnswer(i->duplicate.get());
        when(JDBC.sql(startsWith("select count(*) from public.enrollment")).param(eq("id"),any()).query(Long.class).single()).thenAnswer(i->occupancy.get());
        when(JDBC.sql(contains("insert into public.enrollment")).param(eq("student"),any()).param(eq("offering"),any()).query(Long.class).single()).thenReturn(101L);
        var own=entity(101L,11L);var other=entity(202L,22L);
        when(RECORDS.findAllByStudent_Id(11L)).thenReturn(List.of(own));when(RECORDS.findAllByStudent_Id(22L)).thenReturn(List.of(other));
        when(RECORDS.findByIdAndStudent_Id(101L,11L)).thenReturn(Optional.of(own));
        when(JDBC.sql("select student_id=:owner from public.enrollment where id=:id").param("owner",11L).param("id",101L).query(Boolean.class).optional()).thenReturn(Optional.of(true));
        when(JDBC.sql("select student_id=:owner from public.enrollment where id=:id").param("owner",11L).param("id",202L).query(Boolean.class).optional()).thenReturn(Optional.of(false));
    }
    static String token(long account){return TOKENS.issue(account,account*100,BASE);}
    static HttpResponse<String> request(String method,String path,String body,String jwt)throws Exception{
        var b=HttpRequest.newBuilder(URI.create(base+path));if(jwt!=null)b.header("Authorization","Bearer "+jwt);
        if(body!=null)b.header("Content-Type","application/json");
        return client.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    static String body(){return "{\"courseOfferingId\":5}";}
    @Test void studentSelfEnrollmentUsesPersistedBindingAndCommittedReceipt()throws Exception{
        var response=request("POST","/api/v1/enrollments",body(),token(1));assertEquals(201,response.statusCode());
        var dto=JSON.readTree(response.body());assertEquals(Set.of("id","studentId","courseOfferingId"),Set.copyOf(dto.propertyNames()));
        assertEquals(11,dto.get("studentId").longValue());assertEquals(101,dto.get("id").longValue());assertEquals(5,dto.get("courseOfferingId").longValue());
        assertEquals("/api/v1/enrollments/101",response.headers().firstValue("Location").orElseThrow());
        verify(ACCOUNTS,times(4)).current(any(),any());
        var order=inOrder(ACCOUNTS,JDBC);order.verify(JDBC).sql(contains("for update"));order.verify(ACCOUNTS).current(any(),any());order.verify(JDBC).sql(contains("insert into public.enrollment"));
    }
    @Test void adminEnrollmentPreservesTargetStudentAsOwner()throws Exception{
        var response=request("POST","/api/v1/students/41/enrollments",body(),token(3));assertEquals(201,response.statusCode());
        assertEquals(41,JSON.readTree(response.body()).get("studentId").longValue());
    }
    @ParameterizedTest @ValueSource(longs={1,4})
    void nonAdminCannotUseAdminEnrollmentRoute(long account)throws Exception{
        assertEquals(403,request("POST","/api/v1/students/22/enrollments",body(),token(account)).statusCode());
        verify(JDBC,never()).sql(contains("insert into public.enrollment"));
    }
    @Test void instructorAndUnboundStudentCannotCreateOrListSelf()throws Exception{
        for(long account:new long[]{4,5}){
            assertEquals(403,request("POST","/api/v1/enrollments",body(),token(account)).statusCode());
            assertEquals(403,request("GET","/api/v1/enrollments",null,token(account)).statusCode());
        }
    }
    @ParameterizedTest @ValueSource(strings={"","{}","null","[]","{","{\"courseOfferingId\":null}","{\"courseOfferingId\":0}","{\"courseOfferingId\":1.5}","{\"courseOfferingId\":\"5\"}","{\"courseOfferingId\":9223372036854775808}","{\"courseOfferingId\":5,\"studentId\":22}","{\"courseOfferingId\":5,\"role\":\"ADMIN\"}","{\"courseOfferingId\":5,\"courseOfferingId\":6}","{}{}"})
    void invalidOrTamperedBodyIs400WithoutInsert(String body)throws Exception{
        assertEquals(400,request("POST","/api/v1/enrollments",body,token(1)).statusCode());
        verify(JDBC,never()).sql(contains("insert into public.enrollment"));
    }
    @ParameterizedTest @ValueSource(strings={"inactive","duplicate","full","before","after"})
    void businessRulesProduce409ForStudentAndAdminWithoutInsert(String kind)throws Exception{
        switch(kind){case "inactive"->studentStatus.set(StudentStatus.INACTIVE);case "duplicate"->duplicate.set(true);
            case "full"->occupancy.set(2);case "before"->NOW.set(BASE.minusSeconds(61));case "after"->NOW.set(BASE.plusSeconds(60));}
        assertEquals(409,request("POST","/api/v1/enrollments",body(),token(1)).statusCode());
        assertEquals(409,request("POST","/api/v1/students/11/enrollments",body(),token(3)).statusCode());
        verify(JDBC,never()).sql(contains("insert into public.enrollment"));
    }
    @Test void listAndReadAreOwnerScopedCrossStudentIs403UnknownIs404()throws Exception{
        var list=request("GET","/api/v1/enrollments",null,token(1));assertEquals(200,list.statusCode());
        assertEquals(1,JSON.readTree(list.body()).size());assertEquals(11,JSON.readTree(list.body()).get(0).get("studentId").longValue());
        assertEquals(200,request("GET","/api/v1/enrollments/101",null,token(1)).statusCode());
        assertEquals(403,request("GET","/api/v1/enrollments/202",null,token(1)).statusCode());
        assertEquals(404,request("GET","/api/v1/enrollments/999",null,token(1)).statusCode());
        assertEquals(403,request("GET","/api/v1/enrollments",null,token(3)).statusCode());
        verify(RECORDS,never()).findByIdAndStudent_Id(202L,11L);
    }
    @ParameterizedTest @ValueSource(strings={"missing","revoked","expired","forged"})
    void invalidBearerIs401(String kind)throws Exception{
        String jwt=token(1);
        switch(kind){case "missing"->jwt=null;case "revoked"->revoked.set(true);case "expired"->jwt=TOKENS.issue(1L,100L,BASE.minusSeconds(901));
            case "forged"->jwt=new AccessTokens(key(),AUTH_CLOCK).issue(1L,100L,BASE);}
        assertEquals(401,request("POST","/api/v1/enrollments",body(),jwt).statusCode());verify(JDBC,never()).sql(contains("insert into public.enrollment"));
    }
    @ParameterizedTest @ValueSource(strings={"role","revoke"})
    void finalGuardAfterOfferingLockRejectsActorChanges(String change)throws Exception{
        changedAfterLock.set(change);assertEquals(change.equals("role")?403:401,request("POST","/api/v1/enrollments",body(),token(1)).statusCode());
        verify(JDBC,never()).sql(contains("insert into public.enrollment"));
    }
    @Test void snapshotSuccessCannotBypassCapacityLostBeforeAtomicAttempt()throws Exception{
        var lockedQuery=JDBC.sql(contains("for update")).param(eq("id"),any()).query(org.mockito.ArgumentMatchers.<RowMapper<EnrollmentStateReader.Offering>>any());
        doAnswer(i->{occupancy.set(2);return Optional.of(offering());}).when(lockedQuery).optional();
        assertEquals(409,request("POST","/api/v1/enrollments",body(),token(1)).statusCode());
        verify(JDBC).sql(contains("for update"));verify(JDBC,never()).sql(contains("insert into public.enrollment"));
    }
    @Test void missingAuthorizedOfferingIs404()throws Exception{
        missing.set(true);assertEquals(404,request("POST","/api/v1/enrollments",body(),token(1)).statusCode());
    }
    @Test void commitFailureNeverProducesCreatedEnrollment()throws Exception{
        var lastNew=new AtomicReference<TransactionStatus>();var atomicStatus=new AtomicReference<TransactionStatus>();
        doAnswer(i->{var status=new SimpleTransactionStatus();TransactionDefinition definition=i.getArgument(0);
            if(definition.getPropagationBehavior()==TransactionDefinition.PROPAGATION_REQUIRES_NEW)lastNew.set(status);
            return status;}).when(MANAGER).getTransaction(any());
        // Atomic transaction is the final REQUIRES_NEW request after the preliminary snapshot; identify it by lock.
        var lockedQuery=JDBC.sql(contains("for update")).param(eq("id"),any()).query(org.mockito.ArgumentMatchers.<RowMapper<EnrollmentStateReader.Offering>>any());
        doAnswer(i->{atomicStatus.set(lastNew.get());return Optional.of(offering());}).when(lockedQuery).optional();
        doAnswer(i->{if(i.getArgument(0)==atomicStatus.get() && atomicStatus.get()!=null)throw new IllegalStateException("private commit failure");return null;}).when(MANAGER).commit(any());
        var response=request("POST","/api/v1/enrollments",body(),token(1));assertEquals(500,response.statusCode());assertFalse(response.body().contains("private"));
        verify(JDBC).sql(contains("insert into public.enrollment"));
        // Test double does not prove rollback; real PostgreSQL deferred-trigger test provides that check.
    }
}

package com.example.sis.grade.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.example.sis.api.contract.ApiFailure;
import com.example.sis.auth.*;
import com.example.sis.grade.http.GradeDtos.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

/** Service behavior under deterministic JDBC outcomes; real SQL/atomicity remain covered by grade-persistence-it. */
class GradeServiceBehaviorTest {
    record Call(String sql,Map<String,Object> parameters) { }
    final JdbcClient jdbc=mock(JdbcClient.class);
    final PlatformTransactionManager transactions=mock(PlatformTransactionManager.class);
    final Authentication actor=mock(Authentication.class);
    final List<Call> calls=new ArrayList<>(),writes=new ArrayList<>();
    GradeService service;String offeringStatus="ACTIVE",liveStudentRole="STUDENT";Long registrationOffering=5L;
    boolean gradeExisted=true,liveSession=true,auditFailure=false;int updateCount=1;
    AccountPrincipal serverPrincipal=new AccountPrincipal(21L,22L,null,AccountRole.INSTRUCTOR,23L);
    InstructorGradeResponse before=row("DRAFT",0,"70",null),after=before;
    static final Instant AT=Instant.parse("2026-01-01T00:00:00Z");
    static InstructorGradeResponse row(String state,int version,String draft,String published) {
        return new InstructorGradeResponse(99L,11L,101L,"SYNTHETIC","Test","Student",new BigDecimal(draft),
            published==null?null:new BigDecimal(published),state,version,AT,AT,published==null?null:AT);
    }
    @BeforeEach void fixture() {
        when(transactions.getTransaction(any())).thenAnswer(call->new SimpleTransactionStatus());
        when(actor.isAuthenticated()).thenReturn(true);
        when(actor.getPrincipal()).thenReturn(new AccountPrincipal(1L,2L,101L,AccountRole.STUDENT,null));
        when(jdbc.sql(anyString())).thenAnswer(invocation->statement(invocation.getArgument(0)));
        var authTransactions=mock(PlatformTransactionManager.class);
        when(authTransactions.getTransaction(any())).thenAnswer(call->new SimpleTransactionStatus());
        var authorization=new AccountAuthorizationService(new AccountSessionStore(jdbc),Clock.fixed(AT,ZoneOffset.UTC),authTransactions);
        service=new GradeService(jdbc,authorization,transactions);
    }
    @SuppressWarnings({"unchecked","rawtypes"})
    JdbcClient.StatementSpec statement(String sql) {
        var call=new Call(sql,new HashMap<>());calls.add(call);
        var statement=mock(JdbcClient.StatementSpec.class,RETURNS_SELF);
        when(statement.param(anyString(),any())).thenAnswer(i->{call.parameters().put(i.getArgument(0),i.getArgument(1));return statement;});
        when(statement.param(anyString(),any(),anyInt())).thenAnswer(i->{call.parameters().put(i.getArgument(0),i.getArgument(1));return statement;});
        when(statement.update()).thenAnswer(i->{
            if(sql.startsWith("insert into public.grade_audit")&&auditFailure)throw new DataAccessResourceFailureException("synthetic audit failure");
            if(sql.startsWith("insert into public.grade")||sql.startsWith("update public.grade"))writes.add(call);
            return sql.startsWith("update public.grade set")?updateCount:1;
        });
        var string=mock(JdbcClient.MappedQuerySpec.class);
        when(statement.query(String.class)).thenReturn(string);when(string.optional()).thenAnswer(i->Optional.ofNullable(offeringStatus));
        var number=mock(JdbcClient.MappedQuerySpec.class);
        when(statement.query(Long.class)).thenReturn(number);when(number.optional()).thenAnswer(i->Optional.ofNullable(sql.contains("public.instructor")?serverPrincipal.instructorId():registrationOffering));
        var bool=mock(JdbcClient.MappedQuerySpec.class);
        when(statement.query(Boolean.class)).thenReturn(bool);when(bool.single()).thenAnswer(i->gradeExisted);
        when(statement.query(any(RowMapper.class))).thenAnswer(i->{
            var result=mock(JdbcClient.MappedQuerySpec.class);
            if(sql.contains("select a.id,s.id as sid"))when(result.optional()).thenAnswer(x->Optional.ofNullable(serverPrincipal));
            else if(sql.contains("select a.role,a.student_id"))when(result.optional()).thenAnswer(x->liveSession?Optional.of(new Object[]{liveStudentRole,101L}):Optional.empty());
            else when(result.optional()).thenAnswer(x->Optional.ofNullable(sql.contains("for update of g")?before:after));
            when(result.list()).thenReturn(List.of(new StudentPublishedGrade(5L,"TEST","Synthetic course",8L,new BigDecimal("80"),AT)));
            return result;
        });
        return statement;
    }
    GradeUpsertRequest request(Integer version,String reason) {return new GradeUpsertRequest(new BigDecimal("90"),version,reason);}
    void noProductWrites(){assertTrue(writes.isEmpty());verify(transactions).rollback(any());verify(transactions,never()).commit(any());}
    @ParameterizedTest @ValueSource(strings={"ADMIN","STUDENT"})
    void liveNonInstructorRoleCannotMutateGrades(String role) {
        serverPrincipal=new AccountPrincipal(21L,22L,null,AccountRole.valueOf(role),null);
        assertThrows(AccessDeniedException.class,()->service.upsert(actor,5L,11L,request(0,null)));noProductWrites();
        assertTrue(calls.stream().noneMatch(c->c.sql().contains("public.enrollment")||c.sql().contains("public.course_offering")),"No existence query may follow a failed live role check");
    }
    @Test void instructorWithoutBindingIsDenied() {
        serverPrincipal=new AccountPrincipal(21L,22L,null,AccountRole.INSTRUCTOR,null);
        assertThrows(AccessDeniedException.class,()->service.get(actor,5L,11L));noProductWrites();
    }
    @ParameterizedTest @ValueSource(strings={"update","publish"})
    void inactiveOfferingRejectsEveryMutationBeforeRegistrationOrWrites(String operation) {
        offeringStatus="INACTIVE";
        if(operation.equals("update"))assertThrows(AccessDeniedException.class,()->service.upsert(actor,5L,11L,request(0,null)));
        else assertThrows(AccessDeniedException.class,()->service.publish(actor,5L,11L,new GradePublicationRequest(0)));
        noProductWrites();assertTrue(calls.stream().noneMatch(c->c.sql().contains("public.enrollment")));
    }
    @Test void inactiveOfferingCanStillBeReadByItsAssignedInstructor() {
        offeringStatus="INACTIVE";assertEquals(before,service.get(actor,5L,11L));verify(transactions).commit(any());
    }
    @Test void unassignedOfferingLeaksNoRegistrationExistence() {
        offeringStatus=null;assertThrows(AccessDeniedException.class,()->service.get(actor,5L,11L));
        assertTrue(calls.stream().noneMatch(c->c.sql().contains("public.enrollment")));noProductWrites();
    }
    @Test void absentRegistrationReturns404WithoutMutation() {
        registrationOffering=null;assertEquals(ApiFailure.Kind.NOT_FOUND,assertThrows(ApiFailure.class,()->service.get(actor,5L,11L)).kind());noProductWrites();
    }
    @Test void crossOfferingRegistrationIsDenied() {
        registrationOffering=8L;assertThrows(AccessDeniedException.class,()->service.get(actor,5L,11L));noProductWrites();
    }
    @Test void createIsDraftAndAuditedByTheLiveServerPrincipal() {
        gradeExisted=false;before=null;after=row("DRAFT",0,"90",null);
        var result=service.upsert(actor,5L,11L,request(null,null));assertTrue(result.created());assertEquals(after,result.grade());
        var audit=writes.stream().filter(c->c.sql().startsWith("insert into public.grade_audit")).findFirst().orElseThrow();
        assertEquals(21L,audit.parameters().get("actor"));assertEquals("CREATE",audit.parameters().get("action"));
        assertNull(audit.parameters().get("oldDraft"));assertEquals(new BigDecimal("90"),audit.parameters().get("newDraft"));verify(transactions).commit(any());
    }
    @Test void initialCreateWithVersionIsAConflict() {
        gradeExisted=false;before=null;
        assertEquals(ApiFailure.Kind.CONFLICT,assertThrows(ApiFailure.class,()->service.upsert(actor,5L,11L,request(0,null))).kind());noProductWrites();
    }
    @Test void concurrentInitialCreateWinnerCannotBeOverwritten() {
        gradeExisted=false;
        assertEquals(ApiFailure.Kind.CONFLICT,assertThrows(ApiFailure.class,()->service.upsert(actor,5L,11L,request(null,null))).kind());noProductWrites();
    }
    @Test void existingGradeWithoutVersionReturns428() {
        assertEquals(ApiFailure.Kind.PRECONDITION_REQUIRED,assertThrows(ApiFailure.class,()->service.upsert(actor,5L,11L,request(null,null))).kind());noProductWrites();
    }
    @ParameterizedTest @ValueSource(ints={1,Integer.MAX_VALUE})
    void staleOrOverflowingVersionCannotWrite(int version) {
        assertEquals(ApiFailure.Kind.CONFLICT,assertThrows(ApiFailure.class,()->service.upsert(actor,5L,11L,request(version,null))).kind());noProductWrites();
    }
    @Test void draftCannotCarryACorrectionReason() {
        assertEquals(ApiFailure.Kind.VALIDATION,assertThrows(ApiFailure.class,()->service.upsert(actor,5L,11L,request(0,"reason"))).kind());noProductWrites();
    }
    @ParameterizedTest @ValueSource(strings={"","   ","\u00a0"})
    void publishedCorrectionRequiresANonblankReason(String reason) {
        before=row("PUBLISHED",3,"80","80");
        assertEquals(ApiFailure.Kind.VALIDATION,assertThrows(ApiFailure.class,()->service.upsert(actor,5L,11L,request(3,reason))).kind());noProductWrites();
    }
    @Test void correctionPreservesPriorPublicationAndNormalizesItsAuditReason() {
        before=row("PUBLISHED",3,"80","80");after=row("CORRECTION_PENDING",4,"90","80");
        assertEquals(after,service.upsert(actor,5L,11L,request(3,"  Düzeltme açıklaması  ")).grade());
        var update=writes.stream().filter(c->c.sql().startsWith("update public.grade set")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("80.00"),update.parameters().get("published"));assertEquals("CORRECTION_PENDING",update.parameters().get("state"));
        assertEquals(4,update.parameters().get("next"));
        var audit=writes.getLast();assertEquals("Düzeltme açıklaması",audit.parameters().get("reason"));assertEquals("UPDATE",audit.parameters().get("action"));
    }
    @ParameterizedTest @ValueSource(strings={"DRAFT","CORRECTION_PENDING"})
    void publicationAndRepublicationUseCurrentVersionAndAppendPublishAudit(String state) {
        before=row(state,4,"90",state.equals("DRAFT")?null:"80");after=row("PUBLISHED",5,"90","90");
        assertEquals(after,service.publish(actor,5L,11L,new GradePublicationRequest(4)));
        assertEquals("PUBLISH",writes.getLast().parameters().get("action"));assertEquals(new BigDecimal("90.00"),writes.getFirst().parameters().get("published"));
        assertEquals(before.publishedValue(),writes.getLast().parameters().get("oldPublished"));
    }
    @Test void publicationOfAnAbsentGradeReturns404WithoutAudit() {
        before=null;
        assertEquals(ApiFailure.Kind.NOT_FOUND,assertThrows(ApiFailure.class,()->service.publish(actor,5L,11L,new GradePublicationRequest(0))).kind());noProductWrites();
    }
    @Test void repeatedPublicationIsRejectedWithoutVersionOrAuditChange() {
        before=row("PUBLISHED",3,"80","80");
        assertEquals(ApiFailure.Kind.INVALID_STATE,assertThrows(ApiFailure.class,()->service.publish(actor,5L,11L,new GradePublicationRequest(3))).kind());noProductWrites();
    }
    @Test void compareAndSetFailureRollsBackWithoutAnAuditInsertOrRetry() {
        updateCount=0;
        assertEquals(ApiFailure.Kind.CONFLICT,assertThrows(ApiFailure.class,()->service.upsert(actor,5L,11L,request(0,null))).kind());
        assertEquals(1,writes.size());verify(transactions).rollback(any());
    }
    @Test void auditFailureRollsBackTheWholeServiceTransaction() {
        after=row("DRAFT",1,"90",null);auditFailure=true;
        assertThrows(DataAccessResourceFailureException.class,()->service.upsert(actor,5L,11L,request(0,null)));
        verify(transactions).rollback(any());verify(transactions,never()).commit(any());
    }
    @Test void studentReadBindsTheLiveStudentAndReturnsOnlyPublishedProjection() {
        assertEquals(1,service.published(actor).items().size());
        assertEquals(101L,calls.getLast().parameters().get("student"));verify(transactions).commit(any());
    }
    @Test void revokedStudentSessionIsDeniedBeforeAnyGradeRead() {
        liveSession=false;assertThrows(AuthenticationFailed.class,()->service.published(actor));
        assertTrue(calls.stream().noneMatch(c->c.sql().contains("from public.grade")));noProductWrites();
    }
    @Test void liveRoleChangeToAdminRevokesStudentGradeAccess() {
        liveStudentRole="ADMIN";assertThrows(AccessDeniedException.class,()->service.published(actor));noProductWrites();
    }
}

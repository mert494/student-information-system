package com.example.sis.enrollment.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static com.example.sis.persistence.application.PostgresApplicationFixture.*;
import com.example.sis.course.domain.CourseStatus;
import com.example.sis.course.persistence.CoursePersistenceService;
import com.example.sis.department.persistence.DepartmentPersistenceService;
import com.example.sis.student.domain.StudentStatus;
import com.example.sis.student.persistence.StudentPersistenceService;
import com.example.sis.enrollment.application.*;
import com.example.sis.enrollment.domain.*;
import com.example.sis.persistence.application.PostgresApplicationFixture;
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Opt-in enrollment-persistence-it. Actual PostgreSQL 18.7 only; each case owns its rows.
 * No test-wide transaction, SQL cleanup, test order, mocks or in-memory persistence.
 */
class EnrollmentPersistenceCheck {
    private static PostgresApplicationFixture db;
    private static CourseOfferingPersistenceService offerings;
    private static PostgresAtomicEnrollmentAdapter atomic;
    private static JdbcClient jdbc;
    @BeforeAll
    static void startFreshOwnedPostgres() throws Exception {
        db=PostgresApplicationFixture.open("SIS_ENROLLMENT_PERSISTENCE_URL","sis_enrollment_");
        offerings=db.bean(CourseOfferingPersistenceService.class);
        atomic=db.bean(PostgresAtomicEnrollmentAdapter.class); jdbc=db.jdbc();
    }
    @AfterAll
    static void closeOnlyOurApplication() { if(db!=null)db.close(); }
    private static Long student() {
        String t=token();
        return db.bean(StudentPersistenceService.class).create("ENR-"+t,"Test","Student",
                "enr-"+t+"@example.test",StudentStatus.ACTIVE).getId();
    }
    private static Long course() {
        Long department=db.bean(DepartmentPersistenceService.class).create("Synthetic "+token()).getId();
        return db.bean(CoursePersistenceService.class).create("ENR-"+token(),"Synthetic Course",
                BigDecimal.ONE,BigDecimal.TEN,department,CourseStatus.ACTIVE).getId();
    }
    private static Long term() {
        return jdbc.sql("insert into public.academic_term default values returning id").query(Long.class).single();
    }
    private static Long instructor() {
        return jdbc.sql("insert into public.instructor default values returning id").query(Long.class).single();
    }
    private static CourseOffering offering(int capacity) {
        var now=Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        return offerings.create(course(),term(),instructor(),
                new CourseOfferingConfiguration(capacity,now.minusSeconds(3600),now.plusSeconds(3600)),
                CourseOfferingStatus.ACTIVE);
    }
    private static long count(Long offering) {
        return jdbc.sql("select count(*) from public.enrollment where course_offering_id=:id")
                .param("id",offering).query(Long.class).single();
    }
    private static PostgresAtomicEnrollmentAdapter at(Clock clock) {
        return new PostgresAtomicEnrollmentAdapter(jdbc,db.bean(PlatformTransactionManager.class),clock);
    }
    private static List<AtomicEnrollmentPort.Result> race(Long first,Long second,Long offering) throws Exception {
        var gate=new CyclicBarrier(2);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var a=pool.submit(()->{gate.await(10,TimeUnit.SECONDS);return atomic.attempt(first,offering,Instant.now());});
            var b=pool.submit(()->{gate.await(10,TimeUnit.SECONDS);return atomic.attempt(second,offering,Instant.now());});
            return List.of(a.get(15,TimeUnit.SECONDS),b.get(15,TimeUnit.SECONDS));
        }
    }
    private static void rejected(AtomicEnrollmentPort.Result result,RejectionReason reason) {
        assertFalse(result.created()); assertTrue(result.rejections().contains(reason),result.toString());
    }
    @Test
    void freshV1ThroughV4HasIdentityOnlyReferencesAndUtcInstantColumns() {
        assertEquals("6",db.bean(Flyway.class).info().current().getVersion().getVersion());
        assertEquals(6,db.bean(Flyway.class).info().applied().length);
        for(String table:List.of("academic_term","instructor","course_offering","enrollment")) {
            assertEquals("YES|BY DEFAULT|bigint",jdbc.sql("""
                    select is_identity || '|' || identity_generation || '|' || data_type
                    from information_schema.columns where table_schema='public' and table_name=:table and column_name='id'
                    """).param("table",table).query(String.class).single());
        }
        assertEquals(List.of("id"),jdbc.sql("""
                select column_name from information_schema.columns
                where table_schema='public' and table_name='academic_term' order by ordinal_position
                """).query(String.class).list());
        // V6 explicitly adds the nullable Account relationship; reject missing OR extra columns.
        assertEquals(List.of("id|bigint|NO","account_id|bigint|YES"),jdbc.sql("""
                select column_name || '|' || data_type || '|' || is_nullable from information_schema.columns
                where table_schema='public' and table_name='instructor' order by ordinal_position
                """).query(String.class).list());
        assertEquals(2L,jdbc.sql("""
                select count(*) from information_schema.columns where table_schema='public'
                and table_name='course_offering' and column_name in ('enrollment_start','enrollment_end')
                and data_type='timestamp with time zone'
                """).query(Long.class).single());
    }
    @Test
    void createsAndReadsOfferingWithRealJpaReferences() {
        var row=offering(2); var found=offerings.find(row.getId()).orElseThrow();
        assertEquals(row.getCourse().getId(),found.getCourse().getId());
        assertEquals(row.getTerm().getId(),found.getTerm().getId());
        assertEquals(row.getInstructor().getId(),found.getInstructor().getId());
        assertEquals(row.getEnrollmentStart(),found.getEnrollmentStart()); assertEquals(2,found.getCapacity());
        assertTrue(db.bean(AcademicTermRepository.class).findById(found.getTerm().getId()).isPresent());
        assertTrue(db.bean(InstructorRepository.class).findById(found.getInstructor().getId()).isPresent());
    }
    @Test
    void realApplicationWiringCreatesThenReadsOnlyTheOwnersRegistration() {
        Long owner=student(), other=student(); var row=offering(2);
        @SuppressWarnings("unchecked") var service=(EnrollmentApplicationService<Long,Long>)db.bean(EnrollmentApplicationService.class);
        assertEquals(EnrollmentOutcome.Status.ENROLLED,service.enroll(owner,new EnrollmentCommand<>(row.getId())).status());
        var records=db.bean(EnrollmentRecordService.class);
        var own=records.listOwn(owner).stream().filter(r->r.offeringId().equals(row.getId())).findFirst().orElseThrow();
        assertTrue(records.findOwn(owner,own.id()).isPresent());
        assertTrue(records.findOwn(other,own.id()).isEmpty()); assertTrue(records.listOwn(other).isEmpty());
        var entity=db.bean(EnrollmentRepository.class).findByIdAndStudent_Id(own.id(),owner).orElseThrow();
        assertEquals(own.id(),entity.getId());
    }
    @Test
    void repeatPairRejectedByPolicyAndDatabaseUniqueConstraint() {
        Long owner=student(); var row=offering(3);
        assertTrue(atomic.attempt(owner,row.getId(),Instant.now()).created());
        rejected(atomic.attempt(owner,row.getId(),Instant.now()),RejectionReason.ALREADY_ENROLLED);
        assertSqlFailure("uq_enrollment_student_offering","23505",()->jdbc.sql("""
                insert into public.enrollment(student_id,course_offering_id) values (:student,:offering)
                """).param("student",owner).param("offering",row.getId()).update());
        assertEquals(1,count(row.getId()));
    }
    @ParameterizedTest
    @ValueSource(strings={"student","course","offering"})
    void inactiveReferencesRejectWithoutCreatingRows(String target) {
        Long owner=student(); var row=offering(2);
        if(target.equals("offering")) offerings.changeStatus(row.getId(),CourseOfferingStatus.INACTIVE);
        else jdbc.sql("update public."+target+" set status='INACTIVE' where id=:id")
                .param("id",target.equals("student")?owner:row.getCourse().getId()).update();
        RejectionReason reason=switch(target) {
            case "student"->RejectionReason.STUDENT_NOT_ACTIVE;
            case "course"->RejectionReason.COURSE_NOT_ACTIVE;
            default->RejectionReason.OFFERING_NOT_ACTIVE;
        };
        rejected(atomic.attempt(owner,row.getId(),Instant.now()),reason); assertEquals(0,count(row.getId()));
    }
    @Test
    void startInclusiveAndEndExclusiveUsePersistedInstants() {
        var row=offering(2);
        var istanbul=ZoneId.of("Europe/Istanbul");
        var localStart=row.getEnrollmentStart().atZone(istanbul).toLocalDateTime();
        var localEnd=row.getEnrollmentEnd().atZone(istanbul).toLocalDateTime();
        assertEquals(ZoneOffset.ofHours(3),row.getEnrollmentStart().atZone(istanbul).getOffset());
        assertEquals(localStart,jdbc.sql("select enrollment_start at time zone 'Europe/Istanbul' from public.course_offering where id=:id")
                .param("id",row.getId()).query(LocalDateTime.class).single());
        assertEquals(localEnd,jdbc.sql("select enrollment_end at time zone 'Europe/Istanbul' from public.course_offering where id=:id")
                .param("id",row.getId()).query(LocalDateTime.class).single());
        // Same persisted instants and boundaries under a non-UTC Clock zone; no machine-default time.
        assertTrue(at(Clock.fixed(localStart.atZone(istanbul).toInstant(),istanbul)).attempt(student(),row.getId(),Instant.EPOCH).created());
        rejected(at(Clock.fixed(localEnd.atZone(istanbul).toInstant(),istanbul)).attempt(student(),row.getId(),Instant.EPOCH),
                RejectionReason.ENROLLMENT_CLOSED);
        assertEquals(1,count(row.getId()));
    }
    @Test
    void beforeOpeningAndAfterClosingNeverInsert() {
        var row=offering(2);
        rejected(at(Clock.fixed(row.getEnrollmentStart().minusSeconds(1),ZoneOffset.UTC)).attempt(student(),row.getId(),Instant.EPOCH),
                RejectionReason.ENROLLMENT_NOT_OPEN);
        rejected(at(Clock.fixed(row.getEnrollmentEnd().plusSeconds(1),ZoneOffset.UTC)).attempt(student(),row.getId(),Instant.EPOCH),
                RejectionReason.ENROLLMENT_CLOSED);
        assertEquals(0,count(row.getId()));
    }
    @Test
    void fullOfferingKeepsExistingRowAndRejectsNewStudent() {
        var row=offering(1);
        assertTrue(atomic.attempt(student(),row.getId(),Instant.now()).created());
        rejected(atomic.attempt(student(),row.getId(),Instant.now()),RejectionReason.OFFERING_FULL);
        assertEquals(1,count(row.getId()));
    }
    @Test
    void concurrentDuplicatePairHasExactlyOneCommittedRow() throws Exception {
        Long owner=student(); var row=offering(3); var results=race(owner,owner,row.getId());
        assertEquals(1,results.stream().filter(AtomicEnrollmentPort.Result::created).count());
        rejected(results.stream().filter(r->!r.created()).findFirst().orElseThrow(),RejectionReason.ALREADY_ENROLLED);
        assertEquals(1,count(row.getId()));
    }
    @Test
    void twoStudentsRacingForLastSeatCannotOversubscribe() throws Exception {
        var row=offering(1); var results=race(student(),student(),row.getId());
        assertEquals(1,results.stream().filter(AtomicEnrollmentPort.Result::created).count());
        rejected(results.stream().filter(r->!r.created()).findFirst().orElseThrow(),RejectionReason.OFFERING_FULL);
        assertEquals(1,count(row.getId()));
    }
    @Test
    void rejectsUnknownReferencesInApplicationAndFkConstraints() {
        Long c=course(),t=term(),i=instructor(); var config=new CourseOfferingConfiguration(1,Instant.now(),Instant.now().plusSeconds(10));
        assertThrows(IllegalArgumentException.class,()->offerings.create(c,Long.MAX_VALUE,i,config,CourseOfferingStatus.ACTIVE));
        assertThrows(IllegalArgumentException.class,()->offerings.create(c,t,Long.MAX_VALUE,config,CourseOfferingStatus.ACTIVE));
        var row=offering(1);
        assertThrows(IllegalArgumentException.class,()->atomic.attempt(Long.MAX_VALUE,row.getId(),Instant.now()));
        assertSqlFailure("fk_enrollment_student","23503",()->jdbc.sql("""
                insert into public.enrollment(student_id,course_offering_id) values (:student,:offering)
                """).param("student",Long.MAX_VALUE).param("offering",row.getId()).update());
        assertSqlFailure("fk_enrollment_offering","23503",()->jdbc.sql("""
                insert into public.enrollment(student_id,course_offering_id) values (:student,:offering)
                """).param("student",student()).param("offering",Long.MAX_VALUE).update());
        assertEquals(0,count(row.getId()));
    }
    @Test
    void offeringForeignKeysAreRealAndNoDeleteCascadeIsConfigured() {
        var row=offering(2);
        for(var pair:List.of(new String[]{"course_id","fk_offering_course"},new String[]{"term_id","fk_offering_term"},
                new String[]{"instructor_id","fk_offering_instructor"})) {
            assertSqlFailure(pair[1],"23503",()->jdbc.sql("update public.course_offering set "+pair[0]+"=:id where id=:offering")
                    .param("id",Long.MAX_VALUE).param("offering",row.getId()).update());
        }
        assertEquals(0L,jdbc.sql("""
                select count(*) from pg_constraint where conrelid in ('public.course_offering'::regclass,'public.enrollment'::regclass)
                and contype='f' and confdeltype='c'
                """).query(Long.class).single());
    }
    @Test
    void sqlCapacityWindowAndStatusConstraintsRejectInvalidWrites() {
        var row=offering(2);
        assertSqlFailure("ck_offering_capacity","23514",()->jdbc.sql("update public.course_offering set capacity=0 where id=:id").param("id",row.getId()).update());
        assertSqlFailure("ck_offering_window","23514",()->jdbc.sql("update public.course_offering set enrollment_end=enrollment_start where id=:id").param("id",row.getId()).update());
        assertSqlFailure("ck_offering_status","23514",()->jdbc.sql("update public.course_offering set status='INVALID' where id=:id").param("id",row.getId()).update());
        assertEquals(2,offerings.find(row.getId()).orElseThrow().getCapacity());
    }
    @Test
    void invalidSqlAfterInsertRollsBackTheWholeTransaction() {
        Long owner=student(); var row=offering(2);
        var tx=EnrollmentTransactions.write(db.bean(PlatformTransactionManager.class));
        assertThrows(DataIntegrityViolationException.class,()->tx.executeWithoutResult(status->{
            jdbc.sql("insert into public.enrollment(student_id,course_offering_id) values (:student,:offering)")
                    .param("student",owner).param("offering",row.getId()).update();
            jdbc.sql("update public.course_offering set capacity=0 where id=:id").param("id",row.getId()).update();
        }));
        assertEquals(0,count(row.getId())); assertEquals(2,offerings.find(row.getId()).orElseThrow().getCapacity());
    }
    @Test
    void deactivationRetainsHistoryAndOccupancyAndPreventsCascadeDeletion() {
        Long owner=student(); var row=offering(2);
        assertTrue(atomic.attempt(owner,row.getId(),Instant.now()).created());
        offerings.changeStatus(row.getId(),CourseOfferingStatus.INACTIVE);
        jdbc.sql("update public.student set status='INACTIVE' where id=:id").param("id",owner).update();
        assertEquals(1,count(row.getId())); assertEquals(1,db.bean(EnrollmentRecordService.class).listOwn(owner).size());
        assertSqlFailure("fk_enrollment_offering","23503",()->jdbc.sql("delete from public.course_offering where id=:id").param("id",row.getId()).update());
        assertSqlFailure("fk_enrollment_student","23503",()->jdbc.sql("delete from public.student where id=:id").param("id",owner).update());
        offerings.changeStatus(row.getId(),CourseOfferingStatus.ACTIVE);
        offerings.changeCapacity(row.getId(),1);
        rejected(atomic.attempt(student(),row.getId(),Instant.now()),RejectionReason.OFFERING_FULL);
    }
    @Test
    void capacityCannotBeNonpositiveOrBelowRetainedEnrollmentCount() {
        var row=offering(3);
        assertTrue(atomic.attempt(student(),row.getId(),Instant.now()).created());
        assertTrue(atomic.attempt(student(),row.getId(),Instant.now()).created());
        assertThrows(IllegalArgumentException.class,()->offerings.changeCapacity(row.getId(),0));
        assertThrows(IllegalStateException.class,()->offerings.changeCapacity(row.getId(),1));
        assertEquals(3,offerings.find(row.getId()).orElseThrow().getCapacity());
        offerings.changeCapacity(row.getId(),2); assertEquals(2,offerings.find(row.getId()).orElseThrow().getCapacity());
    }
    private static Connection lockOffering(Long offering) throws Exception {
        var connection=db.bean(DataSource.class).getConnection();
        connection.setAutoCommit(false);
        try(var stmt=connection.prepareStatement("select id from public.course_offering where id=? for update")) {
            stmt.setLong(1,offering); try(var rows=stmt.executeQuery()){assertTrue(rows.next());}
        }
        return connection;
    }
    private static void awaitDatabaseLockWait(Future<?> future) throws Exception {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
        while(System.nanoTime()<deadline) {
            assertFalse(future.isDone(),"Operation bypassed the Offering lock");
            if(jdbc.sql("""
                    select exists(select 1 from pg_stat_activity where datname=current_database() and pid<>pg_backend_pid()
                    and wait_event_type='Lock' and query like '%course_offering%')
                    """).query(Boolean.class).single()) return;
            Thread.sleep(20);
        }
        fail("No actual PostgreSQL Offering lock wait observed");
    }
    @Test
    void capacityChangesWaitOnTheSameOfferingRowLock() throws Exception {
        var row=offering(2);
        try(var pool=Executors.newSingleThreadExecutor()) {
            Future<?> changed;
            try(var lock=lockOffering(row.getId())) {
                changed=pool.submit(()->offerings.changeCapacity(row.getId(),3));
                try { awaitDatabaseLockWait(changed); } finally { lock.rollback(); }
            }
            changed.get(15,TimeUnit.SECONDS);
        }
        assertEquals(3,offerings.find(row.getId()).orElseThrow().getCapacity());
    }
    private static final class MovingClock extends Clock {
        final AtomicReference<Instant> now;
        MovingClock(Instant start){now=new AtomicReference<>(start);}
        public ZoneId getZone(){return ZoneOffset.UTC;}
        public Clock withZone(ZoneId zone){return Clock.fixed(now.get(),zone);}
        public Instant instant(){return now.get();}
    }
    @Test
    void clockIsResampledAfterWaitingForTheOfferingLock() throws Exception {
        var row=offering(2); Long owner=student();
        var clock=new MovingClock(row.getEnrollmentStart()); var adapter=at(clock);
        try(var pool=Executors.newSingleThreadExecutor()) {
            Future<AtomicEnrollmentPort.Result> attempt;
            try(var lock=lockOffering(row.getId())) {
                attempt=pool.submit(()->adapter.attempt(owner,row.getId(),row.getEnrollmentStart()));
                try { awaitDatabaseLockWait(attempt); clock.now.set(row.getEnrollmentEnd()); } finally { lock.rollback(); }
            }
            rejected(attempt.get(15,TimeUnit.SECONDS),RejectionReason.ENROLLMENT_CLOSED);
        }
        assertEquals(0,count(row.getId()));
    }
    @Test
    void committedEnrollmentIsVisibleOnAnIndependentConnection() throws Exception {
        Long owner=student(); var row=offering(1);
        assertTrue(atomic.attempt(owner,row.getId(),Instant.now()).created());
        try(var connection=db.bean(DataSource.class).getConnection();
            var stmt=connection.prepareStatement("select count(*) from public.enrollment where student_id=? and course_offering_id=?")) {
            stmt.setLong(1,owner); stmt.setLong(2,row.getId());
            try(var result=stmt.executeQuery()){assertTrue(result.next());assertEquals(1,result.getLong(1));}
        }
    }
}

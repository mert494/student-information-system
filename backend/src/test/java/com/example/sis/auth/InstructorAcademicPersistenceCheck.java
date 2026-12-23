package com.example.sis.auth;

import static org.junit.jupiter.api.Assertions.*;
import com.example.sis.enrollment.persistence.InstructorAcademicQueryService;
import java.sql.DriverManager;
import java.time.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

/** Isolated real PostgreSQL, real login/Session/live RBAC; no mocked authorization. */
class InstructorAcademicPersistenceCheck {
    JdbcClient jdbc;AccountSessionStore store;AccountAuthenticationService auth;
    InstructorAcademicQueryService queries;long accountA,offeringA,offeringB,studentA;
    final String password="Synthetic-query-test-only";
    @BeforeEach void database() throws Exception {
        assertEquals("yes",System.getenv("SIS_INSTRUCTOR_QUERY_DISPOSABLE"));
        String server=System.getenv("SIS_INSTRUCTOR_QUERY_SERVER");assertNotNull(server);
        assertTrue(server.startsWith("jdbc:postgresql://127.0.0.1:"));
        String name="sis_instructor_query_"+UUID.randomUUID().toString().replace("-","");
        try(var connection=DriverManager.getConnection(server+"/postgres","postgres","isolated-test-only");var statement=connection.createStatement()) {statement.execute("create database "+name);}
        var data=new DriverManagerDataSource(server+"/"+name,"postgres","isolated-test-only");
        Flyway.configure().dataSource(data).locations("classpath:db/migration").load().migrate();
        jdbc=JdbcClient.create(data);store=new AccountSessionStore(jdbc);var hashing=new PasswordHashing();
        var manager=new JdbcTransactionManager(data);var clock=Clock.systemUTC();
        String hash=hashing.hash(password);
        accountA=store.provision("instructor-a",hash,null,AccountRole.INSTRUCTOR);
        long accountB=store.provision("instructor-b",hash,null,AccountRole.INSTRUCTOR);
        store.provision("admin",hash,null,AccountRole.ADMIN);store.provision("student",hash,null,AccountRole.STUDENT);
        store.provision("unbound",hash,null,AccountRole.INSTRUCTOR);
        long instructorA=jdbc.sql("insert into instructor(account_id) values (:id) returning id").param("id",accountA).query(Long.class).single();
        long instructorB=jdbc.sql("insert into instructor(account_id) values (:id) returning id").param("id",accountB).query(Long.class).single();
        jdbc.sql("insert into department(name) values ('synthetic')").update();
        jdbc.sql("insert into course(course_code,course_code_normalized,course_name,local_credit,ects_credit,department_id,status) select 'T1','t1','Synthetic',1,1,id,'ACTIVE' from department").update();
        jdbc.sql("insert into academic_term default values").update();
        offeringA=offering(instructorA);offeringB=offering(instructorB);
        studentA=student("A");long studentB=student("B");
        jdbc.sql("insert into enrollment(student_id,course_offering_id) values (:student,:offering)").param("student",studentA).param("offering",offeringA).update();
        jdbc.sql("insert into enrollment(student_id,course_offering_id) values (:student,:offering)").param("student",studentB).param("offering",offeringB).update();
        auth=new AccountAuthenticationService(store,hashing,new AccessTokens(Base64.getEncoder().encodeToString(new byte[48]),clock),clock,manager);
        queries=new InstructorAcademicQueryService(jdbc,new AccountAuthorizationService(store,clock,manager),manager);
    }
    long offering(long instructor) {return jdbc.sql("insert into course_offering(course_id,term_id,instructor_id,capacity,enrollment_start,enrollment_end,status) select c.id,t.id,:i,20,now(),now()+interval '1 day','ACTIVE' from course c cross join academic_term t returning id").param("i",instructor).query(Long.class).single();}
    long student(String suffix) {return jdbc.sql("insert into student(student_number,first_name,last_name,email,email_normalized,status) values (:n,'Synthetic','Student',:e,:e,'ACTIVE') returning id").param("n",suffix).param("e",suffix.toLowerCase()+"@example.invalid").query(Long.class).single();}
    UsernamePasswordAuthenticationToken actor(String name) {return new UsernamePasswordAuthenticationToken(auth.authenticate(auth.login(name,password)),null,List.of());}
    @Test void listsOnlyCurrentInstructorsAssignedOfferings() {
        assertEquals(List.of(offeringA),queries.assignedOfferings(actor("instructor-a")).stream().map(InstructorAcademicQueryService.AssignedOffering::id).toList());
        assertEquals(List.of(offeringB),queries.assignedOfferings(actor("instructor-b")).stream().map(InstructorAcademicQueryService.AssignedOffering::id).toList());
    }
    @Test void rosterContainsOnlyRegisteredStudentsAndMinimalProjection() {
        var rows=queries.registeredStudents(actor("instructor-a"),offeringA);assertEquals(1,rows.size());assertEquals(studentA,rows.getFirst().studentId());
        assertEquals(Set.of("registrationId","studentId","studentNumber","firstName","lastName"),
                Arrays.stream(InstructorAcademicQueryService.RegisteredStudent.class.getRecordComponents()).map(java.lang.reflect.RecordComponent::getName).collect(java.util.stream.Collectors.toSet()));
    }
    @Test void adminStudentUnboundAndUnassignedInstructorAreDenied() {
        for(String name:List.of("admin","student","unbound")) {
            var actor=actor(name);assertThrows(AccessDeniedException.class,()->queries.assignedOfferings(actor));
            assertThrows(AccessDeniedException.class,()->queries.registeredStudents(actor,offeringA));
        }
        assertThrows(AccessDeniedException.class,()->queries.registeredStudents(actor("instructor-b"),offeringA));
    }
    @Test void forgedRoleAndBindingCannotOverridePersistedIdentity() {
        var student=(AccountPrincipal)actor("student").getPrincipal();
        var forged=new AccountPrincipal(student.accountId(),student.sessionId(),null,AccountRole.INSTRUCTOR,1L);
        var actor=new UsernamePasswordAuthenticationToken(forged,null,List.of());
        assertThrows(AccessDeniedException.class,()->queries.assignedOfferings(actor));
        assertThrows(AccessDeniedException.class,()->queries.registeredStudents(actor,offeringA));
    }
    @Test void revokedSessionAndRemovedBindingInvalidateCachedIdentity() {
        String token=auth.login("instructor-a",password);var actor=new UsernamePasswordAuthenticationToken(auth.authenticate(token),null,List.of());
        auth.logout(token);assertThrows(AuthenticationFailed.class,()->queries.assignedOfferings(actor));
        var rebound=actor("instructor-a");jdbc.sql("update instructor set account_id=null where account_id=:id").param("id",accountA).update();
        assertThrows(AccessDeniedException.class,()->queries.assignedOfferings(rebound));
    }
}

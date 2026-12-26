package com.example.sis.auth;
import static org.junit.jupiter.api.Assertions.*;
import static com.example.sis.persistence.application.PostgresApplicationFixture.*;
import com.example.sis.persistence.application.PostgresApplicationFixture;
import com.example.sis.student.persistence.StudentPersistenceService;
import com.example.sis.student.domain.StudentStatus;
import java.time.*;
import java.util.Base64;
import org.junit.jupiter.api.*;
import org.springframework.transaction.PlatformTransactionManager;
/** Actual PostgreSQL 18.7 only, isolated fresh sis_auth_* database, never H2/mocks. */
class AuthenticationPersistenceCheck {
    static PostgresApplicationFixture db;static AccountSessionStore store;static AccountAuthenticationService auth;
    static PasswordHashing passwords;static AccessTokens tokens;static final Clock CLOCK=Clock.systemUTC();
    @BeforeAll static void start() throws Exception {
        db=PostgresApplicationFixture.open("SIS_AUTHENTICATION_PERSISTENCE_URL","sis_auth_");
        store=new AccountSessionStore(db.jdbc());passwords=new PasswordHashing();
        byte[] key=new byte[32];new java.security.SecureRandom().nextBytes(key);
        tokens=new AccessTokens(Base64.getEncoder().encodeToString(key),CLOCK);
        auth=new AccountAuthenticationService(store,passwords,tokens,CLOCK,db.bean(PlatformTransactionManager.class));
    }
    @AfterAll static void close(){if(db!=null)db.close();}
    static String account(Long student,String status) {
        String username="auth-"+token();
        db.jdbc().sql("insert into public.account(username_normalized,password_hash,status,student_id,role) values (:name,:hash,:status,:student,'STUDENT')")
                .param("name",username).param("hash",passwords.hash("synthetic-password")).param("status",status)
                .param("student",student,java.sql.Types.BIGINT).update();
        return username;
    }
    @Test void freshV5ConstraintsAndMigrationChainAreApplied() {
        assertEquals(7L,com.example.sis.persistence.PostgresTestAccounts.bootstrapJdbc(System.getenv("SIS_AUTHENTICATION_PERSISTENCE_URL")).sql("select count(*) from flyway_schema_history where success").query(Long.class).single());
        assertEquals(2L,db.jdbc().sql("select count(*) from information_schema.tables where table_schema='public' and table_name in ('account','session')").query(Long.class).single());
    }
    @Test void loginPersistsSessionAndLogoutRevokesIt() {
        String token=auth.login(account(null,"ACTIVE"),"synthetic-password");var principal=auth.authenticate(token);
        assertNotNull(principal.sessionId());
        assertEquals(1L,db.jdbc().sql("select count(*) from public.session where id=:id and revoked_at is null")
                .param("id",principal.sessionId()).query(Long.class).single());
        auth.logout(token);assertThrows(AuthenticationFailed.class,()->auth.authenticate(token));
        assertEquals(1L,db.jdbc().sql("select count(*) from public.session where id=:id and revoked_at is not null")
                .param("id",principal.sessionId()).query(Long.class).single());
    }
    @Test void inactiveStudentWithActiveAccountCanLogin() {
        String t=token();Long student=db.bean(StudentPersistenceService.class).create("AUTH-"+t,"Test","Student","auth-"+t+"@example.test",StudentStatus.INACTIVE).getId();
        assertEquals(student,auth.authenticate(auth.login(account(student,"ACTIVE"),"synthetic-password")).studentId());
    }
    @Test void inactiveAccountAndUnknownCredentialsCreateNoSessions() {
        long before=db.jdbc().sql("select count(*) from public.session").query(Long.class).single();
        assertThrows(AuthenticationFailed.class,()->auth.login(account(null,"INACTIVE"),"synthetic-password"));
        assertThrows(AuthenticationFailed.class,()->auth.login("unknown-"+token(),"wrong"));
        assertEquals(before,db.jdbc().sql("select count(*) from public.session").query(Long.class).single());
    }
    @Test void accountDeactivationInvalidatesPreviouslyIssuedToken() {
        var token=auth.login(account(null,"ACTIVE"),"synthetic-password");var principal=auth.authenticate(token);
        db.jdbc().sql("update public.account set status='INACTIVE' where id=:id").param("id",principal.accountId()).update();
        assertThrows(AuthenticationFailed.class,()->auth.authenticate(token));
    }
    @Test void persistedExpiryAndSessionAccountBindingAreEnforced() {
        String name=account(null,"ACTIVE");String token=auth.login(name,"synthetic-password");var principal=auth.authenticate(token);
        db.jdbc().sql("update public.session set created_at=created_at-interval '1 hour',expires_at=expires_at-interval '1 hour' where id=:id").param("id",principal.sessionId()).update();
        assertThrows(AuthenticationFailed.class,()->auth.authenticate(token));
    }
    @Test void foreignKeysUniquenessAndTimeChecksAreReal() {
        assertSqlFailure("fk_account_student","23503",()->account(Long.MAX_VALUE,"ACTIVE"));
        assertSqlFailure("fk_session_account","23503",()->db.jdbc().sql("insert into public.session(account_id,created_at,expires_at) values (9223372036854775807,now(),now()+interval '15 minutes')").update());
        String name=account(null,"ACTIVE");
        assertSqlFailure("uq_account_username","23505",()->db.jdbc().sql("insert into public.account(username_normalized,password_hash,status,role) values (:name,'test-only','ACTIVE','STUDENT')").param("name",name).update());
        Long id=db.jdbc().sql("select id from public.account where username_normalized=:name").param("name",name).query(Long.class).single();
        assertSqlFailure("ck_session_expiry","23514",()->db.jdbc().sql("insert into public.session(account_id,created_at,expires_at) values (:id,now(),now())").param("id",id).update());
        assertSqlFailure("ck_session_revocation","23514",()->db.jdbc().sql("insert into public.session(account_id,created_at,expires_at,revoked_at) values (:id,now(),now()+interval '15 minutes',now()-interval '1 minute')").param("id",id).update());
    }
    @Test void studentCanHaveOnlyOneAccountAndMultipleUnlinkedAccountsAreAllowed() {
        String t=token();Long student=db.bean(StudentPersistenceService.class).create("AUTH-LINK-"+t,"Test","Student","auth-link-"+t+"@example.test",StudentStatus.ACTIVE).getId();
        account(student,"ACTIVE");assertSqlFailure("uq_account_student","23505",()->account(student,"ACTIVE"));
        account(null,"ACTIVE");account(null,"ACTIVE");
    }
}

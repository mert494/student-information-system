package com.example.sis.auth;
import static org.junit.jupiter.api.Assertions.*;
import static com.example.sis.persistence.application.PostgresApplicationFixture.*;
import com.example.sis.persistence.application.PostgresApplicationFixture;
import java.time.Clock;
import java.util.Base64;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.PlatformTransactionManager;
/** Fresh sis_roles_* PostgreSQL 18.7 only; explicit synthetic roles exist ONLY in tests. */
class RolesPersistenceCheck {
    static PostgresApplicationFixture db;static AccountSessionStore store;static AccountAuthenticationService auth;
    static AccountAuthorizationService authorization;static PasswordHashing passwords;
    @BeforeAll static void start() throws Exception {
        db=PostgresApplicationFixture.open("SIS_ROLES_PERSISTENCE_URL","sis_roles_");
        var manager=db.bean(PlatformTransactionManager.class);store=new AccountSessionStore(db.jdbc());passwords=new PasswordHashing();
        byte[] key=new byte[32];new java.security.SecureRandom().nextBytes(key);var clock=Clock.systemUTC();
        auth=new AccountAuthenticationService(store,passwords,new AccessTokens(Base64.getEncoder().encodeToString(key),clock),clock,manager);
        authorization=new AccountAuthorizationService(store,clock,manager);
    }
    @AfterAll static void close(){if(db!=null)db.close();}
    static String account(AccountRole role) {
        String name="role-"+token();
        db.jdbc().sql("insert into public.account(username_normalized,password_hash,status,role) values (:name,:hash,'ACTIVE',:role)")
                .param("name",name).param("hash",passwords.hash("test-only")).param("role",role.name()).update();return name;
    }
    static AccountPrincipal principal(String name){return auth.authenticate(auth.login(name,"test-only"));}
    static UsernamePasswordAuthenticationToken context(AccountPrincipal principal){return new UsernamePasswordAuthenticationToken(principal,null,java.util.List.of());}
    static Long instructor(){return db.jdbc().sql("insert into public.instructor default values returning id").query(Long.class).single();}
    @Test void roleNotNullAndSingleValueCheckHaveNoPrivilegeDefault() {
        String name=account(AccountRole.STUDENT);var principal=principal(name);
        assertSqlFailure("role","23502",()->db.jdbc().sql("update public.account set role=null where id=:id").param("id",principal.accountId()).update());
        assertSqlFailure("ck_account_role","23514",()->db.jdbc().sql("update public.account set role='ADMIN,STUDENT' where id=:id").param("id",principal.accountId()).update());
        assertNull(db.jdbc().sql("select column_default from information_schema.columns where table_schema='public' and table_name='account' and column_name='role'").query(String.class).optional().orElse(null));
    }
    @Test void instructorAccountUniquenessForeignKeyAndHistoryRetention() {
        // Session history protection has its OWN Account, with no Instructor binding.
        var sessionOwner=principal(account(AccountRole.INSTRUCTOR));
        assertSqlFailure("fk_session_account","23503",()->db.jdbc().sql("delete from public.account where id=:id")
                .param("id",sessionOwner.accountId()).update());
        assertEquals(1L,db.jdbc().sql("select count(*) from public.session where id=:id")
                .param("id",sessionOwner.sessionId()).query(Long.class).single());
        assertEquals(1L,db.jdbc().sql("select count(*) from public.account where id=:id")
                .param("id",sessionOwner.accountId()).query(Long.class).single());
        // Do NOT log this second Account in: isolate the Instructor deletion FK exactly.
        String name=account(AccountRole.INSTRUCTOR);
        Long accountId=db.jdbc().sql("select id from public.account where username_normalized=:name")
                .param("name",name).query(Long.class).single();
        assertEquals(0L,db.jdbc().sql("select count(*) from public.session where account_id=:id")
                .param("id",accountId).query(Long.class).single());
        Long one=instructor(),two=instructor();
        db.jdbc().sql("update public.instructor set account_id=:account where id=:id").param("account",accountId).param("id",one).update();
        assertSqlFailure("uq_instructor_account","23505",()->db.jdbc().sql("update public.instructor set account_id=:account where id=:id").param("account",accountId).param("id",two).update());
        assertSqlFailure("fk_instructor_account","23503",()->db.jdbc().sql("update public.instructor set account_id=9223372036854775807 where id=:id").param("id",two).update());
        assertSqlFailure("fk_instructor_account","23503",()->db.jdbc().sql("delete from public.account where id=:id").param("id",accountId).update());
        assertEquals(1L,db.jdbc().sql("select count(*) from public.account where id=:id").param("id",accountId).query(Long.class).single());
        assertEquals(accountId,db.jdbc().sql("select account_id from public.instructor where id=:id").param("id",one).query(Long.class).single());
        assertNull(db.jdbc().sql("select account_id from public.instructor where id=:id").param("id",two).query(Long.class).optional().orElse(null));
    }
    @Test void oldAdminPrincipalCannotSurviveLiveRoleChangeOrAccountDeactivation() {
        String name=account(AccountRole.ADMIN);var principal=principal(name);authorization.requireAdmin(context(principal));
        db.jdbc().sql("update public.account set role='STUDENT' where id=:id").param("id",principal.accountId()).update();
        assertThrows(AccessDeniedException.class,()->authorization.requireAdmin(context(principal)));
        db.jdbc().sql("update public.account set status='INACTIVE' where id=:id").param("id",principal.accountId()).update();
        assertThrows(AuthenticationFailed.class,()->authorization.requireStudentOwner(context(principal),5L));
    }
    @Test void instructorPrivilegesDeniedWithoutBindingAndAfterUnlink() {
        String name=account(AccountRole.INSTRUCTOR);var principal=principal(name);
        assertThrows(AccessDeniedException.class,()->authorization.requireAssignedOffering(context(principal),1L));
        Long id=instructor();db.jdbc().sql("update public.instructor set account_id=:account where id=:id").param("account",principal.accountId()).param("id",id).update();
        var bound=principal(name);assertEquals(id,bound.instructorId());
        db.jdbc().sql("update public.instructor set account_id=null where id=:id").param("id",id).update();
        assertThrows(AccessDeniedException.class,()->authorization.requireAssignedOffering(context(bound),1L));
    }
    @Test void realAdminProvisioningBindsInstructorAndRollsBackOnInvalidReference() {
        var admin=principal(account(AccountRole.ADMIN));
        var provisioning=new AccountProvisioningService(c->{authorization.requireAdmin(c);},store,passwords,db.bean(PlatformTransactionManager.class));
        Long instructor=instructor();String name="provision-"+token();
        Long account=provisioning.provision(context(admin),name,"test-only",null,AccountRole.INSTRUCTOR,instructor);
        assertEquals(account,db.jdbc().sql("select account_id from public.instructor where id=:id").param("id",instructor).query(Long.class).single());
        String failed="rollback-"+token();
        assertThrows(IllegalArgumentException.class,()->provisioning.provision(context(admin),failed,"test-only",null,AccountRole.INSTRUCTOR,Long.MAX_VALUE));
        assertEquals(0L,db.jdbc().sql("select count(*) from public.account where username_normalized=:name").param("name",failed).query(Long.class).single());
    }
}

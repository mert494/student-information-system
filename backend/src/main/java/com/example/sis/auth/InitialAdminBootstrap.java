package com.example.sis.auth;

import org.springframework.boot.autoconfigure.condition.ConditionalOnNotWebApplication;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;

/** #52 AD-RUNTIME-03: trusted non-web operator context only; never an HTTP capability. */
@Service
@Profile("postgres & operator")
@ConditionalOnNotWebApplication
public class InitialAdminBootstrap {
    public static final class AdminAlreadyExists extends RuntimeException { }
    public static final class DatabaseNotFresh extends RuntimeException { }
    private static final java.util.List<String> DEMO_TABLES=java.util.List.of(
            "academic_term","account","course","course_offering","department",
            "enrollment","instructor","session","student");
    private final JdbcClient jdbc;
    private final AccountSessionStore store;
    private final PasswordHashing passwords;
    private final TransactionTemplate tx;
    public InitialAdminBootstrap(JdbcClient jdbc,AccountSessionStore store,PasswordHashing passwords,PlatformTransactionManager manager) {
        this.jdbc=jdbc;this.store=store;this.passwords=passwords;tx=new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public Long create(String username,String password) {
        return tx.execute(status->{
            // Two-int application namespace/purpose; transaction releases the lock on commit/rollback.
            jdbc.sql("select pg_advisory_xact_lock(:namespace,:purpose)").param("namespace",0x534953).param("purpose",1)
                    .query((row,index)->true).single();
            if(jdbc.sql("select exists(select 1 from public.account where role='ADMIN')").query(Boolean.class).single())
                throw new AdminAlreadyExists(); // includes INACTIVE ADMINs; never reset/regrant implicitly
            return store.provision(UsernameNormalization.normalize(username),passwords.hash(password),null,AccountRole.ADMIN);
        }); // Account ID escapes only after commit; the existing repository owns the write.
    }
    /** JDBC-only adapter must complete preflight first. The guard revalidates the target,
     * permissions, exact schema/checksums and maintenance exclusion on this transaction's
     * JdbcClient. No production guard is wired until the remaining A2 decisions exist.
     */
    public Long createFreshDemo(String username,String password,DemoAdminTransactionGuard guard) {
        if(jdbc.sql("select exists(select 1 from public.flyway_schema_history where version='7')").query(Boolean.class).single())
            throw new IllegalStateException("V7 requires the separately reviewed lock plan; legacy nine-table path denied");
        return createFreshDemo(username,password,guard,false);
    }
    /** UNAPPROVED V7 LOCK PROPOSAL, isolated rehearsal only; no CLI invokes it.
     * Keep the nine-table relative order. Add history ACCESS SHARE, Grade SHARE
     * ROW EXCLUSIVE and audit ACCESS SHARE. Audit gets no write/MAINTAIN grants:
     * the locked empty Grade parent plus its RESTRICT FK excludes audit inserts.
     * Arda must approve this exact plan; E6 nonparticipant exclusion stays external.
     */
    public Long createFreshDemoV7ReviewCandidate(String username,String password,DemoAdminTransactionGuard guard) {
        return createFreshDemo(username,password,guard,true);
    }
    private Long createFreshDemo(String username,String password,DemoAdminTransactionGuard guard,boolean v7Review) {
        java.util.Objects.requireNonNull(guard);
        return tx.execute(status->{
            jdbc.sql("set local lock_timeout = '5s'").update();
            jdbc.sql("set local statement_timeout = '30s'").update();
            guard.validate(jdbc);
            jdbc.sql("select pg_advisory_xact_lock(:namespace,:purpose)")
                    .param("namespace",0x534953).param("purpose",1).query((row,index)->true).single();
            for(String table:DEMO_TABLES) {
                jdbc.sql("lock table public.\""+table+"\" in share row exclusive mode").update();
                if(v7Review && table.equals("enrollment")) {
                    jdbc.sql("lock table public.flyway_schema_history in access share mode").update();
                    jdbc.sql("lock table public.grade in share row exclusive mode").update();
                    jdbc.sql("lock table public.grade_audit in access share mode").update();
                }
            }
            guard.validate(jdbc);
            if(jdbc.sql("select exists(select 1 from public.account where role='ADMIN')")
                    .query(Boolean.class).single())throw new AdminAlreadyExists();
            for(String table:DEMO_TABLES)
                if(jdbc.sql("select exists(select 1 from public.\""+table+"\")")
                        .query(Boolean.class).single())throw new DatabaseNotFresh();
            if(v7Review)for(String table:java.util.List.of("grade","grade_audit"))
                if(jdbc.sql("select exists(select 1 from public.\""+table+"\")").query(Boolean.class).single())throw new DatabaseNotFresh();
            return store.provision(UsernameNormalization.normalize(username),passwords.hash(password),null,AccountRole.ADMIN);
        });
    }
}

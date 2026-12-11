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
}

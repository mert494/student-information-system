package com.example.sis.auth;

import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;

/** No Spring component: instantiated only by the guarded JDBC operator adapter. */
public final class DemoAdminVerifier {
    private final JdbcClient jdbc;
    private final AccountSessionStore store;
    private final PasswordHashing passwords;
    private final TransactionTemplate tx;
    public DemoAdminVerifier(JdbcClient jdbc,AccountSessionStore store,PasswordHashing passwords,
                             PlatformTransactionManager manager) {
        this.jdbc=jdbc;this.store=store;this.passwords=passwords;
        tx=new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        tx.setReadOnly(true);
    }
    public Optional<Long> verify(String username,String password,DemoAdminTransactionGuard guard) {
        Objects.requireNonNull(guard);
        return tx.execute(status->{
            // Enforce PostgreSQL transaction read-only, rather than relying on a JDBC hint.
            jdbc.sql("set transaction read only").update();
            guard.validate(jdbc);
            String normalized;
            try {normalized=UsernameNormalization.normalize(username);}
            catch(IllegalArgumentException invalid) {passwords.matches(password,null);return Optional.empty();}
            var account=store.demoVerificationAccount(normalized);
            boolean matching=passwords.matches(password,account.map(AccountSessionStore.Account::passwordHash).orElse(null));
            if(account.isEmpty())return Optional.empty();
            var found=account.get();
            Long instructor=store.instructor(found.id());
            return matching && "ACTIVE".equals(found.status()) && found.role()==AccountRole.ADMIN
                    && found.studentId()==null && instructor==null ? Optional.of(found.id()):Optional.empty();
        }); // No result leaves this boundary until the read-only transaction commits.
    }
}

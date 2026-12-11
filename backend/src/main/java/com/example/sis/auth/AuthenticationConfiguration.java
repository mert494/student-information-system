package com.example.sis.auth;
import java.time.Clock;
import org.springframework.context.annotation.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.security.access.AccessDeniedException;
/** Enable with SIS_AUTH_ENABLED=true plus postgres profile. Missing key/db wiring fails startup. */
@Configuration(proxyBeanMethods=false)
@ConditionalOnProperty(name="sis.auth.enabled",havingValue="true")
public class AuthenticationConfiguration {
    @Bean AccessTokens accessTokens(Environment environment) {
        if(!environment.acceptsProfiles(Profiles.of("postgres"))) throw new IllegalStateException("Authentication requires postgres profile");
        // Deliberately environment/secret-source only; no repository/config-file secret fallback.
        return new AccessTokens(System.getenv("SIS_AUTH_JWT_SECRET_BASE64"),Clock.systemUTC());
    }
    @Bean PasswordHashing passwordHashing() {return new PasswordHashing();}
    @Bean AccountSessionStore accountSessionStore(JdbcClient jdbc) {return new AccountSessionStore(jdbc);}
    @Bean AccountAuthenticationService accountAuthenticationService(AccountSessionStore store,PasswordHashing passwords,
            AccessTokens tokens,PlatformTransactionManager manager) {
        return new AccountAuthenticationService(store,passwords,tokens,Clock.systemUTC(),manager);
    }
    @Bean AccountAuthorizationService accountAuthorizationService(AccountSessionStore store,PlatformTransactionManager manager) {
        return new AccountAuthorizationService(store,Clock.systemUTC(),manager);
    }
    @Bean AccountProvisioningService accountProvisioningService(AccountSessionStore store,PasswordHashing passwords,
            PlatformTransactionManager manager,AccountAuthorizationService authorization) {
        return new AccountProvisioningService(context->{authorization.requireAdmin(context);},store,passwords,manager);
    }
}

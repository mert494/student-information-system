package com.example.sis.auth;
import java.time.*;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
/** Internal executable login/logout, no public routes or guessed request/response contracts. */
public final class AccountAuthenticationService {
    private final AccountSessionStore store; private final PasswordHashing passwords;
    private final AccessTokens tokens; private final Clock clock; private final TransactionTemplate tx;
    public AccountAuthenticationService(AccountSessionStore store,PasswordHashing passwords,AccessTokens tokens,
            Clock clock,PlatformTransactionManager manager) {
        this.store=store;this.passwords=passwords;this.tokens=tokens;this.clock=clock;
        tx=new TransactionTemplate(manager);tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public record LoginResult(String accessToken,AccountPrincipal principal) {
        @Override public String toString(){return "LoginResult[REDACTED]";}
    }
    public String login(String username,String password) {return loginSession(username,password).accessToken();}
    public LoginResult loginSession(String username,String password) {
        String key;
        try { key=UsernameNormalization.normalize(username); }
        catch(IllegalArgumentException invalid) { passwords.matches(password,null); throw new AuthenticationFailed(); }
        return tx.execute(status->{
            var account=store.account(key).orElse(null);
            boolean valid=passwords.matches(password,account==null?null:account.passwordHash());
            if(!valid || account==null || !"ACTIVE".equals(account.status())) throw new AuthenticationFailed();
            // Student status deliberately does not gate login. Account is the authentication identity.
            Instant created=clock.instant().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
            Long sid=store.createSession(account.id(),created,created.plus(AccessTokens.LIFETIME));
            return new LoginResult(tokens.issue(account.id(),sid,created),new AccountPrincipal(account.id(),sid,account.studentId(),account.role(),
                    account.role()==AccountRole.INSTRUCTOR?store.instructor(account.id()):null));
        }); // no token escapes before the server-side session commits
    }
    public AccountPrincipal authenticate(String token) {
        var claims=tokens.verify(token);
        return tx.execute(status->store.live(claims,clock.instant()).orElseThrow(AuthenticationFailed::new));
    }
    public void logout(String token) {
        var claims=tokens.verify(token);
        tx.executeWithoutResult(status->{
            var principal=store.live(claims,clock.instant()).orElseThrow(AuthenticationFailed::new);
            store.revoke(principal,clock.instant());
        });
    }
}

package com.example.sis.auth;
import java.time.*;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
/** JDBC account/session repository; callers own the enclosing transaction. */
public final class AccountSessionStore {
    private final JdbcClient jdbc;
    public AccountSessionStore(JdbcClient jdbc) {this.jdbc=jdbc;}
    public record Account(Long id,String passwordHash,String status,Long studentId,AccountRole role) {
        public Account {java.util.Objects.requireNonNull(role,"Persisted role is required");}
        @Override public String toString(){return "Account[REDACTED]";}
    }
    public Optional<Account> account(String username) {
        return jdbc.sql("select id,password_hash,status,student_id,role from public.account where username_normalized=:name for share")
            .param("name",username).query((rs,n)->new Account(rs.getLong("id"),rs.getString("password_hash"),
                    rs.getString("status"),rs.getObject("student_id",Long.class),AccountRole.valueOf(rs.getString("role")))).optional();
    }
    public Long instructor(Long account) {
        return jdbc.sql("select id from public.instructor where account_id=:account").param("account",account)
                .query(Long.class).optional().orElse(null);
    }
    /** Narrow nonlocking projection for the read-only demo verifier. Authentication keeps FOR SHARE. */
    Optional<Account> demoVerificationAccount(String username) {
        return jdbc.sql("select id,password_hash,status,student_id,role from public.account where username_normalized=:name")
            .param("name",username).query((rs,n)->new Account(rs.getLong("id"),rs.getString("password_hash"),
                    rs.getString("status"),rs.getObject("student_id",Long.class),AccountRole.valueOf(rs.getString("role")))).optional();
    }
    public Long createSession(Long account,Instant now,Instant expires) {
        return jdbc.sql("insert into public.session(account_id,created_at,expires_at) values (:account,:created,:expires) returning id")
            .param("account",account).param("created",now.atOffset(ZoneOffset.UTC)).param("expires",expires.atOffset(ZoneOffset.UTC)).query(Long.class).single();
    }
    private org.springframework.jdbc.core.RowMapper<AccountPrincipal> principalMapper() {
        return (rs,n)->new AccountPrincipal(rs.getLong("id"),rs.getLong("sid"),rs.getObject("student_id",Long.class),
                AccountRole.valueOf(rs.getString("role")),rs.getObject("instructor_id",Long.class));
    }
    public Optional<AccountPrincipal> live(AccessTokens.Claims claims,Instant now) {
        return jdbc.sql("""
                select a.id,s.id as sid,a.student_id,a.role,i.id as instructor_id from public.session s
                join public.account a on a.id=s.account_id left join public.instructor i on i.account_id=a.id
                where s.id=:sid and a.id=:account and a.status='ACTIVE' and s.revoked_at is null
                and s.created_at=:created and s.expires_at=:expires and s.expires_at>:now
                """).param("sid",claims.sid()).param("account",claims.account())
                .param("created",claims.created().atOffset(ZoneOffset.UTC)).param("expires",claims.expires().atOffset(ZoneOffset.UTC))
                .param("now",now.atOffset(ZoneOffset.UTC)).query(principalMapper()).optional();
    }
    /** Recheck and protect Account role/status and Session until the caller transaction ends.
     * Instructor binding changes also lock its Account via controlled provisioning.
     */
    public Optional<AccountPrincipal> current(AccountPrincipal reference,Instant now) {
        return jdbc.sql("""
                select a.id,s.id as sid,a.student_id,a.role,i.id as instructor_id from public.session s
                join public.account a on a.id=s.account_id left join public.instructor i on i.account_id=a.id
                where s.id=:sid and a.id=:account and a.status='ACTIVE' and s.revoked_at is null
                and s.created_at<=:now and s.expires_at>:now for share of a,s
                """).param("sid",reference.sessionId()).param("account",reference.accountId())
                .param("now",now.atOffset(ZoneOffset.UTC)).query(principalMapper()).optional().map(current -> {
                    Long binding=current.instructorId();
                    if(binding!=null) {
                        binding=jdbc.sql("select id from public.instructor where id=:id and account_id=:account for share")
                                .param("id",binding).param("account",current.accountId()).query(Long.class).optional().orElse(null);
                    }
                    return new AccountPrincipal(current.accountId(),current.sessionId(),current.studentId(),current.role(),binding);
                });
    }
    public boolean assignedOffering(Long offering,Long instructor) {
        return jdbc.sql("select id from public.course_offering where id=:offering and instructor_id=:instructor for share")
                .param("offering",offering).param("instructor",instructor).query(Long.class).optional().isPresent();
    }
    public void revoke(AccountPrincipal principal,Instant now) {
        jdbc.sql("update public.session set revoked_at=coalesce(revoked_at,:now) where id=:sid and account_id=:account")
            .param("now",now.atOffset(ZoneOffset.UTC)).param("sid",principal.sessionId()).param("account",principal.accountId()).update();
    }
    Long provision(String username,String hash,Long student,AccountRole role) {
        return jdbc.sql("insert into public.account(username_normalized,password_hash,status,student_id,role) values (:name,:hash,'ACTIVE',:student,:role) returning id")
            .param("name",username).param("hash",hash).param("student",student,java.sql.Types.BIGINT).param("role",role.name()).query(Long.class).single();
    }
    void bindInstructor(Long account,Long instructor) {
        int changed=jdbc.sql("update public.instructor set account_id=:account where id=:instructor and account_id is null")
                .param("account",account).param("instructor",instructor).update();
        if(changed!=1)throw new IllegalArgumentException("Instructor must exist and have no Account binding");
    }
}

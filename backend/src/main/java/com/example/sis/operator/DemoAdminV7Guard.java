package com.example.sis.operator;

import com.example.sis.auth.DemoAdminTransactionGuard;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Candidate authority checks, unwired from all CLI/operator entry points. */
public final class DemoAdminV7Guard implements DemoAdminTransactionGuard {
    private final DemoAdminTrustedSchema schema;
    private final DemoAdminResourceAttestation attestation;
    private final byte[] witness,signature;
    private final String target,role,login;
    public DemoAdminV7Guard(DemoAdminTrustedSchema schema,DemoAdminResourceAttestation attestation,byte[] witness,byte[] signature,String target,String role,String login) {
        this.schema=Objects.requireNonNull(schema);this.attestation=Objects.requireNonNull(attestation);this.witness=witness.clone();this.signature=signature.clone();
        this.target=DemoAdminPreflight.canonicalTarget(target);this.role=Objects.requireNonNull(role);this.login=Objects.requireNonNull(login);
    }
    @Override public void validate(JdbcClient jdbc) {
        var identity=attestation.verify(witness,signature); // rechecked inside every protected transaction
        if(!target.equals(identity.jdbcTarget()))deny();
        jdbc.sql("select 1").query(Integer.class).single();
        var actual=jdbc.sql("select current_database(),system_identifier::text,current_setting('server_version_num')::int,pg_is_in_recovery() from pg_control_system()")
            .query((rs,n)->List.of(rs.getString(1),rs.getString(2),rs.getInt(3),rs.getBoolean(4))).single();
        if(!actual.equals(List.of(identity.database(),identity.systemIdentifier(),identity.serverVersion(),false)))deny();
        var roles=jdbc.sql("""
                select current_user::text,session_user::text,
                exists(select 1 from pg_roles where rolname in(current_user,session_user) and (rolsuper or rolbypassrls or rolcreaterole or rolcreatedb or rolreplication)),
                has_schema_privilege(current_user,'public','CREATE') or has_schema_privilege(current_user,'sis_technical','CREATE')
                """).query((rs,n)->List.of(rs.getString(1),rs.getString(2),rs.getBoolean(3),rs.getBoolean(4))).single();
        if(!roles.equals(List.of(role,login,false,false)))deny();
        if(!jdbc.sql("""
                select exists(select 1 from pg_event_trigger e join pg_proc p on p.oid=e.evtfoid
                where e.evtname='sis_require_migration_lease' and e.evtevent='ddl_command_start' and e.evtenabled='O'
                and p.oid='public.require_migration_lease()'::regprocedure and e.evtowner=p.proowner
                and pg_get_userbyid(p.proowner) not in(current_user,session_user)
                and not exists(select 1 from aclexplode(coalesce(p.proacl,acldefault('f',p.proowner))) a where a.grantee=0))
                """).query(Boolean.class).single())deny();
        String coordinator=com.example.sis.auth.DemoAdminV7Locks.COORDINATOR;
        if(!jdbc.sql("select exists(select 1 from pg_roles where rolname=:role and not (rolsuper or rolcanlogin or rolbypassrls or rolcreaterole or rolcreatedb or rolreplication))")
                .param("role",coordinator).query(Boolean.class).single())deny();
        if(!jdbc.sql("select exists(select 1 from pg_auth_members where roleid=(select oid from pg_roles where rolname=:role) and member=(select oid from pg_roles where rolname=session_user) and set_option and not inherit_option and not admin_option)")
                .param("role",coordinator).query(Boolean.class).single())deny();
        for(String table:com.example.sis.auth.DemoAdminV7Locks.TABLES) {
            if(!jdbc.sql("select has_table_privilege(:role,:table,'SELECT') and has_table_privilege(:role,:table,'MAINTAIN') and not has_table_privilege(:role,:table,'UPDATE,DELETE,TRUNCATE,REFERENCES,TRIGGER') and has_table_privilege(:role,:table,'INSERT')=(:table='public.account')")
                    .param("role",coordinator).param("table","public."+table).query(Boolean.class).single())deny();
        }
        if(!jdbc.sql("select has_sequence_privilege(:role,'public.account_id_seq','USAGE') and not has_sequence_privilege(:role,'public.account_id_seq','UPDATE')")
                .param("role",coordinator).query(Boolean.class).single())deny();
        if(jdbc.sql("select has_schema_privilege(:role,'public','CREATE') or has_schema_privilege(:role,'sis_technical','CREATE') or has_database_privilege(:role,current_database(),'CREATE,TEMP')")
                .param("role",coordinator).query(Boolean.class).single())deny();
        if(!jdbc.sql("select current_schema()='public' and current_setting('session_replication_role')='origin' and not has_parameter_privilege(current_user,'session_replication_role','SET') and not has_database_privilege(current_user,current_database(),'CREATE,TEMP')").query(Boolean.class).single())deny();
        if(jdbc.sql("select exists(select 1 from pg_class where relnamespace in('public'::regnamespace,'sis_technical'::regnamespace) and relowner=(select oid from pg_roles where rolname=current_user))").query(Boolean.class).single())deny();
        if(jdbc.sql("select exists(select 1 from pg_trigger where tgrelid='public.grade_audit'::regclass and tgname='grade_audit_append_only' and not tgisinternal and tgenabled='O')").query(Boolean.class).single()!=true)deny();
        for(String privilege:List.of("UPDATE","DELETE","TRUNCATE","MAINTAIN"))
            if(jdbc.sql("select has_table_privilege(:role,'public.grade_audit',:privilege)").param("role",role).param("privilege",privilege).query(Boolean.class).single())deny();
        if(!jdbc.sql("select has_table_privilege('sis_grade_runtime','public.grade_audit','SELECT') and has_table_privilege('sis_grade_runtime','public.grade_audit','INSERT') and not has_table_privilege('sis_grade_runtime','public.grade_audit','UPDATE,DELETE,TRUNCATE,MAINTAIN')").query(Boolean.class).single())deny();
        schema.validate(jdbc);
    }
    public void preflight(javax.sql.DataSource data,String configuredTarget) {
        if(!target.equals(DemoAdminPreflight.canonicalTarget(configuredTarget)))deny();
        var tx=new org.springframework.transaction.support.TransactionTemplate(new org.springframework.jdbc.support.JdbcTransactionManager(data));
        tx.setReadOnly(true);tx.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ);
        tx.executeWithoutResult(s->{
            var connection=org.springframework.jdbc.datasource.DataSourceUtils.getConnection(data);
            try {if(!target.equals(DemoAdminPreflight.canonicalTarget(connection.getMetaData().getURL())))deny();}
            catch(java.sql.SQLException error){deny();}finally{org.springframework.jdbc.datasource.DataSourceUtils.releaseConnection(connection,data);}
            validate(JdbcClient.create(data));
        });
    }
    private static void deny(){throw new IllegalArgumentException("S404_V7_PREFLIGHT_DENIED");}
}

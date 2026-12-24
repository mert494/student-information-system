package com.example.sis.operator;

import java.util.*;
import javax.sql.DataSource;
import com.example.sis.auth.DemoAdminTransactionGuard;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Structural diagnostic candidate, never a substitute for DemoAdminV7Guard's
 * independent attestation and v2 authority manifest. Never instantiated by the CLI.
 * Expected values are
 * trusted version-controlled review inputs, never inferred from the operator's target.
 */
public final class DemoAdminPreflight implements DemoAdminTransactionGuard {
    public record Expected(String jdbcTarget,String database,String server,int serverVersion,
                           String metadataSha256,List<String> migrationRows) {
        public Expected {migrationRows=List.copyOf(migrationRows);}
        @Override public String toString(){return "Expected[REDACTED]";}
    }
    private final Expected expected;
    public DemoAdminPreflight(Expected expected) {this.expected=Objects.requireNonNull(expected);}
    public static String canonicalTarget(String value) {
        if(value==null || !value.matches("jdbc:postgresql://[a-zA-Z0-9.-]+:[0-9]{1,5}/[a-zA-Z0-9_]+"))
            throw new IllegalArgumentException("Ambiguous JDBC target");
        int colon=value.lastIndexOf(':');int slash=value.indexOf('/',colon);
        int port=Integer.parseInt(value.substring(colon+1,slash));
        if(port<1 || port>65535 || !Integer.toString(port).equals(value.substring(colon+1,slash)))
            throw new IllegalArgumentException("Noncanonical JDBC port");
        if(!value.equals(value.toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("Noncanonical JDBC target");
        return value;
    }
    public void preflight(DataSource datasource,String configuredTarget) {
        if(!canonicalTarget(configuredTarget).equals(canonicalTarget(expected.jdbcTarget())))deny();
        var tx=new TransactionTemplate(new JdbcTransactionManager(datasource));
        tx.setReadOnly(true);tx.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        tx.executeWithoutResult(status->{
            var connection=org.springframework.jdbc.datasource.DataSourceUtils.getConnection(datasource);
            try {if(!canonicalTarget(connection.getMetaData().getURL()).equals(configuredTarget))deny();}
            catch(java.sql.SQLException failure) {throw new IllegalArgumentException("DEMO_ADMIN_PREFLIGHT_DENIED");}
            finally {org.springframework.jdbc.datasource.DataSourceUtils.releaseConnection(connection,datasource);}
            var jdbc=JdbcClient.create(datasource);
            jdbc.sql("set transaction read only").update();
            jdbc.sql("set local statement_timeout = '30s'").update();
            validate(jdbc);
        });
    }
    @Override public void validate(JdbcClient jdbc) {
        if(jdbc.sql("select exists(select 1 from pg_roles where rolname in(current_user,session_user) and (rolsuper or rolbypassrls))").query(Boolean.class).single())deny();
        var actual=jdbc.sql("select current_database(),system_identifier::text,current_setting('server_version_num')::int,pg_is_in_recovery() from pg_control_system()")
                .query((rs,n)->List.of(rs.getString(1),rs.getString(2),rs.getInt(3),rs.getBoolean(4))).single();
        if(!actual.equals(List.of(expected.database(),expected.server(),expected.serverVersion(),false)))deny();
        if(!jdbc.sql("select current_schema()='public'").query(Boolean.class).single())deny();
        if(!jdbc.sql("select has_schema_privilege(current_user,'public','USAGE') and has_schema_privilege(current_user,'sis_technical','USAGE')")
                .query(Boolean.class).single())deny();
        if(!jdbc.sql("select bool_and(has_table_privilege(current_user,c.oid,'SELECT')) from pg_class c join pg_namespace n on n.oid=c.relnamespace where n.nspname in ('public','sis_technical') and c.relkind='r'")
                .query(Boolean.class).single())deny();
        var history=jdbc.sql("select version||':'||checksum||':'||success::text from public.flyway_schema_history where version is not null order by installed_rank")
                .query(String.class).list();
        if(!expected.migrationRows().equals(DemoAdminTrustedSchema.V7_HISTORY) || !history.equals(expected.migrationRows()))deny();
        if(jdbc.sql("select count(*) from public.flyway_schema_history").query(Long.class).single()!=7L)deny();
        if(!DemoAdminMetadata.sha256(DemoAdminMetadata.canonical(jdbc)).equals(expected.metadataSha256()))deny();
    }
    private static void deny() {throw new IllegalArgumentException("DEMO_ADMIN_PREFLIGHT_DENIED");}
}

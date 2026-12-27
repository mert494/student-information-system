package com.example.sis.auth;

import static org.junit.jupiter.api.Assertions.*;
import com.example.sis.SisFoundationApplication;
import java.nio.file.*;
import java.sql.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;

/** S4-04 E6: real PostgreSQL, V1-V7 and the real application configuration; sessions and processes are really killed. */
@Timeout(value=90,threadMode=Timeout.ThreadMode.SEPARATE_THREAD)
class MigrationLeasePersistenceCheck {
    static final String KEY="l.locktype='advisory' and l.classid="+0x534953+" and l.objid=1 and l.objsubid=2 and l.database=(select oid from pg_database where datname=current_database())";
    static final String HELD="exists(select 1 from pg_locks l where l.granted and "+KEY+")";
    static final String WAITING="exists(select 1 from pg_locks l where not l.granted and "+KEY+")";
    static final String SLEEPING="exists(select 1 from pg_stat_activity a where a.datname=current_database() and a.state='active' and a.query like '%pg_sleep%' and a.pid<>pg_backend_pid())";
    static final String KILL="select count(*) from (select pg_terminate_backend(a.pid) from pg_stat_activity a where a.datname=current_database() and a.query like '%pg_sleep%' and a.pid<>pg_backend_pid()) killed";
    static final String GUARD="DDL requires the SIS migration lease";
    @TempDir Path extra;
    final String declared=System.getenv("SIS_MIGRATION_LEASE_URL"),user=System.getenv("SPRING_DATASOURCE_USERNAME"),password=System.getenv("SPRING_DATASOURCE_PASSWORD");
    String url;Connection sql;

    @BeforeEach void database(TestInfo test) throws Exception {
        assertTrue(declared!=null&&declared.matches("jdbc:postgresql://127\\.0\\.0\\.1:\\d+/sis_lease_[0-9a-f]+"),"only a new disposable loopback database is allowed");
        url=declared;com.example.sis.persistence.PostgresTestAccounts.useOnly(url,user,password);
        // The declared CI database gets V1-V7 only; cases with a probe migration use their own new database.
        if(!test.getTags().contains("declared-database")) {
            String name="sis_leasecase_"+UUID.randomUUID().toString().replace("-","");
            try(var admin=connect();var s=admin.createStatement()) {s.execute("create database "+name);s.execute("grant create on database "+name+" to sis_s404_schema_owner");
                s.execute("revoke all on database "+name+" from public");s.execute("grant connect on database "+name+" to sis_app_runtime,sis_s404_migrator");}
            url=declared.substring(0,declared.lastIndexOf('/')+1)+name;
            // The runner created the roles and prepared the declared database; a new one needs the same schema owner.
            try(var admin=connect();var s=admin.createStatement()) {s.execute("alter schema public owner to sis_s404_schema_owner");}
            com.example.sis.persistence.PostgresTestAccounts.useOnly(url,user,password);
        }
        sql=connect();
    }
    @AfterEach void close() throws Exception {if(sql!=null)sql.close();}

    Connection connect() throws SQLException {return DriverManager.getConnection(url,user,password);}
    String one(String query) throws SQLException {try(var s=sql.createStatement();var r=s.executeQuery(query)) {assertTrue(r.next());return r.getString(1);}}
    void await(String condition) throws Exception {
        long end=System.nanoTime()+Duration.ofSeconds(40).toNanos();
        while(!"t".equals(one("select "+condition))) {assertTrue(System.nanoTime()<end,"not reached: "+condition);Thread.sleep(50);}
    }
    void probe(int seconds) throws Exception {probe("",seconds);}
    void probe(String setting,int seconds) throws Exception {
        Files.writeString(extra.resolve("V900__probe.sql"),setting+"create table public.lease_probe_a(id int);\nselect pg_sleep("+seconds+");\ncreate table public.lease_probe_b(id int);\n");
    }
    /** Credentials come only from the environment. */
    String[] arguments() {
        return new String[]{"--spring.profiles.active=postgres","--spring.main.banner-mode=off","--spring.main.web-application-type=none",
                "--spring.datasource.url="+url,"--spring.flyway.locations=classpath:db/migration,filesystem:"+extra.toAbsolutePath()};
    }
    CompletableFuture<ConfigurableApplicationContext> application() {
        return background(()->com.example.sis.persistence.PostgresTestAccounts.application(SisFoundationApplication.class).web(WebApplicationType.NONE).run(arguments()));
    }
    static <T> CompletableFuture<T> background(Callable<T> work) {
        var result=new CompletableFuture<T>();
        var thread=new Thread(()->{try {result.complete(work.call());} catch(Throwable error) {result.completeExceptionally(error);}},"lease-case");
        thread.setDaemon(true);thread.start();return result;
    }
    static void starts(CompletableFuture<ConfigurableApplicationContext> application) throws Exception {application.get(60,TimeUnit.SECONDS).close();}
    Process process() throws Exception {
        var command=new ArrayList<>(List.of(Path.of(System.getProperty("java.home"),"bin","java").toString(),"-cp",System.getProperty("java.class.path"),SisFoundationApplication.class.getName()));
        command.addAll(List.of(arguments()));
        var process=new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
        process.environment().put("SPRING_DATASOURCE_USERNAME","sis_app_runtime");
        process.environment().put("SPRING_DATASOURCE_PASSWORD",System.getenv("SIS_APP_RUNTIME_PASSWORD"));
        return process.start();
    }
    /** The exact lock of InitialAdminBootstrap. */
    boolean provisioningCanLock(String timeout) throws SQLException {
        try(var c=connect();var s=c.createStatement()) {
            c.setAutoCommit(false);s.execute("set local lock_timeout='"+timeout+"'");
            try {s.execute("select pg_advisory_xact_lock("+0x534953+",1)");return true;}
            catch(SQLException e) {assertEquals("55P03",e.getSQLState());return false;}
            finally {c.rollback();}
        }
    }
    void probeApplied(boolean expected) throws SQLException {
        assertEquals("7",one("select count(*) from public.flyway_schema_history where success and version::int<=7"));
        String actual=one("select concat_ws(',',(select count(*) from public.flyway_schema_history where version='900' and success),to_regclass('public.lease_probe_a') is not null,to_regclass('public.lease_probe_b') is not null)");
        assertEquals(expected?"1,t,t":"0,f,f",actual,"history and schema must agree, without a partial migration");
    }
    /** 42501 is also the code of ordinary privilege errors, so the message tells which control refused the statement. */
    void refused(Connection connection,String statement,boolean byGuard) {
        var error=assertThrows(SQLException.class,()->{try(var s=connection.createStatement()) {s.execute(statement);}},statement);
        assertEquals("42501",error.getSQLState(),statement);assertEquals(byGuard,error.getMessage().contains(GUARD),statement);
    }
    /** False where the server platform refuses the setting (F103-1). Linux, which CI and the deployment use, must support it. */
    boolean serverDetectsLostClients() throws SQLException {
        boolean supported=true;
        try(var c=connect();var s=c.createStatement()) {s.execute("set client_connection_check_interval='1s'");}
        catch(SQLException error) {assertEquals("22023",error.getSQLState());supported=false;}
        assertTrue(supported||!one("select version()").contains("linux"),"early detection must not disappear on Linux");
        return supported;
    }
    /** Kills the migrating process while another participant already waits for the lease. That participant must never meet the old DDL or a part of it. */
    void killedProcess(String setting,int seconds,boolean detectedEarly) throws Exception {
        probe(setting,seconds);var process=process();
        try {
            await(SLEEPING);assertEquals("t",one("select "+HELD));
            var next=background(()->{try(var c=connect();var s=c.createStatement()) {
                c.setAutoCommit(false);s.execute("set local lock_timeout='60s'");s.execute("select pg_advisory_xact_lock("+0x534953+",1)");
                try(var r=s.executeQuery("select concat_ws(',',"+SLEEPING+",(select count(*) from public.flyway_schema_history where version='900'),to_regclass('public.lease_probe_a') is not null,to_regclass('public.lease_probe_b') is not null)")) {
                    assertTrue(r.next());return r.getString(1);
                } finally {c.rollback();}
            }});
            await(WAITING);process.destroyForcibly();assertTrue(process.waitFor(10,TimeUnit.SECONDS));long lost=System.nanoTime();
            if(!detectedEarly) {
                Thread.sleep(3000); // three times the interval that a supporting server would use
                assertEquals("t",one("select "+SLEEPING),"the statement of the dead client still runs");
                assertFalse(next.isDone());assertFalse(provisioningCanLock("300ms"));
            }
            assertEquals("f,0,f,f",next.get(45,TimeUnit.SECONDS),"the lease must open only after the DDL ended and was rolled back");
            if(detectedEarly)assertTrue(Duration.ofNanos(System.nanoTime()-lost).toSeconds()<15,"PostgreSQL must notice the lost client before the statement ends");
            assertEquals("f",one("select "+SLEEPING));probeApplied(false);assertTrue(provisioningCanLock("300ms"));
        } finally {process.destroyForcibly();}
        probe(0);starts(application());probeApplied(true);
    }
    void installGuard() throws Exception {
        starts(application()); // the guard follows V1-V7: Flyway refuses a schema that is not empty and has no history
        try(var s=sql.createStatement()) {s.execute(Files.readString(Path.of("..","scripts","require_migration_lease.sql")));}
    }

    @Test void leaseHistoryLockAndMigrationShareOneSession() throws Exception {
        probe(3);var application=application();await(SLEEPING);
        assertEquals("1",one("select count(*) from pg_stat_activity a where a.datname=current_database() and a.pid<>pg_backend_pid()"));
        assertEquals("ExclusiveLock",one("select l.mode from pg_locks l join pg_stat_activity a using(pid) where l.granted and a.query like '%pg_sleep%' and a.pid<>pg_backend_pid() and "+KEY));
        assertEquals("1",one("select count(*) from pg_locks l join pg_stat_activity a using(pid) where l.granted and l.locktype='advisory' and l.objsubid=1 and a.datname=current_database() and a.query like '%pg_sleep%' and a.pid<>pg_backend_pid()"),"Flyway history lock");
        assertFalse(provisioningCanLock("300ms"));
        var context=application.get(60,TimeUnit.SECONDS);
        try {probeApplied(true);assertEquals("0",one("select count(*) from pg_locks where locktype='advisory' and database=(select oid from pg_database where datname=current_database())"));assertTrue(provisioningCanLock("300ms"));}
        finally {context.close();}
    }
    @Test void realProvisioningWaitsForTheMigrationAndThenSucceeds() throws Exception {
        probe(3);var application=application();await(SLEEPING);
        var data=new DriverManagerDataSource(url,user,password);var jdbc=JdbcClient.create(data);
        var admin=background(()->new InitialAdminBootstrap(jdbc,new AccountSessionStore(jdbc),new PasswordHashing(),new JdbcTransactionManager(data)).create("lease-admin",UUID.randomUUID().toString()));
        await(WAITING);assertFalse(admin.isDone());assertEquals("0",one("select count(*) from public.account"));
        starts(application);assertNotNull(admin.get(30,TimeUnit.SECONDS));probeApplied(true);
        assertEquals("1",one("select count(*) from public.account where role='ADMIN'"));
    }
    @Test @Tag("declared-database") void migrationWaitsWhileProvisioningHoldsTheLock() throws Exception {
        try(var provisioning=connect();var s=provisioning.createStatement()) {
            provisioning.setAutoCommit(false);s.execute("select pg_advisory_xact_lock("+0x534953+",1)");
            var application=application();await(WAITING);Thread.sleep(1500);assertFalse(application.isDone());
            assertEquals("0",one("select count(*) from pg_tables where schemaname not in ('pg_catalog','information_schema')"));
            provisioning.commit();starts(application);
        }
        assertEquals("7",one("select count(*) from public.flyway_schema_history where success"));
    }
    @Test void lostSessionStopsTheApplicationProcessAndRollsBack() throws Exception {
        probe(30);var process=process();
        try {
            await(SLEEPING);assertEquals("1",one(KILL));
            assertTrue(process.waitFor(30,TimeUnit.SECONDS),"application did not stop after losing the lease");assertEquals(1,process.exitValue());
        } finally {process.destroyForcibly();}
        await("not "+HELD);probeApplied(false);assertTrue(provisioningCanLock("300ms"));
        probe(0);starts(application());probeApplied(true);
    }
    @Test void lostSessionLeavesNoLeaseEvenIfTheProcessSurvives() throws Exception {
        probe(30);var application=application();await(SLEEPING);assertEquals("1",one(KILL));
        assertThrows(ExecutionException.class,()->application.get(30,TimeUnit.SECONDS).close());
        assertEquals("0",one("select count(*) from pg_stat_activity a where a.datname=current_database() and a.pid<>pg_backend_pid()"));
        probeApplied(false);assertTrue(provisioningCanLock("300ms"));
    }
    @Test void killedProcessAbortsItsDdlBeforeTheLeaseOpens() throws Exception {
        boolean detected=serverDetectsLostClients();killedProcess("",detected?60:15,detected);
    }
    /** The fallback of F103-1 on every platform: the migration switches the early detection off, as on a server that refuses it. */
    @Test void withoutEarlyDetectionTheLeaseStaysHeldUntilTheDdlOfAKilledProcessEnds() throws Exception {
        killedProcess("set client_connection_check_interval=0;\n",15,false);
    }
    @Test void twoDeploymentsMigrateOneAfterTheOther() throws Exception {
        probe(2);var first=application();await(SLEEPING);var second=application();await(WAITING);
        starts(first);starts(second);probeApplied(true);
        assertEquals("8",one("select count(*) from public.flyway_schema_history"));
    }
    @Test void queuedProvisionerGivesUpAndMigrationStillCompletes() throws Exception {
        probe(0);
        try(var holder=connect();var s=holder.createStatement()) {
            s.execute("select pg_advisory_lock("+0x534953+",1)");
            var provisioner=background(()->provisioningCanLock("5s"));await(WAITING);var application=application();
            assertFalse(provisioner.get(15,TimeUnit.SECONDS));s.execute("select pg_advisory_unlock("+0x534953+",1)");starts(application);probeApplied(true);
        }
    }
    @Test void databaseGuardRefusesDdlWithoutTheLeaseAndFlywayStillMigrates() throws Exception {
        installGuard();probe(0);starts(application());probeApplied(true);
        for(String ddl:List.of("create table public.intruder(id int)","create schema intruder","alter table public.grade_audit disable trigger grade_audit_append_only","drop table public.lease_probe_a",
                "grant delete on public.grade_audit to sis_grade_runtime","create or replace function public.reject_grade_audit_mutation() returns trigger language plpgsql as 'begin return null; end'",
                "drop function public.require_migration_lease() cascade"))refused(sql,ddl,true);
        probeApplied(true);
        try(var shared=connect();var s=shared.createStatement()) {s.execute("select pg_advisory_lock_shared("+0x534953+",1)");refused(shared,"create table public.intruder(id int)",true);}
    }
    @Test void nonSuperuserOwnerCannotSwitchTheGuardOff() throws Exception {
        installGuard();String role="sis_lease_owner_"+UUID.randomUUID().toString().replace("-",""),secret=UUID.randomUUID().toString();
        try(var s=sql.createStatement()) {s.execute("create role "+role+" login nosuperuser nobypassrls password '"+secret+"'");s.execute("alter database "+url.substring(url.lastIndexOf('/')+1)+" owner to "+role);}
        try(var owner=DriverManager.getConnection(url,role,secret)) {
            for(String statement:List.of("create table public.intruder(id int)","drop function public.require_migration_lease() cascade"))refused(owner,statement,true);
            for(String statement:List.of("alter event trigger sis_require_migration_lease disable","drop event trigger sis_require_migration_lease","set event_triggers=off","set session_replication_role=replica"))refused(owner,statement,false);
        }
        assertEquals("O",one("select evtenabled from pg_event_trigger where evtname='sis_require_migration_lease'"));
    }
}

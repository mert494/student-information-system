package com.example.sis.persistence;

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

/** S4-04 E6: real PostgreSQL and the real application configuration; sessions and processes are really killed. */
@Timeout(value=90,threadMode=Timeout.ThreadMode.SEPARATE_THREAD)
class MigrationLeasePersistenceCheck {
    static final String LEASED="exists(select 1 from pg_locks l where l.pid=a.pid and l.locktype='advisory' and l.granted and l.mode='ShareLock' and l.classid=5458259 and l.objid=1 and l.objsubid=2)";
    static final String HELD="exists(select 1 from pg_locks where locktype='advisory' and classid=5458259 and database=(select oid from pg_database where datname=current_database()))";
    static final String SLEEPING="a.datname=current_database() and a.state='active' and a.query like '%pg_sleep%' and a.pid<>pg_backend_pid()";
    @TempDir Path extra;
    String server,user,password,url;Connection sql;

    @BeforeEach void database() throws Exception {
        assertEquals("yes",System.getenv("SIS_LEASE_TEST_DISPOSABLE"));
        server=System.getenv("SIS_LEASE_TEST_SERVER");assertTrue(server.startsWith("jdbc:postgresql://127.0.0.1:"));
        user=System.getenv("SIS_LEASE_TEST_USER");password=System.getenv("SIS_LEASE_TEST_PASSWORD");
        String name="sis_lease_"+UUID.randomUUID().toString().replace("-","");
        try(var admin=DriverManager.getConnection(server+"/postgres",user,password);var s=admin.createStatement()) {s.execute("create database "+name);}
        url=server+"/"+name;sql=connect();
    }
    @AfterEach void close() throws Exception {sql.close();}

    Connection connect() throws SQLException {return DriverManager.getConnection(url,user,password);}
    String one(String query) throws SQLException {try(var s=sql.createStatement();var r=s.executeQuery(query)) {assertTrue(r.next());return r.getString(1);}}
    void run(String statement) throws SQLException {try(var s=sql.createStatement()) {s.execute(statement);}}
    void await(String condition) throws Exception {
        long end=System.nanoTime()+Duration.ofSeconds(40).toNanos();
        while(!"t".equals(one("select "+condition))) {assertTrue(System.nanoTime()<end,"not reached: "+condition);Thread.sleep(50);}
    }
    void slowMigration(int seconds) throws Exception {
        Files.writeString(extra.resolve("V900__slow_probe.sql"),"create table public.lease_probe_a(id int);\nselect pg_sleep("+seconds+");\ncreate table public.lease_probe_b(id int);\n");
    }
    String[] arguments() {
        return new String[]{"--spring.profiles.active=postgres","--spring.main.banner-mode=off","--spring.datasource.url="+url,"--spring.datasource.username="+user,
                "--spring.datasource.password="+password,"--spring.flyway.locations=classpath:db/migration,filesystem:"+extra.toAbsolutePath()};
    }
    CompletableFuture<ConfigurableApplicationContext> application() {
        return CompletableFuture.supplyAsync(()->new SpringApplicationBuilder(SisFoundationApplication.class).web(WebApplicationType.NONE).run(arguments()),
                task->{var t=new Thread(task,"lease-application");t.setDaemon(true);t.start();});
    }
    void starts(CompletableFuture<ConfigurableApplicationContext> application) throws Exception {application.get(60,TimeUnit.SECONDS).close();}
    /** A real application process, because Flyway leaves its remaining session open after a lost one until the process ends. */
    Process process() throws Exception {
        var command=new ArrayList<>(List.of(Path.of(System.getProperty("java.home"),"bin","java").toString(),"-cp",System.getProperty("java.class.path"),
                SisFoundationApplication.class.getName()));command.addAll(List.of(arguments()));command.add("--spring.main.web-application-type=none");
        return new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
    }
    void aborts(Process process) throws Exception {
        assertTrue(process.waitFor(30,TimeUnit.SECONDS),"application did not stop after losing a session");assertEquals(1,process.exitValue());
    }
    /** The exact lock used by InitialAdminBootstrap. */
    boolean provisioningCanLock(String timeout) throws SQLException {
        try(var c=connect();var s=c.createStatement()) {
            c.setAutoCommit(false);s.execute("set local lock_timeout='"+timeout+"'");
            try {s.execute("select pg_advisory_xact_lock("+0x534953+",1)");return true;}
            catch(SQLException e) {assertEquals("55P03",e.getSQLState());return false;}
            finally {c.rollback();}
        }
    }
    void applied(boolean expected) throws SQLException {
        boolean row="t".equals(one("select exists(select 1 from public.flyway_schema_history where version='900' and success)"));
        assertEquals(row,"t".equals(one("select to_regclass('public.lease_probe_a') is not null")),"history and schema disagree");
        assertEquals(row,"t".equals(one("select to_regclass('public.lease_probe_b') is not null")),"partial migration");
        assertEquals(expected,row);
    }

    @Test void everyMigrationSessionHoldsTheLeaseAndReleasesItAtTheEnd() throws Exception {
        slowMigration(3);var application=application();await("exists(select 1 from pg_stat_activity a where "+SLEEPING+")");
        String sessions=one("select count(*)||'/'||count(*) filter (where "+LEASED+") from pg_stat_activity a where a.datname=current_database() and a.pid<>pg_backend_pid()");
        System.out.println("E6 sessions total/leased: "+sessions);var parts=sessions.split("/");
        assertEquals(parts[0],parts[1]);assertTrue(Integer.parseInt(parts[0])>=1);
        assertFalse(provisioningCanLock("300ms"));
        var context=application.get(60,TimeUnit.SECONDS);
        try {applied(true);assertEquals("f",one("select "+HELD));assertTrue(provisioningCanLock("300ms"));}
        finally {context.close();}
    }
    @Test void migrationWaitsWhileProvisioningHoldsTheLock() throws Exception {
        try(var provisioning=connect();var s=provisioning.createStatement()) {
            provisioning.setAutoCommit(false);s.execute("select pg_advisory_xact_lock("+0x534953+",1)");
            var application=application();await("exists(select 1 from pg_locks where locktype='advisory' and classid=5458259 and not granted)");
            Thread.sleep(1500);assertFalse(application.isDone());
            assertEquals("0",one("select count(*) from pg_tables where schemaname not in ('pg_catalog','information_schema')"));
            provisioning.commit();starts(application);
        }
        assertEquals("6",one("select count(*) from public.flyway_schema_history where success"));
    }
    @Test void killedMigrationSessionAbortsRollsBackAndFreesTheLock() throws Exception {
        slowMigration(20);var process=process();
        try {
            await("exists(select 1 from pg_stat_activity a where "+SLEEPING+")");
            assertEquals("t",one("select pg_terminate_backend(a.pid) from pg_stat_activity a where "+SLEEPING));aborts(process);
        } finally {process.destroyForcibly();}
        await("not "+HELD);
        applied(false);assertTrue(provisioningCanLock("300ms"));
        slowMigration(0);starts(application());applied(true);
    }
    @Test void losingEveryOtherFlywaySessionNeverOpensTheLockWhileDdlRuns() throws Exception {
        slowMigration(4);var process=process();
        try {
            await("exists(select 1 from pg_stat_activity a where "+SLEEPING+")");
            assertEquals("1",one("select count(*) from (select pg_terminate_backend(a.pid) from pg_stat_activity a where a.datname=current_database() and a.pid<>pg_backend_pid() and not ("+SLEEPING+")) killed"));
            assertEquals("t",one("select exists(select 1 from pg_stat_activity a where "+SLEEPING+" and "+LEASED+")"));
            assertFalse(provisioningCanLock("300ms"));aborts(process);
        } finally {process.destroyForcibly();}
        await("not "+HELD);applied(false);
        slowMigration(0);starts(application());applied(true);
    }
    @Test void killedApplicationProcessKeepsTheLockUntilItsDdlSessionEnds() throws Exception {
        slowMigration(5);var process=process();
        try {
            await("exists(select 1 from pg_stat_activity a where "+SLEEPING+")");
            process.destroyForcibly();assertTrue(process.waitFor(10,TimeUnit.SECONDS));
            assertEquals("t",one("select exists(select 1 from pg_stat_activity a where "+SLEEPING+" and "+LEASED+")"));
            assertFalse(provisioningCanLock("300ms"));
            await("not "+HELD);
            applied(false);assertTrue(provisioningCanLock("300ms"));
        } finally {process.destroyForcibly();}
    }
    @Test void queuedProvisionerGivesUpAndMigrationStillCompletes() throws Exception {
        slowMigration(0);
        try(var holder=connect();var s=holder.createStatement()) {
            s.execute("select pg_advisory_lock_shared(5458259,1)");
            var provisioner=CompletableFuture.supplyAsync(()->{try {return provisioningCanLock("5s");} catch(SQLException e) {throw new CompletionException(e);}});
            await("exists(select 1 from pg_locks where locktype='advisory' and classid=5458259 and mode='ExclusiveLock' and not granted)");
            var application=application();assertFalse(provisioner.get(15,TimeUnit.SECONDS));starts(application);applied(true);
        }
    }
    @Test void databaseGuardRefusesDdlWithoutTheLease() throws Exception {
        starts(application()); // the guard follows V1..Vn: Flyway refuses a schema that is not empty and has no history
        run(Files.readString(Path.of("..","scripts","require_migration_lease.sql")));
        for(String ddl:List.of("create table public.intruder(id int)","create schema intruder"))
            assertEquals("42501",assertThrows(SQLException.class,()->run(ddl)).getSQLState());
        slowMigration(0);starts(application());applied(true);
        for(String ddl:List.of("alter table public.student add column intruder int","drop table public.lease_probe_a","grant select on public.account to public","drop function public.require_migration_lease() cascade"))
            assertEquals("42501",assertThrows(SQLException.class,()->run(ddl)).getSQLState());
        applied(true);
    }
}

package com.example.sis.persistence;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.nio.file.*;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.*;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Test fixture only: product contexts use the canonical runtime; bootstrap remains separate for setup/assertions. */
public final class PostgresTestAccounts {
    private PostgresTestAccounts() { }
    public static SpringApplicationBuilder application(Class<?>... sources) {
        String password=System.getenv("SIS_APP_RUNTIME_PASSWORD");assertNotNull(password,"Runner must create the canonical runtime login");
        return new SpringApplicationBuilder(sources).initializers(context->{
            useOnly(context.getEnvironment().getRequiredProperty("spring.datasource.url"));
            context.getEnvironment().getPropertySources()
                .addFirst(new MapPropertySource("owned-fixture-runtime",Map.of("spring.datasource.username","sis_app_runtime","spring.datasource.password",password)));
        });
    }
    /** Random per run; the runner passes the one that it put on its own databases. */
    private static final String RUN=Objects.requireNonNullElseGet(System.getenv("SIS_TEST_RUN_ID"),()->UUID.randomUUID().toString());
    /** The mark of a database that this run created: the run, the cluster (the identifier that initdb gave it) and the OID. A name proves nothing.
     * A database that somebody else created is not taken for ours, not even a restored copy that brings the comment of ours along. */
    private static final String MARK="'sis-test-run "+RUN+" '||(select system_identifier from pg_control_system())||' '||oid";
    /** The only way to get the mark: CREATE DATABASE has to succeed first. */
    public static void create(Statement server,String database,String options) throws SQLException {
        assertTrue(database.matches("sis_[a-z0-9_]+")&&RUN.matches("[0-9a-f-]{32,36}"),database);
        server.execute("create database "+database+" "+options);
        String mark;try(var row=server.executeQuery("select "+MARK+" from pg_database where datname='"+database+"'")) {assertTrue(row.next(),database);mark=row.getString(1);}
        server.execute("comment on database "+database+" is '"+mark+"'");
    }
    private static boolean owned(Statement server,String database) throws SQLException {
        try(var row=server.executeQuery("select shobj_description(oid,'pg_database')="+MARK+" from pg_database where datname='"+database.replace("'","''")+"'")) {return row.next()&&row.getBoolean(1);}
    }
    /** The runner names the port and the identifier of every cluster that it found new and empty ("5432=7398...,5433=..."). Nothing is changed on
     * another one. Without the runner (opt-in security suite) only the mark, which has the identifier too, allows a removal. */
    static void requireCluster(Statement server,String url,String approved) throws SQLException {
        if(approved==null) {assertNull(System.getenv("SIS_TEST_RUN_ID"),"The runner has to name its clusters in SIS_TEST_CLUSTERS");return;}
        String port=url.replaceAll(".*:(\\d+)/.*","$1"),identifier;
        try(var row=server.executeQuery("select system_identifier from pg_control_system()")) {row.next();identifier=row.getString(1);}
        assertTrue(List.of(approved.split(",")).contains(port+"="+identifier),"Nothing was removed: the server on port "+port+" is not a cluster of this test run: "+identifier);
    }
    /** A new database of this run on the server of the given URL, for a case that needs its own. */
    public static String newDatabase(String url,String prefix,String user,String password) {
        String created=url.substring(0,url.lastIndexOf('/')+1)+prefix+UUID.randomUUID().toString().replace("-","");
        useOnly(created,true,user,password,System.getenv("SIS_TEST_CLUSTERS"));return created;
    }
    public static void useOnly(String url) {useOnly(url,System.getenv("SPRING_DATASOURCE_USERNAME"),System.getenv("SPRING_DATASOURCE_PASSWORD"));}
    /** The start guard accepts exactly one SIS database on a server (#120, Arda 2026-12-27). Declared databases have a cluster of their own, so there is
     * nothing to do for them. Cases that need a new database each share one cluster and follow each other: the earlier ones are removed, after their
     * Flyway history was kept for the runner. First the cluster and then every database on it must be proven to be from this run; otherwise the
     * test stops and nothing is removed. */
    public static void useOnly(String url,String user,String password) {
        useOnly(url,List.of(Objects.requireNonNullElse(System.getenv("SIS_TEST_DATABASES"),"").split(",")).contains(url.substring(url.lastIndexOf('/')+1)),user,password,System.getenv("SIS_TEST_CLUSTERS"));
    }
    static void useOnly(String url,boolean create,String user,String password,String clusters) {
        assertTrue(url.matches("jdbc:postgresql://(127\\.0\\.0\\.1|localhost):\\d+/[a-z0-9_]+"),"Only a database of the disposable loopback server is allowed");
        int end=url.lastIndexOf('/')+1;String server=url.substring(0,end),target=url.substring(end);
        try(var connection=DriverManager.getConnection(server+"postgres",user,password);var statement=connection.createStatement()) {
            statement.execute("select pg_advisory_lock(120,2)"); // several applications may start at once
            requireCluster(statement,url,clusters);
            var databases=new ArrayList<String>();
            try(var rows=statement.executeQuery("select datname from pg_database where datname not in ('postgres','template0','template1') order by 1")) {while(rows.next())databases.add(rows.getString(1));}
            boolean exists=databases.remove(target);
            for(String other:databases)assertTrue(owned(statement,other),"Nothing was removed: the server has a database that this test run did not create: "+other);
            for(String other:databases) {
                keepHistory(server,other,user,password);
                assertTrue(owned(statement,other),"Not removed, it is no longer the database of this test run: "+other);
                statement.execute("drop database "+other); // no FORCE: a session that is still open stops the test
            }
            if(exists)return;
            assertTrue(create,"The database does not exist and is not declared in SIS_TEST_DATABASES: "+target);
            // The database part of scripts/sis_database_accounts.sql. The start guard itself refuses any difference.
            create(statement,target,"encoding 'UTF8' template template0");
            statement.execute("revoke all on database "+target+" from public");
            statement.execute("grant connect on database "+target+" to sis_app_runtime,sis_s404_migrator");
            statement.execute("grant create on database "+target+" to sis_s404_schema_owner");
            try(var created=DriverManager.getConnection(url,user,password);var schema=created.createStatement()) {
                schema.execute("alter schema public owner to sis_s404_schema_owner");schema.execute("revoke create on schema public from public");
            }
        } catch(SQLException|IOException error) {throw new IllegalStateException("The test databases could not be prepared",error);}
    }
    /** Every removed database gets a file; it is empty when no migration ran there. */
    private static void keepHistory(String server,String database,String user,String password) throws SQLException,IOException {
        try(var connection=DriverManager.getConnection(server+database,user,password);var statement=connection.createStatement()) {
            var lines=new StringBuilder();boolean migrated;
            try(var table=statement.executeQuery("select to_regclass('public.flyway_schema_history') is not null")) {table.next();migrated=table.getBoolean(1);}
            if(migrated)try(var rows=statement.executeQuery("select concat_ws('|',version,script,checksum,case when success then 't' else 'f' end) from public.flyway_schema_history order by installed_rank")) {
                while(rows.next())lines.append(rows.getString(1)).append('\n');
            }
            var directory=Path.of("target","database-history");Files.createDirectories(directory);Files.writeString(directory.resolve(database+".log"),lines);
        }
    }
    public static JdbcClient bootstrapJdbc(String url) {
        return JdbcClient.create(new DriverManagerDataSource(url,System.getenv("SPRING_DATASOURCE_USERNAME"),System.getenv("SPRING_DATASOURCE_PASSWORD")));
    }
}

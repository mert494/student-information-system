package com.example.sis.persistence;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.nio.file.*;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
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
    private static final Set<String> CREATED=ConcurrentHashMap.newKeySet();
    /** A fixture that creates its own database names it here first; only such databases and those of the runner may be removed. */
    public static void created(String database) {assertTrue(database.matches("sis_[a-z0-9_]+"),database);CREATED.add(database);}
    private static boolean owned(String database) {
        String declared=System.getenv("SIS_TEST_OWNED_DATABASES");
        return CREATED.contains(database)||declared!=null&&List.of(declared.split(",")).contains(database);
    }
    /** A new database of this run on the same server. */
    public static String newDatabase(String url,String prefix,String user,String password) {
        String database=prefix+UUID.randomUUID().toString().replace("-","");created(database);
        String created=url.substring(0,url.lastIndexOf('/')+1)+database;useOnly(created,user,password);return created;
    }
    public static void useOnly(String url) {useOnly(url,System.getenv("SPRING_DATASOURCE_USERNAME"),System.getenv("SPRING_DATASOURCE_PASSWORD"));}
    /** The start guard accepts exactly one SIS database on the server (#120, Arda 2026-12-27), so the databases of a run follow each other:
     * the others of this run are removed, after their Flyway history was kept for the runner, and the requested one is created when it is not there.
     * A database that this run does not own stops the test before anything is removed. */
    public static void useOnly(String url,String user,String password) {
        assertTrue(url.matches("jdbc:postgresql://(127\\.0\\.0\\.1|localhost):\\d+/[a-z0-9_]+"),"Only a database of the disposable loopback server is allowed");
        int end=url.lastIndexOf('/')+1;String server=url.substring(0,end),target=url.substring(end);
        try(var connection=DriverManager.getConnection(server+"postgres",user,password);var statement=connection.createStatement()) {
            statement.execute("select pg_advisory_lock(120,2)"); // several applications may start at once
            var databases=new ArrayList<String>();
            try(var rows=statement.executeQuery("select datname from pg_database where datname not in ('postgres','template0','template1') order by 1")) {while(rows.next())databases.add(rows.getString(1));}
            boolean exists=databases.remove(target);
            for(String other:databases)assertTrue(owned(other),"The disposable server has a database that is not declared in SIS_TEST_OWNED_DATABASES and was not created by this run: "+other);
            for(String other:databases) {keepHistory(server,other,user,password);statement.execute("drop database "+other+" with (force)");}
            if(exists)return;
            assertTrue(owned(target),"Not declared in SIS_TEST_OWNED_DATABASES: "+target);
            // The database part of scripts/sis_database_accounts.sql. The start guard itself refuses any difference.
            statement.execute("create database "+target+" encoding 'UTF8' template template0");
            statement.execute("revoke all on database "+target+" from public");
            statement.execute("grant connect on database "+target+" to sis_app_runtime,sis_s404_migrator");
            statement.execute("grant create on database "+target+" to sis_s404_schema_owner");
            try(var created=DriverManager.getConnection(url,user,password);var schema=created.createStatement()) {
                schema.execute("alter schema public owner to sis_s404_schema_owner");schema.execute("revoke create on schema public from public");
            }
        } catch(SQLException|IOException error) {throw new IllegalStateException("The test databases could not be prepared",error);}
    }
    private static void keepHistory(String server,String database,String user,String password) throws SQLException,IOException {
        try(var connection=DriverManager.getConnection(server+database,user,password);var statement=connection.createStatement()) {
            try(var table=statement.executeQuery("select to_regclass('public.flyway_schema_history') is not null")) {table.next();if(!table.getBoolean(1))return;}
            var lines=new StringBuilder();
            try(var rows=statement.executeQuery("select concat_ws('|',version,script,checksum,case when success then 't' else 'f' end) from public.flyway_schema_history order by installed_rank")) {
                while(rows.next())lines.append(rows.getString(1)).append('\n');
            }
            var directory=Path.of("target","database-history");Files.createDirectories(directory);Files.writeString(directory.resolve(database+".log"),lines);
        }
    }
    public static JdbcClient bootstrapJdbc(String url) {
        return JdbcClient.create(new DriverManagerDataSource(url,System.getenv("SPRING_DATASOURCE_USERNAME"),System.getenv("SPRING_DATASOURCE_PASSWORD")));
    }
}

package com.example.sis.persistence;

import static org.junit.jupiter.api.Assertions.*;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Map;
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
    public static void useOnly(String url) {useOnly(url,System.getenv("SPRING_DATASOURCE_USERNAME"),System.getenv("SPRING_DATASOURCE_PASSWORD"));}
    /** The start guard accepts a server with one SIS database only. A profile that owns several on its disposable server opens one at a time
     * and closes the others for new connections. Nothing is dropped, and a database that no suite created stops the test unchanged. */
    public static void useOnly(String url,String user,String password) {
        assertTrue(url.matches("jdbc:postgresql://(127\\.0\\.0\\.1|localhost):\\d+/[a-z0-9_]+"),"Only a database of the disposable loopback server is allowed");
        int end=url.lastIndexOf('/')+1;String target=url.substring(end);
        try(var connection=DriverManager.getConnection(url.substring(0,end)+"postgres",user,password);var statement=connection.createStatement()) {
            statement.execute("select pg_advisory_lock(120,2)"); // several applications may start at once
            var changes=new ArrayList<String>();
            try(var rows=statement.executeQuery("select datname,datname='"+target+"' from pg_database where datname not in ('postgres','template0','template1') and datallowconn<>(datname='"+target+"') order by 2,1")) {
                while(rows.next()) {
                    assertTrue(rows.getString(1).matches("sis_[a-z0-9_]+_([0-9a-f]{12}|[0-9a-f]{32})"),"The disposable server has a database that no suite created: "+rows.getString(1));
                    changes.add("alter database "+rows.getString(1)+" allow_connections "+rows.getBoolean(2));
                }
            }
            for(String change:changes)statement.execute(change);
        } catch(SQLException error) {throw new IllegalStateException("The test databases could not be prepared",error);}
    }
    public static JdbcClient bootstrapJdbc(String url) {
        return JdbcClient.create(new DriverManagerDataSource(url,System.getenv("SPRING_DATASOURCE_USERNAME"),System.getenv("SPRING_DATASOURCE_PASSWORD")));
    }
}

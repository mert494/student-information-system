package com.example.sis.auth;
import static org.junit.jupiter.api.Assertions.*;
import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
/** Dedicated empty sis_role_migration_* database. No reset, deletion, mocks or cross-test state. */
class RoleMigrationPersistenceCheck {
    @Test void existingV5AccountsRequireExplicitReviewedRolesBeforeV6AndPreserveThoseValues() throws Exception {
        assertEquals("yes",System.getenv("SIS_APPLICATION_PERSISTENCE_DISPOSABLE"));
        String url=System.getenv("SIS_ROLE_MIGRATION_URL");assertNotNull(url);assertTrue(url.startsWith("jdbc:postgresql://"));
        String user=System.getenv("SPRING_DATASOURCE_USERNAME"),password=System.getenv("SPRING_DATASOURCE_PASSWORD");
        com.example.sis.persistence.PostgresTestAccounts.useOnly(url,user,password);
        try(var c=DriverManager.getConnection(url,user,password);var sql=c.createStatement()) {
            try(var r=sql.executeQuery("select current_database(),current_setting('server_version')")) {
                assertTrue(r.next());assertTrue(r.getString(1).startsWith("sis_role_migration_"));assertEquals("18.7",r.getString(2).split(" ")[0]);
            }
            try(var r=sql.executeQuery("select count(*) from information_schema.tables where table_schema not in ('pg_catalog','information_schema')")) {
                assertTrue(r.next());assertEquals(0,r.getLong(1));
            }
        }
        Flyway.configure().dataSource(url,user,password).target("5").cleanDisabled(true).load().migrate();
        try(var c=DriverManager.getConnection(url,user,password);var sql=c.createStatement()) {
            sql.executeUpdate("insert into public.account(username_normalized,password_hash,status) values ('synthetic-student','test-only','ACTIVE'),('synthetic-instructor','test-only','ACTIVE')");
        }
        var latest=Flyway.configure().dataSource(url,user,password).cleanDisabled(true).load();
        var failure=assertThrows(RuntimeException.class,latest::migrate);
        Throwable cause=failure;while(cause.getCause()!=null)cause=cause.getCause();
        assertTrue(cause.getMessage().contains("explicitly reviewed"));
        try(var c=DriverManager.getConnection(url,user,password);var sql=c.createStatement()) {
            try(var r=sql.executeQuery("select count(*) from public.account")){assertTrue(r.next());assertEquals(2,r.getLong(1));}
            // Simulate an explicit operator-reviewed mapping; never part of production migration.
            sql.execute("alter table public.account add column role text");
            sql.executeUpdate("update public.account set role=case username_normalized when 'synthetic-student' then 'STUDENT' when 'synthetic-instructor' then 'INSTRUCTOR' end");
        }
        latest.migrate();
        try(var c=DriverManager.getConnection(url,user,password);var sql=c.createStatement();
            var r=sql.executeQuery("select username_normalized,role from public.account order by username_normalized")) {
            assertTrue(r.next());assertEquals("INSTRUCTOR",r.getString(2));assertTrue(r.next());assertEquals("STUDENT",r.getString(2));assertFalse(r.next());
        }
    }
}

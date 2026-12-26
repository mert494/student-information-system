package com.example.sis.persistence;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;
import javax.sql.DataSource;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/** S4-04 two-account boundary (#101, Arda 2026-12-26). The application and Flyway use different PostgreSQL logins, and Flyway
 * works only as the non-login schema owner. Every missing, equal or unexpected identity stops the start before a migration.
 * Messages name the setting, never a value.
 */
@Configuration(proxyBeanMethods=false)
@Profile("postgres")
public class DatabaseAccounts {
    static final String SCHEMA_OWNER="sis_s404_schema_owner";

    /** Runs before any bean that could open a connection. */
    @Bean static BeanFactoryPostProcessor separateDatabaseAccounts(Environment environment) {
        requireSeparate(environment);
        return factory->{};
    }

    static void requireSeparate(Environment environment) {
        String application=required(environment,"spring.datasource.username"),migration=required(environment,"spring.flyway.user");
        required(environment,"spring.datasource.password");
        required(environment,"spring.flyway.password");
        if(application.strip().equalsIgnoreCase(migration.strip()))
            throw new IllegalStateException("spring.datasource.username and spring.flyway.user must be two different PostgreSQL logins");
    }

    private static String required(Environment environment,String name) {
        String value;
        try {value=environment.getProperty(name);}
        catch(IllegalArgumentException unresolved) {value=null;} // the environment variable behind the placeholder is missing
        if(value==null||value.isBlank())throw new IllegalStateException(name+" must be set explicitly; there is no fallback to another account");
        return value;
    }

    /** The configured name can be overridden by the JDBC URL or by pool settings, so PostgreSQL is asked who is really connected.
     * One unpooled connection: the pool must not hold sessions while the migration runs.
     */
    static void requireApplicationLogin(DataSource source,String expected) {
        try(var connection=unpooled(source);var statement=connection.createStatement();var result=statement.executeQuery("select session_user")) {
            if(!result.next()||!expected.equals(result.getString(1)))
                throw new IllegalStateException("The application is not connected with spring.datasource.username");
        } catch(SQLException error) {
            throw new IllegalStateException("The application login could not be verified",error);
        }
    }

    private static Connection unpooled(DataSource source) throws SQLException {
        if(!(source instanceof HikariDataSource pool))return source.getConnection();
        var properties=new Properties();
        properties.putAll(pool.getDataSourceProperties());
        properties.setProperty("user",pool.getUsername());
        properties.setProperty("password",pool.getPassword());
        return DriverManager.getConnection(pool.getJdbcUrl(),properties);
    }

    /** Applies the configured init SQL to the lease session and asks PostgreSQL for the result. Flyway repeats the same SQL on this session. */
    static void requireSchemaOwner(Statement session,String initSql,String expected) {
        if(initSql==null||initSql.isBlank())
            throw new IllegalStateException("spring.flyway.init-sqls must contain SET ROLE "+SCHEMA_OWNER);
        try {
            session.execute(initSql);
            try(var result=session.executeQuery("select current_user,session_user,rolsuper or rolcreaterole or rolcreatedb or rolreplication or rolbypassrls or rolinherit from pg_catalog.pg_roles where rolname=session_user")) {
                if(!result.next()||!SCHEMA_OWNER.equals(result.getString(1)))
                    throw new IllegalStateException("Flyway must run as "+SCHEMA_OWNER);
                if(!expected.equals(result.getString(2)))
                    throw new IllegalStateException("Flyway is not connected with spring.flyway.user");
                if(result.getBoolean(3))
                    throw new IllegalStateException("The Flyway login must be NOINHERIT and must not have administrative attributes");
            }
        } catch(SQLException error) {
            throw new IllegalStateException("Flyway could not become "+SCHEMA_OWNER,error);
        }
    }
}

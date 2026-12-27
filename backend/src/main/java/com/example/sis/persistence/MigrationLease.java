package com.example.sis.persistence;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.datasource.AbstractDataSource;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;

/** S4-04 E6. The exclusive lease, Flyway's history lock and every migration use one physical PostgreSQL session.
 * If that session is lost, PostgreSQL rolls back its open transaction before it releases the lease, and Flyway cannot continue.
 */
@Configuration(proxyBeanMethods=false)
@Profile("postgres")
public class MigrationLease {
    /** The same key as the exclusive transaction lock in InitialAdminBootstrap. */
    static final String ACQUIRE="select pg_advisory_lock("+0x534953+",1)";
    private static final Logger LOG=LoggerFactory.getLogger(MigrationLease.class);

    @Bean FlywayMigrationStrategy migrationLeaseStrategy(ObjectProvider<DataSource> application,Environment environment) {
        return flyway->{
            String login=environment.getRequiredProperty("spring.datasource.username");
            DatabaseAccounts.requireApplicationLogin(application.getObject(),login,false);
            migrate(flyway,environment.getRequiredProperty("spring.flyway.user"));
            DatabaseAccounts.requireApplicationLogin(application.getObject(),login,true); // the pool opens only after this
        };
    }

    static void migrate(Flyway flyway,String login) {
        var configuration=flyway.getConfiguration();
        // A pooled session would go back to the pool with the lease still held.
        if(!(configuration.getDataSource() instanceof SimpleDriverDataSource source))
            throw new IllegalStateException("Flyway needs its own unpooled connection for the migration lease");
        try(Connection session=source.getConnection()) {
            try(var statement=session.createStatement()) {
                statement.execute("set lock_timeout='30s'");
                statement.execute(ACQUIRE);
                statement.execute("reset lock_timeout");
                watchClient(statement);
                statement.execute("set tcp_keepalives_idle=10");
                statement.execute("set tcp_keepalives_interval=5");
                statement.execute("set tcp_keepalives_count=3");
                DatabaseAccounts.requireSchemaOwner(statement,configuration.getInitSql(),login);
            }
            Flyway.configure(configuration.getClassLoader()).configuration(configuration).dataSource(new LeaseSession(session)).load().migrate();
        } catch(SQLException error) {
            throw new IllegalStateException("Migration lease was not acquired or was lost",error);
        }
    }

    /** Lets PostgreSQL stop the DDL of a vanished client at once, instead of after the running statement.
     * Servers whose platform cannot report a closed client, such as Windows, refuse the setting with 22023 (F103-1). Only that
     * refusal is tolerated: the exclusive lease, the single session and the rollback before release do not depend on the setting,
     * so without it a lost lease opens later, never earlier. Every other error, and any unexpected value, stops the migration.
     */
    static void watchClient(Statement statement) throws SQLException {
        String expected="1s";
        try {statement.execute("set client_connection_check_interval='1s'");}
        catch(SQLException error) {
            if(!"22023".equals(error.getSQLState()))throw error;
            expected="0";
            LOG.warn("PostgreSQL on this platform cannot detect a lost client early. If this process is killed, the migration lease stays held until the running statement ends.");
        }
        try(var actual=statement.executeQuery("show client_connection_check_interval")) {
            if(!actual.next()||!expected.equals(actual.getString(1)))throw new SQLException("Unexpected client_connection_check_interval","55000");
        }
    }

    /** Always the same physical session. It never reconnects, because a new session would not hold the lease. */
    static final class LeaseSession extends AbstractDataSource {
        private final Connection session;
        LeaseSession(Connection session) {this.session=session;}
        @Override public Connection getConnection() throws SQLException {
            if(session.isClosed())throw new SQLException("The migration lease session is closed","08003");
            return (Connection)Proxy.newProxyInstance(Connection.class.getClassLoader(),new Class<?>[]{Connection.class},(proxy,method,arguments)->{
                if(method.getName().equals("close"))return null; // only migrate() ends the session
                try {return method.invoke(session,arguments);} catch(InvocationTargetException error) {throw error.getCause();}
            });
        }
        @Override public Connection getConnection(String username,String password) throws SQLException {
            throw new SQLException("The migration lease session has fixed credentials","28000");
        }
    }
}

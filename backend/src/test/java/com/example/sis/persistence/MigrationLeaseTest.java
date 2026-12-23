package com.example.sis.persistence;

import static org.junit.jupiter.api.Assertions.*;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.AbstractDataSource;

/** Fail-closed rules that need no database. Real sessions are covered by MigrationLeasePersistenceCheck. */
class MigrationLeaseTest {
    static Connection connection(AtomicBoolean closed) {
        return (Connection)Proxy.newProxyInstance(Connection.class.getClassLoader(),new Class<?>[]{Connection.class},(proxy,method,arguments)->switch(method.getName()) {
            case "close"->{closed.set(true);yield null;}
            case "isClosed"->closed.get();
            case "commit"->throw new SQLException("lost","08006");
            default->throw new UnsupportedOperationException(method.getName());
        });
    }
    @Test void sharedOrPooledDataSourceIsRefusedBeforeConnecting() {
        var pooled=new AbstractDataSource() {
            @Override public Connection getConnection() {throw new AssertionError("must not connect");}
            @Override public Connection getConnection(String username,String password) {throw new AssertionError("must not connect");}
        };
        assertThrows(IllegalStateException.class,()->MigrationLease.migrate(Flyway.configure().dataSource(pooled).load()));
    }
    @Test void flywayCannotCloseReplaceOrReauthenticateTheLeaseSession() throws Exception {
        var closed=new AtomicBoolean();var session=new MigrationLease.LeaseSession(connection(closed));
        var first=session.getConnection();first.close();assertFalse(closed.get());assertFalse(session.getConnection().isClosed());
        assertEquals("08006",assertThrows(SQLException.class,first::commit).getSQLState());
        assertThrows(SQLException.class,()->session.getConnection("other","other"));
        closed.set(true);assertEquals("08003",assertThrows(SQLException.class,session::getConnection).getSQLState());
    }
}

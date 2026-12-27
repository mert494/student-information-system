package com.example.sis.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicBoolean;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
        assertThrows(IllegalStateException.class,()->MigrationLease.migrate(Flyway.configure().dataSource(pooled).load(),"sis_s404_migrator"));
    }
    @Test void flywayCannotCloseReplaceOrReauthenticateTheLeaseSession() throws Exception {
        var closed=new AtomicBoolean();var session=new MigrationLease.LeaseSession(connection(closed));
        var first=session.getConnection();first.close();assertFalse(closed.get());assertFalse(session.getConnection().isClosed());
        assertEquals("08006",assertThrows(SQLException.class,first::commit).getSQLState());
        assertThrows(SQLException.class,()->session.getConnection("other","other"));
        closed.set(true);assertEquals("08003",assertThrows(SQLException.class,session::getConnection).getSQLState());
    }
    /** A server that answers the setting with an SQLSTATE (null: accepted) and then reports this value. */
    static Statement server(String refusal,String reported) throws SQLException {
        var statement=mock(Statement.class);var value=mock(ResultSet.class);
        if(refusal!=null)when(statement.execute(anyString())).thenThrow(new SQLException("refused",refusal));
        when(statement.executeQuery("show client_connection_check_interval")).thenReturn(value);
        when(value.next()).thenReturn(true);when(value.getString(1)).thenReturn(reported);
        return statement;
    }
    @Test void onlyTheUnsupportedPlatformAnswerIsTolerated() throws Exception {
        var supported=server(null,"1s");var unsupported=server("22023","0");
        assertDoesNotThrow(()->MigrationLease.watchClient(supported));
        assertDoesNotThrow(()->MigrationLease.watchClient(unsupported));
    }
    @ParameterizedTest @ValueSource(strings={"57P01","08006","08003","25P02","42501","42704","55P03",""})
    void everyOtherErrorStopsTheMigration(String state) throws Exception {
        var refused=server(state,"0");
        assertEquals(state,assertThrows(SQLException.class,()->MigrationLease.watchClient(refused)).getSQLState());
    }
    @Test void anUnexpectedValueStopsTheMigration() throws Exception {
        var unexpectedSupported=server(null,"0");var unexpectedUnsupported=server("22023","1s");
        assertEquals("55000",assertThrows(SQLException.class,()->MigrationLease.watchClient(unexpectedSupported)).getSQLState());
        assertEquals("55000",assertThrows(SQLException.class,()->MigrationLease.watchClient(unexpectedUnsupported)).getSQLState());
    }
}

package com.example.sis.operator;

import static org.junit.jupiter.api.Assertions.*;
import java.lang.reflect.Proxy;
import java.net.SocketException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.postgresql.util.PSQLState;

class TerminatedLeaseTest {
    private static Connection connection(SQLException failure, AtomicBoolean closed) {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
            (proxy, method, args) -> {
                if (!method.getName().equals("close")) throw new UnsupportedOperationException(method.getName());
                closed.set(true);
                if (failure != null) throw failure;
                return null;
            });
    }
    private static SQLException reset() {
        return new SQLException("Unable to close connection properly", "08006", new SocketException("Connection reset by peer"));
    }
    private static TerminatedLease lease(SQLException failure, boolean confirmed) {
        var resource = new TerminatedLease(connection(failure, new AtomicBoolean()));
        if (confirmed) resource.confirmTermination();
        return resource;
    }
    private static SQLException driverReset() {
        return new PSQLException("Unable to close connection properly", PSQLState.UNKNOWN_STATE,
                new SocketException("Connection reset by peer"));
    }
    @Test void confirmedPgjdbcUnknownStateResetOnCloseIsTolerated() {
        assertDoesNotThrow(() -> lease(driverReset(), true).close());
    }
    @Test void unconfirmedPgjdbcUnknownStateResetIsNotHidden() {
        var error = driverReset(); assertSame(error, assertThrows(SQLException.class, () -> lease(error, false).close()));
    }
    @Test void genericUnknownStateResetIsNotHidden() {
        var error = new SQLException("Unable to close connection properly", "", new SocketException("Connection reset"));
        assertSame(error, assertThrows(SQLException.class, () -> lease(error, true).close()));
    }
    @Test void unrelatedPgjdbcUnknownStateErrorIsNotHidden() {
        var error = new PSQLException("unrelated connection operation failed", PSQLState.UNKNOWN_STATE, new SocketException("Connection reset"));
        assertSame(error, assertThrows(SQLException.class, () -> lease(error, true).close()));
    }
    @Test void pgjdbcUnknownStateTimeoutIsNotHidden() {
        var error = new PSQLException("Unable to close connection properly", PSQLState.UNKNOWN_STATE, new SocketException("Read timed out"));
        assertSame(error, assertThrows(SQLException.class, () -> lease(error, true).close()));
    }
    @Test void pgjdbcUnknownStateWithoutSocketResetIsNotHidden() {
        var error = new PSQLException("Unable to close connection properly", PSQLState.UNKNOWN_STATE);
        assertSame(error, assertThrows(SQLException.class, () -> lease(error, true).close()));
    }
    @Test void normalConnectionIsClosed() throws Exception {
        var closed = new AtomicBoolean();
        try (var resource = new TerminatedLease(connection(null, closed))) { assertNotNull(resource.connection()); }
        assertTrue(closed.get());
    }
    @Test void confirmedTerminatedResetOnCloseIsTolerated() {
        assertDoesNotThrow(() -> lease(reset(), true).close());
    }
    @Test void unconfirmedResetIsNotHidden() {
        var error = reset(); assertSame(error, assertThrows(SQLException.class, () -> lease(error, false).close()));
    }
    @Test void differentSqlStateIsNotHidden() {
        var error = new SQLException("unexpected authorization error", "42501", new SocketException("Connection reset"));
        assertSame(error, assertThrows(SQLException.class, () -> lease(error, true).close()));
    }
    @Test void connectionTimeoutIsNotHidden() {
        var error = new SQLException("close failed", "08006", new SocketException("Read timed out"));
        assertSame(error, assertThrows(SQLException.class, () -> lease(error, true).close()));
    }
    @Test void connectionFailureWithoutSocketResetIsNotHidden() {
        var error = new SQLException("close failed", "08006");
        assertSame(error, assertThrows(SQLException.class, () -> lease(error, true).close()));
    }
    @Test void bodyAssertionRemainsPrimaryWithExpectedCloseReset() {
        var primary = new AssertionError("real assertion failure");
        assertSame(primary, assertThrows(AssertionError.class, () -> { try (var resource = lease(reset(), true)) { throw primary; } }));
    }
    @Test void bodyConnectionFailureRemainsPrimaryWithExpectedCloseReset() {
        var primary = new SQLException("real migration connection failure", "08006");
        assertSame(primary, assertThrows(SQLException.class, () -> { try (var resource = lease(reset(), true)) { throw primary; } }));
    }
    @Test void unexpectedCloseFailureIsSuppressedOnTheRealBodyFailure() {
        var primary = new AssertionError("real assertion failure"); var close = new SQLException("unexpected close failure", "08006");
        var result = assertThrows(AssertionError.class, () -> { try (var resource = lease(close, true)) { throw primary; } });
        assertSame(primary, result); assertArrayEquals(new Throwable[]{close}, result.getSuppressed());
    }
}

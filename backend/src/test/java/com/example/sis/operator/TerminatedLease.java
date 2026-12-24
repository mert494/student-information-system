package com.example.sis.operator;

import java.net.SocketException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;

/** F101-4 test-only resource. Only the confirmed terminated lease's reset-on-close is expected. */
final class TerminatedLease implements AutoCloseable {
    private final Connection connection;
    private boolean terminationConfirmed;
    TerminatedLease(Connection connection) { this.connection = connection; }
    Connection connection() { return connection; }
    void confirmTermination() { terminationConfirmed = true; }
    @Override public void close() throws SQLException {
        try { connection.close(); }
        catch (SQLException error) {
            if (!terminationConfirmed || !"08006".equals(error.getSQLState()) || !resetCause(error)) throw error;
        }
    }
    private static boolean resetCause(SQLException error) {
        for (Throwable cause = error.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof SocketException && cause.getMessage() != null
                    && cause.getMessage().toLowerCase(Locale.ROOT).contains("connection reset")) return true;
        }
        return false;
    }
}

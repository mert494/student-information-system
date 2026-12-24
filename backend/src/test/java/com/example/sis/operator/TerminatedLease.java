package com.example.sis.operator;

import java.net.SocketException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;
import org.postgresql.util.PSQLException;
import org.postgresql.util.PSQLState;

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
            if (!terminationConfirmed || !expectedCloseState(error) || !resetCause(error)) throw error;
        }
    }
    private static boolean expectedCloseState(SQLException error) {
        // PgJDBC 42.7.14 wraps IOException from PgConnection.close with UNKNOWN_STATE (empty), not 08006.
        // Keep the driver-specific close signature narrow; a generic unknown SQL error must still fail.
        return "08006".equals(error.getSQLState()) || error instanceof PSQLException
                && PSQLState.UNKNOWN_STATE.getState().equals(error.getSQLState())
                && "Unable to close connection properly".equals(error.getMessage());
    }
    private static boolean resetCause(SQLException error) {
        for (Throwable cause = error.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof SocketException && cause.getMessage() != null
                    && cause.getMessage().toLowerCase(Locale.ROOT).contains("connection reset")) return true;
        }
        return false;
    }
}

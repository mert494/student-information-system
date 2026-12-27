package com.example.sis.operator;

import static org.junit.jupiter.api.Assertions.*;

import com.example.sis.auth.DemoAdminV7Locks;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/** #65 / Sonar 02d3a9fc: opt-in, real JDBC on an explicitly disposable server.
 * No manifest enrollment or application-account policy change. */
class DemoAdminV7RoleRestoreCheck {
    DemoAdminV7Fixture f;

    @BeforeEach void fresh() throws Exception { f = new DemoAdminV7Fixture(); }

    JdbcClient client(Connection connection) {
        return JdbcClient.create(new SingleConnectionDataSource(connection, true));
    }

    String role(JdbcClient jdbc) { return jdbc.sql("select current_user").query(String.class).single(); }

    void unchanged() {
        assertEquals(0, f.accounts());
        assertEquals(0, f.sessions());
        assertEquals(0, f.jdbc.sql("select count(*) from grade_audit").query(Long.class).single());
    }

    void allLocksOnSameTransaction(JdbcClient jdbc, String before) {
        assertEquals(before, jdbc.sql("select pg_backend_pid()::text || ':' || txid_current()::text").query(String.class).single());
        var locks = jdbc.sql("select c.relname from pg_locks l join pg_class c on c.oid=l.relation where l.pid=pg_backend_pid() and l.granted and l.mode='ShareRowExclusiveLock' and c.relnamespace='public'::regnamespace order by c.relname").query(String.class).list();
        assertEquals(DemoAdminV7Locks.TABLES, locks);
    }

    @ParameterizedTest @ValueSource(booleans={true,false})
    void restoresOperatorAndReleasesAllLocksAfterCommitOrRollback(boolean commit) throws Exception {
        try (var connection = f.operator.getConnection()) {
            connection.setAutoCommit(false);
            var jdbc = client(connection);
            String before = jdbc.sql("select pg_backend_pid()::text || ':' || txid_current()::text").query(String.class).single();
            DemoAdminV7Locks.acquire(jdbc);
            assertEquals(DemoAdminV7Fixture.ROLE, role(jdbc));
            allLocksOnSameTransaction(jdbc, before);
            if (commit) connection.commit(); else connection.rollback();
            assertEquals(DemoAdminV7Fixture.ROLE, role(jdbc));
            assertEquals(0, jdbc.sql("select count(*) from pg_locks where pid=pg_backend_pid() and mode='ShareRowExclusiveLock'").query(Long.class).single());
            connection.rollback();
        }
        unchanged();
    }

    // Fixed synthetic DDL; the production statement never interpolates these identifiers.
    static Stream<Arguments> specialRoles() {
        return Stream.of(
            Arguments.of("review space", "create role \"review space\" nologin", "grant \"review space\" to sis_s404_login with inherit false, set true", "drop role \"review space\"", true),
            Arguments.of("review \"quote\"", "create role \"review \"\"quote\"\"\" nologin", "grant \"review \"\"quote\"\"\" to sis_s404_login with inherit false, set true", "drop role \"review \"\"quote\"\"\"", false),
            Arguments.of("review'; reset role;--", "create role \"review'; reset role;--\" nologin", "grant \"review'; reset role;--\" to sis_s404_login with inherit false, set true", "drop role \"review'; reset role;--\"", true),
            Arguments.of("İnceleme gerekçesi", "create role \"İnceleme gerekçesi\" nologin", "grant \"İnceleme gerekçesi\" to sis_s404_login with inherit false, set true", "drop role \"İnceleme gerekçesi\"", false)
        );
    }

    // The two special-role commit cases detect set_config(..., false) session leakage;
    // the ordinary operator cases already use the session role and cannot distinguish it.
    @ParameterizedTest @MethodSource("specialRoles")
    void restoresExactSpecialRoleWithoutSqlExecutionAndRemainsTransactionLocal(
            String expected, String create, String grant, String drop, boolean commit) throws Exception {
        f.ddl(create);
        try {
            f.ddl(grant);
            try (var connection = f.operator.getConnection()) {
                connection.setAutoCommit(false);
                var jdbc = client(connection);
                jdbc.sql("select set_config('role', :role, true)").param("role", expected).query(String.class).single();
                assertEquals(expected, role(jdbc));
                String before = jdbc.sql("select pg_backend_pid()::text || ':' || txid_current()::text").query(String.class).single();
                DemoAdminV7Locks.acquire(jdbc);
                assertEquals(expected, role(jdbc));
                allLocksOnSameTransaction(jdbc, before);
                if (commit) connection.commit(); else connection.rollback();
                assertEquals(DemoAdminV7Fixture.ROLE, role(jdbc));
                connection.rollback();
            }
        } finally { f.ddl(drop); }
        unchanged();
    }

    @Test void revokedRestorationAuthorityFailsAndRollsBackWithoutWrites() throws Exception {
        try (var connection = f.operator.getConnection()) {
            f.ddl("revoke sis_s404_operator from sis_s404_login");
            try {
                connection.setAutoCommit(false);
                var jdbc = client(connection);
                var error = assertThrows(DataAccessException.class, () -> DemoAdminV7Locks.acquire(jdbc));
                assertEquals("42501", ((SQLException) error.getMostSpecificCause()).getSQLState());
                connection.rollback();
                assertEquals(DemoAdminV7Fixture.ROLE, role(jdbc));
                assertEquals(0, jdbc.sql("select count(*) from pg_locks where pid=pg_backend_pid() and mode='ShareRowExclusiveLock'").query(Long.class).single());
                connection.rollback();
            } finally { f.ddl("grant sis_s404_operator to sis_s404_login with inherit false, set true, admin false"); }
        }
        unchanged();
    }

    @Test void coordinatorWithoutSetAuthorityIsStillDeniedBeforeLocks() throws Exception {
        f.ddl("revoke sis_s404_coordinator from sis_s404_login");
        try (var connection = f.operator.getConnection()) {
            connection.setAutoCommit(false);
            var jdbc = client(connection);
            var error = assertThrows(DataAccessException.class, () -> DemoAdminV7Locks.acquire(jdbc));
            assertEquals("42501", ((SQLException) error.getMostSpecificCause()).getSQLState());
            connection.rollback();
            assertEquals(DemoAdminV7Fixture.ROLE, role(jdbc));
            connection.rollback();
        } finally { f.ddl("grant sis_s404_coordinator to sis_s404_login with inherit false, set true, admin false"); }
        unchanged();
    }
}

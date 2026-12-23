package com.example.sis.auth;

import org.springframework.jdbc.core.simple.JdbcClient;

/** Internal adapter boundary, never operator-supplied SQL or an environment bypass.
 * A validator must throw on missing authority, target/schema/checksum drift or inability
 * to exclude deployment. It uses the supplied transaction-bound JDBC client only.
 */
@FunctionalInterface
public interface DemoAdminTransactionGuard {
    void validate(JdbcClient jdbc);
}

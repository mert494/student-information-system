package com.example.sis.auth;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Approved V7 order. MAINTAIN permits locks without GradeAudit mutation privileges.
 * Role switching and locks use the provisioning transaction's connection.
 * This internal candidate remains unreachable from the closed CLI. */
public final class DemoAdminV7Locks {
    public static final String COORDINATOR="sis_s404_coordinator";
    public static final List<String> TABLES=List.of("academic_term","account","course","course_offering","department",
        "enrollment","flyway_schema_history","grade","grade_audit","instructor","session","student");
    private DemoAdminV7Locks() { }
    public static void acquire(JdbcClient jdbc) {
        String operator=jdbc.sql("select current_user").query(String.class).single();
        jdbc.sql("set local role sis_s404_coordinator").update();
        for(String table:TABLES)jdbc.sql(DemoAdminStatements.lock(table)).update();
        jdbc.sql("select set_config('role', :role, true)").param("role",operator).query(String.class).single();
    }
}

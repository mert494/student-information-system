package com.example.sis.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.simple.JdbcClient;

class DemoAdminStatementsTest {
    static final List<String> ORDER=List.of("academic_term","account","course","course_offering","department","enrollment",
        "flyway_schema_history","grade","grade_audit","instructor","session","student");
    @Test void twelveApprovedLocksKeepTheirExactOrderModeAndOriginalRole() {
        var jdbc=mock(JdbcClient.class);var statements=new ArrayList<String>();
        when(jdbc.sql(anyString())).thenAnswer(call->{
            String sql=call.getArgument(0);statements.add(sql);
            var statement=mock(JdbcClient.StatementSpec.class,RETURNS_DEEP_STUBS);
            when(statement.query(String.class).single()).thenReturn("sis_s404_operator");return statement;
        });
        DemoAdminV7Locks.acquire(jdbc);
        var expected=new ArrayList<String>(List.of("select current_user","set local role sis_s404_coordinator"));
        for(String table:ORDER)expected.add("lock table public.\""+table+"\" in share row exclusive mode");
        expected.add("select set_config('role', :role, true)");
        assertEquals(ORDER,DemoAdminV7Locks.TABLES);assertEquals(expected,statements);
    }
    @ParameterizedTest @ValueSource(strings={"unknown","grade;drop table account","grade\"","public.grade",""})
    void unknownTableNamesCannotProduceStatements(String table) {
        assertThrows(IllegalArgumentException.class,()->DemoAdminStatements.lock(table));
        assertThrows(IllegalArgumentException.class,()->DemoAdminStatements.freshness(table));
    }
    @ParameterizedTest @ValueSource(strings={"sis_s404_operator","sis_s404_login","sis_s404_coordinator","operator\";reset role;--","review space","İnceleme gerekçesi"})
    void databaseRoleRestorationBindsOneTransactionLocalValue(String role) {
        var jdbc=mock(JdbcClient.class);var calls=new ArrayList<String>();
        var restoration=mock(JdbcClient.StatementSpec.class,RETURNS_DEEP_STUBS);
        when(jdbc.sql(anyString())).thenAnswer(call->{
            String sql=call.getArgument(0);calls.add(sql);
            if(sql.equals("select set_config('role', :role, true)"))return restoration;
            var statement=mock(JdbcClient.StatementSpec.class,RETURNS_DEEP_STUBS);
            when(statement.query(String.class).single()).thenReturn(role);return statement;
        });
        DemoAdminV7Locks.acquire(jdbc);
        assertEquals("select set_config('role', :role, true)",calls.getLast());
        verify(restoration).param("role",role);
        verify(restoration.param("role",role).query(String.class)).single();
        assertEquals(15,calls.size());
    }
    @Test void freshnessUsesOnlyExistingProductTables() {
        for(String table:ORDER)if(!table.equals("flyway_schema_history"))
            assertEquals("select exists(select 1 from public.\""+table+"\")",DemoAdminStatements.freshness(table));
        assertThrows(IllegalArgumentException.class,()->DemoAdminStatements.freshness("flyway_schema_history"));
    }
}

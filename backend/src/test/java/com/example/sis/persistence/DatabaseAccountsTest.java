package com.example.sis.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/** Fail-closed account rules that need no database. Real logins are covered by DatabaseAccountsPersistenceCheck. */
class DatabaseAccountsTest {
    static final String SECRET="fixture-private-value";
    static Map<String,Object> complete() {
        return new HashMap<>(Map.of("SPRING_PROFILES_ACTIVE","postgres","SPRING_DATASOURCE_URL","jdbc:postgresql://127.0.0.1:1/fixture",
            "SPRING_DATASOURCE_USERNAME","sis_app_runtime","SPRING_DATASOURCE_PASSWORD",SECRET+"-app",
            "SPRING_FLYWAY_USER","sis_s404_migrator","SPRING_FLYWAY_PASSWORD",SECRET+"-migration"));
    }
    /** The real application-postgres.properties with only this environment; the variables of the test machine are removed. */
    static Throwable start(Map<String,Object> variables) {
        var failure=new Throwable[1];
        new ApplicationContextRunner()
            .withInitializer(context->{
                var sources=context.getEnvironment().getPropertySources();
                sources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
                sources.addFirst(new SystemEnvironmentPropertySource("fixture-systemEnvironment",variables));
            })
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(DatabaseAccounts.class)
            .run(context->failure[0]=context.getStartupFailure());
        return failure[0];
    }
    static void denied(Map<String,Object> variables,String setting) {
        var error=start(variables);
        assertNotNull(error,"The start must fail");
        var messages=new StringBuilder();
        for(var cause=error;cause!=null;cause=cause.getCause())messages.append(cause.getMessage()).append('\n');
        assertTrue(messages.toString().contains(setting),messages.toString());
        assertFalse(messages.toString().contains(SECRET),"A message must not contain a password");
    }
    @Test void twoCompleteAndDifferentAccountsAreAccepted() {assertNull(start(complete()));}
    @ParameterizedTest @ValueSource(strings={"SPRING_DATASOURCE_USERNAME","SPRING_FLYWAY_USER"})
    void aDifferentConfiguredPrincipalIsRejectedBeforeConnecting(String variable) {
        var variables=complete();variables.put(variable,"sis_unapproved_fixture");denied(variables,"approved");
    }

    @ParameterizedTest
    @CsvSource({"SPRING_DATASOURCE_USERNAME,spring.datasource.username","SPRING_DATASOURCE_PASSWORD,spring.datasource.password",
        "SPRING_FLYWAY_USER,spring.flyway.user","SPRING_FLYWAY_PASSWORD,spring.flyway.password"})
    void aMissingOrBlankIdentityStopsTheStart(String variable,String setting) {
        var missing=complete();missing.remove(variable);denied(missing,setting);
        for(String blank:new String[]{"","   "}) {var empty=complete();empty.put(variable,blank);denied(empty,setting);}
    }
    @ParameterizedTest @ValueSource(strings={"sis_app_runtime"," sis_app_runtime ","SIS_APP_RUNTIME"})
    void theSameLoginForBothStopsTheStart(String login) {
        var same=complete();same.put("SPRING_FLYWAY_USER",login);denied(same,"two different PostgreSQL logins");
    }
    /** A session that answers the identity query with these values. */
    static Statement session(String role,String login,boolean administrative) throws SQLException {
        var statement=mock(Statement.class);var row=mock(ResultSet.class);var attributes=mock(ResultSet.class);var membership=mock(ResultSet.class);
        when(statement.executeQuery("select current_user,session_user")).thenReturn(row);when(row.next()).thenReturn(true);
        when(row.getString(1)).thenReturn(role);when(row.getString(2)).thenReturn(login);
        when(statement.executeQuery(contains("rolcanlogin"))).thenReturn(attributes);when(attributes.next()).thenReturn(true);
        when(attributes.getString(1)).thenReturn(login);when(attributes.getBoolean(2)).thenReturn(true);
        when(attributes.getBoolean(4)).thenReturn(administrative);when(attributes.getInt(9)).thenReturn(-1);when(attributes.getBoolean(10)).thenReturn(true);
        when(statement.executeQuery(contains("pg_auth_members"))).thenReturn(membership);when(membership.next()).thenReturn(true,false);
        when(membership.getString(1)).thenReturn("sis_s404_schema_owner");when(membership.getBoolean(3)).thenReturn(true);
        authority(statement,DatabaseAuthority.PREPARED);
        return statement;
    }
    /** The catalog query answers with exactly these facts; null stands for one that PostgreSQL could not resolve. */
    static Statement authority(Statement statement,Collection<String> facts) throws SQLException {
        var rows=mock(ResultSet.class);var left=new ArrayList<>(facts).iterator();
        when(rows.next()).thenAnswer(call->left.hasNext());when(rows.getString(1)).thenAnswer(call->left.next());
        doReturn(rows).when(statement).executeQuery(DatabaseAuthority.FACTS);
        return statement;
    }
    static void authorityDenied(Collection<String> facts,boolean migrated,String detail) throws SQLException {
        var statement=authority(mock(Statement.class),facts);
        var error=assertThrows(IllegalStateException.class,()->DatabaseAuthority.require(statement,migrated));
        assertTrue(error.getMessage().contains(detail),error.getMessage());
    }
    @Test void onlyTheCompleteApprovedAuthorityIsAccepted() throws Exception {
        var complete=new HashSet<>(DatabaseAuthority.PREPARED);complete.addAll(DatabaseAuthority.MIGRATED);
        DatabaseAuthority.require(authority(mock(Statement.class),DatabaseAuthority.PREPARED),false);
        DatabaseAuthority.require(authority(mock(Statement.class),complete),false);
        DatabaseAuthority.require(authority(mock(Statement.class),complete),true);
        authorityDenied(DatabaseAuthority.PREPARED,true,"missing: [effective sis_app_runtime public.academic_term DELETE, effective sis_app_runtime public.academic_term INSERT");
        authorityDenied(List.of(),false,"Unexpected: [], missing: [database");
        for(String fact:complete) {var less=new HashSet<>(complete);less.remove(fact);authorityDenied(less,true,"Unexpected: [], missing: ["+fact+"]");}
        for(String fact:Arrays.asList("member sis_grade_runtime pg_read_all_data t t f",null)) {
            var more=new ArrayList<>(complete);more.add(fact);
            for(boolean migrated:new boolean[]{false,true})authorityDenied(more,migrated,"Unexpected: ["+fact+"], missing: []");
        }
    }
    @Test void unreadableAuthorityStopsTheMigrationBeforeTheRoleChange() throws Exception {
        var session=session("sis_s404_schema_owner","sis_s404_migrator",false);
        doThrow(new SQLException("denied","42501")).when(session).executeQuery(DatabaseAuthority.FACTS);
        assertThrows(IllegalStateException.class,()->DatabaseAccounts.requireSchemaOwner(session,INIT,"sis_s404_migrator"));verify(session,never()).execute(INIT);
        var fresh=authority(session("sis_s404_schema_owner","sis_s404_migrator",false),List.of());
        assertThrows(IllegalStateException.class,()->DatabaseAccounts.requireSchemaOwner(fresh,INIT,"sis_s404_migrator"));verify(fresh,never()).execute(INIT);
    }
    @Test void switchingFlywayOffCannotSkipTheChecks() {
        var variables=complete();variables.put("SPRING_FLYWAY_ENABLED","false");denied(variables,"spring.flyway.enabled must stay true");
    }
    static final String INIT="SET ROLE sis_s404_schema_owner";
    @Test void onlyTheSchemaOwnerRoleOfTheConfiguredLoginMayMigrate() throws Exception {
        var approved=session("sis_s404_schema_owner","sis_s404_migrator",false);
        DatabaseAccounts.requireSchemaOwner(approved,INIT,"sis_s404_migrator");verify(approved).execute(INIT);
        for(var wrong:new Statement[]{session("sis_s404_migrator","sis_s404_migrator",false),session("sis_grade_runtime","sis_s404_migrator",false),
                session("sis_s404_schema_owner","sis_app_runtime",false),session("sis_s404_schema_owner","sis_s404_migrator",true)})
            assertThrows(IllegalStateException.class,()->DatabaseAccounts.requireSchemaOwner(wrong,INIT,"sis_s404_migrator"));
    }
    @Test void missingInitSqlIsRefusedWithoutTouchingTheSession() {
        for(String missing:new String[]{null,""," \n"}) {
            var session=mock(Statement.class);
            assertThrows(IllegalStateException.class,()->DatabaseAccounts.requireSchemaOwner(session,missing,"sis_s404_migrator"));
            verifyNoInteractions(session);
        }
    }
    @Test void aRefusedRoleChangeStopsTheMigration() throws Exception {
        var session=session("sis_s404_schema_owner","sis_s404_migrator",false);when(session.execute(INIT)).thenThrow(new SQLException("denied","42501"));
        var error=assertThrows(IllegalStateException.class,()->DatabaseAccounts.requireSchemaOwner(session,INIT,"sis_s404_migrator"));
        assertEquals("42501",assertInstanceOf(SQLException.class,error.getCause()).getSQLState());
    }
}

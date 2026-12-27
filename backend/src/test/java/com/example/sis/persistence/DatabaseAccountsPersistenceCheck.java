package com.example.sis.persistence;

import static org.junit.jupiter.api.Assertions.*;
import com.example.sis.SisFoundationApplication;
import com.example.sis.auth.PasswordHashing;
import java.net.URI;
import java.net.http.*;
import java.sql.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** S4-04 two-account boundary (#101) on real PostgreSQL 18.7. The runner created both logins with scripts/sis_database_accounts.sql,
 * the file that Compose uses too, on two servers: the first has the database of the running application, the second those of the cases tagged
 * "own-database", which must stay empty until the setup is right. The start guard accepts one SIS database per server, so the latter take turns.
 */
class DatabaseAccountsPersistenceCheck {
    static final String APPLICATION="sis_app_runtime",MIGRATOR="sis_s404_migrator",OWNER="sis_s404_schema_owner",RUNTIME="sis_grade_runtime";
    static final String COORDINATOR="sis_s404_coordinator",OPERATOR="sis_s404_operator",PASSWORD="Synthetic-accounts-test-only";
    static final String USER_OBJECTS="n.nspname !~ '^pg_' and n.nspname<>'information_schema'";
    static final ObjectMapper JSON=new ObjectMapper();
    static String url,denied,superuser;static ConfigurableApplicationContext web;static Connection admin;

    static String variable(String name) {var value=System.getenv(name);assertNotNull(value,name);return value;}
    static Connection connect(String database,String user,String password) throws SQLException {return DriverManager.getConnection(database,user,password);}
    static Connection application() throws SQLException {return connect(url,APPLICATION,variable("SIS_APP_RUNTIME_PASSWORD"));}
    static Connection migrator() throws SQLException {return connect(url,MIGRATOR,variable("SPRING_FLYWAY_PASSWORD"));}
    static ConfigurableApplicationContext start(WebApplicationType type,String database,String... changes) {
        var arguments=new ArrayList<>(List.of("--spring.profiles.active=postgres","--spring.main.banner-mode=off","--sis.auth.enabled=true","--server.port=0",
            "--spring.datasource.url="+database,"--spring.datasource.username="+APPLICATION,"--spring.datasource.password="+variable("SIS_APP_RUNTIME_PASSWORD")));
        arguments.addAll(List.of(changes)); // the last value of a repeated argument does not win, so every change uses another name
        return new SpringApplicationBuilder(SisFoundationApplication.class).web(type).run(arguments.toArray(String[]::new));
    }
    static List<String> rows(Connection connection,String query) throws SQLException {
        var values=new ArrayList<String>();
        try(var statement=connection.createStatement();var result=statement.executeQuery(query)) {while(result.next())values.add(result.getString(1));}
        return values;
    }
    static void refused(Connection connection,String... statements) throws SQLException {
        for(String sql:statements)
            try(var statement=connection.createStatement()) {assertEquals("42501",assertThrows(SQLException.class,()->statement.execute(sql),sql).getSQLState(),sql);}
    }

    @BeforeAll static void start() throws Exception {
        assertEquals("yes",System.getenv("SIS_APPLICATION_PERSISTENCE_DISPOSABLE"));
        url=variable("SIS_ACCOUNTS_URL");denied=variable("SIS_ACCOUNTS_DENIED_URL");superuser=variable("SPRING_DATASOURCE_USERNAME");
        assertTrue(url.matches("jdbc:postgresql://127\\.0\\.0\\.1:\\d+/sis_accounts_[0-9a-f]{12}")&&denied.matches("jdbc:postgresql://127\\.0\\.0\\.1:\\d+/sis_accounts_denied_[0-9a-f]{12}"));
        assertNotEquals(server(url),server(denied),"each declared database needs its own server");
        for(String database:List.of(url,denied)) {
            connectAdmin(database,"postgres");
            assertEquals("18.7",rows(admin,"show server_version").getFirst().split(" ")[0]);
            for(String role:List.of(COORDINATOR,OPERATOR))execute(admin,"create role "+role+" nologin"); // they exist on a real target, so a refusal must not mean "unknown role"
        }
    }
    static String server(String database) {return database.substring(0,database.lastIndexOf('/')+1);}
    static void connectAdmin(String server,String database) throws SQLException {
        if(admin!=null)admin.close();
        admin=connect(server(server)+database,superuser,variable("SPRING_DATASOURCE_PASSWORD"));
    }
    @BeforeEach void adminOnTheServerOfTheCase(TestInfo test) throws Exception {
        if(test.getTags().contains("own-database")) {connectAdmin(denied,"postgres");return;}
        connectAdmin(url,name(url));
        if(web==null)web=start(WebApplicationType.SERVLET,url);
    }
    @AfterAll static void stop() throws Exception {if(web!=null)web.close();if(admin!=null)admin.close();}

    static JsonNode call(HttpClient http,int status,String method,String path,String body,String token) throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+((WebServerApplicationContext)web).getWebServer().getPort()+path)).header("Content-Type","application/json");
        if(token!=null)request.header("Authorization","Bearer "+token);
        var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(status,response.statusCode(),response.body());
        return JSON.readTree(response.body());
    }
    static String emptyGuardDatabase() {return PostgresTestAccounts.newDatabase(denied,"sis_accounts_guard_",superuser,variable("SPRING_DATASOURCE_PASSWORD"));}
    static RuntimeException deniedBeforeMigration(String database,String expected,String... changes) throws Exception {
        // A successful start must close even when assertThrows subsequently fails on the unfixed source.
        var error=assertThrows(RuntimeException.class,()->start(WebApplicationType.NONE,database,changes).close());
        boolean found=false;for(Throwable cause=error;cause!=null;cause=cause.getCause())found|=String.valueOf(cause.getMessage()).contains(expected);
        assertTrue(found,()->"Expected credential/role guard: "+expected+", not an unrelated startup failure");
        try(var connection=connect(database,superuser,variable("SPRING_DATASOURCE_PASSWORD"))) {
            assertEquals(List.of(),rows(connection,"select c.relname from pg_class c join pg_namespace n on n.oid=c.relnamespace where "+USER_OBJECTS),"No Grade, audit, schema or Flyway history may be written");
        }
        return error;
    }
    void substituteApplicationLoginIsRejectedBeforeMigration() throws Exception {
        // The configured superuser really authenticates; rejection cannot mean an unknown login or wrong password.
        String database=emptyGuardDatabase(),name=database.substring(database.lastIndexOf('/')+1),substitute="sis_other_application";
        try(var statement=admin.createStatement()) {
            statement.execute("create role "+substitute+" login inherit nosuperuser nocreatedb nocreaterole noreplication nobypassrls password 'Synthetic-substitute-only'");
            statement.execute("grant "+RUNTIME+" to "+substitute+" with inherit true,set true,admin false");
            statement.execute("grant connect on database "+name+" to "+substitute);
            try {
                for(var credentials:List.of(new String[]{superuser,variable("SPRING_DATASOURCE_PASSWORD")},new String[]{substitute,"Synthetic-substitute-only"})) {
                    var environment=new org.springframework.core.env.StandardEnvironment();
                    environment.getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource("substitute-application",Map.of(
                        "spring.datasource.username",credentials[0],"spring.datasource.password",credentials[1])));
                    var error=assertThrows(RuntimeException.class,()->new SpringApplicationBuilder(SisFoundationApplication.class).environment(environment)
                        .web(WebApplicationType.NONE).run("--spring.profiles.active=postgres","--sis.auth.enabled=false","--spring.datasource.url="+database).close());
                    boolean intended=false;for(Throwable cause=error;cause!=null;cause=cause.getCause())intended|=String.valueOf(cause.getMessage()).contains("approved application login");
                    assertTrue(intended,"The exact-identity guard, not a connection failure, must reject the substitute");
                    try(var connection=connect(database,superuser,variable("SPRING_DATASOURCE_PASSWORD"))) {assertEquals(List.of(),rows(connection,"select c.relname from pg_class c join pg_namespace n on n.oid=c.relnamespace where "+USER_OBJECTS));}
                }
            } finally {statement.execute("revoke connect on database "+name+" from "+substitute);statement.execute("drop role "+substitute);}
        }
    }
    void substituteMigrationLoginIsRejectedBeforeMigration() throws Exception {
        String database=emptyGuardDatabase(),substitute="sis_other_migrator";
        try(var statement=admin.createStatement()) {
            statement.execute("create role "+substitute+" login noinherit nosuperuser nocreatedb nocreaterole noreplication nobypassrls password 'Synthetic-substitute-only'");
            statement.execute("grant "+OWNER+" to "+substitute+" with inherit false,set true,admin false");
            statement.execute("grant connect on database "+database.substring(database.lastIndexOf('/')+1)+" to "+substitute);
        }
        try {deniedBeforeMigration(database,"approved migration login","--spring.flyway.user="+substitute,"--spring.flyway.password=Synthetic-substitute-only");}
        finally {try(var statement=admin.createStatement()) {statement.execute("revoke connect on database "+database.substring(database.lastIndexOf('/')+1)+" from "+substitute);statement.execute("drop role "+substitute);}}
    }
    void roleAttributesAndMembershipChangesAreRejectedBeforeMigration() throws Exception {
        // Mutations are confined to the runner-owned cluster; restore every role change even on an assertion failure.
        String database=emptyGuardDatabase();
        String[][] mutations={
            {APPLICATION,"superuser","nosuperuser"},{APPLICATION,"createdb","nocreatedb"},{APPLICATION,"createrole","nocreaterole"},
            {APPLICATION,"replication","noreplication"},{APPLICATION,"bypassrls","nobypassrls"},{APPLICATION,"noinherit","inherit"},
            {MIGRATOR,"superuser","nosuperuser"},{MIGRATOR,"createdb","nocreatedb"},{MIGRATOR,"createrole","nocreaterole"},
            {MIGRATOR,"replication","noreplication"},{MIGRATOR,"bypassrls","nobypassrls"},{MIGRATOR,"inherit","noinherit"},
            {APPLICATION,"connection limit 100","connection limit -1"},{MIGRATOR,"connection limit 100","connection limit -1"},
            {APPLICATION,"set search_path=public","reset search_path"},{MIGRATOR,"set search_path=public","reset search_path"}};
        for(var mutation:mutations) {
            try(var statement=admin.createStatement()) {
                statement.execute("alter role "+mutation[0]+" "+mutation[1]);
                try {deniedBeforeMigration(database,mutation[0].equals(APPLICATION)?"approved application login":"approved migration login");}
                finally {statement.execute("alter role "+mutation[0]+" "+mutation[2]);}
            }
        }
        for(String login:List.of(APPLICATION,MIGRATOR)) {
            String parent=login.equals(APPLICATION)?RUNTIME:OWNER,inherit=login.equals(APPLICATION)?"true":"false";
            for(String options:List.of("inherit "+(inherit.equals("true")?"false":"true")+",set true,admin false","inherit "+inherit+",set false,admin false","inherit "+inherit+",set true,admin true")) {
                try(var statement=admin.createStatement()) {
                    statement.execute("grant "+parent+" to "+login+" with "+options);
                    try {deniedBeforeMigration(database,login.equals(APPLICATION)?"approved application login":"approved migration login");}
                    finally {statement.execute("grant "+parent+" to "+login+" with inherit "+inherit+",set true,admin false");}
                }
            }
            try(var statement=admin.createStatement()) {
                statement.execute("grant pg_read_all_data to "+login);
                try {deniedBeforeMigration(database,login.equals(APPLICATION)?"approved application login":"approved migration login");}
                finally {statement.execute("revoke pg_read_all_data from "+login);}
            }
            try(var statement=admin.createStatement()) {
                statement.execute("revoke "+parent+" from "+login);
                try {deniedBeforeMigration(database,login.equals(APPLICATION)?"approved application login":"approved migration login");}
                finally {statement.execute("grant "+parent+" to "+login+" with inherit "+inherit+",set true,admin false");}
            }
        }
    }
    void missingBlankSameAndIncorrectCredentialsAreRejectedBeforeMigration() throws Exception {
        String database=emptyGuardDatabase();
        var complete=new HashMap<String,Object>(Map.of("SPRING_DATASOURCE_USERNAME",APPLICATION,"SPRING_DATASOURCE_PASSWORD",variable("SIS_APP_RUNTIME_PASSWORD"),
            "SPRING_FLYWAY_USER",MIGRATOR,"SPRING_FLYWAY_PASSWORD",variable("SPRING_FLYWAY_PASSWORD"),"SPRING_FLYWAY_INITSQLS_0","SET ROLE "+OWNER));
        for(String setting:List.of("SPRING_DATASOURCE_USERNAME","SPRING_DATASOURCE_PASSWORD","SPRING_FLYWAY_USER","SPRING_FLYWAY_PASSWORD")) {
            for(String value:new String[]{null,"","   "}) {
                var values=new HashMap<>(complete);if(value==null)values.remove(setting);else values.put(setting,value);
                credentialEnvironmentIsDenied(database,values,"must be set explicitly");
            }
        }
        var same=new HashMap<>(complete);same.put("SPRING_FLYWAY_USER",APPLICATION);same.put("SPRING_FLYWAY_PASSWORD",complete.get("SPRING_DATASOURCE_PASSWORD"));
        credentialEnvironmentIsDenied(database,same,"two different PostgreSQL logins");
        for(String setting:List.of("SPRING_DATASOURCE_PASSWORD","SPRING_FLYWAY_PASSWORD")) {
            var wrong=new HashMap<>(complete);wrong.put(setting,"Synthetic-deliberately-wrong-password");
            credentialEnvironmentIsDenied(database,wrong,"28P01");
        }
    }
    void credentialEnvironmentIsDenied(String database,Map<String,Object> values,String expected) throws Exception {
        var environment=new org.springframework.core.env.StandardEnvironment();
        environment.getPropertySources().remove(org.springframework.core.env.StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(org.springframework.core.env.StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().addFirst(new org.springframework.core.env.SystemEnvironmentPropertySource("only-owned-fixture",values));
        var error=assertThrows(RuntimeException.class,()->new SpringApplicationBuilder(SisFoundationApplication.class).environment(environment)
            .web(WebApplicationType.NONE).run("--spring.profiles.active=postgres","--sis.auth.enabled=false","--spring.datasource.url="+database).close());
        boolean intended=false;
        for(Throwable cause=error;cause!=null;cause=cause.getCause()) {
            intended|=String.valueOf(cause.getMessage()).contains(expected);
            if(cause instanceof SQLException sql)intended|=expected.equals(sql.getSQLState());
        }
        assertTrue(intended,"Expected credential rejection, not an unrelated startup failure");
        try(var connection=connect(database,superuser,variable("SPRING_DATASOURCE_PASSWORD"))) {assertEquals(List.of(),rows(connection,"select c.relname from pg_class c join pg_namespace n on n.oid=c.relnamespace where "+USER_OBJECTS));}
    }
    @Test void applicationWorksWithItsOwnLoginOnASchemaMigratedByTheOwner() throws Exception {
        assertEquals(List.of("7"),rows(admin,"select count(*) from public.flyway_schema_history where success"));
        assertEquals(List.of(OWNER),rows(admin,"select distinct pg_get_userbyid(c.relowner) from pg_class c join pg_namespace n on n.oid=c.relnamespace where "+USER_OBJECTS),"Flyway's own table included");
        assertEquals(List.of(OWNER),rows(admin,"select distinct pg_get_userbyid(p.proowner) from pg_proc p join pg_namespace n on n.oid=p.pronamespace where "+USER_OBJECTS));
        assertEquals(List.of(APPLICATION),rows(admin,"select distinct usename from pg_stat_activity where datname=current_database() and pid<>pg_backend_pid()"),"only the application is still connected");
        String hash=new PasswordHashing().hash(PASSWORD);
        try(var statement=admin.createStatement()) {
            statement.execute("""
                with s as (insert into student(student_number,first_name,last_name,email,email_normalized,status) values ('ACC-1','Synthetic','Student','a@example.test','a@example.test','ACTIVE') returning id),
                     sa as (insert into account(username_normalized,password_hash,status,role,student_id) select 'acc-student','%1$s','ACTIVE','STUDENT',id from s),
                     ia as (insert into account(username_normalized,password_hash,status,role) values ('acc-instructor','%1$s','ACTIVE','INSTRUCTOR') returning id),
                     i as (insert into instructor(account_id) select id from ia returning id),
                     d as (insert into department(name) values ('Synthetic') returning id),
                     c as (insert into course(course_code,course_code_normalized,course_name,local_credit,ects_credit,department_id,status) select 'ACC','acc','Synthetic',1,1,id,'ACTIVE' from d returning id),
                     t as (insert into academic_term default values returning id),
                     o as (insert into course_offering(course_id,term_id,instructor_id,capacity,enrollment_start,enrollment_end,status) select c.id,t.id,i.id,5,now()-interval '1 hour',now()+interval '1 day','ACTIVE' from c,t,i returning id)
                insert into enrollment(student_id,course_offering_id) select s.id,o.id from s,o""".formatted(hash));
        }
        String path=rows(admin,"select '/api/v1/instructor/course-offerings/'||course_offering_id||'/registrations/'||id||'/grade' from enrollment").getFirst();
        try(var http=HttpClient.newHttpClient()) {
            String instructor=call(http,200,"POST","/api/v1/auth/login","{\"username\":\"acc-instructor\",\"password\":\""+PASSWORD+"\"}",null).get("accessToken").stringValue();
            String student=call(http,200,"POST","/api/v1/auth/login","{\"username\":\"acc-student\",\"password\":\""+PASSWORD+"\"}",null).get("accessToken").stringValue();
            int version=call(http,201,"PUT",path,"{\"value\":85.5}",instructor).get("version").intValue();
            call(http,200,"POST",path+"/publication","{\"version\":"+version+"}",instructor);
            assertTrue(call(http,200,"GET","/api/v1/me/grades",null,student).toString().contains("85.5"));
        }
        assertEquals(List.of("PUBLISHED"),rows(admin,"select status from grade"));
        assertNotEquals(List.of("0"),rows(admin,"select count(*) from grade_audit"));
    }
    @Test void bothLoginsHaveExactlyTheApprovedAttributesMembershipsAndDatabaseAuthority() throws Exception {
        assertEquals(List.of("sis_app_runtime t t f f f f f -1 -","sis_s404_migrator t f f f f f f -1 -"),rows(admin,
            "select concat_ws(' ',rolname,rolcanlogin,rolinherit,rolsuper,rolcreatedb,rolcreaterole,rolreplication,rolbypassrls,rolconnlimit,coalesce(rolconfig::text,'-')) from pg_roles where rolname in ('"+APPLICATION+"','"+MIGRATOR+"') order by rolname"));
        assertEquals(List.of("sis_app_runtime sis_grade_runtime t t f","sis_s404_migrator sis_s404_schema_owner f t f"),rows(admin,
            "select concat_ws(' ',member::regrole,roleid::regrole,inherit_option,set_option,admin_option) from pg_auth_members where pg_get_userbyid(member) like 'sis\\_%' order by 1"));
        assertEquals(List.of("sis_app_runtime CONNECT","sis_s404_migrator CONNECT","sis_s404_schema_owner CREATE"),rows(admin,
            "select concat_ws(' ',case when a.grantee=0 then 'PUBLIC' else pg_get_userbyid(a.grantee) end,a.privilege_type) from pg_database d cross join lateral aclexplode(d.datacl) a where d.datname=current_database() and a.grantee<>d.datdba order by 1"));
        assertEquals(List.of(),rows(admin,"select datname from pg_database d cross join lateral aclexplode(coalesce(d.datacl,acldefault('d',d.datdba))) a where d.datname in ('postgres','template1') and a.grantee=0"));
        // No object grant names a login: all runtime privileges come from the one group role.
        assertEquals(List.of(),rows(admin,"select c.relname from pg_class c cross join lateral aclexplode(c.relacl) a where a.grantee in ('"+APPLICATION+"'::regrole,'"+MIGRATOR+"'::regrole)"));
        assertEquals(List.of(),rows(admin,"select defaclobjtype::text from pg_default_acl"));
    }
    @Test void applicationLoginHasOnlyTheGradeRuntimePrivileges() throws Exception {
        assertEquals(List.of("grade_audit INSERT,SELECT"),rows(admin,"""
            select format('%s %s',c.relname,string_agg(p,',' order by p)) from pg_class c join pg_namespace n on n.oid=c.relnamespace
            cross join unnest(array['SELECT','INSERT','UPDATE','DELETE','TRUNCATE','REFERENCES','TRIGGER','MAINTAIN']) p
            where c.relkind='r' and\s"""+USER_OBJECTS+" and has_table_privilege('"+APPLICATION+"',c.oid,p) group by c.relname having string_agg(p,',' order by p)<>'DELETE,INSERT,SELECT,UPDATE'"));
        try(var c=application()) {
            assertEquals(List.of("11"),rows(c,"select count(*) from pg_class c join pg_namespace n on n.oid=c.relnamespace where c.relkind='r' and "+USER_OBJECTS+" and has_table_privilege(c.oid,'SELECT')"),"product tables only, without the migration history");
            refused(c,"create table public.intruder(id int)","create temp table intruder(id int)","create schema intruder","create role intruder","create database intruder",
                "create function public.intruder() returns int language sql as 'select 1'","alter table public.grade add column intruder int","drop table public.grade","truncate public.grade",
                "alter table public.grade_audit disable trigger all","update public.grade_audit set id=id","delete from public.grade_audit",
                "select * from public.flyway_schema_history","insert into public.flyway_schema_history(installed_rank,description,type,script,installed_by,execution_time,success) values (99,'x','SQL','x','x',0,true)",
                "grant sis_grade_runtime to "+MIGRATOR,"select pg_read_file('PG_VERSION')","copy public.grade to program 'true'");
            // Without the grant option PostgreSQL answers with a warning and grants nothing.
            try(var statement=c.createStatement()) {statement.execute("grant select on public.grade to "+COORDINATOR+",public");assertNotNull(statement.getWarnings());}
            assertEquals(List.of("f"),rows(admin,"select has_table_privilege('"+COORDINATOR+"','public.grade','SELECT')"));
            for(String role:List.of(OWNER,MIGRATOR,COORDINATOR,OPERATOR,superuser))refused(c,"set role \""+role+"\"","set session authorization \""+role+"\"");
            try(var statement=c.createStatement()) {statement.execute("set role "+RUNTIME);} // the one approved role, used by GradeService
            refused(c,"create table public.intruder(id int)","set role "+OWNER,"delete from public.grade_audit");
        }
        otherDatabasesAreClosed(APPLICATION,variable("SIS_APP_RUNTIME_PASSWORD"));
    }
    @Test void migrationLoginCanWorkOnlyAsTheSchemaOwner() throws Exception {
        try(var c=migrator()) {
            // NOINHERIT: without SET ROLE the login can do nothing in the schema.
            refused(c,"create table public.intruder(id int)","create schema intruder","create temp table intruder(id int)","select * from public.flyway_schema_history","select * from public.account","drop table public.grade");
            for(String role:List.of(RUNTIME,APPLICATION,COORDINATOR,OPERATOR,superuser))refused(c,"set role \""+role+"\"","set session authorization \""+role+"\"");
            c.setAutoCommit(false);
            try(var statement=c.createStatement()) {statement.execute("set local role "+OWNER);statement.execute("create table public.owner_probe(id int)");}
            c.rollback();
            try(var statement=c.createStatement()) {statement.execute("set role "+OWNER);}
            c.commit();c.setAutoCommit(true);
            for(String role:List.of(RUNTIME,APPLICATION,COORDINATOR,OPERATOR,superuser))refused(c,"set role \""+role+"\"");
            refused(c,"create role intruder","alter role "+MIGRATOR+" superuser","alter role "+APPLICATION+" password 'x'","grant "+COORDINATOR+" to "+MIGRATOR,"create temp table intruder(id int)","select pg_read_file('PG_VERSION')");
        }
        assertEquals(List.of(),rows(admin,"select relname from pg_class where relname in ('owner_probe','intruder')"));
        otherDatabasesAreClosed(MIGRATOR,variable("SPRING_FLYWAY_PASSWORD"));
    }
    static void otherDatabasesAreClosed(String login,String password) throws SQLException {
        for(String database:List.of("postgres","template1")) {
            String target=server(url)+database;
            var opened=new Connection[1]; // only set, and then closed, when the server wrongly accepts the login
            try {assertEquals("42501",assertThrows(SQLException.class,()->opened[0]=connect(target,login,password)).getSQLState(),database);}
            finally {if(opened[0]!=null)opened[0].close();}
        }
    }
    static String name(String database) {return database.substring(database.lastIndexOf('/')+1);}
    static void execute(Connection connection,String commands) throws SQLException {try(var statement=connection.createStatement()) {statement.execute(commands);}}
    /** CREATE, DROP and ALTER DATABASE need a command of their own. */
    static void each(Connection connection,String commands) throws SQLException {for(String command:commands.split(";"))execute(connection,command);}

    /** F120-2: I1, I2 and other indirect paths, with the real application start. The logins themselves stay exactly as approved. */
    @Tag("own-database") @Test void indirectRoleAndPublicPrivilegesStopTheStartBeforeMigration() throws Exception {
        String database=emptyGuardDatabase();
        for(String[] drift:new String[][]{
                {"grant pg_read_all_data to "+RUNTIME,"revoke pg_read_all_data from "+RUNTIME,"reach "+APPLICATION+" pg_read_all_data"}, // I1
                {"alter role "+OWNER+" superuser","alter role "+OWNER+" nosuperuser","role "+OWNER+" f t t"}, // I2
                {"create role sis_start_probe nologin;grant pg_write_all_data to sis_start_probe;grant sis_start_probe to "+OWNER,"drop role sis_start_probe","reach "+MIGRATOR+" pg_write_all_data"},
                {"grant temporary on database "+name(database)+" to public","revoke temporary on database "+name(database)+" from public","database PUBLIC TEMPORARY"}}) {
            execute(admin,drift[0]);
            try {deniedBeforeMigration(database,drift[2]);} finally {execute(admin,drift[1]);}
        }
        start(WebApplicationType.NONE,database).close();
        try(var c=connect(database,superuser,variable("SPRING_DATASOURCE_PASSWORD"))) {assertEquals(List.of("7"),rows(c,"select count(*) from public.flyway_schema_history where success"));}
    }
    /** Arda's reviews of bf51ed6 and cf3a0bb, with the real application start before the migration and after it: a setting for every role, a fifth
     * database whether it accepts connections or not, an expected database that was renamed or removed, and CONNECT or TEMP on any of them. */
    @Tag("own-database") @Test void databaseWideSettingsAndOtherDatabasesStopTheStartUntilTheyAreRemoved() throws Exception {
        String database=emptyGuardDatabase(),name=name(database),other="sis_probe_database",missing="missing: [server-database ";
        connectAdmin(database,name); // "postgres" can only be renamed or removed while nobody uses it
        // The two cases with DROP DATABASE remove what initdb created, so they need the proof that the whole cluster is a disposable one of this run.
        try(var statement=admin.createStatement()) {PostgresTestAccounts.requireCluster(statement,database,variable("SIS_TEST_CLUSTERS"));}
        for(String maintenance:List.of("postgres","template1"))
            try(var c=connect(server(database)+maintenance,superuser,variable("SPRING_DATASOURCE_PASSWORD"))) {assertEquals(List.of(),rows(c,"select c.relname from pg_class c join pg_namespace n on n.oid=c.relnamespace where "+USER_OBJECTS),maintenance);}
        String[][] drifts={
            {"alter database "+name+" set session_replication_role=replica","alter database "+name+" reset session_replication_role","setting every-role "+name+" session_replication_role"},
            {"alter role all set session_replication_role=replica","alter role all reset session_replication_role","setting every-role every-database session_replication_role"},
            {"create database "+other+" template template0","drop database "+other,"other-database "+other},
            {"create database "+other+" template template0 allow_connections false","drop database "+other,"other-database "+other},
            {"alter database postgres rename to "+other,"alter database "+other+" rename to postgres",missing+"postgres]"},
            {"alter database template0 rename to "+other,"alter database "+other+" rename to template0",missing+"template0 closed]"},
            {"alter database template1 rename to "+other,"alter database "+other+" rename to template1",missing+"template1]"},
            {"drop database postgres","create database postgres template template0;revoke all on database postgres from public",missing+"postgres]"},
            {"alter database template1 is_template false;drop database template1","create database template1 template template0 is_template true;revoke all on database template1 from public",missing+"template1]"},
            {"grant connect on database "+name+" to public","revoke connect on database "+name+" from public","database PUBLIC CONNECT"},
            {"grant temporary on database "+name+" to "+APPLICATION,"revoke temporary on database "+name+" from "+APPLICATION,"database "+APPLICATION+" TEMPORARY"},
            {"grant connect on database postgres to public","revoke connect on database postgres from public","database postgres PUBLIC CONNECT"},
            {"grant temporary on database template1 to "+MIGRATOR,"revoke temporary on database template1 from "+MIGRATOR,"database template1 "+MIGRATOR+" TEMPORARY"}};
        for(String[] drift:drifts) {
            each(admin,drift[0]);
            try {refusedByTheAuthorityGuard(deniedBeforeMigration(database,drift[2]),drift[2]);} finally {each(admin,drift[1]);}
        }
        start(WebApplicationType.NONE,database).close(); // the same database is accepted when every change is undone
        for(String[] drift:drifts) {
            each(admin,drift[0]);
            try {restartDenied(database,drift[2]);} finally {each(admin,drift[1]);}
        }
        start(WebApplicationType.NONE,database).close(); // exactly the target, postgres, template0 and template1
        assertEquals(List.of("7"),rows(admin,"select count(*) from public.flyway_schema_history where success"));
    }
    /** Mert's acceptance criterion: the test setup removes only what this run provably created. A name, even a declared one, is no proof. */
    @Tag("own-database") @Test void aDatabaseThatThisRunDidNotCreateIsNeverRemoved() throws Exception {
        String own=emptyGuardDatabase(),declared=name(denied),unknown="sis_probe_database",inventory="select oid||' '||datname from pg_database order by oid";
        assertEquals(List.of(),rows(admin,"select datname from pg_database where datname='"+declared+"'"),"the declared database of this run was removed for the new one");
        String mark=rows(admin,"select shobj_description(oid,'pg_database') from pg_database where datname='"+name(own)+"'").getFirst();
        String cluster=rows(admin,"select system_identifier from pg_control_system()").getFirst();
        assertEquals("sis-test-run "+variable("SIS_TEST_RUN_ID")+" "+cluster+" "+rows(admin,"select oid from pg_database where datname='"+name(own)+"'").getFirst(),mark);
        for(String foreign:List.of(declared,unknown)) {
            execute(admin,"create database "+foreign+" template template0");
            try {
                try(var c=connect(server(denied)+foreign,superuser,variable("SPRING_DATASOURCE_PASSWORD"))) {execute(c,"create table public.foreign_data as select 42 as id");}
                var before=rows(admin,inventory);
                String oid=rows(admin,"select oid from pg_database where datname='"+foreign+"'").getFirst();
                // no mark, the mark of another run, of our run on another cluster, and that of our own database, as a restored dump would bring it along
                for(String comment:List.of("null","'sis-test-run "+"0".repeat(32)+" "+cluster+" "+oid+"'","'sis-test-run "+variable("SIS_TEST_RUN_ID")+" 1"+cluster+" "+oid+"'","'"+mark+"'")) {
                    execute(admin,"comment on database "+foreign+" is "+comment);
                    for(org.junit.jupiter.api.function.Executable attempt:List.<org.junit.jupiter.api.function.Executable>of(()->PostgresTestAccounts.useOnly(own),DatabaseAccountsPersistenceCheck::emptyGuardDatabase)) {
                        var error=assertThrows(AssertionError.class,attempt,comment);
                        assertTrue(error.getMessage().contains("Nothing was removed")&&error.getMessage().contains(foreign),error.getMessage());
                    }
                    assertEquals(before,rows(admin,inventory),"neither the foreign database nor our own may be touched");
                }
                try(var c=connect(server(denied)+foreign,superuser,variable("SPRING_DATASOURCE_PASSWORD"))) {assertEquals(List.of("42"),rows(c,"select id from public.foreign_data"));}
            } finally {execute(admin,"drop database "+foreign);}
        }
        // The mark is right, but the server is not the cluster that the runner found new and empty behind this port.
        var before=rows(admin,inventory);String port=denied.replaceAll(".*:(\\d+)/.*","$1"),password=variable("SPRING_DATASOURCE_PASSWORD");
        for(String clusters:List.of("",port+"=1"+cluster,"1"+port+"="+cluster)) {
            var error=assertThrows(AssertionError.class,()->PostgresTestAccounts.useOnly(denied,true,superuser,password,clusters),clusters);
            assertTrue(error.getMessage().contains("Nothing was removed")&&error.getMessage().contains(cluster),error.getMessage());
            assertEquals(before,rows(admin,inventory));
        }
        PostgresTestAccounts.useOnly(denied); // with only databases of this run the change works again
        assertEquals(List.of(declared),rows(admin,"select datname from pg_database where datname not in ('postgres','template0','template1')"));
    }
    static void restartDenied(String database,String expected) {
        refusedByTheAuthorityGuard(assertThrows(RuntimeException.class,()->start(WebApplicationType.NONE,database).close(),expected),expected);
    }
    /** The fact must be in the message of the guard itself, and PostgreSQL must not have failed: a lost connection or a broken fixture is no refusal. */
    static void refusedByTheAuthorityGuard(Throwable error,String expected) {
        boolean found=false;
        for(Throwable cause=error;cause!=null;cause=cause.getCause()) {
            assertFalse(cause instanceof SQLException,()->expected+" expected, but: "+error);
            String message=String.valueOf(cause.getMessage());found|=message.contains("The approved database authority is required. ")&&message.contains(expected);
        }
        assertTrue(found,()->expected+" expected, but: "+error);
    }
    @Tag("own-database") @Test void driftAfterMigrationStopsTheRestartUntilItIsRemoved() throws Exception {
        String database=emptyGuardDatabase();start(WebApplicationType.NONE,database).close();
        try(var c=connect(database,superuser,variable("SPRING_DATASOURCE_PASSWORD"))) {
            for(String[] drift:new String[][]{
                    {"grant update on public.grade_audit to "+RUNTIME,"revoke update on public.grade_audit from "+RUNTIME,"effective "+APPLICATION+" public.grade_audit UPDATE"},
                    {"grant select on public.flyway_schema_history to public","revoke select on public.flyway_schema_history from public","relation public.flyway_schema_history PUBLIC SELECT"},
                    {"revoke insert on public.grade_audit from "+RUNTIME,"grant insert on public.grade_audit to "+RUNTIME,"missing: [effective "+APPLICATION+" public.grade_audit INSERT, relation public.grade_audit "+RUNTIME+" INSERT]"},
                    {"drop trigger grade_audit_append_only on public.grade_audit","create trigger grade_audit_append_only before update or delete or truncate on public.grade_audit for each statement execute function public.reject_grade_audit_mutation()","missing: [trigger public.grade_audit grade_audit_append_only"}}) {
                execute(c,drift[0]);
                try {restartDenied(database,drift[2]);} finally {execute(c,drift[1]);}
            }
            // The approved operator objects are not a drift: the lease guard and the coordinator's own grants (#101).
            execute(c,"grant usage on schema public to "+COORDINATOR+";grant select,maintain on all tables in schema public to "+COORDINATOR+";grant insert on public.account to "+COORDINATOR);
            execute(c,java.nio.file.Files.readString(java.nio.file.Path.of("..","scripts","require_migration_lease.sql")));
            execute(c,"alter event trigger sis_require_migration_lease disable");restartDenied(database,"event-trigger sis_require_migration_lease D ");
            execute(c,"alter event trigger sis_require_migration_lease enable");
            start(WebApplicationType.NONE,database).close();
            assertEquals(List.of("7"),rows(c,"select count(*) from public.flyway_schema_history"));
        }
    }
    /** One drift, how to remove it, and the fact that has to be named. The database is migrated and every drift is removed again. */
    static List<String[]> drifts(String database) throws SQLException {
        var drifts=new ArrayList<String[]>();
        String audit=rows(admin,"select pg_get_functiondef('public.reject_grade_audit_mutation()'::regprocedure)").getFirst();
        for(String role:List.of(RUNTIME,OWNER)) {
            for(String attribute:List.of("superuser","createdb","createrole","replication","bypassrls","login"))
                drifts.add(new String[]{"alter role "+role+" "+attribute,"alter role "+role+" no"+attribute,"role "+role+" "});
            drifts.add(new String[]{"alter role "+role+" noinherit","alter role "+role+" inherit","role "+role+" f f"});
            drifts.add(new String[]{"alter role "+role+" connection limit 5","alter role "+role+" connection limit -1","role "+role+" f t f f f f f 5 -"});
            drifts.add(new String[]{"alter role "+role+" set work_mem='5MB'","alter role "+role+" reset work_mem","role "+role+" f t f f f f f -1 configured"});
            for(String system:rows(admin,"select rolname from pg_roles where rolname like 'pg\\_%' and rolname<>'pg_database_owner' order by 1"))
                drifts.add(new String[]{"grant "+system+" to "+role,"revoke "+system+" from "+role,"member "+role+" "+system+" t t f"});
        }
        for(String role:List.of(APPLICATION,MIGRATOR,RUNTIME,OWNER)) {
            drifts.add(new String[]{"grant "+role+" to sis_probe","revoke "+role+" from sis_probe","member sis_probe "+role+" "});
            drifts.add(new String[]{"alter role "+role+" in database "+database+" set work_mem='5MB'","alter role "+role+" in database "+database+" reset work_mem","setting "+role+" "});
        }
        for(String[] drift:new String[][]{
                // membership chains and unused options
                {"grant pg_write_all_data to sis_probe;grant sis_probe to "+RUNTIME,"revoke sis_probe from "+RUNTIME+";revoke pg_write_all_data from sis_probe","reach "+APPLICATION+" pg_write_all_data"},
                {"grant sis_probe to "+RUNTIME+" with inherit false,set false","revoke sis_probe from "+RUNTIME,"member "+RUNTIME+" sis_probe f f f"},
                {"grant "+OWNER+" to "+RUNTIME,"revoke "+OWNER+" from "+RUNTIME,"reach "+APPLICATION+" "+OWNER},
                {"grant "+RUNTIME+" to "+OWNER,"revoke "+RUNTIME+" from "+OWNER,"reach "+MIGRATOR+" "+RUNTIME},
                {"grant "+COORDINATOR+" to "+OWNER,"revoke "+COORDINATOR+" from "+OWNER,"reach "+MIGRATOR+" "+COORDINATOR},
                // databases
                {"grant connect on database "+database+" to public","revoke connect on database "+database+" from public","database PUBLIC CONNECT"},
                {"grant temporary on database "+database+" to public","revoke temporary on database "+database+" from public","effective "+APPLICATION+" database TEMPORARY"},
                {"grant create on database "+database+" to "+RUNTIME,"revoke create on database "+database+" from "+RUNTIME,"effective "+APPLICATION+" database CREATE"},
                {"grant temporary on database "+database+" to "+MIGRATOR,"revoke temporary on database "+database+" from "+MIGRATOR,"database "+MIGRATOR+" TEMPORARY"},
                {"grant connect on database "+database+" to "+APPLICATION+" with grant option","revoke grant option for connect on database "+database+" from "+APPLICATION,"database "+APPLICATION+" CONNECT WITH GRANT OPTION"},
                {"alter database "+database+" owner to "+OWNER,"alter database "+database+" owner to \""+superuser+"\";grant create on database "+database+" to "+OWNER,"owns "+OWNER+" pg_database"},
                {"grant connect on database postgres to public","revoke connect on database postgres from public","database postgres PUBLIC CONNECT"},
                {"grant connect on database template1 to "+APPLICATION,"revoke connect on database template1 from "+APPLICATION,"database template1 "+APPLICATION+" CONNECT"},
                {"grant temporary on database template1 to public","revoke temporary on database template1 from public","effective "+MIGRATOR+" database template1 TEMPORARY"},
                {"revoke connect on database template0 from public;alter database template0 allow_connections true","alter database template0 allow_connections false;grant connect on database template0 to public","server-database template0 open"},
                {"grant temporary on database template0 to "+MIGRATOR,"revoke temporary on database template0 from "+MIGRATOR,"database template0 "+MIGRATOR+" TEMPORARY"},
                {"alter database template1 rename to sis_probe_template","alter database sis_probe_template rename to template1","missing: [server-database template1]"},
                {"create database sis_probe_database template template0 allow_connections false","drop database sis_probe_database","other-database sis_probe_database"},
                {"create database sis_probe_database template template0","drop database sis_probe_database","effective "+MIGRATOR+" database sis_probe_database TEMPORARY"},
                {"create database sis_probe_database template template0 owner "+RUNTIME,"drop database sis_probe_database","effective "+APPLICATION+" database sis_probe_database CREATE"},
                // settings that reach every login of the database or of the server
                {"alter database "+database+" set work_mem='5MB'","alter database "+database+" reset work_mem","setting every-role "+database+" work_mem"},
                {"alter database "+database+" set sis.probe='x=y'","alter database "+database+" reset all","setting every-role "+database+" sis.probe]"},
                {"alter role all set search_path=public","alter role all reset search_path","setting every-role every-database search_path"},
                // schemas and ownership
                {"grant create on schema public to public","revoke create on schema public from public","schema public PUBLIC CREATE"},
                {"grant create on schema public to "+RUNTIME,"revoke create on schema public from "+RUNTIME,"effective "+APPLICATION+" schema public CREATE"},
                {"grant usage on schema sis_technical to "+RUNTIME,"revoke usage on schema sis_technical from "+RUNTIME,"schema sis_technical "+RUNTIME+" USAGE"},
                {"create schema sis_probe_space authorization "+APPLICATION,"drop schema sis_probe_space","owns "+APPLICATION+" pg_namespace"},
                {"create schema sis_probe_space","drop schema sis_probe_space","foreign-owner schema sis_probe_space"},
                {"create table public.sis_probe_table(id int)","drop table public.sis_probe_table","foreign-owner relation public.sis_probe_table"},
                {"alter table public.grade owner to "+APPLICATION,"alter table public.grade owner to "+OWNER,"owns "+APPLICATION+" pg_class"},
                // tables, columns and sequences
                {"grant insert on public.flyway_schema_history to "+RUNTIME,"revoke insert on public.flyway_schema_history from "+RUNTIME,"effective "+APPLICATION+" public.flyway_schema_history INSERT"},
                {"grant delete on public.grade_audit to public","revoke delete on public.grade_audit from public","relation public.grade_audit PUBLIC DELETE"},
                {"grant select on public.grade to public","revoke select on public.grade from public","effective "+MIGRATOR+" public.grade SELECT"},
                {"grant select on public.grade to "+APPLICATION,"revoke select on public.grade from "+APPLICATION,"relation public.grade "+APPLICATION+" SELECT"},
                {"grant select on public.grade to "+RUNTIME+" with grant option","revoke grant option for select on public.grade from "+RUNTIME,"relation public.grade "+RUNTIME+" SELECT WITH GRANT OPTION"},
                {"grant update(action) on public.grade_audit to "+RUNTIME,"revoke update(action) on public.grade_audit from "+RUNTIME,"column public.grade_audit.action "+RUNTIME+" UPDATE"},
                {"grant select(script) on public.flyway_schema_history to public","revoke select(script) on public.flyway_schema_history from public","column public.flyway_schema_history.script PUBLIC SELECT"},
                {"grant update on sequence public.grade_id_seq to "+RUNTIME,"revoke update on sequence public.grade_id_seq from "+RUNTIME,"effective "+APPLICATION+" public.grade_id_seq UPDATE"},
                {"create view public.sis_probe_view as select * from public.flyway_schema_history;grant select on public.sis_probe_view to "+RUNTIME,"drop view public.sis_probe_view","relation public.sis_probe_view "+RUNTIME+" SELECT"},
                // functions, PostgreSQL's own objects, parameters and the remaining object types
                {"create function public.sis_probe_definer() returns int language sql security definer as 'select 1'","drop function public.sis_probe_definer()","function public.sis_probe_definer() SECURITY DEFINER PUBLIC EXECUTE"},
                {"alter function public.reject_grade_audit_mutation() security definer","alter function public.reject_grade_audit_mutation() security invoker","function public.reject_grade_audit_mutation() SECURITY DEFINER PUBLIC EXECUTE"},
                {"grant execute on function pg_catalog.pg_read_file(text) to "+RUNTIME,"revoke execute on function pg_catalog.pg_read_file(text) from "+RUNTIME,"function pg_read_file(text) "+RUNTIME+" EXECUTE"},
                {"grant execute on function pg_catalog.pg_read_file(text) to public","revoke execute on function pg_catalog.pg_read_file(text) from public","system function pg_read_file(text) PUBLIC EXECUTE"},
                {"grant select on pg_catalog.pg_authid to "+RUNTIME,"revoke select on pg_catalog.pg_authid from "+RUNTIME,"relation pg_authid "+RUNTIME+" SELECT"},
                {"grant select on pg_catalog.pg_authid to public","revoke select on pg_catalog.pg_authid from public","system relation pg_authid PUBLIC SELECT"},
                {"grant select(rolpassword) on pg_catalog.pg_authid to public","revoke select(rolpassword) on pg_catalog.pg_authid from public","system column pg_authid.rolpassword PUBLIC SELECT"},
                {"grant set on parameter session_replication_role to "+RUNTIME,"revoke set on parameter session_replication_role from "+RUNTIME,"parameter session_replication_role "+RUNTIME+" SET"},
                {"grant set on parameter session_replication_role to public","revoke set on parameter session_replication_role from public","parameter session_replication_role PUBLIC SET"},
                {"grant create on tablespace pg_default to public","revoke create on tablespace pg_default from public","tablespace pg_default PUBLIC CREATE"},
                {"create type public.sis_probe_type as enum('x');grant usage on type public.sis_probe_type to "+RUNTIME,"drop type public.sis_probe_type","other-grant "+RUNTIME+" pg_type"},
                {"select lo_create(990001);grant select on large object 990001 to public","select lo_unlink(990001)","large-object 990001 PUBLIC SELECT"},
                {"create foreign data wrapper sis_probe_wrapper;grant usage on foreign data wrapper sis_probe_wrapper to public","drop foreign data wrapper sis_probe_wrapper","foreign-data-wrapper sis_probe_wrapper PUBLIC USAGE"},
                // the append-only audit, triggers and row access
                {"alter table public.grade_audit disable trigger grade_audit_append_only","alter table public.grade_audit enable trigger grade_audit_append_only","trigger public.grade_audit grade_audit_append_only D rejecting"},
                {"alter table public.grade_audit enable replica trigger grade_audit_append_only","alter table public.grade_audit enable trigger grade_audit_append_only","trigger public.grade_audit grade_audit_append_only R rejecting"},
                {"create or replace function public.reject_grade_audit_mutation() returns trigger language plpgsql set search_path=pg_catalog as 'begin return null; end'",audit,"trigger public.grade_audit grade_audit_append_only O other-body"},
                {"create trigger sis_probe_trigger before insert on public.grade for each row execute function pg_catalog.suppress_redundant_updates_trigger()","drop trigger sis_probe_trigger on public.grade","trigger public.grade sis_probe_trigger O other-body"},
                {"alter table public.enrollment disable trigger all","alter table public.enrollment enable trigger all","constraint-trigger public.enrollment D"},
                {"create function public.sis_probe_event() returns event_trigger language plpgsql as 'begin end';revoke execute on function public.sis_probe_event() from public;create event trigger sis_probe_event on ddl_command_end execute function public.sis_probe_event()",
                    "drop event trigger sis_probe_event;drop function public.sis_probe_event()","event-trigger sis_probe_event O ddl_command_end public.sis_probe_event()"},
                {"alter table public.grade enable row level security","alter table public.grade disable row level security","row-security public.grade enabled"},
                {"alter table public.grade_audit force row level security","alter table public.grade_audit no force row level security","row-security public.grade_audit forced"},
                {"create policy sis_probe_policy on public.grade using (true)","drop policy sis_probe_policy on public.grade","policy public.grade sis_probe_policy"},
                // default privileges
                {"alter default privileges for role "+OWNER+" in schema public grant select on tables to "+APPLICATION,"alter default privileges for role "+OWNER+" in schema public revoke select on tables from "+APPLICATION,"default-privileges "+OWNER},
                {"alter default privileges for role "+OWNER+" grant insert on tables to public","alter default privileges for role "+OWNER+" revoke insert on tables from public","default-privileges "+OWNER}})
            drifts.add(drift);
        return drifts;
    }
    @Test void everyUnapprovedAuthorityIsRefusedInTheSessionOfEachLogin() throws Exception {
        execute(admin,"create role sis_probe nologin");
        try(var application=application();var migrator=migrator();var a=application.createStatement();var m=migrator.createStatement()) {
            DatabaseAuthority.require(a,true);DatabaseAuthority.require(m,true);
            var drifts=drifts(name(url));assertTrue(drifts.size()>108,"system roles included");
            for(String[] drift:drifts) {
                execute(admin,drift[0]);
                try {
                    var error=assertThrows(IllegalStateException.class,()->DatabaseAuthority.require(a,true),drift[0]);
                    assertTrue(error.getMessage().contains(drift[2]),()->drift[0]+": "+error.getMessage());
                    assertThrows(IllegalStateException.class,()->DatabaseAccounts.requireSchemaOwner(m,"SET ROLE "+OWNER,MIGRATOR),drift[0]);
                    assertEquals(List.of(MIGRATOR),rows(migrator,"select current_user"),"refused before SET ROLE: "+drift[0]);
                } finally {execute(admin,drift[1]);}
                DatabaseAuthority.require(a,true); // the refusal came from this drift alone, and it is gone
            }
            for(String[] missing:new String[][]{ // V7 grants may be missing before the migration, never after it
                    {"revoke delete on public.enrollment from "+RUNTIME,"grant delete on public.enrollment to "+RUNTIME,"relation public.enrollment "+RUNTIME+" DELETE"},
                    {"revoke usage on schema public from "+RUNTIME,"grant usage on schema public to "+RUNTIME,"schema public "+RUNTIME+" USAGE"}}) {
                execute(admin,missing[0]);
                try {
                    var error=assertThrows(IllegalStateException.class,()->DatabaseAuthority.require(a,true),missing[0]);
                    assertTrue(error.getMessage().contains(missing[2]),()->missing[0]+": "+error.getMessage());
                    DatabaseAuthority.require(m,false);
                } finally {execute(admin,missing[1]);}
            }
            DatabaseAuthority.require(a,true);
            DatabaseAccounts.requireSchemaOwner(m,"SET ROLE "+OWNER,MIGRATOR);assertEquals(List.of(OWNER),rows(migrator,"select current_user"));
        } finally {execute(admin,"drop role sis_probe");}
    }
    @Tag("own-database") @Test void everyWrongIdentityOrRoleLeavesTheDatabaseEmptyAndTheApprovedSetupMigrates() throws Exception {
        substituteApplicationLoginIsRejectedBeforeMigration();
        substituteMigrationLoginIsRejectedBeforeMigration();
        roleAttributesAndMembershipChangesAreRejectedBeforeMigration();
        missingBlankSameAndIncorrectCredentialsAreRejectedBeforeMigration();
        String superuserPassword=variable("SPRING_DATASOURCE_PASSWORD"),init="--spring.flyway.init-sqls[0]=";
        var wrong=new LinkedHashMap<String,String[]>();
        wrong.put("spring.flyway.init-sqls must contain",new String[]{"--spring.flyway.init-sqls="});
        wrong.put("Flyway must run as "+OWNER,new String[]{init+"select 1"});
        wrong.put("Flyway could not become "+OWNER,new String[]{init+"SET ROLE "+RUNTIME});
        wrong.put("spring.datasource.username and spring.flyway.user must be two different",new String[]{"--spring.flyway.user="+APPLICATION});
        wrong.put("spring.flyway.user must be set explicitly",new String[]{"--spring.flyway.user="});
        wrong.put("spring.flyway.password must be set explicitly",new String[]{"--spring.flyway.password="});
        wrong.put("The approved migration login is required",new String[]{"--spring.flyway.user="+superuser,"--spring.flyway.password="+superuserPassword});
        // The configured names differ, but the pool or the URL connects as somebody else.
        wrong.put("approved application login",new String[]{"--spring.datasource.hikari.username="+MIGRATOR,"--spring.datasource.hikari.password="+variable("SPRING_FLYWAY_PASSWORD")});
        wrong.put("The approved migration login attributes and memberships are required",new String[]{"--spring.flyway.url="+denied+"?user="+superuser+"&password="+superuserPassword});
        PostgresTestAccounts.useOnly(denied);
        try(var c=connect(denied,superuser,superuserPassword)) {
            for(var attempt:wrong.entrySet()) {
                var error=assertThrows(RuntimeException.class,()->start(WebApplicationType.NONE,denied,attempt.getValue()).close(),attempt.getKey());
                boolean found=false;for(Throwable cause=error;cause!=null;cause=cause.getCause())found|=String.valueOf(cause.getMessage()).contains(attempt.getKey());
                assertTrue(found,()->attempt.getKey()+" expected, but: "+error);
                assertEquals(List.of(),rows(c,"select c.relname from pg_class c join pg_namespace n on n.oid=c.relnamespace where "+USER_OBJECTS),attempt.getKey());
                assertEquals(List.of("public"),rows(c,"select n.nspname from pg_namespace n where "+USER_OBJECTS),attempt.getKey());
            }
            start(WebApplicationType.NONE,denied).close();
            assertEquals(List.of("7"),rows(c,"select count(*) from public.flyway_schema_history where success"));
        }
    }
}

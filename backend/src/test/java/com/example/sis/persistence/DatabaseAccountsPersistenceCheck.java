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
 * the file that Compose uses too. Two fresh databases: one runs the real application, the other must stay empty until the setup is right.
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
        admin=connect(url,superuser,variable("SPRING_DATASOURCE_PASSWORD"));
        assertEquals("18.7",rows(admin,"show server_version").getFirst().split(" ")[0]);
        try(var statement=admin.createStatement()) { // they exist on a real target, so a refusal must not mean "unknown role"
            for(String role:List.of(COORDINATOR,OPERATOR))statement.execute("create role "+role+" nologin");
        }
        web=start(WebApplicationType.SERVLET,url);
    }
    @AfterAll static void stop() throws Exception {if(web!=null)web.close();if(admin!=null)admin.close();}

    static JsonNode call(HttpClient http,int status,String method,String path,String body,String token) throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+((WebServerApplicationContext)web).getWebServer().getPort()+path)).header("Content-Type","application/json");
        if(token!=null)request.header("Authorization","Bearer "+token);
        var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(status,response.statusCode(),response.body());
        return JSON.readTree(response.body());
    }
    static String emptyGuardDatabase() throws SQLException {
        String database="sis_accounts_guard_"+UUID.randomUUID().toString().replace("-","").substring(0,12);
        try(var statement=admin.createStatement()) {
            statement.execute("create database "+database+" template template0 encoding 'UTF8'");
            statement.execute("revoke all on database "+database+" from public");
            statement.execute("grant connect on database "+database+" to "+APPLICATION+","+MIGRATOR);
            statement.execute("grant create on database "+database+" to "+OWNER);
        }
        String databaseUrl=url.substring(0,url.lastIndexOf('/')+1)+database;
        try(var connection=connect(databaseUrl,superuser,variable("SPRING_DATASOURCE_PASSWORD"));var statement=connection.createStatement()) {
            statement.execute("alter schema public owner to "+OWNER);statement.execute("revoke create on schema public from public");
        }
        return databaseUrl;
    }
    static void deniedBeforeMigration(String database,String expected,String... changes) throws Exception {
        // A successful start must close even when assertThrows subsequently fails on the unfixed source.
        var error=assertThrows(RuntimeException.class,()->start(WebApplicationType.NONE,database,changes).close());
        boolean found=false;for(Throwable cause=error;cause!=null;cause=cause.getCause())found|=String.valueOf(cause.getMessage()).contains(expected);
        assertTrue(found,()->"Expected credential/role guard: "+expected+", not an unrelated startup failure");
        try(var connection=connect(database,superuser,variable("SPRING_DATASOURCE_PASSWORD"))) {
            assertEquals(List.of(),rows(connection,"select c.relname from pg_class c join pg_namespace n on n.oid=c.relnamespace where "+USER_OBJECTS),"No Grade, audit, schema or Flyway history may be written");
        }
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
            String target=url.substring(0,url.lastIndexOf('/')+1)+database;
            var opened=new Connection[1]; // only set, and then closed, when the server wrongly accepts the login
            try {assertEquals("42501",assertThrows(SQLException.class,()->opened[0]=connect(target,login,password)).getSQLState(),database);}
            finally {if(opened[0]!=null)opened[0].close();}
        }
    }
    @Test void everyWrongIdentityOrRoleLeavesTheDatabaseEmptyAndTheApprovedSetupMigrates() throws Exception {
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

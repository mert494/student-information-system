package com.example.sis.operator;

import static org.junit.jupiter.api.Assertions.*;
import java.sql.*;
import java.time.*;
import java.security.*;
import java.util.*;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import com.example.sis.auth.*;
import tools.jackson.databind.json.JsonMapper;

/** Test-only authority template; NOT Baris's real target registry. One owned DB per
 * fixture instance. Fixed roles are created only on an explicitly owned disposable server.
 */
public final class DemoAdminV7Fixture {
    /** Reproduce source metadata into build output only; never update/enroll the
     * trusted classpath manifest or an actual deployment/resource registry. */
    public static void main(String[] args) throws Exception {
        if(args.length!=0)throw new IllegalArgumentException("No target/enrollment arguments");
        var fixture=new DemoAdminV7Fixture();fixture.addApplicationLogin();String text=fixture.metadata();
        var directory=java.nio.file.Path.of("target/s404-security-source");java.nio.file.Files.createDirectories(directory);
        java.nio.file.Files.writeString(directory.resolve("security-metadata-v2.txt"),text,java.nio.charset.StandardCharsets.UTF_8,java.nio.file.StandardOpenOption.CREATE_NEW);
        java.nio.file.Files.writeString(directory.resolve("security-metadata-v2.sha256"),DemoAdminMetadata.sha256(text)+"\n",java.nio.charset.StandardCharsets.US_ASCII,java.nio.file.StandardOpenOption.CREATE_NEW);
        System.out.println("Source fixture metadata reproduced into build output only; no target enrolled");
    }
    public static final String OWNER="sis_s404_schema_owner",ROLE="sis_s404_operator",LOGIN="sis_s404_login",MIGRATOR="sis_s404_migrator";
    /** Approved application login (#101, Arda 2026-12-26). The trusted v2 manifest does not contain it until its regeneration is approved. */
    public static final String APPLICATION="sis_app_runtime";
    public static final String OP_PASSWORD="isolated-operator-test-only";
    public final String target;public final DriverManagerDataSource admin,operator;
    public final JdbcClient jdbc,op;public final JdbcTransactionManager manager;
    public final InitialAdminBootstrap bootstrap;public final DemoAdminVerifier verifier;
    public final KeyPair key;public final DemoAdminResourceAttestation.Identity identity;
    public final byte[] payload,signature;
    public final java.util.concurrent.atomic.AtomicInteger connections=new java.util.concurrent.atomic.AtomicInteger();
    public DemoAdminV7Fixture() throws Exception {this(false);}
    public DemoAdminV7Fixture(boolean applicationMigration) throws Exception {
        assertEquals("yes",System.getenv("SIS_DEMO_TEST_DISPOSABLE"));
        String server=System.getenv("SIS_DEMO_TEST_SERVER");assertNotNull(server);assertTrue(server.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+"));
        String user=System.getenv().getOrDefault("SIS_DEMO_TEST_USER","postgres"),password=System.getenv().getOrDefault("SIS_DEMO_TEST_PASSWORD","isolated-test-only");
        String name="sis_s404_security_"+UUID.randomUUID().toString().replace("-","");target=server+"/"+name;com.example.sis.persistence.PostgresTestAccounts.created(name);
        try(var c=DriverManager.getConnection(server+"/postgres",user,password);var s=c.createStatement()){
            for(String role:List.of(OWNER,ROLE,"sis_grade_runtime",DemoAdminV7Locks.COORDINATOR))s.execute("DO $$ BEGIN IF NOT EXISTS(SELECT FROM pg_roles WHERE rolname='"+role+"') THEN CREATE ROLE "+role+" NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS; END IF; END $$");
            s.execute("DO $$ BEGIN IF NOT EXISTS(SELECT FROM pg_roles WHERE rolname='"+LOGIN+"') THEN CREATE ROLE "+LOGIN+" LOGIN NOINHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS PASSWORD '"+OP_PASSWORD+"'; END IF; END $$");
            s.execute("DO $$ BEGIN IF NOT EXISTS(SELECT FROM pg_roles WHERE rolname='"+MIGRATOR+"') THEN CREATE ROLE "+MIGRATOR+" LOGIN NOINHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS PASSWORD '"+OP_PASSWORD+"'; END IF; END $$");
            s.execute("GRANT "+OWNER+" TO "+MIGRATOR+" WITH INHERIT FALSE, SET TRUE");
            s.execute("REVOKE ALL ON DATABASE postgres,template1 FROM PUBLIC"); // as in scripts/sis_database_accounts.sql
            s.execute("GRANT "+ROLE+","+DemoAdminV7Locks.COORDINATOR+" TO "+LOGIN+" WITH INHERIT FALSE, SET TRUE");s.execute("CREATE DATABASE "+name+" ENCODING 'UTF8' TEMPLATE template0");
        }
        admin=new DriverManagerDataSource(target,user,password);jdbc=JdbcClient.create(admin);
        jdbc.sql("revoke all on database \""+name+"\" from public").update();
        jdbc.sql("grant connect on database \""+name+"\" to "+LOGIN+","+ROLE+","+MIGRATOR).update();
        jdbc.sql("grant create on database \""+name+"\" to "+OWNER).update();
        jdbc.sql("alter schema public owner to "+OWNER).update();jdbc.sql("revoke create on schema public from public").update();
        var migration=new DriverManagerDataSource(target,user,password){@Override public Connection getConnection() throws SQLException {var c=super.getConnection();try(var s=c.createStatement()){s.execute("set role "+OWNER);}return c;}};
        if(applicationMigration) {
            addApplicationLogin();
            com.example.sis.persistence.PostgresTestAccounts.useOnly(target,user,password); // the start guard refuses the databases of the earlier cases
            try(var app=new org.springframework.boot.builder.SpringApplicationBuilder(com.example.sis.SisFoundationApplication.class).web(org.springframework.boot.WebApplicationType.NONE).run(
                    "--spring.profiles.active=postgres","--sis.auth.enabled=false","--spring.datasource.url="+target,
                    "--spring.datasource.username="+APPLICATION,"--spring.datasource.password="+OP_PASSWORD,
                    "--spring.flyway.user="+MIGRATOR,"--spring.flyway.password="+OP_PASSWORD,"--spring.flyway.init-sqls[0]=SET ROLE "+OWNER)) {
                assertTrue(app.isActive());
            } finally {removeApplicationLogin();}
        } else Flyway.configure().dataSource(migration).locations("classpath:db/migration").cleanDisabled(true).load().migrate();
        jdbc.sql("grant usage on schema public,sis_technical to "+ROLE).update();jdbc.sql("grant select on all tables in schema public,sis_technical to "+ROLE).update();
        jdbc.sql("grant insert on public.account to "+ROLE).update();jdbc.sql("grant usage on sequence public.account_id_seq to "+ROLE).update();
        jdbc.sql("grant usage on schema public to "+DemoAdminV7Locks.COORDINATOR).update();
        for(String table:DemoAdminV7Locks.TABLES)jdbc.sql("grant select,maintain on public.\""+table+"\" to "+DemoAdminV7Locks.COORDINATOR).update();
        jdbc.sql("grant insert on public.account to "+DemoAdminV7Locks.COORDINATOR).update();
        jdbc.sql("grant usage on sequence public.account_id_seq to "+DemoAdminV7Locks.COORDINATOR).update();
        jdbc.sql("grant execute on function pg_catalog.pg_control_system() to "+ROLE).update();
        jdbc.sql(java.nio.file.Files.readString(java.nio.file.Path.of("..","scripts","require_migration_lease.sql"))).update();
        operator=new DriverManagerDataSource(target,LOGIN,OP_PASSWORD){@Override public Connection getConnection() throws SQLException {connections.incrementAndGet();var c=super.getConnection();try(var s=c.createStatement()){s.execute("set role "+ROLE);}return c;}};
        op=JdbcClient.create(operator);manager=new JdbcTransactionManager(operator);
        var store=new AccountSessionStore(op);var hashing=new PasswordHashing();bootstrap=new InitialAdminBootstrap(op,store,hashing,manager);verifier=new DemoAdminVerifier(op,store,hashing,manager);
        key=KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        String system=jdbc.sql("select system_identifier::text from pg_control_system()").query(String.class).single();
        // Synthetic resource fields exist only in this fixture. No operational registry is written.
        identity=new DemoAdminResourceAttestation.Identity(target,name,system,180007,false,"synthetic-review-project","a".repeat(64),"synthetic-volume","2026-12-24T00:00:00Z","b".repeat(64),"sha256:"+"c".repeat(64),"postgres@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328");
        payload=payload(identity);signature=sign(payload);
    }
    /** Roles belong to the whole test server, so a test that adds the login removes it again. */
    public void addApplicationLogin() {
        jdbc.sql("create role "+APPLICATION+" login inherit nosuperuser nocreatedb nocreaterole noreplication nobypassrls password '"+OP_PASSWORD+"'").update();
        jdbc.sql("grant sis_grade_runtime to "+APPLICATION+" with inherit true, set true, admin false").update();
        jdbc.sql("grant connect on database \""+target.substring(target.lastIndexOf('/')+1)+"\" to "+APPLICATION).update();
    }
    public void removeApplicationLogin() {
        jdbc.sql("revoke connect on database \""+target.substring(target.lastIndexOf('/')+1)+"\" from "+APPLICATION).update();
        jdbc.sql("drop role "+APPLICATION).update();
    }
    /** Explicit test-only fault injection; event-trigger DDL always holds its own exclusive lease on the executing connection. */
    public void ddl(String command) {
        try(var c=admin.getConnection();var s=c.createStatement()) {
            s.execute("set lock_timeout='5s'");s.execute("select pg_advisory_lock(5458259,1)");s.execute(command);
        } catch(SQLException error){throw new IllegalStateException(error);}
    }
    public byte[] payload(DemoAdminResourceAttestation.Identity id) throws Exception {
        var fields=new LinkedHashMap<String,Object>();
        for(var c:DemoAdminResourceAttestation.Identity.class.getRecordComponents())fields.put(c.getName(),c.getAccessor().invoke(id));
        fields.put("schemaVersion",1);fields.put("nonce","d".repeat(32));fields.put("issuedAt",Instant.now().minusSeconds(1).toString());fields.put("expiresAt",Instant.now().plusSeconds(120).toString());fields.put("postgresPublished",false);fields.put("mountDestination","/var/lib/postgresql");
        return JsonMapper.builder().build().writeValueAsBytes(fields);
    }
    public byte[] sign(byte[] bytes) throws Exception {var signer=Signature.getInstance("Ed25519");signer.initSign(key.getPrivate());signer.update(bytes);return signer.sign();}
    public DemoAdminResourceAttestation attest(){return new DemoAdminResourceAttestation(identity,key.getPublic(),Clock.systemUTC(),"d".repeat(32));}
    public DemoAdminV7Guard guard(){return new DemoAdminV7Guard(DemoAdminTrustedSchema.candidate(),attest(),payload,signature,target,ROLE,LOGIN);}
    public String metadata(){var tx=new TransactionTemplate(manager);tx.setReadOnly(true);return tx.execute(s->DemoAdminSecurityMetadata.canonical(op));}
    public long accounts(){return jdbc.sql("select count(*) from account").query(Long.class).single();}
    public long sessions(){return jdbc.sql("select count(*) from session").query(Long.class).single();}
}

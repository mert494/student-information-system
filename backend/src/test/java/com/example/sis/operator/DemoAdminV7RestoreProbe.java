package com.example.sis.operator;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import tools.jackson.databind.json.JsonMapper;

/** Standalone opt-in Docker pg_dump/psql experiment, outside hosted #100 inventory.
 * Creates a fresh empty fixture and restores only that fixture into a NEW DB.
 * Retains owner/ACL commands. Never uses --clean, --no-owner or --no-privileges. */
public final class DemoAdminV7RestoreProbe {
    static String docker(String... args) throws Exception {
        var command=new ArrayList<>(List.of("docker"));command.addAll(List.of(args));
        var process=new ProcessBuilder(command).redirectErrorStream(true).start();
        String output=new String(process.getInputStream().readAllBytes(),StandardCharsets.UTF_8);
        assertEquals(0,process.waitFor(),output);return output;
    }
    public static void main(String[] args) throws Exception {
        assertEquals("yes",System.getenv("SIS_DEMO_TEST_DISPOSABLE"));
        String container=System.getenv("SIS_DEMO_TEST_CONTAINER");assertNotNull(container);
        assertTrue(container.matches("codex-[a-z0-9-]+"));
        var inspected=JsonMapper.builder().build().readTree(docker("inspect",container));
        assertEquals("s404-e6-combined",inspected.get(0).get("Config").get("Labels").get("codex.task").stringValue());
        var source=new DemoAdminV7Fixture();source.guard().preflight(source.operator,source.target);String before=source.metadata();
        String from=source.identity.database(),to="sis_s404_restore_"+UUID.randomUUID().toString().replace("-","");
        assertTrue(from.matches("sis_s404_security_[a-f0-9]{32}"));
        String dump=docker("exec",container,"pg_dump","-U","postgres","--create","--format=plain",from);
        assertTrue(dump.contains("CREATE DATABASE "+from));
        var restore=new ProcessBuilder("docker","exec","-i",container,"psql","-X","-v","ON_ERROR_STOP=1","-U","postgres","-d","postgres").redirectErrorStream(true).start();
        try(var input=restore.getOutputStream()){input.write(dump.replace(from,to).replaceAll("(?m)^(\\\\connect[^\\r\\n]*)$", "$1\nSELECT pg_advisory_lock(5458259,1);").getBytes(StandardCharsets.UTF_8));}
        String log=new String(restore.getInputStream().readAllBytes(),StandardCharsets.UTF_8);assertEquals(0,restore.waitFor(),log);
        String target=source.target.substring(0,source.target.lastIndexOf('/')+1)+to;
        var admin=new DriverManagerDataSource(target,"postgres","isolated-test-only");var jdbc=JdbcClient.create(admin);
        var tx=new org.springframework.transaction.support.TransactionTemplate(new org.springframework.jdbc.support.JdbcTransactionManager(admin));tx.setReadOnly(true);
        String after=tx.execute(s->DemoAdminSecurityMetadata.canonical(jdbc));
        assertEquals(before.lines().filter(l->!l.startsWith("constraint\t")).toList(),after.lines().filter(l->!l.startsWith("constraint\t")).toList(),"Only the separately recorded CHECK deparse differences may remain");
        for(String kind:List.of("object-authority","object-acl","schema-authority","schema-acl","database-authority","column-acl","routine-acl","type-acl","default-acl","event-trigger","trigger"))
            assertEquals(before.lines().filter(l->l.startsWith(kind+"\t")).toList(),after.lines().filter(l->l.startsWith(kind+"\t")).toList(),kind);
        assertEquals(DemoAdminTrustedSchema.V7_HISTORY,jdbc.sql("select version||':'||checksum||':'||success::text from flyway_schema_history order by installed_rank").query(String.class).list());
        assertTrue(jdbc.sql("select exists(select 1 from pg_trigger where tgrelid='public.grade_audit'::regclass and tgname='grade_audit_append_only' and tgenabled='O')").query(Boolean.class).single());
        assertTrue(jdbc.sql("select exists(select 1 from pg_event_trigger where evtname='sis_require_migration_lease' and evtenabled='O')").query(Boolean.class).single());
        var denied=assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.sql("create table restore_unleased_ddl(id int)").update());
        assertEquals("42501",((java.sql.SQLException)denied.getMostSpecificCause()).getSQLState());
        for(String sql:List.of("update grade_audit set reason='x' where false","delete from grade_audit where false","truncate grade_audit"))assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.sql(sql).update());
        var op=JdbcClient.create(new DriverManagerDataSource(target,DemoAdminV7Fixture.LOGIN,DemoAdminV7Fixture.OP_PASSWORD));
        assertThrows(IllegalArgumentException.class,()->source.guard().validate(op),"Restored DB must not inherit source target acceptance");
        boolean structuralMatch=before.equals(after);
        // Exact mismatch remains rejected; restoring never updates the trusted source.
        if(!structuralMatch)assertThrows(IllegalArgumentException.class,()->DemoAdminTrustedSchema.candidate().validate(jdbc));
        var result=Map.of("scope","OWNED_EMPTY_FIXTURE_RESTORE_ONLY","status","PASS","ownerAclTriggerChecksumChecks",true,
            "restoredTargetAccepted",false,"exactFingerprintMatches",structuralMatch,
            "sourceFingerprint",DemoAdminMetadata.sha256(before),"restoredFingerprint",DemoAdminMetadata.sha256(after));
        Files.writeString(Path.of("target/s404-restore-result.json"),JsonMapper.builder().build().writeValueAsString(result),StandardOpenOption.CREATE_NEW);
        if(!structuralMatch)Files.writeString(Path.of("target/s404-restore-fingerprint.diff"),"REMOVED\n"+String.join("\n",before.lines().filter(l->!after.lines().toList().contains(l)).toList())+"\nADDED\n"+String.join("\n",after.lines().filter(l->!before.lines().toList().contains(l)).toList()),StandardOpenOption.CREATE_NEW);
        System.out.println(result);
    }
}

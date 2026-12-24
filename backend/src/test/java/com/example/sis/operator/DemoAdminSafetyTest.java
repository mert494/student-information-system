package com.example.sis.operator;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DemoAdminSafetyTest {
    @TempDir Path temp;
    @Test void exactProfilesOnlyAndNoConfigurationExpansion() {
        DemoAdminProfiles.validate(Map.of("SPRING_PROFILES_ACTIVE","postgres,operator"),new Properties());
        for(String active:List.of("prod","postgres,operator,prod","postgres,production","postgres","postgres,operator,operator","postgres, operator"))
            assertThrows(IllegalArgumentException.class,()->DemoAdminProfiles.validate(Map.of("SPRING_PROFILES_ACTIVE",active),new Properties()));
        for(String key:List.of("SPRING_PROFILES_DEFAULT","SPRING_PROFILES_INCLUDE","SPRING_PROFILES_GROUP_DEMO","SPRING_PROFILES_ADDITIONAL","SPRING_CONFIG_IMPORT","SPRING_APPLICATION_JSON"))
            assertThrows(IllegalArgumentException.class,()->DemoAdminProfiles.validate(Map.of("SPRING_PROFILES_ACTIVE","postgres,operator",key,""),new Properties()));
        var system=new Properties();system.setProperty("spring.profiles.active","prod");
        assertThrows(IllegalArgumentException.class,()->DemoAdminProfiles.validate(Map.of("SPRING_PROFILES_ACTIVE","postgres,operator"),system));
    }
    @Test void canonicalJdbcRejectsAmbiguity() {
        assertEquals("jdbc:postgresql://localhost:5432/sis_test",DemoAdminPreflight.canonicalTarget("jdbc:postgresql://localhost:5432/sis_test"));
        for(String target:List.of("jdbc:postgresql://localhost:5432/sis_test?currentSchema=other","jdbc:postgresql://a,b:5432/db","jdbc:postgresql://LOCALHOST:5432/db","jdbc:postgresql://localhost:05432/db","jdbc:postgresql://localhost:65536/db"))
            assertThrows(IllegalArgumentException.class,()->DemoAdminPreflight.canonicalTarget(target));
    }
    @Test void existingReceiptDeniesBeforeOperation() throws Exception {
        Path file=temp.resolve("receipt.json");Files.writeString(file,"existing");var called=new AtomicBoolean();
        assertEquals(2,DemoAdminExecution.execute(file,"CREATE_NEW_ONLY","test",()->{called.set(true);return Optional.of(1L);}));
        assertFalse(called.get());assertEquals("existing",Files.readString(file));
    }
    @Test void receiptContainsOnlyPublicResultAfterCommit() throws Exception {
        try(var probe=DemoAdminReceipt.reserve(temp.resolve("probe.json"))) { }
        Path file=temp.resolve("receipt.json");
        assertEquals(0,DemoAdminExecution.execute(file,"CREATE_NEW_ONLY","test",()->{
            try {assertEquals(0,Files.size(file));}catch(Exception failure){throw new RuntimeException(failure);}
            return Optional.of(4L);
        }));
        String json=Files.readString(file);assertTrue(json.contains("\"accountId\":4"));
        assertFalse(json.contains("password"));assertFalse(json.contains("username"));
        assertFalse(json.contains("jdbc"));assertFalse(json.contains("accessToken"));
    }
    @Test void mismatchAndFailureHaveNoReceipt() {
        Path mismatch=temp.resolve("mismatch.json"),failure=temp.resolve("failure.json");
        assertEquals(4,DemoAdminExecution.execute(mismatch,"VERIFY_ONLY","test",Optional::empty));
        assertFalse(Files.exists(mismatch));
        assertEquals(1,DemoAdminExecution.execute(failure,"CREATE_NEW_ONLY","test",()->{throw new IllegalStateException();}));
        assertFalse(Files.exists(failure));
    }
    @Test void postCommitOutputFailureDisclosesCommittedStateAndReturnsFive() {
        Path path=temp.resolve("deleted-after-commit.json");
        assertEquals(5,DemoAdminExecution.execute(path,"CREATE_NEW_ONLY","test",()->{
            try {Files.delete(path);}catch(Exception failure){throw new RuntimeException(failure);}
            return Optional.of(7L);
        }));assertFalse(Files.exists(path));
    }
}

package com.example.sis.operator;

import static org.junit.jupiter.api.Assertions.*;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DemoAdminCommandTest {
    private Map<String,String> configuration() {
        return new HashMap<>(Map.of("SIS_DEMO_PROVISIONING_ENABLED","true","SIS_AUTH_ENABLED","true",
                "SIS_DEMO_ENVIRONMENT","test","SIS_DEMO_PROVISIONING_MODE","CREATE_NEW_ONLY",
                "SIS_DEMO_PROVISIONING_CONFIRM","CREATE_NEW_ONLY","SPRING_PROFILES_ACTIVE","postgres,operator"));
    }
    @Test void everyMandatoryValueIsRequired() {
        for(String key:configuration().keySet()) {
            var env=configuration();env.remove(key);
            assertEquals(2,DemoAdminCommand.run(env),key);
        }
    }
    @Test void confirmationMustMatchBothModesExactly() {
        for(String mode:new String[]{"CREATE_NEW_ONLY","VERIFY_ONLY"}) {
            var env=configuration();env.put("SIS_DEMO_PROVISIONING_MODE",mode);
            env.put("SIS_DEMO_PROVISIONING_CONFIRM",mode+" ");
            assertEquals(2,DemoAdminCommand.run(env));
        }
    }
    @Test void labelsAndProfilesCannotReplaceApprovedAuthority() {
        for(String profile:new String[]{"demo","prod","production","demo,prod","postgres,operator"}) {
            var env=configuration();env.put("SPRING_PROFILES_ACTIVE",profile);
            env.put("SPRING_PROFILES_DEFAULT",profile);env.put("SPRING_PROFILES_INCLUDE",profile);
            assertEquals(2,DemoAdminCommand.run(env));
        }
    }
    @Test void cliDispatchRemainsClosedWithoutConsoleOrContext() {
        assertEquals(2,OperatorCli.run("demo-admin",null));
        assertEquals(2,OperatorCli.run("bootstrap",null));
    }
}

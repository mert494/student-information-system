package com.example.sis.operator;

import java.util.Map;
import java.util.Set;

/** Fail-closed entry point. No context, datasource, Flyway or receipt before A2 authority. */
public final class DemoAdminCommand {
    private DemoAdminCommand() { }
    public static int run(Map<String,String> env) {
        try {DemoAdminProfiles.validate(env,System.getProperties());}
        catch(IllegalArgumentException denied) {System.err.println("DEMO_ADMIN_PROFILE_DENIED");return 2;}
        String mode=env.get("SIS_DEMO_PROVISIONING_MODE");
        if(!"true".equals(env.get("SIS_DEMO_PROVISIONING_ENABLED"))
                || !"true".equals(env.get("SIS_AUTH_ENABLED"))
                || !Set.of("demo","test").contains(env.getOrDefault("SIS_DEMO_ENVIRONMENT",""))
                || mode==null || !Set.of("CREATE_NEW_ONLY","VERIFY_ONLY").contains(mode)
                || !mode.equals(env.get("SIS_DEMO_PROVISIONING_CONFIRM"))) {
            System.err.println("DEMO_ADMIN_CONFIGURATION_DENIED");return 2;
        }
        // No operator-provided allowlist/expected signature may authorize itself.
        // This also denies all active/default/additional profile combinations, including prod.
        System.err.println("DEMO_ADMIN_AUTHORITY_PENDING: E1-E6 acceptance, actual server identity, approved schema fingerprint and deployment coordination");
        return 2;
    }
}

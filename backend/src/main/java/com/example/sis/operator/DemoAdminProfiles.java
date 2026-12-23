package com.example.sis.operator;

import java.util.*;

/** No Spring configuration loading occurs in this JDBC-only command. */
final class DemoAdminProfiles {
    private DemoAdminProfiles() { }
    static void validate(Map<String,String> env,Properties properties) {
        for(String key:env.keySet()) {
            if((key.startsWith("SPRING_PROFILES_") && !key.equals("SPRING_PROFILES_ACTIVE"))
                    || key.startsWith("SPRING_CONFIG_") || key.equals("SPRING_APPLICATION_JSON"))
                throw new IllegalArgumentException("Unsupported profile/configuration source");
        }
        for(String key:properties.stringPropertyNames())
            if(key.startsWith("spring.profiles.") || key.startsWith("spring.config.") || key.equals("spring.application.json"))
                throw new IllegalArgumentException("Unsupported system configuration source");
        String raw=env.getOrDefault("SPRING_PROFILES_ACTIVE","");
        var profiles=Arrays.asList(raw.split(",",-1));
        if(profiles.size()!=2 || !new HashSet<>(profiles).equals(Set.of("postgres","operator")))
            throw new IllegalArgumentException("Exact postgres,operator profiles required");
    }
}

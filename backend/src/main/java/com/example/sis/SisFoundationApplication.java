package com.example.sis;

import java.lang.management.ManagementFactory;
import java.lang.management.RuntimeMXBean;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class SisFoundationApplication {
    public static void main(String[] args) {
        if(java.util.Arrays.stream(args).anyMatch(arg->arg.startsWith("--operator"))) {
            if(args.length!=1 || !args[0].startsWith("--operator=")) {
                System.err.println("Use exactly --operator=bootstrap|student|department|term|instructor|demo-admin; configuration and secrets belong in the environment");
                System.exit(2);return;
            }
            System.exit(com.example.sis.operator.OperatorCli.run(args[0].substring("--operator=".length()),System.console()));return;
        }
        SpringApplication.run(SisFoundationApplication.class, args);
    }

    @Bean
    RuntimeMXBean runtimeMxBean() {
        return ManagementFactory.getRuntimeMXBean();
    }
}

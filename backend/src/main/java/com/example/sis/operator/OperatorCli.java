package com.example.sis.operator;

import com.example.sis.SisFoundationApplication;
import com.example.sis.auth.*;
import java.io.Console;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

/** Operator-only entry, explicit command, real non-echo console, no password/role arguments. */
public final class OperatorCli {
    private OperatorCli() { }
    private static final Set<String> COMMANDS=Set.of("bootstrap","student","department","term","instructor");
    public static int run(String command,Console console) {
        if("demo-admin".equals(command))return DemoAdminCommand.run(System.getenv());
        if(!COMMANDS.contains(command)) {System.err.println("Unsupported operator command");return 2;}
        if(console==null) {System.err.println("An interactive, non-echo password console is required");return 2;}
        try(var context=new SpringApplicationBuilder(SisFoundationApplication.class).web(WebApplicationType.NONE)
                .profiles("postgres","operator").run("--sis.auth.enabled=true","--logging.level.root=ERROR")) {
            if(command.equals("bootstrap")) {
                String username=console.readLine("Initial ADMIN username: ");
                char[] password=console.readPassword("Initial ADMIN password: ");
                try {context.getBean(InitialAdminBootstrap.class).create(username,new String(password));}
                finally {if(password!=null)Arrays.fill(password,'\0');}
                console.printf("Initial ADMIN created. No credential was logged.%n");return 0;
            }
            var auth=context.getBean(AccountAuthenticationService.class);
            String username=console.readLine("Existing ADMIN username: ");char[] password=console.readPassword("ADMIN password: ");
            String token;
            try {token=auth.login(username,new String(password));}
            finally {if(password!=null)Arrays.fill(password,'\0');}
            try {
                var actor=new UsernamePasswordAuthenticationToken(auth.authenticate(token),null,List.of());
                var service=context.getBean(OperatorProvisioningService.class);
                switch(command) {
                    case "student" -> {
                        String number=console.readLine("Student Number: "),first=console.readLine("First Name: "),last=console.readLine("Last Name: ");
                        String email=console.readLine("Student Email: "),account=console.readLine("STUDENT username: ");
                        char[] secret=console.readPassword("STUDENT password: ");
                        try {var created=service.student(actor,number,first,last,email,account,new String(secret));
                            console.printf("Created Student %d and linked Account %d%n",created.studentId(),created.accountId());}
                        finally {if(secret!=null)Arrays.fill(secret,'\0');}
                    }
                    case "department" -> console.printf("Created Department %d%n",service.department(actor,console.readLine("Department name: ")));
                    case "term" -> console.printf("Created Academic Term %d%n",service.term(actor));
                    case "instructor" -> console.printf("Created Instructor reference %d%n",service.instructor(actor));
                    default -> throw new IllegalStateException("Unsupported command");
                }
            } finally {auth.logout(token);} // real persisted administrative Session revoked
            return 0;
        } catch(InitialAdminBootstrap.AdminAlreadyExists exists) {
            System.err.println("ADMIN already exists; no Account was changed");return 3;
        } catch(Exception failure) {
            System.err.println("Operator command failed; no success claimed; inspect private server diagnostics");return 1;
        }
    }
}

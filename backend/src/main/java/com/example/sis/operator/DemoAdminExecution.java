package com.example.sis.operator;

import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Supplier;
import com.example.sis.auth.InitialAdminBootstrap;

/** Internal adapter execution semantics; closed CLI does not wire this candidate yet. */
final class DemoAdminExecution {
    private DemoAdminExecution() { }
    static int execute(Path output,String mode,String environment,Supplier<Optional<Long>> committedOperation) {
        boolean completed=false;
        if(!java.util.Set.of("CREATE_NEW_ONLY","VERIFY_ONLY").contains(mode)
                || !java.util.Set.of("demo","test").contains(environment))return 2;
        try(var receipt=DemoAdminReceipt.reserve(output)) {
            Optional<Long> id=committedOperation.get(); // operation returns only after commit
            if(id.isEmpty())return 4;
            completed=true;
            receipt.publish(mode,environment,id.get());return 0;
        } catch(InitialAdminBootstrap.AdminAlreadyExists|InitialAdminBootstrap.DatabaseNotFresh denied) {return 3;}
        catch(java.nio.file.FileAlreadyExistsException denied) {return 2;}
        catch(Exception failure) {
            if(completed) {
                System.err.println("EVIDENCE_OUTPUT_FAILED: operation committed; do not retry CREATE; use VERIFY_ONLY with a new output path");return 5;
            }
            System.err.println("DEMO_ADMIN_FAILED: no success claimed");return 1;
        }
    }
}

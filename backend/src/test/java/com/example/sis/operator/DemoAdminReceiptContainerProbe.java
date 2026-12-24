package com.example.sis.operator;

import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.Set;

/** File-I/O-only Docker experiment; dummy receipt, no DB/provisioning acceptance. */
public final class DemoAdminReceiptContainerProbe {
    public static void main(String[] args) throws Exception {
        Path parent=Path.of("/var/lib/sis/operator-output"),path=parent.resolve("synthetic-receipt.json");
        try(var receipt=DemoAdminReceipt.reserve(path)) {
            receipt.publish("VERIFY_ONLY","test",1);
            if(!Files.getPosixFilePermissions(path).equals(PosixFilePermissions.fromString("rw-------")))throw new IllegalStateException("Receipt must be0600");
            if(!Files.getPosixFilePermissions(parent).equals(PosixFilePermissions.fromString("rwx------")))throw new IllegalStateException("Parent must be0700");
            System.out.println("SYNTHETIC_FILE_IO_ONLY: named owner, private parent,0600 receipt; no DB operation");
        }catch(UserPrincipalNotFoundException unnamed) {
            System.err.println("UNNAMED_UID_OWNER_LOOKUP_DENIED_BEFORE_DB");System.exit(2);
        }
    }
}

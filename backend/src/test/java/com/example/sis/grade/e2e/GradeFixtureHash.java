package com.example.sis.grade.e2e;
import com.example.sis.auth.PasswordHashing;
/** #64 test-only helper; never provisions an account or invokes the operator CLI. */
public final class GradeFixtureHash {
    public static void main(String[] args) throws Exception {
        if (!"CREATE_NEW_ONLY".equals(System.getenv("SIS_GRADE_E2E_DISPOSABLE"))) throw new IllegalStateException("Use isolated Grade runner");
        System.out.print(new PasswordHashing().hash(new String(System.in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)));
    }
}

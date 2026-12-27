package com.example.sis.auth;

/** Fixed statements for the existing, closed operator protocol (#65); never accepts SQL identifiers from a caller. */
final class DemoAdminStatements {
    private DemoAdminStatements() { }
    static String lock(String table) {
        return switch(table) {
            case "academic_term" -> "lock table public.\"academic_term\" in share row exclusive mode";
            case "account" -> "lock table public.\"account\" in share row exclusive mode";
            case "course" -> "lock table public.\"course\" in share row exclusive mode";
            case "course_offering" -> "lock table public.\"course_offering\" in share row exclusive mode";
            case "department" -> "lock table public.\"department\" in share row exclusive mode";
            case "enrollment" -> "lock table public.\"enrollment\" in share row exclusive mode";
            case "flyway_schema_history" -> "lock table public.\"flyway_schema_history\" in share row exclusive mode";
            case "grade" -> "lock table public.\"grade\" in share row exclusive mode";
            case "grade_audit" -> "lock table public.\"grade_audit\" in share row exclusive mode";
            case "instructor" -> "lock table public.\"instructor\" in share row exclusive mode";
            case "session" -> "lock table public.\"session\" in share row exclusive mode";
            case "student" -> "lock table public.\"student\" in share row exclusive mode";
            default -> throw new IllegalArgumentException("Unsupported provisioning table");
        };
    }
    static String freshness(String table) {
        return switch(table) {
            case "academic_term" -> "select exists(select 1 from public.\"academic_term\")";
            case "account" -> "select exists(select 1 from public.\"account\")";
            case "course" -> "select exists(select 1 from public.\"course\")";
            case "course_offering" -> "select exists(select 1 from public.\"course_offering\")";
            case "department" -> "select exists(select 1 from public.\"department\")";
            case "enrollment" -> "select exists(select 1 from public.\"enrollment\")";
            case "grade" -> "select exists(select 1 from public.\"grade\")";
            case "grade_audit" -> "select exists(select 1 from public.\"grade_audit\")";
            case "instructor" -> "select exists(select 1 from public.\"instructor\")";
            case "session" -> "select exists(select 1 from public.\"session\")";
            case "student" -> "select exists(select 1 from public.\"student\")";
            default -> throw new IllegalArgumentException("Unsupported provisioning table");
        };
    }
}

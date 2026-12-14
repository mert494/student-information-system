package com.example.sis.enrollment.persistence;
/** Safe internal reference outcome, no private identifiers. Remains an IllegalArgumentException for legacy callers. */
public final class EnrollmentReferenceMissing extends IllegalArgumentException {
    public EnrollmentReferenceMissing(){super("Enrollment reference was not found");}
}

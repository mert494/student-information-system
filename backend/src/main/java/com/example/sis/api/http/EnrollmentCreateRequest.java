package com.example.sis.api.http;
/** Proposed Enrollment contract only; Student identity is never accepted in this body. */
public record EnrollmentCreateRequest(Long courseOfferingId) {}

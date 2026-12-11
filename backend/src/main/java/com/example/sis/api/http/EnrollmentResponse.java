package com.example.sis.api.http;
/** Proposed response fields pending Arda approval. IDs are persisted, never JWT/session credentials. */
public record EnrollmentResponse(Long id,Long studentId,Long courseOfferingId) {}

package com.example.sis.enrollment.domain;

import java.util.Objects;
import java.util.Set;

/** A decision about supplied facts only; permission here is never proof of an enrollment commit. */
public record PolicyDecision(Set<RejectionReason> rejections) {
    public PolicyDecision {
        rejections = Set.copyOf(Objects.requireNonNull(rejections, "Rejections are required"));
    }

    public boolean permitted() {
        return rejections.isEmpty();
    }
}

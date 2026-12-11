package com.example.sis.student.domain;

/**
 * Issue #57: closed internal states from the 8 December PO decision on #52.
 * No JSON spelling, persistence mapping, default, transition or login rule.
 */
public enum StudentStatus {
    ACTIVE,
    INACTIVE
}

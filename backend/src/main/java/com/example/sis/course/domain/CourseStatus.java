package com.example.sis.course.domain;

/**
 * Issue #58: closed internal states from the 8 December PO decision on #52.
 * No JSON spelling, persistence mapping, default or transition rule.
 */
public enum CourseStatus {
    ACTIVE,
    INACTIVE
}

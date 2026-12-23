# Sprint 4 — Product Owner Decisions

**Document:** `docs/sprint4/S4_PO_DECISIONS.md`  
**Role:** Product Owner  
**Status:** PO decisions recorded; implementation and QA verification remain separate.

## 1. Sprint 4 Scope

The following requirements are approved for Sprint 4:

- **FR-06:** Instructor Grade Entry/Update.
- **FR-07:** Student Published Grade Viewing.

## 2. Grade Rules

### 2.1 Grading Scale
- Grades use a numeric scale from 0 to 100.
- Up to two decimal places are allowed.
- Values outside this range are invalid.

### 2.2 Grade Multiplicity
- Exactly one final Grade is stored per Registration in Sprint 4.
- Multiple assessment records (midterm, quiz, assignment) and weighted-average calculations are out of scope.

### 2.3 Creation and Update Authority
- Only an authenticated Instructor assigned to the relevant CourseOffering may create or update Grades.
- The Student must have a Registration in that CourseOffering.
- Instructors may manage Grades only for Students registered in their assigned Offerings.

### 2.4 Publication
- Only the assigned Instructor may publish a Grade.
- Newly created Grades start as DRAFT.
- Draft and unpublished Grades must never be visible to Students.

### 2.5 Student Visibility
- Students may view only their own published Grades.
- Students must not access or modify another Student's Grades.

### 2.6 Published Grade Corrections
- Only the assigned Instructor may correct a published Grade.
- Every correction requires a reason and an audit trail.
- The audit record must include the old value, new value, actor, timestamp, and reason.
- The corrected Grade must be published again before the Student sees the updated value.
- Until republication, the previously published value remains visible.

### 2.7 Authorization Boundary
- Instructors may read, create, update, and publish Grades only for their assigned CourseOfferings.
- Authorization must be enforced server-side.
- Authenticated unauthorized requests must return HTTP 403.

## 3. ADMIN Permissions

ADMIN may:
- Manage users.
- Manage Courses.
- Manage CourseOfferings.
- Manage Instructor assignments.

ADMIN must not:
- View Grade values.
- Create or update Grades.
- Publish Grades.
- Publish Grades on behalf of an Instructor.

## 4. NFR-AVAIL-01 — Backup and Recovery

The approved PO targets are:

- Backup frequency: Daily.
- Recovery Point Objective (RPO): ≤ 24 hours.
- Recovery Time Objective (RTO): ≤ 4 hours.

Required verification evidence:
- Backup timestamp.
- Restore duration.
- Data readability and consistency validation.
- Tested environment.
- Related commit reference.

These targets do not establish that implementation or verification has passed.

## 5. Final Demo Scope

The final demo will use synthetic data only:

- 1 Admin.
- 1 Instructor.
- 2 Students.
- Course: CENG301 Operating Systems.
- Term: Fall 2026.
- One CourseOffering assigned to the Instructor.
- Two Student Enrollment records.

### 5.1 Grade Demo Scenario

1. Instructor creates Student A's Grade as DRAFT: 85.50.
2. Instructor creates Student B's Grade as DRAFT: 72.00.
3. Students cannot see draft Grades.
4. Instructor publishes both Grades.
5. Each Student sees only their own published Grade.
6. Instructor corrects Student A's Grade from 85.50 to 86.00, providing a reason.
7. Before republication, Student A continues to see 85.50.
8. After republication, Student A sees 86.00.

Cross-Student access and access by an unassigned Instructor must be rejected.

## 6. Deferred Scope

E2E-02-c, including account deactivation and enrollment cancellation/re-enrollment, is out of scope for this Sprint 4 delivery.

Multiple assessment records and weighted-average Grade calculations are also out of scope.

## 7. Product Acceptance Checklist

### ADMIN Management
- Admin authentication and role permissions.
- User management.
- Course and CourseOffering management.
- Instructor assignment management.
- No Grade access for Admin.

### Student Enrollment
- Student can view available CourseOfferings.
- Student can enroll in an Offering.
- Student can view their own Registrations.
- Invalid enrollment attempts receive appropriate feedback.

### Instructor Assigned Offerings
- Instructor sees only assigned CourseOfferings.
- Instructor sees only Students registered in those Offerings.
- Access to unassigned Offerings is rejected.

### Grade Entry and Publication
- Grade range and precision are enforced.
- At most one final Grade exists per Registration.
- Draft Grades remain hidden from Students.
- Only the assigned Instructor can publish.
- Corrections require a reason and audit record.
- Republication is required for corrected values to become visible.

### Student Published Grades
- Student sees only their own published Grades.
- Unpublished Grades remain hidden.
- Cross-Student access is rejected.

### Accessibility and Error Handling
- Clear labels and keyboard accessibility.
- Loading, empty, success, and error states.
- Clear error messages and appropriate retry behavior.
- Appropriate focus and screen-reader behavior.

## 8. Previous PO Decisions — F-08 and F-11

F-08 and F-11 were previously accepted by the Product Owner.

Their original approved wording and supporting evidence must be preserved from the existing decision records. They must not be redefined or closed without the relevant evidence.

## 9. Related GitHub Issues

- Main architecture and PO decision record: [Issue #52](https://github.com/mert494/student-information-system/issues/52)
- Backend Grade implementation: [Issue #60](https://github.com/mert494/student-information-system/issues/60)
- Frontend Grade implementation: [Issue #63](https://github.com/mert494/student-information-system/issues/63)
- Backup and recovery: [Issue #65](https://github.com/mert494/student-information-system/issues/65)

## 10. Decision Boundaries

This document records Product Owner decisions and Sprint 4 product scope.

It does not constitute:
- Technical implementation approval.
- OpenAPI/API contract approval.
- QA acceptance.
- Test evidence.
- Confirmation of task completion.

Technical implementation and API reconciliation remain separate responsibilities. Independent QA verification and acceptance must be supported by evidence.

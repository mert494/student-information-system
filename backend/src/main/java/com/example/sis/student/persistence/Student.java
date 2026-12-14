package com.example.sis.student.persistence;

import com.example.sis.student.domain.StudentStatus;
import com.example.sis.student.validation.StudentNormalizationService;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** Approved #52 Student persistence S1-S4. No external DTO or HTTP representation. */
@Entity
@Table(name = "student", schema = "public")
public class Student {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(nullable = false, updatable = false)
    private Long id;

    @Column(name = "student_number", nullable = false, updatable = false, columnDefinition = "text")
    private String studentNumber;
    @Column(name = "first_name", nullable = false, columnDefinition = "text")
    private String firstName;
    @Column(name = "last_name", nullable = false, columnDefinition = "text")
    private String lastName;
    @Column(nullable = false, columnDefinition = "text")
    private String email;
    @Column(name = "email_normalized", nullable = false, columnDefinition = "text")
    private String emailNormalized;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private StudentStatus status;

    protected Student() {
    }

    public static Student create(String number, String first, String last, String email, StudentStatus status) {
        var normalized = StudentNormalizationService.normalize(number, first, last, email, status);
        var student = new Student();
        student.apply(normalized);
        return student;
    }

    /** Complete internal update; no PATCH omission/null policy or Student Number mutation. */
    public void updateDetails(String first, String last, String email, StudentStatus status) {
        var normalized = StudentNormalizationService.normalize(studentNumber, first, last, email, status);
        // Validate every submitted value before mutating any managed field.
        apply(normalized);
    }

    public void changeStatus(StudentStatus status) {
        updateDetails(firstName, lastName, email, status);
    }

    @PrePersist
    @PreUpdate
    private void validateForPersistence() {
        apply(StudentNormalizationService.normalize(studentNumber, firstName, lastName, email, status));
    }

    private void apply(StudentNormalizationService.Values values) {
        studentNumber = values.studentNumber();
        firstName = values.firstName();
        lastName = values.lastName();
        email = values.email();
        emailNormalized = values.emailNormalized();
        status = values.status();
    }

    public Long getId() { return id; }
    public String getStudentNumber() { return studentNumber; }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public String getEmail() { return email; }
    public String getEmailNormalized() { return emailNormalized; }
    public StudentStatus getStatus() { return status; }
}

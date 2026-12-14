package com.example.sis.enrollment.persistence;

import com.example.sis.course.persistence.Course;
import com.example.sis.enrollment.domain.*;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.Objects;

/** AD-ENROLL-01. Capacity/status writes belong to the locked service, not detached entity mutation. */
@Entity
@Table(name = "course_offering", schema = "public")
public class CourseOffering {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(nullable = false, updatable = false)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false, updatable = false)
    private Course course;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "term_id", nullable = false, updatable = false)
    private AcademicTerm term;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "instructor_id", nullable = false, updatable = false)
    private Instructor instructor;
    @Column(nullable = false, updatable = false)
    private Integer capacity;
    @Column(name = "enrollment_start", nullable = false, updatable = false, columnDefinition = "timestamptz")
    private Instant enrollmentStart;
    @Column(name = "enrollment_end", nullable = false, updatable = false, columnDefinition = "timestamptz")
    private Instant enrollmentEnd;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 8)
    private CourseOfferingStatus status;
    protected CourseOffering() { }

    static CourseOffering create(Course course, AcademicTerm term, Instructor instructor,
                                 CourseOfferingConfiguration configuration, CourseOfferingStatus status) {
        Objects.requireNonNull(course, "Existing Course is required");
        Objects.requireNonNull(term, "Existing Term is required");
        Objects.requireNonNull(instructor, "Existing Instructor is required");
        Objects.requireNonNull(status, "Offering status is required");
        if (course.getId() == null || term.getId() == null || instructor.getId() == null
                || !CourseOfferingPolicy.validateNewOffering(course.getStatus(), configuration).permitted()) {
            throw new IllegalArgumentException("Invalid Offering definition or references");
        }
        var row = new CourseOffering();
        row.course = course; row.term = term; row.instructor = instructor;
        row.capacity = configuration.capacity(); row.enrollmentStart = configuration.enrollmentStart();
        row.enrollmentEnd = configuration.enrollmentEnd(); row.status = status;
        return row;
    }
    public Long getId() { return id; }
    public Course getCourse() { return course; }
    public AcademicTerm getTerm() { return term; }
    public Instructor getInstructor() { return instructor; }
    public Integer getCapacity() { return capacity; }
    public Instant getEnrollmentStart() { return enrollmentStart; }
    public Instant getEnrollmentEnd() { return enrollmentEnd; }
    public CourseOfferingStatus getStatus() { return status; }
}

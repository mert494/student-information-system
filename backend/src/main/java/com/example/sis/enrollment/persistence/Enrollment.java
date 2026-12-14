package com.example.sis.enrollment.persistence;

import com.example.sis.student.persistence.Student;
import jakarta.persistence.*;

/** AD-ENROLL-01 read mapping. Inserts are owned by the atomic transaction adapter. */
@Entity
@Table(name = "enrollment", schema = "public")
public class Enrollment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(nullable = false, updatable = false)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_offering_id", nullable = false, updatable = false)
    private CourseOffering offering;
    protected Enrollment() { }
    public Long getId() { return id; }
    public Student getStudent() { return student; }
    public CourseOffering getOffering() { return offering; }
}

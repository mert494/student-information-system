package com.example.sis.course.persistence;

import com.example.sis.course.domain.CourseStatus;
import com.example.sis.course.validation.CourseNormalizationService;
import com.example.sis.department.persistence.Department;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Minimum AD-COURSE-01 mapping; Mert-accepted key/numeric details await Arda acknowledgment. */
@Entity
@Table(name = "course", schema = "public")
public class Course {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(nullable = false, updatable = false)
    private Long id;

    @Column(name = "course_code", nullable = false, updatable = false, columnDefinition = "text")
    private String courseCode;
    @Column(name = "course_code_normalized", nullable = false, updatable = false, columnDefinition = "text")
    private String courseCodeNormalized;
    @Column(name = "course_name", nullable = false, columnDefinition = "text")
    private String courseName;
    @Column(name = "local_credit", nullable = false, columnDefinition = "numeric")
    private BigDecimal localCredit;
    @Column(name = "ects_credit", nullable = false, columnDefinition = "numeric")
    private BigDecimal ectsCredit;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "department_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_course_department"))
    private Department department;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private CourseStatus status;

    protected Course() {
    }

    public static Course create(String code, String name, BigDecimal local, BigDecimal ects,
                                Department department, CourseStatus status) {
        var values = CourseNormalizationService.normalize(code, name, local, ects, status);
        requirePersistedDepartment(department);
        var course = new Course();
        course.apply(values, department);
        return course;
    }

    /** Complete internal update, with no Course Code mutation or external PATCH contract. */
    public void updateDetails(String name, BigDecimal local, BigDecimal ects,
                              Department department, CourseStatus status) {
        var values = CourseNormalizationService.normalize(courseCode, name, local, ects, status);
        requirePersistedDepartment(department);
        apply(values, department);
    }

    public void changeStatus(CourseStatus status) {
        updateDetails(courseName, localCredit, ectsCredit, department, status);
    }

    @PrePersist
    @PreUpdate
    private void validateForPersistence() {
        var values = CourseNormalizationService.normalize(courseCode, courseName, localCredit, ectsCredit, status);
        requirePersistedDepartment(department);
        apply(values, department);
    }

    private static void requirePersistedDepartment(Department department) {
        if (department == null || department.getId() == null) {
            throw new IllegalArgumentException("Course must reference an existing Department");
        }
    }

    private void apply(CourseNormalizationService.Values values, Department department) {
        courseCode = values.code();
        courseCodeNormalized = values.comparisonKey();
        courseName = values.name();
        localCredit = values.localCredit();
        ectsCredit = values.ectsCredit();
        status = values.status();
        this.department = department;
    }

    public Long getId() { return id; }
    public String getCourseCode() { return courseCode; }
    public String getCourseCodeNormalized() { return courseCodeNormalized; }
    public String getCourseName() { return courseName; }
    public BigDecimal getLocalCredit() { return localCredit; }
    public BigDecimal getEctsCredit() { return ectsCredit; }
    public Department getDepartment() { return department; }
    public CourseStatus getStatus() { return status; }
}

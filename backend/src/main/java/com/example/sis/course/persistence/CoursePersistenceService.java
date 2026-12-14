package com.example.sis.course.persistence;

import com.example.sis.course.domain.CourseStatus;
import com.example.sis.course.application.CourseUpdateCommand;
import java.util.List;
import com.example.sis.department.persistence.Department;
import com.example.sis.department.persistence.DepartmentRepository;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Internal Course persistence; authorization and HTTP remain separate contracts. */
@Service
@Profile("postgres")
public class CoursePersistenceService {
    private final CourseRepository courses;
    private final DepartmentRepository departments;

    public CoursePersistenceService(CourseRepository courses, DepartmentRepository departments) {
        this.courses = courses;
        this.departments = departments;
    }

    @Transactional
    public Course create(String code, String name, BigDecimal local, BigDecimal ects,
                         Long departmentId, CourseStatus status) {
        return courses.saveAndFlush(Course.create(code, name, local, ects,
                existingDepartment(departmentId), status));
    }

    @Transactional(readOnly = true)
    public Optional<Course> find(Long id) {
        return courses.findById(Objects.requireNonNull(id, "Course ID is required"));
    }

    /** Include inactive records; the repository fetches Department for detached readback. */
    @Transactional(readOnly = true)
    public List<Course> list() {
        return List.copyOf(courses.findAll());
    }

    @Transactional
    public Optional<Course> updatePartial(Long id, CourseUpdateCommand command) {
        Objects.requireNonNull(id, "Course ID is required");
        Objects.requireNonNull(command, "Course update command is required");
        return courses.findById(id).map(course -> {
            if (!command.hasChanges()) {
                return course;
            }
            Department department = course.getDepartment();
            if (command.departmentId().provided()) {
                if (command.departmentId().value() == null) {
                    throw new IllegalArgumentException("Department is required");
                }
                department = existingDepartment(command.departmentId().value());
            }
            course.updateDetails(command.name().orElse(course.getCourseName()),
                    command.localCredit().orElse(course.getLocalCredit()),
                    command.ectsCredit().orElse(course.getEctsCredit()),
                    department, command.status().orElse(course.getStatus()));
            return courses.saveAndFlush(course);
        });
    }

    @Transactional
    public Optional<Course> updateDetails(Long id, String name, BigDecimal local, BigDecimal ects,
                                          Long departmentId, CourseStatus status) {
        return courses.findById(Objects.requireNonNull(id, "Course ID is required")).map(course -> {
            Department department = existingDepartment(departmentId);
            course.updateDetails(name, local, ects, department, status);
            return courses.saveAndFlush(course);
        });
    }

    @Transactional
    public Optional<Course> updateStatus(Long id, CourseStatus status) {
        return courses.findById(Objects.requireNonNull(id, "Course ID is required")).map(course -> {
            course.changeStatus(status);
            return courses.saveAndFlush(course);
        });
    }

    private Department existingDepartment(Long id) {
        return departments.findById(Objects.requireNonNull(id, "Department ID is required"))
                .orElseThrow(() -> new IllegalArgumentException("Referenced Department does not exist"));
    }
}

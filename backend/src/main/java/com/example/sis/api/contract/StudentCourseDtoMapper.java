package com.example.sis.api.contract;

import com.example.sis.course.persistence.Course;
import com.example.sis.student.persistence.Student;
import java.util.Objects;

/** Explicit projections; entity instances never become API response bodies. */
public final class StudentCourseDtoMapper {
    private StudentCourseDtoMapper() {
    }

    public static StudentResponse student(Student entity) {
        Objects.requireNonNull(entity, "Student is required");
        return new StudentResponse(entity.getId(), entity.getStudentNumber(), entity.getFirstName(),
                entity.getLastName(), entity.getEmail(), entity.getStatus());
    }

    public static CourseResponse course(Course entity) {
        Objects.requireNonNull(entity, "Course is required");
        return new CourseResponse(entity.getId(), entity.getCourseCode(), entity.getCourseName(),
                entity.getLocalCredit(), entity.getEctsCredit(), entity.getDepartment().getId(), entity.getStatus());
    }
}

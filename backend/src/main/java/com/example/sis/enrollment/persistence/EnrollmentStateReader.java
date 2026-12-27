package com.example.sis.enrollment.persistence;

import com.example.sis.course.domain.CourseStatus;
import com.example.sis.student.domain.StudentStatus;
import com.example.sis.enrollment.domain.*;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;

/** No JPA first-level cache in authoritative rechecks. All IDs are trusted internal references. */
final class EnrollmentStateReader {
    private final JdbcClient jdbc;
    EnrollmentStateReader(JdbcClient jdbc) { this.jdbc = jdbc; }
    record Offering(Long id, Long courseId, Long termId, Long instructorId,
                    int capacity, Instant start, Instant end, CourseOfferingStatus status) { }

    Offering offering(Long id, boolean lock) {
        Objects.requireNonNull(id, "Offering reference is required");
        var query=lock?jdbc.sql("""
                select id, course_id, term_id, instructor_id, capacity, enrollment_start, enrollment_end, status
                from public.course_offering where id=:id for update
                """):jdbc.sql("""
                select id, course_id, term_id, instructor_id, capacity, enrollment_start, enrollment_end, status
                from public.course_offering where id=:id
                """);
        return query.param("id", id).query((rs, n) -> new Offering(rs.getLong("id"), rs.getLong("course_id"),
                        rs.getLong("term_id"), rs.getLong("instructor_id"), rs.getInt("capacity"),
                        rs.getObject("enrollment_start", OffsetDateTime.class).toInstant(),
                        rs.getObject("enrollment_end", OffsetDateTime.class).toInstant(),
                        CourseOfferingStatus.valueOf(rs.getString("status"))))
                .optional().orElseThrow(() -> new EnrollmentReferenceMissing());
    }

    EnrollmentFacts facts(Long student, Offering offering, boolean protectStatuses) {
        Objects.requireNonNull(student, "Authorized Student reference is required");
        // Lock order: Offering -> Student -> Course. SHARE protects status until insert commits.
        // Existing Student/Course status updates must wait; concurrent enrollments can share these locks.
        var studentQuery=protectStatuses?jdbc.sql("select status from public.student where id=:id for share")
                :jdbc.sql("select status from public.student where id=:id");
        var studentStatus = studentQuery.param("id", student).query(String.class).optional()
                .orElseThrow(() -> new EnrollmentReferenceMissing());
        var courseQuery=protectStatuses?jdbc.sql("select status from public.course where id=:id for share")
                :jdbc.sql("select status from public.course where id=:id");
        var courseStatus = courseQuery.param("id", offering.courseId()).query(String.class).single();
        boolean term = jdbc.sql("select exists(select 1 from public.academic_term where id=:id)")
                .param("id", offering.termId()).query(Boolean.class).single();
        boolean instructor = jdbc.sql("select exists(select 1 from public.instructor where id=:id)")
                .param("id", offering.instructorId()).query(Boolean.class).single();
        boolean duplicate = jdbc.sql("""
                select exists(select 1 from public.enrollment where student_id=:student and course_offering_id=:offering)
                """).param("student", student).param("offering", offering.id()).query(Boolean.class).single();
        return new EnrollmentFacts(StudentStatus.valueOf(studentStatus), CourseStatus.valueOf(courseStatus),
                new CourseOfferingState(new CourseOfferingConfiguration(offering.capacity(), offering.start(), offering.end()),
                        offering.status(), term, instructor, occupied(offering.id())), duplicate);
    }
    long occupied(Long offering) {
        return jdbc.sql("select count(*) from public.enrollment where course_offering_id=:id")
                .param("id", offering).query(Long.class).single();
    }
}

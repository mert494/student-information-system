package com.example.sis.enrollment.persistence;

import com.example.sis.course.persistence.CourseRepository;
import com.example.sis.enrollment.domain.*;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** Internal provisioning/management. No HTTP or authorization policy is supplied here. */
@Service
@Profile("postgres")
public class CourseOfferingPersistenceService {
    private final CourseRepository courses;
    private final AcademicTermRepository terms;
    private final InstructorRepository instructors;
    private final CourseOfferingRepository offerings;
    private final JdbcClient jdbc;
    private final EnrollmentStateReader reader;
    private final TransactionTemplate transactions;
    private final TransactionTemplate participating;
    public CourseOfferingPersistenceService(CourseRepository courses, AcademicTermRepository terms,
            InstructorRepository instructors, CourseOfferingRepository offerings,
            JdbcClient jdbc, PlatformTransactionManager manager) {
        this.courses = courses; this.terms = terms; this.instructors = instructors; this.offerings = offerings;
        this.jdbc = jdbc; reader = new EnrollmentStateReader(jdbc); transactions = EnrollmentTransactions.write(manager);
        participating = EnrollmentTransactions.write(manager);
        participating.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_MANDATORY);
    }
    /** Existing internal operation keeps its independent commit boundary. */
    public CourseOffering create(Long course, Long term, Long instructor,
                                 CourseOfferingConfiguration configuration, CourseOfferingStatus status) {
        return transactions.execute(tx -> createRow(course, term, instructor, configuration, status));
    }
    /** HTTP transaction owner has already run its live Admin guard; require its active transaction. */
    public CourseOffering createInCurrentTransaction(Long course, Long term, Long instructor,
                                 CourseOfferingConfiguration configuration, CourseOfferingStatus status) {
        return participating.execute(tx -> createRow(course, term, instructor, configuration, status));
    }
    private CourseOffering createRow(Long course, Long term, Long instructor,
                                 CourseOfferingConfiguration configuration, CourseOfferingStatus status) {
        jdbc.sql("select id from public.course where id=:id for share").param("id", Objects.requireNonNull(course))
                .query(Long.class).optional().orElseThrow(() -> new IllegalArgumentException("Course reference was not found"));
        var row = CourseOffering.create(courses.findById(course).orElseThrow(),
                terms.findById(Objects.requireNonNull(term)).orElseThrow(() -> new IllegalArgumentException("Term reference was not found")),
                instructors.findById(Objects.requireNonNull(instructor)).orElseThrow(() -> new IllegalArgumentException("Instructor reference was not found")),
                configuration, status);
        return offerings.saveAndFlush(row);
    }
    public Optional<CourseOffering> find(Long offering) {
        return transactions.execute(tx -> offerings.findById(Objects.requireNonNull(offering)));
    }
    public Optional<CourseOffering> findInCurrentTransaction(Long offering) {
        return participating.execute(tx -> offerings.findById(Objects.requireNonNull(offering)));
    }
    public void changeCapacity(Long offering, int capacity) {
        if (capacity <= 0) { throw new IllegalArgumentException("Capacity must be positive"); }
        transactions.executeWithoutResult(tx -> {
            reader.offering(offering, true);
            if (capacity < reader.occupied(offering)) {
                throw new IllegalStateException("Capacity cannot be reduced below retained registrations");
            }
            jdbc.sql("update public.course_offering set capacity=:capacity where id=:id")
                    .param("capacity", capacity).param("id", offering).update();
        });
    }
    public void changeStatus(Long offering, CourseOfferingStatus status) {
        Objects.requireNonNull(status, "Offering status is required");
        transactions.executeWithoutResult(tx -> {
            reader.offering(offering, true);
            jdbc.sql("update public.course_offering set status=:status where id=:id")
                    .param("status", status.name()).param("id", offering).update();
        });
    }
}

package com.example.sis.enrollment.persistence;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Caller must bind authorizedStudent to the authenticated principal BEFORE calling.
 * No HTTP exposure, account inference, arbitrary-owner operation or unrestricted listing.
 */
@Service
@Profile("postgres")
@Transactional(readOnly = true)
public class EnrollmentRecordService {
    private final EnrollmentRepository enrollments;
    public EnrollmentRecordService(EnrollmentRepository enrollments) { this.enrollments = enrollments; }
    /** Internal projection, not an external DTO contract. */
    public record Registration(Long id, Long offeringId) { }
    public Optional<Registration> findOwn(Long authorizedStudent, Long enrollment) {
        Objects.requireNonNull(authorizedStudent, "Authorized Student reference is required");
        return enrollments.findByIdAndStudent_Id(Objects.requireNonNull(enrollment), authorizedStudent)
                .map(row -> new Registration(row.getId(), row.getOffering().getId()));
    }
    public List<Registration> listOwn(Long authorizedStudent) {
        return enrollments.findAllByStudent_Id(Objects.requireNonNull(authorizedStudent))
                .stream().map(row -> new Registration(row.getId(), row.getOffering().getId())).toList();
    }
}

package com.example.sis.grade.http;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Exact wire fields authorized by #60 comment8005720596. */
public final class GradeDtos {
    private GradeDtos() { }
    public record AssignedOffering(Long offeringId,Long courseId,String courseCode,String courseName,Long termId) { }
    public record InstructorCourseOfferingListResponse(List<AssignedOffering> items) { }
    public record InstructorStudent(Long registrationId,Long studentId,String studentNumber,String firstName,String lastName) { }
    public record InstructorStudentListResponse(List<InstructorStudent> items) { }
    public record GradeUpsertRequest(BigDecimal value,Integer version,String reason) { }
    public record GradePublicationRequest(Integer version) { }
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS)
    public record InstructorGradeResponse(Long id,Long registrationId,Long studentId,String studentNumber,String firstName,String lastName,
            BigDecimal draftValue,BigDecimal publishedValue,String status,Integer version,Instant createdAt,Instant updatedAt,Instant publishedAt) { }
    public record StudentPublishedGrade(Long courseOfferingId,String courseCode,String courseName,Long termId,BigDecimal value,Instant publishedAt) { }
    public record StudentPublishedGradeListResponse(List<StudentPublishedGrade> items) { }
}

package com.example.sis.student.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static com.example.sis.application.FieldUpdate.omitted;
import static com.example.sis.application.FieldUpdate.provided;
import static com.example.sis.persistence.application.PostgresApplicationFixture.assertSqlFailure;
import static com.example.sis.persistence.application.PostgresApplicationFixture.token;

import com.example.sis.persistence.application.PostgresApplicationFixture;
import com.example.sis.student.application.StudentUpdateCommand;
import com.example.sis.student.domain.StudentStatus;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * #57 opt-in real PostgreSQL checks. Services commit before independent JDBC
 * readback; no test-level rollback can hide a failed application transaction.
 * Each test owns unique rows and never assumes global list counts or ordering.
 */
class StudentApplicationPersistenceCheck {
    private static PostgresApplicationFixture database;
    private static StudentPersistenceService students;

    @BeforeAll
    static void startFreshStudentDatabase() throws Exception {
        database = PostgresApplicationFixture.open("SIS_STUDENT_APPLICATION_URL", "sis_student_application_");
        students = database.bean(StudentPersistenceService.class);
    }

    @AfterAll
    static void closeApplicationOnly() {
        if (database != null) {
            database.close();
        }
    }

    private static Student create() {
        return students.create("S-" + token(), "Ada", "Synthetic", "student-" + token() + "@example.test", StudentStatus.ACTIVE);
    }

    private static StudentUpdateCommand unchanged() {
        return new StudentUpdateCommand(omitted(), omitted(), omitted(), omitted(), omitted());
    }

    private record Row(long id, String number, String first, String last, String email, String key, String status) { }

    private static Row row(Long id) {
        return database.jdbc().sql("""
                select id,student_number,first_name,last_name,email,email_normalized,status
                from public.student where id=:id
                """).param("id", id).query((rs, index) -> new Row(rs.getLong("id"), rs.getString("student_number"),
                        rs.getString("first_name"), rs.getString("last_name"), rs.getString("email"),
                        rs.getString("email_normalized"), rs.getString("status"))).single();
    }

    @Test
    void freshDatabaseMigratesV1ThroughV4AndValidatesJpaMappings() {
        database.assertV1ThroughV4();
        assertEquals("YES|BY DEFAULT|bigint", database.jdbc().sql("""
                select is_identity || '|' || identity_generation || '|' || data_type
                from information_schema.columns where table_schema='public' and table_name='student' and column_name='id'
                """).query(String.class).single());
    }

    @Test
    void twoCommittedStudentsAppearInListAndReadWithCanonicalValuesAndGeneratedIds() {
        String suffix = token();
        var first = students.create(" S-e\u0301-" + suffix + " ", "Ada", "Synthetic",
                " E\u0301leve-" + suffix + "@EXAMPLE.TEST ", StudentStatus.ACTIVE);
        var second = students.create("S-second-" + suffix, "Grace", "Synthetic",
                "second-" + suffix + "@example.test", StudentStatus.INACTIVE);
        assertNotNull(first.getId());
        assertNotNull(second.getId());
        assertTrue(first.getId() > 0 && second.getId() > 0);
        assertNotEquals(first.getId(), second.getId());
        Set<Long> ids = Set.of(first.getId(), second.getId());
        var listed = students.list().stream().filter(student -> ids.contains(student.getId())).toList();
        assertEquals(ids, listed.stream().map(Student::getId).collect(java.util.stream.Collectors.toSet()));
        var read = students.find(first.getId()).orElseThrow();
        assertNotSame(first, read);
        assertEquals("S-é-" + suffix, read.getStudentNumber());
        assertEquals("Éleve-" + suffix + "@EXAMPLE.TEST", read.getEmail());
        assertEquals("éleve-" + suffix + "@example.test", read.getEmailNormalized());
        assertEquals(read.getStudentNumber(), row(first.getId()).number());
        assertEquals(read.getEmailNormalized(), row(first.getId()).key());
        assertEquals(StudentStatus.INACTIVE, students.find(second.getId()).orElseThrow().getStatus());
    }

    @Test
    void changingOnlyFirstNameCommitsAndKeepsEveryOmittedField() {
        var first = create();
        Row before = row(first.getId());
        students.updatePartial(first.getId(), new StudentUpdateCommand(omitted(), provided("Changed"),
                omitted(), omitted(), omitted())).orElseThrow();
        assertEquals(new Row(before.id(), before.number(), "Changed", before.last(), before.email(), before.key(), before.status()),
                row(first.getId()));
        assertEquals("Changed", students.find(first.getId()).orElseThrow().getFirstName());
    }

    @Test
    void omittedFieldsRemainUnchangedIncludingAnEntirelyOmittedCommand() {
        var first = create();
        Row before = row(first.getId());
        assertEquals(first.getId(), students.updatePartial(first.getId(), unchanged()).orElseThrow().getId());
        assertEquals(before, row(first.getId()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"first", "last", "email", "status"})
    void explicitlyNullRequiredFieldRejectsTheWholePersistedUpdate(String field) {
        var first = create();
        Row before = row(first.getId());
        var command = new StudentUpdateCommand(omitted(),
                provided(field.equals("first") ? null : "Changed"),
                provided(field.equals("last") ? null : "Changed"),
                provided(field.equals("email") ? null : "new-" + token() + "@example.test"),
                provided(field.equals("status") ? null : StudentStatus.INACTIVE));
        assertThrows(IllegalArgumentException.class, () -> students.updatePartial(first.getId(), command));
        assertEquals(before, row(first.getId()));
    }

    @Test
    void immutableStudentNumberWriteRejectsEveryOtherSubmittedChange() {
        var first = create();
        Row before = row(first.getId());
        assertThrows(IllegalArgumentException.class, () -> students.updatePartial(first.getId(),
                new StudentUpdateCommand(provided("New-" + token()), provided("Changed"),
                        provided("Changed"), provided("new-" + token() + "@example.test"), provided(StudentStatus.INACTIVE))));
        assertEquals(before, row(first.getId()));
    }

    @Test
    void anotherExistingStudentNumberIsRejectedAsAnImmutableWriteNotADatabaseUpdate() {
        var owner = create();
        var target = create();
        Row ownerBefore = row(owner.getId()), targetBefore = row(target.getId());
        // Number updates cannot reach SQL; this is not a fabricated UNIQUE-update result.
        assertThrows(IllegalArgumentException.class, () -> students.updatePartial(target.getId(),
                new StudentUpdateCommand(provided(owner.getStudentNumber()), provided("Changed"),
                        omitted(), omitted(), provided(StudentStatus.INACTIVE))));
        assertEquals(ownerBefore, row(owner.getId()));
        assertEquals(targetBefore, row(target.getId()));
    }

    @Test
    void duplicateNormalizedEmailRollsBackNamesEmailAndStatusAtTheDatabaseBoundary() {
        String suffix = token();
        var owner = students.create("owner-" + suffix, "Owner", "Synthetic",
                " E\u0301leve-" + suffix + "@Example.TEST ", StudentStatus.INACTIVE);
        var target = create();
        Row ownerBefore = row(owner.getId()), targetBefore = row(target.getId());
        String duplicate = " E\u0301LEVE-" + suffix + "@EXAMPLE.TEST ";
        assertSqlFailure("uq_student_email_normalized", "23505", () -> students.updatePartial(target.getId(),
                new StudentUpdateCommand(omitted(), provided("Changed"), provided("Changed"),
                        provided(duplicate), provided(StudentStatus.INACTIVE))));
        assertEquals(targetBefore, row(target.getId()));
        assertEquals(ownerBefore, row(owner.getId()));
        assertEquals(targetBefore.first(), students.find(target.getId()).orElseThrow().getFirstName());
    }

    @Test
    void invalidEmailDoesNotPartiallyPersistOtherValidChanges() {
        var first = create();
        Row before = row(first.getId());
        assertThrows(IllegalArgumentException.class, () -> students.updatePartial(first.getId(),
                new StudentUpdateCommand(omitted(), provided("Changed"), provided("Changed"),
                        provided("invalid"), provided(StudentStatus.INACTIVE))));
        assertEquals(before, row(first.getId()));
    }

    @Test
    void blankNameDoesNotPartiallyPersistEmailOrStatus() {
        var first = create();
        Row before = row(first.getId());
        assertThrows(IllegalArgumentException.class, () -> students.updatePartial(first.getId(),
                new StudentUpdateCommand(omitted(), provided("Changed"), provided(" \t"),
                        provided("new-" + token() + "@example.test"), provided(StudentStatus.INACTIVE))));
        assertEquals(before, row(first.getId()));
    }

    @Test
    void activeToInactiveCommitsWithoutDeletionAndRemainsListed() {
        var first = create();
        Row before = row(first.getId());
        students.updatePartial(first.getId(), new StudentUpdateCommand(omitted(), omitted(), omitted(),
                omitted(), provided(StudentStatus.INACTIVE))).orElseThrow();
        assertEquals(new Row(before.id(), before.number(), before.first(), before.last(), before.email(), before.key(), "INACTIVE"),
                row(first.getId()));
        assertTrue(students.find(first.getId()).isPresent());
        assertTrue(students.list().stream().anyMatch(student -> student.getId().equals(first.getId())
                && student.getStatus() == StudentStatus.INACTIVE));
    }

    @Test
    void validEmailPartialUpdateUsesNfcTrimAndRootLowercaseWithoutChangingOmittedFields() {
        var first = create();
        Row before = row(first.getId());
        String suffix = token();
        String display = "Éleve-" + suffix + "@EXAMPLE.TEST";
        students.updatePartial(first.getId(), new StudentUpdateCommand(omitted(), omitted(), omitted(),
                provided(" E\u0301leve-" + suffix + "@EXAMPLE.TEST "), omitted())).orElseThrow();
        assertEquals(new Row(before.id(), before.number(), before.first(), before.last(),
                display, display.toLowerCase(Locale.ROOT), before.status()), row(first.getId()));
    }

    @Test
    void unknownTargetHasExplicitEmptyResultAndCreatesNoRecord() {
        assertTrue(students.find(Long.MAX_VALUE).isEmpty());
        assertTrue(students.updatePartial(Long.MAX_VALUE,
                new StudentUpdateCommand(omitted(), provided("Changed"), omitted(), omitted(), omitted())).isEmpty());
        assertEquals(0L, database.jdbc().sql("select count(*) from public.student where id=:id")
                .param("id", Long.MAX_VALUE).query(Long.class).single());
    }
}

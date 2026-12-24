import { describe, expect, it } from 'vitest';
import { renderToStaticMarkup } from 'react-dom/server';
import { GradeEntryPanel } from './GradeEntryPanel';
import type { InstructorGradeResponse, InstructorOffering, InstructorStudent } from './instructorTypes';

const offering: InstructorOffering = {
  offeringId: 5,
  courseId: 3,
  courseCode: 'CS-3',
  courseName: 'Algorithms',
  termId: 8,
};

const student: InstructorStudent = {
  registrationId: 11,
  studentId: 101,
  studentNumber: '2026001',
  firstName: 'Ada',
  lastName: 'Lovelace',
};

describe('GradeEntryPanel', () => {
  it('preserves previous publishedValue notice during CORRECTION_PENDING and shows publish button', () => {
    const existingGrade: InstructorGradeResponse = {
      id: 99,
      registrationId: 11,
      studentId: 101,
      studentNumber: '2026001',
      firstName: 'Ada',
      lastName: 'Lovelace',
      draftValue: 92,
      publishedValue: 80,
      status: 'CORRECTION_PENDING',
      version: 3,
      createdAt: '2026-03-31T10:00:00Z',
      publishedAt: '2026-04-01T10:00:00Z',
      updatedAt: '2026-04-02T10:00:00Z',
    };

    const html = renderToStaticMarkup(
      <GradeEntryPanel
        offering={offering}
        student={student}
        existingGrade={existingGrade}
        authToken="token-1"
      />,
    );

    expect(html).toContain('80');
    expect(html).toContain('Notu Yayımla');
    expect(html).toContain('Düzeltme gerekçesi');
  });
});

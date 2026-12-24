/** FR-06/FR-07 wire contract: #60 comment 8005720596. No UI/fixture behavior. */
export const gradeRoutes = {
  offerings: '/api/v1/instructor/course-offerings',
  students: '/api/v1/instructor/course-offerings/{offeringId}/students',
  grade: '/api/v1/instructor/course-offerings/{offeringId}/registrations/{registrationId}/grade',
  publication: '/api/v1/instructor/course-offerings/{offeringId}/registrations/{registrationId}/grade/publication',
  own: '/api/v1/me/grades',
} as const;

export interface Items<T> {
  items: T[];
}

export interface AssignedOffering {
  offeringId: number;
  courseId: number;
  courseCode: string;
  courseName: string;
  termId: number;
}

export interface InstructorStudent {
  registrationId: number;
  studentId: number;
  studentNumber: string;
  firstName: string;
  lastName: string;
}

export interface GradeUpsertRequest {
  value: number;
  version?: number;
  reason?: string;
}

export interface GradePublicationRequest {
  version: number;
}

export type GradeStatus = 'DRAFT' | 'PUBLISHED' | 'CORRECTION_PENDING';

export interface InstructorGradeResponse {
  id: number;
  registrationId: number;
  studentId: number;
  studentNumber: string;
  firstName: string;
  lastName: string;
  draftValue: number;
  publishedValue: number | null;
  status: GradeStatus;
  version: number;
  createdAt: string;
  updatedAt: string;
  publishedAt: string | null;
}

export interface StudentPublishedGrade {
  courseOfferingId: number;
  courseCode: string;
  courseName: string;
  termId: number;
  value: number;
  publishedAt: string;
}

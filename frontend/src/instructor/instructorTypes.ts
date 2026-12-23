export interface InstructorOffering {
  readonly id: string;
  readonly courseCode: string;
  readonly title: string;
  readonly sectionCode: string;
  readonly termLabel: string;
}

export interface RosterStudentItem {
  readonly enrollmentId: string;
  readonly studentId: string;
  readonly studentNumber: string;
  readonly fullName: string;
  readonly currentGrade: number | null;
}
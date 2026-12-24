import type {
  AssignedOffering,
  GradeUpsertRequest,
  InstructorStudent,
} from '../api/gradeContract';

export type {
  AssignedOffering,
  GradePublicationRequest,
  GradeStatus,
  GradeUpsertRequest,
  InstructorGradeResponse,
  InstructorStudent,
  Items,
  StudentPublishedGrade,
} from '../api/gradeContract';

export type InstructorOffering = AssignedOffering;
export type RosterStudentItem = InstructorStudent;
export type GradeEntryPayload = GradeUpsertRequest;

export function validateGradeValue(raw: string): { valid: boolean; value?: number; error?: string } {
  const trimmed = raw.trim();
  if (!trimmed) {
    return { valid: false, error: 'Not değeri zorunludur.' };
  }
  const num = Number(trimmed);
  if (!Number.isFinite(num) || num < 0 || num > 100) {
    return { valid: false, error: 'Not değeri 0 ile 100 arasında olmalıdır.' };
  }
  const scaled = num * 100;
  if (Math.abs(scaled - Math.round(scaled)) > 1e-9) {
    return { valid: false, error: 'Not değeri en fazla 2 ondalık basamak içerebilir.' };
  }
  return { valid: true, value: num };
}

export interface ManagedCourse {
  readonly id: string;
  readonly courseCode: string;
  readonly title: string;
  readonly credits: number;
}

export interface CreateCourseInput {
  readonly courseCode: string;
  readonly title: string;
  readonly credits: number;
}

export type PatchCourseInput = Partial<CreateCourseInput>;

export interface ManagedStudent {
  readonly id: string;
  readonly studentNumber: string;
  readonly fullName: string;
  readonly email: string;
}

export interface CreateStudentInput {
  readonly studentNumber: string;
  readonly fullName: string;
  readonly email: string;
}

export type PatchStudentInput = Partial<CreateStudentInput>;

export type FieldErrors<T extends string> = Partial<Record<T, string>>;

/** Builds a strict PATCH payload containing only fields whose normalized values changed. */
export function buildCoursePatch(
  original: ManagedCourse,
  draft: CreateCourseInput,
): PatchCourseInput {
  const patch: Record<string, string | number> = {};
  const nextCode = draft.courseCode.trim();
  const nextTitle = draft.title.trim();
  const nextCredits = Number(draft.credits);

  if (nextCode !== original.courseCode.trim()) {
    patch.courseCode = nextCode;
  }
  if (nextTitle !== original.title.trim()) {
    patch.title = nextTitle;
  }
  if (Number.isFinite(nextCredits) && nextCredits !== original.credits) {
    patch.credits = nextCredits;
  }

  return patch as PatchCourseInput;
}

/** Builds a strict PATCH payload containing only fields whose normalized values changed. */
export function buildStudentPatch(
  original: ManagedStudent,
  draft: CreateStudentInput,
): PatchStudentInput {
  const patch: Record<string, string> = {};
  const nextNumber = draft.studentNumber.trim();
  const nextFullName = draft.fullName.trim();
  const nextEmail = draft.email.trim();

  if (nextNumber !== original.studentNumber.trim()) {
    patch.studentNumber = nextNumber;
  }
  if (nextFullName !== original.fullName.trim()) {
    patch.fullName = nextFullName;
  }
  if (nextEmail !== original.email.trim()) {
    patch.email = nextEmail;
  }

  return patch as PatchStudentInput;
}

export function validateCourseInput(
  input: CreateCourseInput,
): FieldErrors<'courseCode' | 'title' | 'credits'> {
  const errors: FieldErrors<'courseCode' | 'title' | 'credits'> = {};

  if (!input.courseCode.trim()) {
    errors.courseCode = 'Ders kodu zorunludur.';
  }
  if (!input.title.trim()) {
    errors.title = 'Ders adı zorunludur.';
  }
  if (!Number.isInteger(input.credits) || input.credits < 1 || input.credits > 10) {
    errors.credits = 'Kredi değeri 1 ile 10 arasında tam sayı olmalıdır.';
  }

  return errors;
}

export function validateStudentInput(
  input: CreateStudentInput,
): FieldErrors<'studentNumber' | 'fullName' | 'email'> {
  const errors: FieldErrors<'studentNumber' | 'fullName' | 'email'> = {};

  if (!input.studentNumber.trim()) {
    errors.studentNumber = 'Öğrenci numarası zorunludur.';
  }
  if (!input.fullName.trim()) {
    errors.fullName = 'Ad soyad zorunludur.';
  }
  const trimmedEmail = input.email.trim();
  if (!trimmedEmail) {
    errors.email = 'E-posta adresi zorunludur.';
  } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
    errors.email = 'Geçerli bir e-posta adresi girin.';
  }

  return errors;
}
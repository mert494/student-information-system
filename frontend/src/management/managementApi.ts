import type { UserRole } from '../auth/authTypes';
import type {
  CreateCourseInput,
  CreateStudentInput,
  ManagedCourse,
  ManagedStudent,
  PatchCourseInput,
  PatchStudentInput,
} from './managementTypes';

export type ManagementApiErrorKind =
  | 'unauthorized'
  | 'forbidden'
  | 'network'
  | 'server'
  | 'invalid-response';

export class ManagementApiError extends Error {
  readonly kind: ManagementApiErrorKind;

  constructor(kind: ManagementApiErrorKind, message: string) {
    super(message);
    this.name = 'ManagementApiError';
    this.kind = kind;
  }
}

export interface ManagementRequestOptions {
  readonly role: UserRole | null;
  readonly accessToken?: string | null;
  readonly signal?: AbortSignal;
  readonly baseUrl?: string;
}

function assertAdminRole(role: UserRole | null): void {
  if (!role) {
    throw new ManagementApiError('unauthorized', 'Oturum açılmadan yönetim işlemleri yapılamaz.');
  }
  if (role !== 'admin') {
    throw new ManagementApiError('forbidden', 'Bu yönetim işlemi yalnızca ADMIN rolü içindir.');
  }
}

async function requestJson<T>(
  path: string,
  init: RequestInit,
  options: ManagementRequestOptions,
): Promise<T> {
  assertAdminRole(options.role);

  if (options.signal?.aborted) {
    throw new ManagementApiError('network', 'İstek iptal edildi.');
  }

  const baseUrl = options.baseUrl ?? '/api/v1';
  const headers: Record<string, string> = {
    Accept: 'application/json',
  };

  if (init.body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (options.accessToken && options.accessToken.trim()) {
    headers.Authorization = `Bearer ${options.accessToken.trim()}`;
  }

  let response: Response;
  try {
    response = await fetch(`${baseUrl}${path}`, {
      ...init,
      headers,
      signal: options.signal,
    });
  } catch (err) {
    if (err instanceof DOMException && err.name === 'AbortError') {
      throw new ManagementApiError('network', 'İstek iptal edildi.');
    }
    throw new ManagementApiError(
      'network',
      'Yönetim servisine ulaşılamıyor (canlı backend endpoint henüz hazır değil veya ağ hatası oluştu).',
    );
  }

  if (response.status === 401) {
    throw new ManagementApiError('unauthorized', 'Oturum doğrulanamadı. Lütfen yeniden giriş yapın.');
  }
  if (response.status === 403) {
    throw new ManagementApiError('forbidden', 'Bu işlem için yetkiniz bulunmuyor.');
  }
  if (!response.ok) {
    throw new ManagementApiError('server', 'İşlem sırasında sunucu hatası oluştu.');
  }

  try {
    return (await response.json()) as T;
  } catch {
    throw new ManagementApiError('invalid-response', 'Sunucu yanıtı okunamadı.');
  }
}

function normalizeManagedCourse(raw: unknown): ManagedCourse | null {
  if (!raw || typeof raw !== 'object') return null;
  const r = raw as Record<string, unknown>;
  const id = typeof r.id === 'string' ? r.id : typeof r.courseId === 'string' ? r.courseId : '';
  const courseCode =
    typeof r.courseCode === 'string' ? r.courseCode : typeof r.code === 'string' ? r.code : '';
  const title = typeof r.title === 'string' ? r.title : typeof r.name === 'string' ? r.name : '';
  const credits = typeof r.credits === 'number' ? r.credits : Number(r.credits);

  if (!id.trim() || !courseCode.trim() || !title.trim() || !Number.isFinite(credits)) {
    return null;
  }
  return {
    id: id.trim(),
    courseCode: courseCode.trim(),
    title: title.trim(),
    credits,
  };
}

function normalizeManagedStudent(raw: unknown): ManagedStudent | null {
  if (!raw || typeof raw !== 'object') return null;
  const r = raw as Record<string, unknown>;
  const id =
    typeof r.id === 'string' ? r.id : typeof r.studentId === 'string' ? r.studentId : '';
  const studentNumber =
    typeof r.studentNumber === 'string'
      ? r.studentNumber
      : typeof r.number === 'string'
        ? r.number
        : '';
  const fullName =
    typeof r.fullName === 'string' ? r.fullName : typeof r.name === 'string' ? r.name : '';
  const email = typeof r.email === 'string' ? r.email : '';

  if (!id.trim() || !studentNumber.trim() || !fullName.trim() || !email.trim()) {
    return null;
  }
  return {
    id: id.trim(),
    studentNumber: studentNumber.trim(),
    fullName: fullName.trim(),
    email: email.trim(),
  };
}

function extractList(payload: unknown, keys: readonly string[]): readonly unknown[] {
  if (Array.isArray(payload)) return payload;
  if (payload && typeof payload === 'object') {
    const rec = payload as Record<string, unknown>;
    for (const key of keys) {
      if (Array.isArray(rec[key])) {
        return rec[key] as readonly unknown[];
      }
    }
  }
  throw new ManagementApiError('invalid-response', 'Beklenmeyen liste yanıtı.');
}

/** Live backend integration for /management/courses remains BLOCKED until published. */
export async function listManagedCourses(
  options: ManagementRequestOptions,
): Promise<readonly ManagedCourse[]> {
  const payload = await requestJson<unknown>('/courses', { method: 'GET' }, options);
  return extractList(payload, ['items', 'courses'])
    .map(normalizeManagedCourse)
    .filter((item): item is ManagedCourse => item !== null);
}

/** Live backend integration for creating courses remains BLOCKED until published. */
export async function createManagedCourse(
  input: CreateCourseInput,
  options: ManagementRequestOptions,
): Promise<ManagedCourse> {
  const payload = await requestJson<unknown>(
    '/courses',
    {
      method: 'POST',
      body: JSON.stringify({
        courseCode: input.courseCode.trim(),
        title: input.title.trim(),
        credits: Number(input.credits),
      }),
    },
    options,
  );
  const normalized = normalizeManagedCourse(payload);
  if (!normalized) {
    throw new ManagementApiError('invalid-response', 'Oluşturulan ders yanıtı geçersiz.');
  }
  return normalized;
}

/** Strict PATCH: sends only modified fields. Live endpoint remains BLOCKED until published. */
export async function patchManagedCourse(
  courseId: string,
  patch: PatchCourseInput,
  options: ManagementRequestOptions,
): Promise<ManagedCourse> {
  const payload = await requestJson<unknown>(
    `/courses/${encodeURIComponent(courseId)}`,
    {
      method: 'PATCH',
      body: JSON.stringify(patch),
    },
    options,
  );
  const normalized = normalizeManagedCourse(payload);
  if (!normalized) {
    throw new ManagementApiError('invalid-response', 'Güncellenen ders yanıtı geçersiz.');
  }
  return normalized;
}

/** Live backend integration for /students remains BLOCKED until published. */
export async function listManagedStudents(
  options: ManagementRequestOptions,
): Promise<readonly ManagedStudent[]> {
  const payload = await requestJson<unknown>('/students', { method: 'GET' }, options);
  return extractList(payload, ['items', 'students'])
    .map(normalizeManagedStudent)
    .filter((item): item is ManagedStudent => item !== null);
}

/** Live backend integration for creating students remains BLOCKED until published. */
export async function createManagedStudent(
  input: CreateStudentInput,
  options: ManagementRequestOptions,
): Promise<ManagedStudent> {
  const payload = await requestJson<unknown>(
    '/students',
    {
      method: 'POST',
      body: JSON.stringify({
        studentNumber: input.studentNumber.trim(),
        fullName: input.fullName.trim(),
        email: input.email.trim(),
      }),
    },
    options,
  );
  const normalized = normalizeManagedStudent(payload);
  if (!normalized) {
    throw new ManagementApiError('invalid-response', 'Oluşturulan öğrenci yanıtı geçersiz.');
  }
  return normalized;
}

/** Strict PATCH: sends only modified fields. Live endpoint remains BLOCKED until published. */
export async function patchManagedStudent(
  studentId: string,
  patch: PatchStudentInput,
  options: ManagementRequestOptions,
): Promise<ManagedStudent> {
  const payload = await requestJson<unknown>(
    `/students/${encodeURIComponent(studentId)}`,
    {
      method: 'PATCH',
      body: JSON.stringify(patch),
    },
    options,
  );
  const normalized = normalizeManagedStudent(payload);
  if (!normalized) {
    throw new ManagementApiError('invalid-response', 'Güncellenen öğrenci yanıtı geçersiz.');
  }
  return normalized;
}
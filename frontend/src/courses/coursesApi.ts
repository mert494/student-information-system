import type { UserRole } from '../auth/authTypes';
import type { CourseSummary } from './CourseSummary';

export type CourseApiErrorKind =
  | 'unauthorized'
  | 'forbidden'
  | 'network'
  | 'server'
  | 'invalid-response';

export class CourseApiError extends Error {
  readonly kind: CourseApiErrorKind;

  constructor(kind: CourseApiErrorKind, message: string) {
    super(message);
    this.name = 'CourseApiError';
    this.kind = kind;
  }
}

export interface FetchCoursesOptions {
  readonly role: UserRole | null;
  readonly accessToken?: string | null;
  readonly signal?: AbortSignal;
  readonly baseUrl?: string;
}

function normalizeCourse(raw: unknown): CourseSummary | null {
  if (!raw || typeof raw !== 'object') return null;
  const record = raw as Record<string, unknown>;
  const courseId =
    typeof record.courseId === 'string'
      ? record.courseId
      : typeof record.id === 'string' || typeof record.id === 'number'
        ? String(record.id)
        : '';
  const courseCode =
    typeof record.courseCode === 'string'
      ? record.courseCode
      : typeof record.code === 'string'
        ? record.code
        : '';
  const title =
    typeof record.title === 'string'
      ? record.title
      : typeof record.name === 'string'
        ? record.name
        : '';

  if (!courseId.trim() || !courseCode.trim() || !title.trim()) {
    return null;
  }

  return {
    courseId: courseId.trim(),
    courseCode: courseCode.trim(),
    title: title.trim(),
  };
}

/**
 * Fetches courses for ADMIN only.
 * Live backend integration remains BLOCKED until the Course endpoint is published.
 */
export async function fetchCourses(options: FetchCoursesOptions): Promise<readonly CourseSummary[]> {
  const { role, accessToken, signal, baseUrl = '/api/v1' } = options;

  if (!role) {
    throw new CourseApiError('unauthorized', 'Oturum açılmadan ders listesine erişilemez.');
  }

  // Course read access is currently restricted to ADMIN until backend permissions change.
  if (role !== 'admin') {
    throw new CourseApiError('forbidden', 'Ders listesini görüntüleme yetkiniz bulunmuyor.');
  }

  if (signal?.aborted) {
    throw new CourseApiError('network', 'İstek iptal edildi.');
  }

  let response: Response;
  try {
    const headers: Record<string, string> = {
      Accept: 'application/json',
    };
    if (accessToken && accessToken.trim()) {
      headers.Authorization = `Bearer ${accessToken.trim()}`;
    }

    response = await fetch(`${baseUrl}/courses`, {
      method: 'GET',
      headers,
      signal,
    });
  } catch (err) {
    if (err instanceof DOMException && err.name === 'AbortError') {
      throw new CourseApiError('network', 'Ders listesi isteği iptal edildi.');
    }
    throw new CourseApiError(
      'network',
      'Ders listesi şu anda yüklenemiyor (backend bağlantısı hazır değil veya ağ hatası oluştu).',
    );
  }

  if (response.status === 401) {
    throw new CourseApiError('unauthorized', 'Oturum doğrulanamadı. Lütfen yeniden giriş yapın.');
  }
  if (response.status === 403) {
    throw new CourseApiError('forbidden', 'Ders listesini görüntüleme yetkiniz bulunmuyor.');
  }
  if (!response.ok) {
    throw new CourseApiError('server', 'Ders listesi alınırken sunucu hatası oluştu.');
  }

  let payload: unknown;
  try {
    payload = await response.json();
  } catch {
    throw new CourseApiError('invalid-response', 'Ders listesi yanıtı okunamadı.');
  }

  const rawRecord =
    payload && typeof payload === 'object' ? (payload as Record<string, unknown>) : null;
  const rawItems: readonly unknown[] | null = Array.isArray(payload)
    ? payload
    : rawRecord && Array.isArray(rawRecord.items)
      ? rawRecord.items
      : rawRecord && Array.isArray(rawRecord.courses)
        ? rawRecord.courses
        : null;

  if (!rawItems) {
    throw new CourseApiError('invalid-response', 'Beklenmeyen ders listesi formatı.');
  }

  return rawItems
    .map(normalizeCourse)
    .filter((item): item is CourseSummary => item !== null);
}
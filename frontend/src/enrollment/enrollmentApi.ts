import type { UserRole } from '../auth/authTypes';
import type {
  CourseOffering,
  EnrollmentOutcomeStatus,
  EnrollmentRequestInput,
  EnrollmentResult,
} from './enrollmentTypes';

export type EnrollmentErrorKind =
  | 'unauthorized'
  | 'forbidden'
  | 'capacity-full'
  | 'duplicate-enrollment'
  | 'outside-registration-window'
  | 'network'
  | 'server'
  | 'invalid-response';

export class EnrollmentApiError extends Error {
  readonly kind: EnrollmentErrorKind;

  constructor(kind: EnrollmentErrorKind, message: string) {
    super(message);
    this.name = 'EnrollmentApiError';
    this.kind = kind;
  }
}

export interface EnrollmentRequestOptions {
  readonly role: UserRole | null;
  readonly accessToken?: string | null;
  readonly signal?: AbortSignal;
  readonly baseUrl?: string;
}

function assertStudentRole(role: UserRole | null): void {
  if (!role) {
    throw new EnrollmentApiError(
      'unauthorized',
      'Ders kaydı için önce oturum açmalısınız.',
    );
  }
  if (role !== 'student') {
    throw new EnrollmentApiError(
      'forbidden',
      'Ders kayıt kullanıcı akışı yalnızca STUDENT rolü içindir.',
    );
  }
}

function classifyBackendFailure(
  status: number,
  rawBody: unknown,
): EnrollmentApiError {
  const rec =
    rawBody && typeof rawBody === 'object'
      ? (rawBody as Record<string, unknown>)
      : null;

  const codeText = [
    rec?.code,
    rec?.error,
    rec?.reason,
    rec?.type,
  ]
    .filter((v): v is string => typeof v === 'string')
    .join(' ')
    .toLowerCase();

  const messageText = [
    rec?.message,
    rec?.detail,
    typeof rawBody === 'string' ? rawBody : '',
  ]
    .filter((v): v is string => typeof v === 'string')
    .join(' ')
    .toLowerCase();

  const combined = `${codeText} ${messageText}`;

  if (status === 401) {
    return new EnrollmentApiError(
      'unauthorized',
      'Oturum süreniz dolmuş veya doğrulanamamış. Lütfen yeniden giriş yapın.',
    );
  }
  if (status === 403) {
    return new EnrollmentApiError(
      'forbidden',
      'Bu ders kayıt işlemi için yetkiniz bulunmuyor.',
    );
  }
  if (
    combined.includes('capacity') ||
    combined.includes('full') ||
    combined.includes('kontenjan') ||
    combined.includes('dolu')
  ) {
    return new EnrollmentApiError(
      'capacity-full',
      'Kayıt başarısız: Seçilen şubenin kontenjanı dolu.',
    );
  }
  if (
    status === 409 ||
    combined.includes('duplicate') ||
    combined.includes('already') ||
    combined.includes('mükerrer') ||
    combined.includes('zaten kayıtlı')
  ) {
    return new EnrollmentApiError(
      'duplicate-enrollment',
      'Kayıt başarısız: Bu derse/şubeye zaten kayıtlısınız (duplicate kayıt).',
    );
  }
  if (
    combined.includes('window') ||
    combined.includes('deadline') ||
    combined.includes('period') ||
    combined.includes('tarih') ||
    combined.includes('dönem') ||
    combined.includes('closed')
  ) {
    return new EnrollmentApiError(
      'outside-registration-window',
      'Kayıt başarısız: Ders kayıt tarih aralığı dışında işlem yapılamaz.',
    );
  }

  return new EnrollmentApiError(
    'server',
    'Ders kayıt işlemi sırasında sunucu hatası oluştu.',
  );
}

async function requestJson(
  path: string,
  init: RequestInit,
  options: EnrollmentRequestOptions,
): Promise<unknown> {
  assertStudentRole(options.role);

  if (options.signal?.aborted) {
    throw new EnrollmentApiError('network', 'İstek iptal edildi.');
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
      throw new EnrollmentApiError('network', 'İstek iptal edildi.');
    }
    throw new EnrollmentApiError(
      'network',
      'Enrollment servisine ulaşılamıyor (canlı endpoint BLOCKED veya ağ hatası oluştu).',
    );
  }

  let parsedBody: unknown = null;
  const rawText = await response.text();
  if (rawText) {
    try {
      parsedBody = JSON.parse(rawText);
    } catch {
      parsedBody = rawText;
    }
  }

  if (!response.ok) {
    throw classifyBackendFailure(response.status, parsedBody);
  }

  if (!rawText) {
    throw new EnrollmentApiError('invalid-response', 'Sunucu boş yanıt döndürdü.');
  }

  return parsedBody;
}

function normalizeOffering(raw: unknown): CourseOffering | null {
  if (!raw || typeof raw !== 'object') return null;
  const r = raw as Record<string, unknown>;

  const id =
    typeof r.id === 'string'
      ? r.id
      : typeof r.offeringId === 'string'
        ? r.offeringId
        : '';
  const courseCode =
    typeof r.courseCode === 'string'
      ? r.courseCode
      : typeof r.code === 'string'
        ? r.code
        : '';
  const title =
    typeof r.title === 'string'
      ? r.title
      : typeof r.courseTitle === 'string'
        ? r.courseTitle
        : typeof r.name === 'string'
          ? r.name
          : '';
  const sectionCode =
    typeof r.sectionCode === 'string'
      ? r.sectionCode
      : typeof r.section === 'string'
        ? r.section
        : '01';
  const termLabel =
    typeof r.termLabel === 'string'
      ? r.termLabel
      : typeof r.term === 'string'
        ? r.term
        : 'Güncel Dönem';

  const enrolledCount =
    typeof r.enrolledCount === 'number'
      ? r.enrolledCount
      : typeof r.enrolled === 'number'
        ? r.enrolled
        : 0;
  const capacity =
    typeof r.capacity === 'number'
      ? r.capacity
      : typeof r.quota === 'number'
        ? r.quota
        : 0;

  const registrationWindowOpen =
    typeof r.registrationWindowOpen === 'boolean'
      ? r.registrationWindowOpen
      : typeof r.isRegistrationOpen === 'boolean'
        ? r.isRegistrationOpen
        : true;

  const registrationWindowNotice =
    typeof r.registrationWindowNotice === 'string'
      ? r.registrationWindowNotice
      : undefined;

  if (!id.trim() || !courseCode.trim() || !title.trim()) {
    return null;
  }

  return {
    id: id.trim(),
    courseCode: courseCode.trim(),
    title: title.trim(),
    sectionCode: sectionCode.trim() || '01',
    termLabel: termLabel.trim() || 'Güncel Dönem',
    enrolledCount: Number.isFinite(enrolledCount) ? enrolledCount : 0,
    capacity: Number.isFinite(capacity) ? capacity : 0,
    registrationWindowOpen,
    registrationWindowNotice,
  };
}

function normalizeEnrollmentResult(
  raw: unknown,
  fallbackOfferingId: string,
): EnrollmentResult {
  if (!raw || typeof raw !== 'object') {
    throw new EnrollmentApiError('invalid-response', 'Kayıt sonucu yanıtı geçersiz.');
  }
  const r = raw as Record<string, unknown>;

  const enrollmentId =
    typeof r.enrollmentId === 'string' && r.enrollmentId.trim()
      ? r.enrollmentId.trim()
      : typeof r.id === 'string' && r.id.trim()
        ? r.id.trim()
        : `enr-${Date.now()}`;

  const offeringId =
    typeof r.offeringId === 'string' && r.offeringId.trim()
      ? r.offeringId.trim()
      : fallbackOfferingId;

  const rawStatus = typeof r.status === 'string' ? r.status.toLowerCase() : 'enrolled';
  const status: EnrollmentOutcomeStatus =
    rawStatus === 'pending' || rawStatus === 'waitlisted'
      ? 'pending'
      : rawStatus === 'already-enrolled' || rawStatus === 'duplicate'
        ? 'already-enrolled'
        : 'enrolled';

  const message =
    typeof r.message === 'string' && r.message.trim()
      ? r.message.trim()
      : status === 'pending'
        ? 'Ders kaydınız bekleme/onay durumuna alındı.'
        : 'Ders kaydınız başarıyla tamamlandı.';

  return {
    enrollmentId,
    offeringId,
    status,
    message,
  };
}

/** Live enrollment offering endpoint remains BLOCKED until backend contract is published. */
export async function listEligibleOfferings(
  options: EnrollmentRequestOptions,
): Promise<readonly CourseOffering[]> {
  const payload = await requestJson(
    '/enrollments/offerings',
    { method: 'GET' },
    options,
  );

  const list = Array.isArray(payload)
    ? payload
    : payload && typeof payload === 'object'
      ? ((payload as Record<string, unknown>).items ??
        (payload as Record<string, unknown>).offerings)
      : null;

  if (!Array.isArray(list)) {
    throw new EnrollmentApiError(
      'invalid-response',
      'Uygun ders şubeleri listesi beklenmeyen formatta döndü.',
    );
  }

  return list
    .map(normalizeOffering)
    .filter((item): item is CourseOffering => item !== null);
}

/** Live enrollment submission endpoint remains BLOCKED until backend contract is published. */
export async function submitEnrollment(
  input: EnrollmentRequestInput,
  options: EnrollmentRequestOptions,
): Promise<EnrollmentResult> {
  const payload = await requestJson(
    '/enrollments',
    {
      method: 'POST',
      body: JSON.stringify({
        offeringId: input.offeringId,
        ...(input.studentId ? { studentId: input.studentId } : {}),
      }),
    },
    options,
  );

  return normalizeEnrollmentResult(payload, input.offeringId);
}
/** #52 AD-API-01 / AD-AUTH-06. All provisional route/JSON mappings live HERE.
 * Existing backend wire contract only, locally authorized by Mert; not final Arda approval.
 * Same-origin bearer transport; no storage, fake identity, fallback records or client authority.
 */
import type { CourseListState } from '../courses/CourseSummary';

export type Role = 'ADMIN' | 'INSTRUCTOR' | 'STUDENT';
export type Status = 'ACTIVE' | 'INACTIVE';
export interface Login { token: string; lifetime: number; account: { id: number; role: Role } }
export interface Student { id: number; number: string; given: string; family: string; email: string; state: Status }
export type StudentDraft = Omit<Student, 'id'>;
export interface Course { id: number; code: string; name: string; local: string; ects: string; department: number; state: Status }
export interface CourseDraft extends Omit<Course, 'id' | 'department'> { department: string }
export interface Offering { id: number; course: number; term: number; instructor: number; seats: number; opens: string; closes: string; state: Status }
export interface OfferingDraft { course: string; term: string; instructor: string; seats: string; opens: string; closes: string; state: Status }
export interface Enrollment { id: number; owner: number; offering: number }
export interface Reference { id: number; name?: string }

const messages: Record<number, string> = {
  0: 'Sunucuya ulaşılamadı. Bağlantınızı kontrol edip tekrar deneyin.',
  400: 'Alanları kontrol edin. Zorunlu alanlar boş bırakılamaz.',
  401: 'Oturumunuz geçersiz veya süresi dolmuş. Tekrar giriş yapın.',
  403: 'Bu işlem için yetkiniz yok.',
  404: 'Kayıt bulunamadı.',
  409: 'İşlem çakıştı. Benzersiz alanları, aktiflik, kontenjan ve kayıt dönemi koşullarını kontrol edin.',
  500: 'İşlem tamamlanamadı. Lütfen tekrar deneyin.',
};
export class ApiProblem extends Error {
  constructor(public readonly status: number, public readonly requestId?: string, message?: string) {
    super(message ?? messages[status] ?? messages[500]);
  }
}
export function errorText(error: unknown): string {
  return error instanceof ApiProblem ? error.message + (error.requestId ? ' İstek: ' + error.requestId : '') : messages[500];
}
function protocol(): never { throw new ApiProblem(500, undefined, 'Sunucu yanıtı güvenli biçimde okunamadı.'); }
function required(value: string): string { if (!value.trim()) throw new ApiProblem(400); return value; }
export function reference(value: string): number {
  if (!/^[1-9]\d*$/.test(value) || !Number.isSafeInteger(Number(value))) throw new ApiProblem(400);
  return Number(value);
}
function decimal(value: string): string {
  const text = value.trim();
  if (!/^(?:0|[1-9]\d*)(?:\.\d+)?(?:[eE][+-]?\d+)?$/.test(text) || !/[1-9]/.test(text.split(/[eE]/)[0])) throw new ApiProblem(400);
  return text; // JSON numeric token, never converted through binary floating point.
}
class WireNumber { constructor(readonly value: number, readonly source?: string) {} }
function parse(text: string): unknown {
  // Modern JSON reviver source preserves arbitrary BigDecimal tokens; unsupported engines fail closed for credits.
  return JSON.parse(text, (_key: string, value: unknown, context?: { source?: string }) =>
    typeof value === 'number' ? new WireNumber(value, context?.source) : value);
}
function object(value: unknown): Record<string, unknown> {
  if (!value || typeof value !== 'object' || Array.isArray(value) || value instanceof WireNumber) return protocol();
  return value as Record<string, unknown>;
}
function text(value: unknown): string { return typeof value === 'string' ? value : protocol(); }
function id(value: unknown): number {
  return value instanceof WireNumber && Number.isSafeInteger(value.value) && value.value > 0 ? value.value : protocol();
}
function state(value: unknown): Status { return value === 'ACTIVE' || value === 'INACTIVE' ? value : protocol(); }
function credit(value: unknown): string {
  if (!(value instanceof WireNumber) || value.source === undefined) return protocol();
  try { return decimal(value.source); } catch { return protocol(); }
}
function student(value: unknown): Student {
  const row = object(value);
  return { id: id(row.id), number: text(row.studentNumber), given: text(row.firstName), family: text(row.lastName), email: text(row.email), state: state(row.status) };
}
function course(value: unknown): Course {
  const row = object(value);
  return { id: id(row.id), code: text(row.courseCode), name: text(row.courseName), local: credit(row.localCredit), ects: credit(row.ectsCredit), department: id(row.departmentId), state: state(row.status) };
}
function offering(value: unknown): Offering {
  const row = object(value);
  return { id: id(row.id), course: id(row.courseId), term: id(row.termId), instructor: id(row.instructorId), seats: id(row.capacity), opens: text(row.enrollmentStart), closes: text(row.enrollmentEnd), state: state(row.status) };
}
function enrollment(value: unknown): Enrollment {
  const row = object(value); return { id: id(row.id), owner: id(row.studentId), offering: id(row.courseOfferingId) };
}
function list<T>(value: unknown, decode: (row: unknown) => T): T[] { if (!Array.isArray(value)) return protocol(); return value.map(decode); }
function studentFields(draft: StudentDraft): Record<string, unknown> {
  return { studentNumber: required(draft.number), firstName: required(draft.given), lastName: required(draft.family), email: required(draft.email), status: state(draft.state) };
}
function courseFields(draft: CourseDraft): Record<string, unknown> {
  return { courseCode: required(draft.code), courseName: required(draft.name), localCredit: decimal(draft.local), ectsCredit: decimal(draft.ects), departmentId: reference(draft.department), status: state(draft.state) };
}
function encode(fields: Record<string, unknown>): string {
  // Only the two approved credit fields are raw JSON NUMBER tokens; every other value uses JSON.stringify.
  return '{' + Object.entries(fields).map(([key, value]) => JSON.stringify(key) + ':' +
    ((key === 'localCredit' || key === 'ectsCredit') ? decimal(String(value)) : JSON.stringify(value))).join(',') + '}';
}
export function courseList(rows: readonly Course[]): CourseListState {
  return { status: 'success', courses: rows.map(row => ({ courseId: String(row.id), courseCode: row.code, title: row.name })) };
}
interface Options { token?: string; onUnauthorized?: () => void; signal?: AbortSignal; fetcher?: typeof fetch }
export class SisApi {
  constructor(private readonly options: Options = {}) {}
  private async request(path: string, method = 'GET', body?: string, signal?: AbortSignal, publicRequest = false): Promise<unknown> {
    const controller = new AbortController();
    const abort = () => controller.abort();
    const signals = [this.options.signal, signal].filter((value): value is AbortSignal => Boolean(value));
    for (const value of signals) { if (value.aborted) controller.abort(); else value.addEventListener('abort', abort, { once: true }); }
    const timer = setTimeout(abort, 15_000);
    const check = () => { if (controller.signal.aborted) throw new DOMException('Request aborted', 'AbortError'); };
    try {
      check();
      if (!publicRequest && !this.options.token) throw new ApiProblem(401);
      const headers: Record<string, string> = { Accept: 'application/json' };
      if (body !== undefined) headers['Content-Type'] = 'application/json';
      if (!publicRequest) headers.Authorization = 'Bearer ' + this.options.token;
      const response = await (this.options.fetcher ?? fetch)(path, { method, headers, body, signal: controller.signal, credentials: 'omit', cache: 'no-store', redirect: 'error' });
      check();
      if (!response.ok) {
        if (response.status === 401 && !publicRequest) this.options.onUnauthorized?.();
        let requestId: string | undefined;
        try {
          const error = object(parse(await response.text()));
          if (typeof error.requestId === 'string' && /^[\da-f]{8}-[\da-f]{4}-[\da-f]{4}-[\da-f]{4}-[\da-f]{12}$/i.test(error.requestId)) requestId = error.requestId;
        } catch { /* Never render raw server bodies, SQL, messages or network exceptions. */ }
        throw new ApiProblem(response.status, requestId);
      }
      const expected = path === '/api/v1/auth/login' ? 200 : path === '/api/v1/auth/logout' ? 204 : method === 'POST' ? 201 : 200;
      if (response.status !== expected) return protocol();
      if (response.status === 204) return undefined;
      const raw = await response.text(); check();
      try { return parse(raw); } catch { return protocol(); }
    } catch (error) {
      if (error instanceof ApiProblem) throw error;
      if (signals.some(value => value.aborted)) throw new DOMException('Request aborted', 'AbortError');
      throw new ApiProblem(0);
    } finally {
      clearTimeout(timer); for (const value of signals) value.removeEventListener('abort', abort);
    }
  }
  async login(username: string, password: string): Promise<Login> {
    const row = object(await this.request('/api/v1/auth/login', 'POST', JSON.stringify({ username: required(username), password: required(password) }), undefined, true));
    const account = object(row.account); const role = account.role;
    if (!['ADMIN', 'INSTRUCTOR', 'STUDENT'].includes(String(role)) || row.tokenType !== 'Bearer' || id(row.expiresIn) !== 900) return protocol();
    const token = text(row.accessToken); if (!token.trim()) return protocol();
    return { token, lifetime: 900, account: { id: id(account.id), role: role as Role } };
  }
  async logout(): Promise<void> { await this.request('/api/v1/auth/logout', 'POST'); }
  async students(signal?: AbortSignal): Promise<Student[]> { return list(await this.request('/api/v1/students', 'GET', undefined, signal), student); }
  async student(idValue: number, signal?: AbortSignal): Promise<Student> { return student(await this.request('/api/v1/students/' + reference(String(idValue)), 'GET', undefined, signal)); }
  async createStudent(draft: StudentDraft): Promise<Student> { return student(await this.request('/api/v1/students', 'POST', encode(studentFields(draft)))); }
  async updateStudent(before: Student, draft: StudentDraft): Promise<Student> {
    if (before.number !== draft.number) throw new ApiProblem(400);
    const fields = studentFields(draft); const prior = studentFields(before); delete fields.studentNumber;
    for (const key of Object.keys(fields)) if (fields[key] === prior[key]) delete fields[key];
    return student(await this.request('/api/v1/students/' + reference(String(before.id)), 'PATCH', encode(fields)));
  }
  async courses(signal?: AbortSignal): Promise<Course[]> { return list(await this.request('/api/v1/courses', 'GET', undefined, signal), course); }
  async course(idValue: number, signal?: AbortSignal): Promise<Course> { return course(await this.request('/api/v1/courses/' + reference(String(idValue)), 'GET', undefined, signal)); }
  async createCourse(draft: CourseDraft): Promise<Course> { return course(await this.request('/api/v1/courses', 'POST', encode(courseFields(draft)))); }
  async updateCourse(before: Course, draft: CourseDraft): Promise<Course> {
    if (before.code !== draft.code) throw new ApiProblem(400);
    const fields = courseFields(draft); const prior = courseFields({ ...before, department: String(before.department) }); delete fields.courseCode;
    for (const key of Object.keys(fields)) if (fields[key] === prior[key]) delete fields[key];
    return course(await this.request('/api/v1/courses/' + reference(String(before.id)), 'PATCH', encode(fields)));
  }
  async offering(idValue: string, signal?: AbortSignal): Promise<Offering> { return offering(await this.request('/api/v1/course-offerings/' + reference(idValue), 'GET', undefined, signal)); }
  async createOffering(draft: OfferingDraft): Promise<Offering> {
    const explicitInstant = (value: string) => { required(value); if (!/(?:Z|[+-]\d{2}:\d{2})$/i.test(value)) throw new ApiProblem(400); return value; };
    return offering(await this.request('/api/v1/course-offerings', 'POST', encode({ courseId: reference(draft.course), termId: reference(draft.term), instructorId: reference(draft.instructor), capacity: reference(draft.seats), enrollmentStart: explicitInstant(draft.opens), enrollmentEnd: explicitInstant(draft.closes), status: state(draft.state) })));
  }
  // AD-RUNTIME-03 released minimum reads; final public DTO approval remains pending.
  async departments(signal?: AbortSignal): Promise<Reference[]> {
    return list(await this.request('/api/v1/departments', 'GET', undefined, signal), value => { const row = object(value); return { id: id(row.id), name: text(row.name) }; });
  }
  async terms(signal?: AbortSignal): Promise<Reference[]> {
    return list(await this.request('/api/v1/academic-terms', 'GET', undefined, signal), value => ({ id: id(object(value).id) }));
  }
  async instructors(signal?: AbortSignal): Promise<Reference[]> {
    return list(await this.request('/api/v1/instructors', 'GET', undefined, signal), value => ({ id: id(object(value).id) }));
  }
  async offerings(signal?: AbortSignal): Promise<Offering[]> { return list(await this.request('/api/v1/course-offerings', 'GET', undefined, signal), offering); }
  async myEnrollments(signal?: AbortSignal): Promise<Enrollment[]> { return list(await this.request('/api/v1/enrollments', 'GET', undefined, signal), enrollment); }
  async myEnrollment(idValue: string): Promise<Enrollment> { return enrollment(await this.request('/api/v1/enrollments/' + reference(idValue))); }
  async enroll(offeringId: string): Promise<Enrollment> { return enrollment(await this.request('/api/v1/enrollments', 'POST', encode({ courseOfferingId: reference(offeringId) }))); }
  async enrollFor(owner: string, offeringId: string): Promise<Enrollment> {
    return enrollment(await this.request('/api/v1/students/' + reference(owner) + '/enrollments', 'POST', encode({ courseOfferingId: reference(offeringId) })));
  }
}

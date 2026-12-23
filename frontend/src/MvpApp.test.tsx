import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import MvpApp from './MvpApp';
import type { Role } from './api/sis';

// Real React + real SisApi orchestration, mocked HTTP only. NOT PostgreSQL/runtime acceptance.
const initialStudent = { id: 7, studentNumber: 'S-7', firstName: 'Ada', lastName: 'Lovelace', email: 'ada@example.test', status: 'ACTIVE' };
const initialCourse = { id: 3, courseCode: 'CS-3', courseName: 'Algorithms', localCredit: 3.5, ectsCredit: 6, departmentId: 9, status: 'ACTIVE' };
const initialOffering = { id: 5, courseId: 3, termId: 8, instructorId: 10, capacity: 2, enrollmentStart: '2026-12-11T00:00:00Z', enrollmentEnd: '2026-12-12T00:00:00Z', status: 'ACTIVE' };
const json = (value: unknown, status = 200) => new Response(status === 204 ? null : JSON.stringify(value), { status });
function server(role: Role, departmentReady?: Promise<void>) {
  const students = [{ ...initialStudent }]; const courses = [{ ...initialCourse }];
  const registrations = [{ id: 11, studentId: 41, courseOfferingId: 5 }];
  const state = { protectedStatus: 200, writeStatus: 201, logoutStatus: 204 };
  const requests = vi.fn<typeof fetch>(async (path, init) => {
    const url = String(path); const method = init?.method ?? 'GET'; const body = init?.body ? JSON.parse(String(init.body)) : {};
    if (url === '/api/v1/auth/login') return json({ accessToken: 'synthetic-test-token', tokenType: 'Bearer', expiresIn: 900, account: { id: 17, role } });
    if (url === '/api/v1/auth/logout') return json({}, state.logoutStatus);
    if (state.protectedStatus !== 200) return json({ message: 'private SQL must never appear' }, state.protectedStatus);
    if (method !== 'GET' && state.writeStatus !== 201) return json({ code: 'CONFLICT' }, state.writeStatus);
    if (url === '/api/v1/students') {
      if (method === 'POST') { const row = { id: 8, ...body }; students.push(row); return json(row, 201); }
      return json(students);
    }
    if (url === '/api/v1/students/7') { if (method === 'PATCH') Object.assign(students[0], body); return json(students[0]); }
    if (url === '/api/v1/courses') {
      if (method === 'POST') { const row = { id: 4, ...body }; courses.push(row); return json(row, 201); }
      return json(courses);
    }
    if (url === '/api/v1/courses/3') { if (method === 'PATCH') Object.assign(courses[0], body); return json(courses[0]); }
    if (url === '/api/v1/departments') {
      if (departmentReady) await departmentReady;
      return json([{ id: 9, name: 'Synthetic test department' }]);
    }
    if (url === '/api/v1/academic-terms') return json([{ id: 8 }]);
    if (url === '/api/v1/instructors') return json([{ id: 10 }]);
    if (url === '/api/v1/course-offerings') return method === 'POST' ? json({ ...initialOffering, ...body }, 201) : json([initialOffering]);
    if (url === '/api/v1/course-offerings/5') return json(initialOffering);
    if (url === '/api/v1/enrollments') {
      if (method === 'POST') { const row = { id: 12, studentId: 41, ...body }; registrations.push(row); return json(row, 201); }
      return json(registrations);
    }
    if (url === '/api/v1/students/7/enrollments') return json({ id: 13, studentId: 7, ...body }, 201);
    throw new Error('Unexpected test request: ' + url);
  });
  vi.stubGlobal('fetch', requests); return { requests, state };
}
function fill(label: string, value: string) { fireEvent.change(screen.getByLabelText(label, { exact: true }), { target: { value } }); }
async function signIn(role: Role = 'ADMIN', departmentReady?: Promise<void>) {
  const wire = server(role, departmentReady); render(<MvpApp />);
  fill('E-posta veya Kullanıcı Adı', 'synthetic-user'); fill('Şifre', 'synthetic-password');
  fireEvent.click(screen.getByRole('button', { name: 'Giriş Yap' })); await screen.findByRole('heading', { name: 'Ana sayfa' }); return wire;
}
beforeEach(() => { window.location.hash = ''; localStorage.clear(); sessionStorage.clear(); });
afterEach(() => { cleanup(); vi.useRealTimers(); vi.unstubAllGlobals(); vi.restoreAllMocks(); window.location.hash = ''; });

describe('minimum integrated product UI, controlled HTTP fixtures', () => {
  it('reuses login/session UI with actual auth wire transport and server-side logout', async () => {
    const { requests } = await signIn('STUDENT'); expect(screen.getByText('Hesap #17')).toBeInTheDocument();
    expect(JSON.parse(String(requests.mock.calls[0][1]?.body))).toEqual({ username: 'synthetic-user', password: 'synthetic-password' });
    expect(localStorage.length).toBe(0); expect(sessionStorage.length).toBe(0); expect(document.body.textContent).not.toContain('synthetic-test-token');
    expect(screen.queryByRole('button', { name: 'Öğrenciler' })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('link', { name: 'İçeriğe geç' }));
    expect(document.getElementById('mvp-content')).toHaveFocus(); expect(window.location.hash).toBe('#/');
    fireEvent.click(screen.getByRole('button', { name: 'Çıkış Yap' })); await screen.findByRole('button', { name: 'Giriş Yap' });
    const logout = requests.mock.calls.find(call => call[0] === '/api/v1/auth/logout');
    expect(logout?.[1]).toMatchObject({ method: 'POST', body: undefined, headers: expect.objectContaining({ Authorization: 'Bearer synthetic-test-token' }) });
    expect(screen.queryByText('Hesap #17')).not.toBeInTheDocument();
  });
  it('does not claim server revocation when logout cannot be acknowledged', async () => {
    const { state } = await signIn(); state.logoutStatus = 500;
    fireEvent.click(screen.getByRole('button', { name: 'Çıkış Yap' })); await screen.findByRole('button', { name: 'Giriş Yap' });
    expect(screen.getByText(/sunucudaki iptal doğrulanamadı/)).toBeInTheDocument();
  });
  it('denies Instructor and unknown/deferred deep routes without issuing protected requests', async () => {
    const { requests } = await signIn('INSTRUCTOR');
    expect(screen.queryByRole('button', { name: 'Kayıt işlemleri' })).not.toBeInTheDocument();
    for (const path of ['/students', '/grading', '/unknown']) {
      act(() => { window.location.hash = path; window.dispatchEvent(new HashChangeEvent('hashchange')); });
      expect(screen.getByRole('alert')).toHaveTextContent('erişiminiz yok');
    }
    expect(requests).toHaveBeenCalledOnce();
  });
  it('invalidates session and clears protected content on live server 401', async () => {
    const { state } = await signIn(); state.protectedStatus = 401;
    fireEvent.click(screen.getByRole('button', { name: 'Öğrenciler' }));
    await screen.findByRole('heading', { name: 'Oturum Süresi Doldu' }); expect(screen.queryByRole('form', { name: 'Öğrenci oluştur' })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Tekrar Giriş Yap' })); expect(screen.getByRole('button', { name: 'Giriş Yap' })).toBeInTheDocument();
  });
  it('keeps forbidden and network errors distinct from authentication loss and permits retry', async () => {
    const { state } = await signIn(); state.protectedStatus = 403;
    fireEvent.click(screen.getByRole('button', { name: 'Öğrenciler' })); await screen.findByText('Bu işlem için yetkiniz yok.');
    expect(screen.queryByText(/private SQL/)).not.toBeInTheDocument(); expect(screen.getByText('Hesap #17')).toBeInTheDocument();
    state.protectedStatus = 200; fireEvent.click(screen.getByRole('button', { name: 'Tekrar dene' })); await screen.findByRole('list', { name: 'Öğrenci listesi' });
  });
  it('lists, creates, reads and PATCHes Students without resubmitting immutable or omitted fields', async () => {
    const { requests } = await signIn(); fireEvent.click(screen.getByRole('button', { name: 'Öğrenciler' }));
    await screen.findByRole('list', { name: 'Öğrenci listesi' }); fireEvent.click(screen.getByRole('button', { name: 'S-7 öğrencisini düzenle' }));
    const form = await screen.findByRole('form', { name: 'Öğrenci güncelle' }); expect(within(form).getByLabelText('Öğrenci numarası')).toHaveAttribute('readonly');
    fill('Ad', 'Updated'); fireEvent.click(screen.getByRole('button', { name: 'Öğrenciyi kaydet' })); await screen.findByText('Öğrenci kaydedildi.');
    const patch = requests.mock.calls.find(call => call[1]?.method === 'PATCH'); expect(JSON.parse(String(patch?.[1]?.body))).toEqual({ firstName: 'Updated' });
    fill('Öğrenci numarası', 'S-8'); fill('Ad', 'New'); fill('Soyad', 'Student'); fill('E-posta', 'new@example.test');
    fireEvent.click(screen.getByRole('button', { name: 'Öğrenciyi kaydet' })); await screen.findByRole('button', { name: 'S-8 öğrencisini düzenle' });
    expect(requests.mock.calls.some(call => call[0] === '/api/v1/students' && call[1]?.method === 'POST')).toBe(true);
  });
  it('keeps form/list data unchanged after rejected conflicting Student updates', async () => {
    const { requests, state } = await signIn(); fireEvent.click(screen.getByRole('button', { name: 'Öğrenciler' }));
    await screen.findByRole('list', { name: 'Öğrenci listesi' }); fireEvent.click(screen.getByRole('button', { name: 'S-7 öğrencisini düzenle' })); await screen.findByRole('form', { name: 'Öğrenci güncelle' });
    state.writeStatus = 409; fill('Ad', 'MustNotAppearAsSaved'); fireEvent.click(screen.getByRole('button', { name: 'Öğrenciyi kaydet' }));
    await screen.findByRole('alert'); expect(screen.queryByText('Öğrenci kaydedildi.')).not.toBeInTheDocument();
    expect(screen.getByRole('list', { name: 'Öğrenci listesi' })).toHaveTextContent('Ada Lovelace');
    expect(requests.mock.calls.filter(call => call[1]?.method === 'PATCH')).toHaveLength(1);
  });
  it('reuses CourseList and keeps Local/ECTS controls separate during create and partial update', async () => {
    let releaseDepartments!: () => void;
    const departmentReady = new Promise<void>(resolve => { releaseDepartments = resolve; });
    const { requests } = await signIn('ADMIN', departmentReady); fireEvent.click(screen.getByRole('button', { name: 'Dersler' })); await screen.findByRole('heading', { name: 'Algorithms' });
    fireEvent.change(screen.getByLabelText('Düzenlenecek ders'), { target: { value: '3' } }); await screen.findByRole('form', { name: 'Ders güncelle' });
    expect(screen.getByLabelText('Ders kodu')).toHaveAttribute('readonly'); expect(screen.getByLabelText('Yerel kredi')).toHaveValue('3.5'); expect(screen.getByLabelText('AKTS kredisi')).toHaveValue('6');
    fill('Ders adı', 'Updated course'); fireEvent.click(screen.getByRole('button', { name: 'Dersi kaydet' })); await screen.findByText('Ders kaydedildi.');
    const patch = requests.mock.calls.find(call => call[1]?.method === 'PATCH'); expect(JSON.parse(String(patch?.[1]?.body))).toEqual({ courseName: 'Updated course' });
    fill('Ders kodu', 'CS-4'); fill('Ders adı', 'New course'); fill('Yerel kredi', '4.25'); fill('AKTS kredisi', '7.5');
    expect(screen.getByLabelText('Mevcut bölüm kimliği', { exact: true })).toBeDisabled();
    await act(async () => { releaseDepartments(); await departmentReady; });
    await screen.findByRole('option', { name: 'Synthetic test department' });
    await waitFor(() => expect(screen.getByLabelText('Mevcut bölüm kimliği', { exact: true })).not.toBeDisabled());
    fill('Mevcut bölüm kimliği', '9');
    fireEvent.click(screen.getByRole('button', { name: 'Dersi kaydet' })); await screen.findByRole('heading', { name: 'New course' });
    const create = requests.mock.calls.find(call => call[0] === '/api/v1/courses' && call[1]?.method === 'POST');
    expect(JSON.parse(String(create?.[1]?.body))).toMatchObject({ localCredit: 4.25, ectsCredit: 7.5, departmentId: 9 });
  });
  it('creates/reads Offering using real Course and released Term/Instructor lookup choices', async () => {
    const { requests } = await signIn(); fireEvent.click(screen.getByRole('button', { name: 'Ders açılışları' }));
    await waitFor(() => expect(screen.getByLabelText('Aktif ders')).not.toBeDisabled());
    fireEvent.change(screen.getByLabelText('Aktif ders'), { target: { value: '3' } });
    fill('Mevcut dönem kimliği', '8'); fill('Mevcut öğretim görevlisi kimliği', '10'); fill('Kontenjan', '2');
    fill('Kayıt başlangıcı (saat dilimi içeren ISO-8601)', '2026-12-11T00:00:00Z'); fill('Kayıt bitişi (saat dilimi içeren ISO-8601)', '2026-12-12T00:00:00Z');
    fireEvent.click(screen.getByRole('button', { name: 'Ders açılışını kaydet' })); await screen.findByText('Ders açılışı kaydedildi.');
    fill('Ders açılışı kimliği', '5'); fireEvent.click(screen.getByRole('button', { name: 'Getir' })); await screen.findByText('Ders açılışı yüklendi.');
    expect(screen.getByRole('list', { name: 'Ders açılışı listesi' })).toBeInTheDocument();
    expect(requests.mock.calls.map(call => call[0])).not.toContain('/api/v1/terms'); expect(requests.mock.calls.map(call => call[0])).toContain('/api/v1/instructors'); expect(requests.mock.calls.map(call => call[0])).toContain('/api/v1/academic-terms');
  });
  it('Student self-enrollment and own list never send an owner from the client', async () => {
    const { requests } = await signIn('STUDENT'); fireEvent.click(screen.getByRole('button', { name: 'Kayıt işlemleri' }));
    await screen.findByRole('list', { name: 'Kendi kayıtlarım' }); expect(screen.queryByLabelText('Öğrenci', { exact: true })).not.toBeInTheDocument();
    fill('Kayıt yapılacak ders açılışı kimliği', '5'); fireEvent.click(screen.getByRole('button', { name: 'Kayıt oluştur' })); await screen.findByText(/Kayıt oluşturuldu: #12 — Öğrenci #41/);
    const request = requests.mock.calls.find(call => call[0] === '/api/v1/enrollments' && call[1]?.method === 'POST'); expect(JSON.parse(String(request?.[1]?.body))).toEqual({ courseOfferingId: 5 });
    expect(requests.mock.calls.some(call => call[0] === '/api/v1/students')).toBe(false);
  });
  it('Admin enrollment uses a persisted target and never calls the Student-only own-list route', async () => {
    const { requests } = await signIn(); fireEvent.click(screen.getByRole('button', { name: 'Kayıt işlemleri' }));
    await screen.findByLabelText('Öğrenci', { exact: true }); fireEvent.change(screen.getByLabelText('Öğrenci', { exact: true }), { target: { value: '7' } });
    fill('Kayıt yapılacak ders açılışı kimliği', '5'); fireEvent.click(screen.getByRole('button', { name: 'Kayıt oluştur' })); await screen.findByText(/Kayıt oluşturuldu: #13 — Öğrenci #7/);
    expect(requests.mock.calls.some(call => call[0] === '/api/v1/students/7/enrollments')).toBe(true);
    expect(requests.mock.calls.some(call => call[0] === '/api/v1/enrollments')).toBe(false);
  });
  it('shows enrollment conflicts without optimistic successful registration', async () => {
    const { state } = await signIn('STUDENT'); fireEvent.click(screen.getByRole('button', { name: 'Kayıt işlemleri' })); await screen.findByRole('list', { name: 'Kendi kayıtlarım' });
    state.writeStatus = 409; fill('Kayıt yapılacak ders açılışı kimliği', '5'); fireEvent.click(screen.getByRole('button', { name: 'Kayıt oluştur' }));
    await screen.findByRole('alert'); expect(screen.queryByText(/Kayıt oluşturuldu:/)).not.toBeInTheDocument(); expect(screen.getByRole('list', { name: 'Kendi kayıtlarım' }).children).toHaveLength(1);
  });
  it('expires the in-memory session after the approved 900 seconds and hides protected data', async () => {
    vi.useFakeTimers(); server('ADMIN'); render(<MvpApp />); fill('E-posta veya Kullanıcı Adı', 'synthetic'); fill('Şifre', 'synthetic');
    await act(async () => { fireEvent.click(screen.getByRole('button', { name: 'Giriş Yap' })); }); expect(screen.getByRole('heading', { name: 'Ana sayfa' })).toBeInTheDocument();
    await act(async () => { await vi.advanceTimersByTimeAsync(900001); }); expect(screen.getByRole('heading', { name: 'Oturum Süresi Doldu' })).toBeInTheDocument();
    expect(screen.queryByText('Hesap #17')).not.toBeInTheDocument(); expect(localStorage.length).toBe(0); expect(sessionStorage.length).toBe(0);
  });
});

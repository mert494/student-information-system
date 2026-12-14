import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiProblem, SisApi, courseList, errorText, type Course, type Student } from './sis';

// Controlled wire fixtures only: no PostgreSQL or real authentication claim.
const student = { id: 7, studentNumber: 'S-7', firstName: 'Ada', lastName: 'Lovelace', email: 'ada@example.test', status: 'ACTIVE' };
const course = { id: 3, courseCode: 'CS-3', courseName: 'Algorithms', localCredit: 3.5, ectsCredit: 6, departmentId: 9, status: 'ACTIVE' };
const offered = { id: 5, courseId: 3, termId: 8, instructorId: 10, capacity: 2, enrollmentStart: '2026-12-11T00:00:00Z', enrollmentEnd: '2026-12-12T00:00:00Z', status: 'ACTIVE' };
const login = { accessToken: 'synthetic-test-token', tokenType: 'Bearer', expiresIn: 900, account: { id: 17, role: 'STUDENT' } };
const response = (body: unknown, status = 200) => new Response(status === 204 ? null : JSON.stringify(body), { status });
const mockApi = (token = 'synthetic-test-token') => {
  const transport = vi.fn<typeof fetch>(); const unauthorized = vi.fn();
  return { transport, unauthorized, api: new SisApi({ token, fetcher: transport, onUnauthorized: unauthorized }) };
};
afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); });

describe('real wire adapter; HTTP doubles are not persistence evidence', () => {
  it('uses final login JSON and bearer-only transport, preserves the password and maps Account only', async () => {
    const { transport, api } = mockApi(); transport.mockResolvedValue(response(login));
    expect(await api.login('ada', ' synthetic password ')).toEqual({ token: login.accessToken, lifetime: 900, account: { id: 17, role: 'STUDENT' } });
    const [path, init] = transport.mock.calls[0];
    expect(path).toBe('/api/v1/auth/login'); expect(JSON.parse(String(init?.body))).toEqual({ username: 'ada', password: ' synthetic password ' });
    expect(init).toMatchObject({ method: 'POST', credentials: 'omit', cache: 'no-store', redirect: 'error' });
    expect(init?.headers).not.toHaveProperty('Authorization');
  });
  it.each([
    { ...login, account: { id: 17, role: 'STAFF' } }, { ...login, expiresIn: 899 }, { ...login, tokenType: 'Basic' },
    { ...login, accessToken: '' }, { ...login, account: { id: '17', role: 'STUDENT' } }, { ...login, account: { id: 9007199254740992, role: 'ADMIN' } },
  ])('rejects malformed or unapproved login authority', async body => {
    const { transport, api } = mockApi(); transport.mockResolvedValue(response(body));
    await expect(api.login('ada', 'test-only')).rejects.toMatchObject({ status: 500 });
  });
  it('keeps unknown-account/wrong-password failures generic without echoing server text', async () => {
    const { transport, api, unauthorized } = mockApi();
    transport.mockResolvedValue(response({ code: 'UNAUTHENTICATED', message: 'private SQL and password', details: [] }, 401));
    for (const username of ['known', 'unknown']) {
      await expect(api.login(username, 'test-only')).rejects.toSatisfy((error: unknown) => error instanceof ApiProblem && !error.message.includes('private'));
    }
    expect(unauthorized).not.toHaveBeenCalled();
  });
  it('logout has no body and sends the bearer to the existing logout route', async () => {
    const { transport, api } = mockApi(); transport.mockResolvedValue(response(null, 204)); await api.logout();
    expect(transport).toHaveBeenCalledWith('/api/v1/auth/logout', expect.objectContaining({ method: 'POST', body: undefined, headers: expect.objectContaining({ Authorization: 'Bearer synthetic-test-token' }) }));
  });
  it('has no unauthenticated production fallback', async () => {
    const { transport } = mockApi(); await expect(new SisApi({ fetcher: transport }).students()).rejects.toMatchObject({ status: 401 }); expect(transport).not.toHaveBeenCalled();
  });
  it('only protected 401 expires the session; 403 remains distinct', async () => {
    const { transport, api, unauthorized } = mockApi();
    transport.mockResolvedValueOnce(response({}, 403)).mockResolvedValueOnce(response({}, 401));
    await expect(api.students()).rejects.toMatchObject({ status: 403 }); expect(unauthorized).not.toHaveBeenCalled();
    await expect(api.students()).rejects.toMatchObject({ status: 401 }); expect(unauthorized).toHaveBeenCalledOnce();
  });
  it.each([400, 404, 409, 500])('sanitizes status %s while retaining a safe requestId', async status => {
    const { transport, api } = mockApi(); const requestId = '12345678-1234-1234-1234-123456789abc';
    transport.mockResolvedValue(response({ message: 'SQL private password', requestId, details: ['private stack'] }, status));
    try { await api.students(); throw new Error('Expected rejection'); } catch (error) {
      expect(error).toMatchObject({ status, requestId }); expect(errorText(error)).not.toMatch(/SQL|password|stack/);
    }
  });
  it('rejects success at an unexpected HTTP status and malformed response shapes', async () => {
    const { transport, api } = mockApi(); transport.mockResolvedValueOnce(response([], 202)).mockResolvedValueOnce(response({ items: [] }));
    await expect(api.students()).rejects.toMatchObject({ status: 500 }); await expect(api.students()).rejects.toMatchObject({ status: 500 });
    transport.mockResolvedValue(new Response('invalid-json', { status: 200 })); await expect(api.students()).rejects.toMatchObject({ status: 500 });
  });
  it('lists, creates and reads Students through actual field mappings', async () => {
    const { transport, api } = mockApi(); transport.mockResolvedValueOnce(response([student])).mockResolvedValueOnce(response(student, 201)).mockResolvedValueOnce(response(student));
    const rows = await api.students(); expect(rows[0]).toEqual({ id: 7, number: 'S-7', given: 'Ada', family: 'Lovelace', email: 'ada@example.test', state: 'ACTIVE' });
    await api.createStudent(rows[0]); await api.student(7);
    expect(JSON.parse(String(transport.mock.calls[1][1]?.body))).toEqual({ studentNumber: 'S-7', firstName: 'Ada', lastName: 'Lovelace', email: 'ada@example.test', status: 'ACTIVE' });
    expect(transport.mock.calls[2][0]).toBe('/api/v1/students/7');
  });
  it('PATCH sends only changed mutable fields and rejects blank or immutable edits before HTTP', async () => {
    const { transport, api } = mockApi(); const before: Student = { id: 7, number: 'S-7', given: 'Ada', family: 'Lovelace', email: 'ada@example.test', state: 'ACTIVE' };
    transport.mockResolvedValue(response({ ...student, firstName: 'Updated' }));
    await api.updateStudent(before, { ...before, given: 'Updated' });
    expect(transport.mock.calls[0][0]).toBe('/api/v1/students/7'); expect(transport.mock.calls[0][1]?.method).toBe('PATCH');
    expect(JSON.parse(String(transport.mock.calls[0][1]?.body))).toEqual({ firstName: 'Updated' });
    await expect(api.updateStudent(before, { ...before, number: 'other' })).rejects.toMatchObject({ status: 400 });
    await expect(api.updateStudent(before, { ...before, given: '' })).rejects.toMatchObject({ status: 400 }); expect(transport).toHaveBeenCalledOnce();
  });
  it('preserves raw BigDecimal tokens on read/create/update and keeps Local/ECTS separate', async () => {
    const { transport, api } = mockApi();
    const raw = JSON.stringify(course).replace('3.5', '3.123456789012345678901234567890');
    transport.mockResolvedValueOnce(new Response('[' + raw + ']')).mockResolvedValueOnce(new Response(raw, { status: 201 })).mockResolvedValueOnce(new Response(raw));
    const rows = await api.courses(); expect(rows[0].local).toBe('3.123456789012345678901234567890'); expect(rows[0].ects).toBe('6');
    const draft = { ...rows[0], department: '9' }; await api.createCourse(draft);
    expect(String(transport.mock.calls[1][1]?.body)).toContain('"localCredit":3.123456789012345678901234567890');
    expect(String(transport.mock.calls[1][1]?.body)).toContain('"ectsCredit":6');
    await api.updateCourse(rows[0], { ...draft, name: 'New name' });
    expect(JSON.parse(String(transport.mock.calls[2][1]?.body))).toEqual({ courseName: 'New name' });
    expect(courseList(rows)).toEqual({ status: 'success', courses: [{ courseId: '3', courseCode: 'CS-3', title: 'Algorithms' }] });
  });
  it('does not impose a maximum credit or decimal scale and never rounds an extreme exponent', async () => {
    const { transport, api } = mockApi(); const raw = JSON.stringify(course).replace('3.5', '1e1000'); transport.mockResolvedValue(new Response(raw, { status: 201 }));
    const result = await api.createCourse({ code: 'C', name: 'Course', local: '1e1000', ects: '0.000000000000000000000000001', department: '9', state: 'ACTIVE' });
    expect(result.local).toBe('1e1000'); expect(String(transport.mock.calls[0][1]?.body)).toContain('"localCredit":1e1000');
  });
  it.each(['0', '-1', 'NaN', '1,5', '01', '0e99'])('rejects nonpositive or invalid JSON credit %s before HTTP', async local => {
    const { transport, api } = mockApi(); await expect(api.createCourse({ code: 'C', name: 'Course', local, ects: '6', department: '9', state: 'ACTIVE' })).rejects.toMatchObject({ status: 400 }); expect(transport).not.toHaveBeenCalled();
  });
  it('reads Course and rejects Course Code modification without sending any PATCH', async () => {
    const { transport, api } = mockApi(); transport.mockResolvedValue(response(course));
    const before = await api.course(3); expect(transport.mock.calls[0][0]).toBe('/api/v1/courses/3');
    await expect(api.updateCourse(before, { ...before, department: '9', code: 'NEW' })).rejects.toMatchObject({ status: 400 }); expect(transport).toHaveBeenCalledOnce();
  });
  it('uses real Offering create/read fields with explicit offsets and no invented lookup calls', async () => {
    const { transport, api } = mockApi(); transport.mockResolvedValueOnce(response(offered, 201)).mockResolvedValueOnce(response(offered));
    await api.createOffering({ course: '3', term: '8', instructor: '10', seats: '2', opens: '2026-12-11T00:00:00.000000001+03:00', closes: '2026-12-12T00:00:00Z', state: 'ACTIVE' });
    const fields = JSON.parse(String(transport.mock.calls[0][1]?.body)); expect(fields).toEqual({ courseId: 3, termId: 8, instructorId: 10, capacity: 2, enrollmentStart: '2026-12-11T00:00:00.000000001+03:00', enrollmentEnd: '2026-12-12T00:00:00Z', status: 'ACTIVE' });
    expect(await api.offering('5')).toMatchObject({ id: 5, course: 3, term: 8, instructor: 10 }); expect(transport.mock.calls.map(call => call[0])).toEqual(['/api/v1/course-offerings', '/api/v1/course-offerings/5']);
  });
  it('rejects invalid reference, capacity or ambiguous local time before HTTP', async () => {
    const { transport, api } = mockApi(); const draft = { course: '3', term: '8', instructor: '10', seats: '2', opens: '2026-12-11T00:00:00Z', closes: '2026-12-12T00:00:00Z', state: 'ACTIVE' as const };
    for (const changed of [{ term: '0' }, { seats: '1.5' }, { instructor: '9007199254740993' }, { opens: '2026-12-11T00:00:00' }]) await expect(api.createOffering({ ...draft, ...changed })).rejects.toMatchObject({ status: 400 });
    expect(transport).not.toHaveBeenCalled();
  });
  it('Student enrollment has no owner/role field; Admin selects owner only via existing route', async () => {
    const { transport, api } = mockApi(); transport.mockImplementation(async () => response({ id: 11, studentId: 41, courseOfferingId: 5 }, 201));
    expect(await api.enroll('5')).toEqual({ id: 11, owner: 41, offering: 5 }); await api.enrollFor('41', '5');
    expect(transport.mock.calls.map(call => call[0])).toEqual(['/api/v1/enrollments', '/api/v1/students/41/enrollments']);
    for (const call of transport.mock.calls) expect(JSON.parse(String(call[1]?.body))).toEqual({ courseOfferingId: 5 });
  });
  it('lists/reads only through existing owner-scoped operations and validates returned IDs', async () => {
    const { transport, api } = mockApi(); const row = { id: 11, studentId: 41, courseOfferingId: 5 };
    transport.mockResolvedValueOnce(response([row])).mockResolvedValueOnce(response(row)).mockResolvedValueOnce(response([{ ...row, id: '11' }]));
    expect(await api.myEnrollments()).toEqual([{ id: 11, owner: 41, offering: 5 }]); await api.myEnrollment('11');
    expect(transport.mock.calls[1][0]).toBe('/api/v1/enrollments/11'); await expect(api.myEnrollments()).rejects.toMatchObject({ status: 500 });
  });
  it('aborts pending reads and refuses late response data after session invalidation', async () => {
    const controller = new AbortController(); let finish!: (value: Response) => void;
    const transport = vi.fn<typeof fetch>(() => new Promise(resolve => { finish = resolve; }));
    const api = new SisApi({ token: 'synthetic-test-token', signal: controller.signal, fetcher: transport });
    const pending = api.students(); controller.abort(); finish(response([student])); await expect(pending).rejects.toMatchObject({ name: 'AbortError' });
  });
  it('bounds network waits and clears timeout/listeners after completion', async () => {
    vi.useFakeTimers(); const transport = vi.fn<typeof fetch>((_path, init) => new Promise((_resolve, reject) => init?.signal?.addEventListener('abort', () => reject(new DOMException('aborted', 'AbortError')))));
    const pending = new SisApi({ token: 'synthetic-test-token', fetcher: transport }).students();
    const rejected = expect(pending).rejects.toMatchObject({ status: 0 }); await vi.advanceTimersByTimeAsync(15001); await rejected; expect(vi.getTimerCount()).toBe(0);
  });
  it('decodes released minimal lookup and discovery DTOs through one adapter without private fields', async () => {
    const { transport, api } = mockApi();
    transport.mockResolvedValueOnce(response([{ id: 9, name: 'Synthetic department' }]))
      .mockResolvedValueOnce(response([{ id: 8 }])).mockResolvedValueOnce(response([{ id: 10, accountId: 99 }]))
      .mockResolvedValueOnce(response([offered]));
    expect(await api.departments()).toEqual([{ id: 9, name: 'Synthetic department' }]);
    expect(await api.terms()).toEqual([{ id: 8 }]); expect(await api.instructors()).toEqual([{ id: 10 }]);
    expect(await api.offerings()).toHaveLength(1);
    expect(transport.mock.calls.map(call => call[0])).toEqual(['/api/v1/departments', '/api/v1/academic-terms', '/api/v1/instructors', '/api/v1/course-offerings']);
  });

});

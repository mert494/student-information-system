import { afterEach, describe, expect, it, vi } from 'vitest';
import { createGradeClient } from './gradeClient';

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status });
afterEach(() => vi.unstubAllGlobals());

describe('Grade transport boundaries', () => {
  it('uses the default transport, trims bearer whitespace and tolerates an empty successful projection', async () => {
    const transport = vi.fn().mockResolvedValue(new Response(null, { status: 204 }));
    vi.stubGlobal('fetch', transport);
    expect(await createGradeClient({ getToken: () => ' synthetic ' }).listOwnPublishedGrades()).toEqual([]);
    expect(transport).toHaveBeenCalledOnce();
    expect(transport.mock.calls[0][1]).toMatchObject({ method: 'GET', headers: { Authorization: 'Bearer synthetic' } });
  });

  it.each([null, undefined, '   '])('rejects an absent usable bearer before any network operation (%s)', async (token) => {
    const transport = vi.fn();
    await expect(createGradeClient({ getToken: () => token, fetchImpl: transport }).getGrade(5, 11))
      .rejects.toMatchObject({ status: 401, code: 'UNAUTHORIZED', requiresReload: false });
    expect(transport).not.toHaveBeenCalled();
  });

  it.each([Infinity, -1, 101, 70.123])('rejects a numeric value outside the precision/range contract (%s)', async (value) => {
    const transport = vi.fn();
    await expect(createGradeClient({ getToken: () => 'synthetic', fetchImpl: transport }).upsertGrade(5, 11, { value }))
      .rejects.toBeInstanceOf(RangeError);
    expect(transport).not.toHaveBeenCalled();
  });

  it('preserves a non-JSON upstream failure message without retrying', async () => {
    const transport = vi.fn().mockResolvedValue(new Response('Synthetic upstream unavailable', { status: 502 }));
    await expect(createGradeClient({ getToken: () => 'synthetic', fetchImpl: transport }).getGrade(5, 11))
      .rejects.toMatchObject({ status: 502, code: 'HTTP_502', message: 'Synthetic upstream unavailable', details: null });
    expect(transport).toHaveBeenCalledOnce();
  });

  it('uses the HTTP fallback for a scalar JSON error instead of treating it as an error envelope', async () => {
    const transport = vi.fn().mockResolvedValue(json(7, 503));
    await expect(createGradeClient({ getToken: () => 'synthetic', fetchImpl: transport }).getGrade(5, 11))
      .rejects.toMatchObject({ status: 503, code: 'HTTP_503', message: 'Request failed with status 503.' });
    expect(transport).toHaveBeenCalledOnce();
  });

  it.each(['offerings', 'students', 'own'] as const)('falls back to an empty %s projection for a malformed wrapper', async (route) => {
    const transport = vi.fn().mockResolvedValue(json({ items: null }));
    const client = createGradeClient({ getToken: () => 'synthetic', fetchImpl: transport });
    const result = route === 'offerings' ? await client.listAssignedOfferings()
      : route === 'students' ? await client.listOfferingStudents(5) : await client.listOwnPublishedGrades();
    expect(result).toEqual([]);expect(transport).toHaveBeenCalledOnce();
  });

  it('rejects fractional concurrency versions locally for both update and publication', async () => {
    const transport = vi.fn();const client = createGradeClient({ getToken: () => 'synthetic', fetchImpl: transport });
    await expect(client.upsertGrade(5, 11, { value: 85, version: 0.5 }, { isExistingGrade: true }))
      .rejects.toMatchObject({ status: 428, code: 'PRECONDITION_REQUIRED' });
    await expect(client.publishGrade(5, 11, { version: 0.5 })).rejects.toMatchObject({ status: 400, code: 'BAD_REQUEST' });
    expect(transport).not.toHaveBeenCalled();
  });

  it('requires a missing correction reason and preserves server error details without replay', async () => {
    const transport = vi.fn().mockResolvedValue(json({ code: 'CONFLICT', message: 'New version required', details: { version: 4 }, requestId: 'synthetic-request' }, 409));
    const client = createGradeClient({ getToken: () => 'synthetic', fetchImpl: transport });
    await expect(client.upsertGrade(5, 11, { value: 85, version: 3 }, { isExistingGrade: true, isPublishedBefore: true }))
      .rejects.toMatchObject({ status: 400, code: 'REASON_REQUIRED' });expect(transport).not.toHaveBeenCalled();
    await expect(client.getGrade(5, 11)).rejects.toMatchObject({ status: 409, requiresReload: true, details: { version: 4 }, requestId: 'synthetic-request' });
    expect(transport).toHaveBeenCalledOnce();
  });

  it.each([['   ', undefined], ['  Corrected  ', 'Corrected']])('normalizes an optional update reason without losing its supplied version (%s)', async (reason, expected) => {
    const transport = vi.fn().mockResolvedValue(json({ id: 99, registrationId: 11, studentId: 101,
      studentNumber: 'SYN-1', firstName: 'Test', lastName: 'Student', draftValue: 85,
      publishedValue: expected ? 80 : null, status: expected ? 'CORRECTION_PENDING' : 'DRAFT', version: 2,
      createdAt: '2026-01-01T00:00:00Z', updatedAt: '2026-01-01T00:00:00Z', publishedAt: expected ? '2026-01-01T00:00:00Z' : null }));
    const client = createGradeClient({ getToken: () => 'synthetic', fetchImpl: transport });
    await client.upsertGrade(5, 11, { value: 85, version: 1, reason });
    expect(JSON.parse(transport.mock.calls[0][1].body)).toEqual({ value: 85, version: 1, ...(expected ? { reason: expected } : {}) });
    expect(transport).toHaveBeenCalledOnce();
  });
});

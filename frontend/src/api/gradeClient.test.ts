import { describe, expect, it, vi } from 'vitest';
import { GradeApiError, createGradeClient } from './gradeClient';

describe('createGradeClient', () => {
  it('sends Bearer auth, no-store, and unwraps items for assigned offerings', async () => {
    const fetchImpl = vi.fn().mockResolvedValue(
      new Response(
        JSON.stringify({
          items: [{ offeringId: 5, courseId: 3, courseCode: 'CS-3', courseName: 'Algorithms', termId: 8 }],
        }),
        { status: 200 },
      ),
    );
    const client = createGradeClient({ getToken: () => 'tok-123', fetchImpl });
    const items = await client.listAssignedOfferings();

    expect(items).toHaveLength(1);
    expect(items[0].offeringId).toBe(5);
    expect(fetchImpl).toHaveBeenCalledWith(
      '/api/v1/instructor/course-offerings',
      expect.objectContaining({
        method: 'GET',
        cache: 'no-store',
        headers: expect.objectContaining({ Authorization: 'Bearer tok-123' }),
      }),
    );
  });

  it('rejects existing grade update without version (428)', async () => {
    const fetchImpl = vi.fn();
    const client = createGradeClient({ getToken: () => 'tok-123', fetchImpl });

    await expect(
      client.upsertGrade(5, 11, { value: 85 }, { isExistingGrade: true }),
    ).rejects.toMatchObject({ status: 428, requiresReload: true });
    expect(fetchImpl).not.toHaveBeenCalled();
  });

  it('requires nonblank reason after publication', async () => {
    const fetchImpl = vi.fn();
    const client = createGradeClient({ getToken: () => 'tok-123', fetchImpl });

    await expect(
      client.upsertGrade(
        5,
        11,
        { value: 90, version: 1, reason: '   ' },
        { isExistingGrade: true, isPublishedBefore: true },
      ),
    ).rejects.toMatchObject({ status: 400, code: 'REASON_REQUIRED' });
    expect(fetchImpl).not.toHaveBeenCalled();
  });

  it('marks 409 responses as requiresReload', async () => {
    const fetchImpl = vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ code: 'CONFLICT', message: 'Stale version' }), { status: 409 }),
    );
    const client = createGradeClient({ getToken: () => 'tok-123', fetchImpl });

    try {
      await client.publishGrade(5, 11, { version: 0 });
      expect.unreachable('Should have thrown');
    } catch (err) {
      expect(err).toBeInstanceOf(GradeApiError);
      expect((err as GradeApiError).status).toBe(409);
      expect((err as GradeApiError).requiresReload).toBe(true);
    }
  });
});

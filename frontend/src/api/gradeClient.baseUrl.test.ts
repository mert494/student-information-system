import { describe, expect, it, vi } from 'vitest';
import { createGradeClient } from './gradeClient';

describe('Grade URL normalization', () => {
  it.each([
    ['empty base', '', '/api/v1/instructor/course-offerings'],
    ['only slashes', '///', '/api/v1/instructor/course-offerings'],
    ['trailing slashes', 'https://example.test/api///', 'https://example.test/api/api/v1/instructor/course-offerings'],
    ['no trailing slash', 'https://example.test', 'https://example.test/api/v1/instructor/course-offerings'],
    ['internal slashes', 'https://example.test/a//b/', 'https://example.test/a//b/api/v1/instructor/course-offerings'],
    ['large matching suffix', 'https://example.test/' + '/'.repeat(100_000), 'https://example.test/api/v1/instructor/course-offerings'],
    ['large nonmatching suffix', 'https://example.test/' + '/'.repeat(100_000) + 'tail', 'https://example.test/' + '/'.repeat(100_000) + 'tail/api/v1/instructor/course-offerings'],
  ])('%s retains URL semantics', async (_name, baseUrl, expected) => {
    const fetchImpl = vi.fn().mockResolvedValue(new Response('{"items":[]}', { status: 200 }));
    await createGradeClient({ baseUrl, fetchImpl, getToken: () => 'synthetic-token' }).listAssignedOfferings();
    expect(fetchImpl).toHaveBeenCalledOnce();
    expect(fetchImpl).toHaveBeenCalledWith(expected, expect.objectContaining({ method: 'GET', cache: 'no-store' }));
  });
});

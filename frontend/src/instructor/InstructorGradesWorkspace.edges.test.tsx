import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { InstructorGradesWorkspace } from './InstructorGradesWorkspace';
const offering = { offeringId: 5, courseId: 3, courseCode: 'SYN-A', courseName: 'Synthetic A', termId: 8 };
const second = { ...offering, offeringId: 6, courseCode: 'SYN-B' };
const student = { registrationId: 11, studentId: 101, studentNumber: 'SYN-1', firstName: 'Test', lastName: 'Student' };
const other = { ...student, registrationId: 12, studentNumber: 'SYN-2' };
const grade = { id: 99, ...student, draftValue: 70, publishedValue: null, status: 'DRAFT', version: 3,
  createdAt: '2026-01-01T00:00:00Z', updatedAt: '2026-01-01T00:00:00Z', publishedAt: null };
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status });
function deferred() { let resolve!: (r: Response) => void, reject!: (r: unknown) => void;
  const promise = new Promise<Response>((yes, no) => { resolve = yes;reject = no; });return { promise, resolve, reject }; }
const props = (fetchImpl: typeof fetch) => ({ authToken: 'synthetic', fetchImpl });

describe('Instructor workspace async boundaries', () => {
  it('distinguishes pending offerings and roster from their final empty state', async () => {
    const offerings = deferred(), roster = deferred();const transport = vi.fn().mockReturnValueOnce(offerings.promise).mockReturnValueOnce(roster.promise);
    render(<InstructorGradesWorkspace {...props(transport)} />);
    expect(screen.getByRole('status')).toHaveTextContent('Şubeler yükleniyor');expect(screen.queryByText('Atanmış ders şubesi bulunmuyor.')).not.toBeInTheDocument();
    await act(async () => offerings.resolve(json({ items: [offering] })));
    expect(await screen.findByRole('button', { name: /SYN-A/ })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByRole('status')).toHaveTextContent('Öğrenciler yükleniyor');
    await act(async () => roster.resolve(json({ items: [] })));
    expect(await screen.findByText('Bu şubede kayıtlı öğrenci bulunmuyor.')).toBeVisible();expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });

  it.each(['offerings', 'roster'] as const)('shows the network fallback for %s and offers no Grade mutation', async target => {
    const transport = target === 'offerings' ? vi.fn().mockRejectedValue(new TypeError('synthetic offline'))
      : vi.fn().mockResolvedValueOnce(json({ items: [offering] })).mockRejectedValue(new TypeError('synthetic offline'));
    render(<InstructorGradesWorkspace {...props(transport)} />);
    expect(await screen.findByRole('alert')).toHaveTextContent(target === 'offerings' ? 'Şubeler yüklenemedi.' : 'Öğrenci listesi yüklenemedi.');
    expect(screen.queryByRole('spinbutton')).not.toBeInTheDocument();expect(transport).toHaveBeenCalledTimes(target === 'offerings' ? 1 : 2);
  });

  it.each(['resolve', 'reject'] as const)('ignores an obsolete offering request after token refresh (%s)', async outcome => {
    const old = deferred();const transport = vi.fn().mockImplementation((input) => String(input).endsWith('/students')
      ? Promise.resolve(json({ items: [] })) : Promise.resolve(json({ items: [second] })));
    transport.mockReturnValueOnce(old.promise);
    const { rerender } = render(<InstructorGradesWorkspace authToken="old-session" fetchImpl={transport} />);
    rerender(<InstructorGradesWorkspace authToken="new-session" fetchImpl={transport} />);
    await screen.findByRole('button', { name: /SYN-B/ });await screen.findByText('Bu şubede kayıtlı öğrenci bulunmuyor.');
    await act(async () => outcome === 'resolve' ? old.resolve(json({ items: [offering] })) : old.reject(new TypeError('old failure')));
    expect(screen.queryByRole('button', { name: /SYN-A/ })).not.toBeInTheDocument();expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it.each(['resolve', 'reject'] as const)('ignores an obsolete roster after changing the offering (%s)', async outcome => {
    const old = deferred();const transport = vi.fn().mockImplementation((input) => {
      const url = String(input);if (url.includes('/5/students')) return old.promise;
      return Promise.resolve(json({ items: url.endsWith('/students') ? [other] : [offering, second] }));
    });
    render(<InstructorGradesWorkspace {...props(transport)} />);
    fireEvent.click(await screen.findByRole('button', { name: /SYN-B/ }));await screen.findByRole('button', { name: /SYN-2/ });
    await act(async () => outcome === 'resolve' ? old.resolve(json({ items: [student] })) : old.reject(new TypeError('old roster failure')));
    expect(screen.queryByRole('button', { name: /SYN-1/ })).not.toBeInTheDocument();expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it.each([403, 'offline'] as const)('keeps a failed Grade read distinct from a missing draft (%s)', async response => {
    const transport = vi.fn().mockImplementation((input) => {
      const url = String(input);if (url.endsWith('/grade')) return response === 403 ? Promise.resolve(json({ message: 'Denied' }, 403)) : Promise.reject(new TypeError('offline'));
      return Promise.resolve(json({ items: url.endsWith('/students') ? [student] : [offering] }));
    });
    render(<InstructorGradesWorkspace {...props(transport)} />);fireEvent.click(await screen.findByRole('button', { name: /SYN-1/ }));
    expect(await screen.findByRole('alert')).toHaveTextContent(response === 403 ? '403' : 'Not kaydı alınırken');
    expect(screen.queryByRole('spinbutton')).not.toBeInTheDocument();expect(transport).toHaveBeenCalledTimes(3);
  });

  it('discards an old Grade error after a newer student selection succeeds', async () => {
    const old = deferred();const transport = vi.fn().mockImplementation((input) => {
      const url = String(input);if (url.includes('/registrations/11/')) return old.promise;
      if (url.endsWith('/grade')) return Promise.resolve(json({ ...grade, ...other, draftValue: 85 }));
      return Promise.resolve(json({ items: url.endsWith('/students') ? [student, other] : [offering] }));
    });
    render(<InstructorGradesWorkspace {...props(transport)} />);fireEvent.click(await screen.findByRole('button', { name: /SYN-1/ }));
    fireEvent.click(screen.getByRole('button', { name: /SYN-2/ }));await waitFor(() => expect(screen.getByRole('spinbutton')).toHaveValue(85));
    await act(async () => old.reject(new TypeError('obsolete Grade failure')));
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();expect(screen.getByRole('spinbutton')).toHaveValue(85);
  });

  it('preserves the selected offering across refresh and allows closing only the editor', async () => {
    const transport = vi.fn().mockImplementation((input) => Promise.resolve(String(input).endsWith('/grade') ? json(grade)
      : json({ items: String(input).endsWith('/students') ? [student] : [offering, second] })));
    const { rerender } = render(<InstructorGradesWorkspace {...props(transport)} />);
    fireEvent.click(await screen.findByRole('button', { name: /SYN-B/ }));await screen.findByRole('button', { name: /SYN-1/ });
    rerender(<InstructorGradesWorkspace authToken="refreshed" fetchImpl={transport} />);
    await waitFor(() => expect(screen.getByRole('button', { name: /SYN-B/ })).toHaveAttribute('aria-pressed', 'true'));
    fireEvent.click(await screen.findByRole('button', { name: /SYN-1/ }));await screen.findByRole('spinbutton');
    const requests = transport.mock.calls.length;fireEvent.click(screen.getByRole('button', { name: 'Not panelini kapat' }));
    expect(screen.queryByRole('spinbutton')).not.toBeInTheDocument();expect(screen.getByRole('button', { name: /SYN-1/ })).toBeVisible();expect(transport).toHaveBeenCalledTimes(requests);
  });
});

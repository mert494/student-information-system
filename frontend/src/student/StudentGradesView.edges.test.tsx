import { act, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { StudentGradesView } from './StudentGradesView';
const published = { courseOfferingId: 5, courseCode: 'SYN', courseName: 'Synthetic', termId: 8, value: 80, publishedAt: '2026-01-01T00:00:00Z' };
const json = (body: unknown) => new Response(JSON.stringify(body), { status: 200 });

describe('Student Grade loading and cancelled failure', () => {
  it('shows loading before deciding that a successful projection is empty', async () => {
    let resolve!: (response: Response) => void;const transport = vi.fn().mockReturnValue(new Promise<Response>(done => { resolve = done; }));
    render(<StudentGradesView authToken="synthetic" fetchImpl={transport} />);
    expect(screen.getByRole('status')).toHaveTextContent('Notlar yükleniyor');expect(screen.queryByText('Henüz yayımlanmış bir notunuz bulunmuyor.')).not.toBeInTheDocument();
    await act(async () => resolve(json({ items: [] })));
    expect(await screen.findByText('Henüz yayımlanmış bir notunuz bulunmuyor.')).toBeVisible();expect(screen.queryByRole('status')).not.toBeInTheDocument();expect(transport).toHaveBeenCalledOnce();
  });
  it('does not replace a new session publication with an obsolete rejected request', async () => {
    let reject!: (error: unknown) => void;const old = new Promise<Response>((_, fail) => { reject = fail; });
    const transport = vi.fn().mockReturnValueOnce(old).mockResolvedValueOnce(json({ items: [published] }));
    const { rerender } = render(<StudentGradesView authToken="old" fetchImpl={transport} />);
    rerender(<StudentGradesView authToken="new" fetchImpl={transport} />);await screen.findByRole('table');
    await act(async () => reject(new TypeError('obsolete request')));
    expect(screen.getByRole('table')).toHaveTextContent('80');expect(screen.queryByRole('alert')).not.toBeInTheDocument();expect(transport).toHaveBeenCalledTimes(2);
  });
});

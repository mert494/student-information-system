import { act, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { StudentGradesView } from './StudentGradesView';
const published = { courseOfferingId: 5, courseCode: 'SYN', courseName: 'Synthetic', termId: 8, value: 80, publishedAt: '2026-01-01T00:00:00Z' };
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status });
describe('Own published Grade behavior', () => {
  it('requires a session without requesting data', async () => {
    const fetchImpl = vi.fn();render(<StudentGradesView fetchImpl={fetchImpl} />);
    expect(await screen.findByRole('alert')).toHaveTextContent('oturum açmanız');expect(fetchImpl).not.toHaveBeenCalled();
  });
  it('renders only the backend published projection with its timestamp', async () => {
    const fetchImpl = vi.fn().mockResolvedValue(json({ items: [published] }));
    render(<StudentGradesView authToken="synthetic" fetchImpl={fetchImpl} />);
    expect(await screen.findByRole('table')).toHaveTextContent('Synthetic');
    expect(screen.getByRole('table')).toHaveTextContent('80');expect(screen.getByRole('table')).toHaveTextContent(published.publishedAt);
    expect(fetchImpl).toHaveBeenCalledWith('/api/v1/me/grades', expect.objectContaining({ headers: expect.objectContaining({ Authorization: 'Bearer synthetic' }), cache: 'no-store' }));
  });
  it('renders the empty-publication state', async () => {
    render(<StudentGradesView authToken="synthetic" fetchImpl={vi.fn().mockResolvedValue(json({ items: [] }))} />);
    expect(await screen.findByText('Henüz yayımlanmış bir notunuz bulunmuyor.')).toBeVisible();expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });
  it.each([401, 403, 500])('shows server status %s without rendering stale data', async (status) => {
    render(<StudentGradesView authToken="synthetic" fetchImpl={vi.fn().mockResolvedValue(json({ message: 'Denied' }, status))} />);
    expect(await screen.findByRole('alert')).toHaveTextContent(String(status));expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });
  it('handles an unavailable backend', async () => {
    render(<StudentGradesView authToken="synthetic" fetchImpl={vi.fn().mockRejectedValue(new TypeError('offline'))} />);
    expect(await screen.findByRole('alert')).toHaveTextContent('beklenmeyen');
  });
  it('ignores a previous session response after the token changes', async () => {
    let resolve!: (value: Response) => void;const first = new Promise<Response>((done) => { resolve = done; });
    const fetchImpl = vi.fn().mockReturnValueOnce(first).mockResolvedValueOnce(json({ items: [] }));
    const { rerender } = render(<StudentGradesView authToken="first-synthetic" fetchImpl={fetchImpl} />);
    rerender(<StudentGradesView authToken="second-synthetic" fetchImpl={fetchImpl} />);
    await screen.findByText('Henüz yayımlanmış bir notunuz bulunmuyor.');
    await act(async () => { resolve(json({ items: [published] })); });
    expect(screen.queryByRole('table')).not.toBeInTheDocument();expect(fetchImpl).toHaveBeenCalledTimes(2);
  });
});

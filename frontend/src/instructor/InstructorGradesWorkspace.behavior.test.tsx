import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { InstructorGradesWorkspace } from './InstructorGradesWorkspace';
const offering = { offeringId: 5, courseId: 3, courseCode: 'SYN-A', courseName: 'Synthetic A', termId: 8 };
const student = { registrationId: 11, studentId: 101, studentNumber: 'SYN-1', firstName: 'Test', lastName: 'Student' };
const baseGrade = { id: 99, ...student, draftValue: 70, publishedValue: null, status: 'DRAFT', version: 0,
  createdAt: '2026-01-01T00:00:00Z', updatedAt: '2026-01-01T00:00:00Z', publishedAt: null };
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status });
const isGrade = (url: string) => /\/registrations\/\d+\/grade$/.test(url);
describe('Instructor Grade selection and recovery', () => {
  it('requires a session and requests nothing', async () => {
    const fetchImpl = vi.fn();render(<InstructorGradesWorkspace fetchImpl={fetchImpl} />);
    expect(await screen.findByRole('alert')).toHaveTextContent('oturum açmanız');expect(fetchImpl).not.toHaveBeenCalled();
  });
  it('shows an empty assigned offering list', async () => {
    render(<InstructorGradesWorkspace authToken="synthetic" fetchImpl={vi.fn().mockResolvedValue(json({ items: [] }))} />);
    expect(await screen.findByText('Atanmış ders şubesi bulunmuyor.')).toBeVisible();expect(screen.queryByRole('spinbutton')).not.toBeInTheDocument();
  });
  it('shows a forbidden offering response without exposing a Grade editor', async () => {
    render(<InstructorGradesWorkspace authToken="synthetic" fetchImpl={vi.fn().mockResolvedValue(json({ message: 'Denied' }, 403))} />);
    expect(await screen.findByRole('alert')).toHaveTextContent('403');expect(screen.queryByRole('spinbutton')).not.toBeInTheDocument();
  });
  it('shows roster denial and does not request or mutate a Grade', async () => {
    const fetchImpl = vi.fn().mockResolvedValueOnce(json({ items: [offering] })).mockResolvedValueOnce(json({ message: 'Denied' }, 403));
    render(<InstructorGradesWorkspace authToken="synthetic" fetchImpl={fetchImpl} />);
    expect(await screen.findByRole('alert')).toHaveTextContent('403');expect(fetchImpl).toHaveBeenCalledTimes(2);expect(screen.queryByRole('spinbutton')).not.toBeInTheDocument();
  });
  it('offers draft creation only after a real not-found Grade response', async () => {
    const fetchImpl = vi.fn().mockImplementation(async (input, init) => {
      const url = String(input);
      if (init?.method === 'PUT') return json({ ...baseGrade, draftValue: 85 }, 201);
      if (isGrade(url)) return json({ code: 'NOT_FOUND' }, 404);
      return json({ items: url.endsWith('/students') ? [student] : [offering] });
    });
    render(<InstructorGradesWorkspace authToken="synthetic" fetchImpl={fetchImpl} />);
    fireEvent.click(await screen.findByRole('button', { name: /SYN-1/ }));
    fireEvent.change(await screen.findByRole('spinbutton'), { target: { value: '85' } });
    fireEvent.click(screen.getByRole('button', { name: 'Taslak Kaydet' }));
    expect(await screen.findByRole('status')).toHaveTextContent('not kaydedildi');
    const mutation = fetchImpl.mock.calls.find(([, init]) => init?.method === 'PUT')!;
    expect(JSON.parse(mutation[1].body)).toEqual({ value: 85 });
  });
  it.each([409, 428])('locks after %s and requires an explicit GET reload before a manual retry', async (status) => {
    let reads = 0, writes = 0;
    const fetchImpl = vi.fn().mockImplementation(async (input, init) => {
      const url = String(input);
      if (init?.method === 'PUT') return writes++ === 0 ? json({ code: 'CONFLICT', message: 'Reload required' }, status) : json({ ...baseGrade, draftValue: 85, version: 2 });
      if (isGrade(url)) return json(reads++ === 0 ? baseGrade : { ...baseGrade, draftValue: 80, version: 1 });
      return json({ items: url.endsWith('/students') ? [student] : [offering] });
    });
    render(<InstructorGradesWorkspace authToken="synthetic" fetchImpl={fetchImpl} />);
    fireEvent.click(await screen.findByRole('button', { name: /SYN-1/ }));
    fireEvent.change(await screen.findByRole('spinbutton'), { target: { value: '90' } });
    fireEvent.click(screen.getByRole('button', { name: 'Notu Güncelle' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(String(status));
    expect(screen.getByRole('spinbutton')).toBeDisabled();expect(screen.getByRole('button', { name: 'Notu Yayımla' })).toBeDisabled();expect(writes).toBe(1);
    fireEvent.click(screen.getByRole('button', { name: 'Not kaydını yeniden yükle' }));
    await waitFor(() => expect(screen.getByRole('spinbutton')).toHaveValue(80));
    expect(reads).toBe(2);expect(writes).toBe(1);expect(screen.getByRole('spinbutton')).toBeEnabled();
    fireEvent.change(screen.getByRole('spinbutton'), { target: { value: '85' } });fireEvent.click(screen.getByRole('button', { name: 'Notu Güncelle' }));
    await waitFor(() => expect(writes).toBe(2));
    const mutations = fetchImpl.mock.calls.filter(([, init]) => init?.method === 'PUT');
    expect(JSON.parse(mutations[1][1].body)).toEqual({ value: 85, version: 1 });
    await waitFor(() => expect(screen.getByRole('spinbutton')).toBeEnabled());
  });
  it('discards an old Grade response after the offering and student selection changes', async () => {
    let resolve!: (value: Response) => void;const old = new Promise<Response>((done) => { resolve = done; });
    const secondOffering = { ...offering, offeringId: 6, courseCode: 'SYN-B' };
    const secondStudent = { ...student, registrationId: 12, studentNumber: 'SYN-2' };
    const fetchImpl = vi.fn().mockImplementation(async (input) => {
      const url = String(input);
      if (url.includes('/registrations/11/grade')) return old;
      if (isGrade(url)) return json({ ...baseGrade, ...secondStudent, draftValue: 85 });
      if (url.endsWith('/students')) return json({ items: url.includes('/6/') ? [secondStudent] : [student] });
      return json({ items: [offering, secondOffering] });
    });
    render(<InstructorGradesWorkspace authToken="synthetic" fetchImpl={fetchImpl} />);
    fireEvent.click(await screen.findByRole('button', { name: /SYN-1/ }));
    fireEvent.click(screen.getByRole('button', { name: /SYN-B/ }));
    fireEvent.click(await screen.findByRole('button', { name: /SYN-2/ }));
    await waitFor(() => expect(screen.getByRole('spinbutton')).toHaveValue(85));
    await act(async () => { resolve(json({ ...baseGrade, draftValue: 10 })); });
    expect(screen.getByRole('spinbutton')).toHaveValue(85);expect(screen.getByRole('button', { name: /SYN-B/ })).toHaveAttribute('aria-pressed', 'true');
  });
});

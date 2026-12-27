import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { GradeEntryPanel } from './GradeEntryPanel';
const offering = { offeringId: 5, courseId: 3, courseCode: 'SYN', courseName: 'Synthetic', termId: 8 };
const student = { registrationId: 11, studentId: 101, studentNumber: 'SYN-1', firstName: 'Test', lastName: 'Student' };
const draft = { id: 99, ...student, draftValue: 70, publishedValue: null, status: 'DRAFT' as const, version: 3,
  createdAt: '2026-01-01T00:00:00Z', updatedAt: '2026-01-01T00:00:00Z', publishedAt: null };

describe('Grade panel pending operations', () => {
  it('awaits the existing offline draft callback, locks edits while pending and closes without HTTP', async () => {
    let complete!: () => void;const pending = new Promise<void>(resolve => { complete = resolve; });
    const submit = vi.fn().mockReturnValue(pending);const close = vi.fn();const transport = vi.fn();
    render(<GradeEntryPanel offering={offering} student={student} onSubmitDraft={submit} onClose={close} fetchImpl={transport} />);
    fireEvent.change(screen.getByRole('spinbutton'), { target: { value: '85.25' } });
    fireEvent.click(screen.getByRole('button', { name: 'Taslak Kaydet' }));
    expect(submit).toHaveBeenCalledExactlyOnceWith({ value: 85.25 });expect(screen.getByRole('spinbutton')).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Kaydediliyor...' })).toBeDisabled();
    await act(async () => complete());
    expect(await screen.findByRole('status')).toHaveTextContent('85.25');expect(screen.getByRole('spinbutton')).toBeEnabled();
    fireEvent.click(screen.getByRole('button', { name: 'Not panelini kapat' }));expect(close).toHaveBeenCalledOnce();expect(transport).not.toHaveBeenCalled();
  });
  it('denies a valid draft without either a usable session or offline callback', async () => {
    const transport = vi.fn();render(<GradeEntryPanel offering={offering} student={student} authToken="   " fetchImpl={transport} />);
    fireEvent.change(screen.getByRole('spinbutton'), { target: { value: '85' } });fireEvent.click(screen.getByRole('button', { name: 'Taslak Kaydet' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('oturum belirteci');expect(transport).not.toHaveBeenCalled();
    expect(screen.queryByRole('button', { name: 'Notu Yayımla' })).not.toBeInTheDocument();
  });
  it('exits the publication busy state after network failure without updating or replaying', async () => {
    let reject!: (reason: unknown) => void;const pending = new Promise<Response>((_, fail) => { reject = fail; });
    const transport = vi.fn().mockReturnValue(pending);const updated = vi.fn();
    render(<GradeEntryPanel offering={offering} student={student} existingGrade={draft} authToken="synthetic" fetchImpl={transport} onGradeUpdated={updated} />);
    fireEvent.click(screen.getByRole('button', { name: 'Notu Yayımla' }));
    expect(screen.getByRole('button', { name: 'Yayımlanıyor...' })).toBeDisabled();expect(screen.getByRole('spinbutton')).toBeDisabled();
    await act(async () => reject(new TypeError('synthetic offline')));
    expect(await screen.findByRole('alert')).toHaveTextContent('Not yayımlanırken');
    await waitFor(() => expect(screen.getByRole('button', { name: 'Notu Yayımla' })).toBeEnabled());
    expect(transport).toHaveBeenCalledOnce();expect(updated).not.toHaveBeenCalled();expect(screen.getByRole('spinbutton')).toHaveValue(70);
  });
  it.each([409, 428])('locks publication and editing after POST %s without an automatic retry', async status => {
    const transport = vi.fn().mockResolvedValue(new Response(JSON.stringify({ message: 'Reload required' }), { status }));
    const updated = vi.fn();render(<GradeEntryPanel offering={offering} student={student} existingGrade={draft} authToken="synthetic" fetchImpl={transport} onGradeUpdated={updated} />);
    fireEvent.click(screen.getByRole('button', { name: 'Notu Yayımla' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(String(status));expect(screen.getByRole('spinbutton')).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Notu Yayımla' })).toBeDisabled();expect(transport).toHaveBeenCalledOnce();expect(updated).not.toHaveBeenCalled();
    expect(transport.mock.calls[0][1]).toMatchObject({ method: 'POST', body: JSON.stringify({ version: 3 }) });
  });
});

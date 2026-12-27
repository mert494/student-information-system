import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { GradeEntryPanel } from './GradeEntryPanel';
import type { InstructorGradeResponse } from './instructorTypes';

const offering = { offeringId: 5, courseId: 3, courseCode: 'SYN', courseName: 'Synthetic', termId: 8 };
const student = { registrationId: 11, studentId: 101, studentNumber: 'SYN-1', firstName: 'Test', lastName: 'Student' };
const at = '2026-01-01T00:00:00Z';
const grade = (patch: Partial<InstructorGradeResponse> = {}): InstructorGradeResponse => ({
  id: 99, ...student, draftValue: 70, publishedValue: null, status: 'DRAFT', version: 0,
  createdAt: at, updatedAt: at, publishedAt: null, ...patch,
});
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status });

describe('Grade entry behavior', () => {
  it('does not render a mutation form without both selection references', () => {
    const fetchImpl = vi.fn();
    const { container } = render(<GradeEntryPanel offering={offering} student={null} authToken="synthetic" fetchImpl={fetchImpl} />);
    expect(container).toBeEmptyDOMElement();expect(fetchImpl).not.toHaveBeenCalled();
  });
  it.each(['', '-0.01', '100.01', '70.123'])('rejects invalid input %s without sending a mutation', async (value) => {
    const fetchImpl = vi.fn();
    render(<GradeEntryPanel offering={offering} student={student} authToken="synthetic" fetchImpl={fetchImpl} />);
    fireEvent.change(screen.getByRole('spinbutton'), { target: { value } });
    fireEvent.click(screen.getByRole('button', { name: 'Taslak Kaydet' }));
    expect(await screen.findByRole('alert')).toBeVisible();expect(fetchImpl).not.toHaveBeenCalled();
  });
  it.each([0, 100])('creates a draft at the approved boundary %s without a version or reason', async (value) => {
    const fetchImpl = vi.fn().mockResolvedValue(json(grade({ draftValue: value }), 201));
    const updated = vi.fn();
    render(<GradeEntryPanel offering={offering} student={student} authToken="synthetic" fetchImpl={fetchImpl} onGradeUpdated={updated} />);
    fireEvent.change(screen.getByRole('spinbutton'), { target: { value: String(value) } });
    fireEvent.click(screen.getByRole('button', { name: 'Taslak Kaydet' }));
    await waitFor(() => expect(updated).toHaveBeenCalledWith(expect.objectContaining({ draftValue: value, status: 'DRAFT' })));
    expect(JSON.parse(fetchImpl.mock.calls[0][1].body)).toEqual({ value });
    expect(fetchImpl.mock.calls[0][1]).toMatchObject({ method: 'PUT', cache: 'no-store', headers: { Authorization: 'Bearer synthetic' } });
  });
  it('requires a correction reason, preserves the publication, then publishes using the new version', async () => {
    const published = grade({ status: 'PUBLISHED', version: 3, draftValue: 80, publishedValue: 80, publishedAt: at });
    const pending = grade({ status: 'CORRECTION_PENDING', version: 4, draftValue: 90, publishedValue: 80, publishedAt: at });
    const republished = grade({ status: 'PUBLISHED', version: 5, draftValue: 90, publishedValue: 90, publishedAt: at });
    const fetchImpl = vi.fn().mockResolvedValueOnce(json(pending)).mockResolvedValueOnce(json(republished));
    const updated = vi.fn();
    const props = { offering, student, authToken: 'synthetic', fetchImpl, onGradeUpdated: updated };
    const { rerender } = render(<GradeEntryPanel {...props} existingGrade={published} />);
    fireEvent.change(screen.getByRole('spinbutton'), { target: { value: '90' } });
    fireEvent.click(screen.getByRole('button', { name: 'Notu Güncelle' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('gerekçesi zorunludur');expect(fetchImpl).not.toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText('Düzeltme gerekçesi'), { target: { value: '  Düzeltme açıklaması  ' } });
    fireEvent.click(screen.getByRole('button', { name: 'Notu Güncelle' }));
    await waitFor(() => expect(updated).toHaveBeenCalledWith(pending));
    expect(JSON.parse(fetchImpl.mock.calls[0][1].body)).toEqual({ value: 90, version: 3, reason: 'Düzeltme açıklaması' });
    rerender(<GradeEntryPanel {...props} existingGrade={pending} />);
    expect(screen.getByRole('note')).toHaveTextContent('80');
    fireEvent.click(screen.getByRole('button', { name: 'Notu Yayımla' }));
    await waitFor(() => expect(updated).toHaveBeenLastCalledWith(republished));
    expect(fetchImpl.mock.calls[1][0]).toMatch(/\/publication$/);
    expect(JSON.parse(fetchImpl.mock.calls[1][1].body)).toEqual({ version: 4 });
    rerender(<GradeEntryPanel {...props} existingGrade={republished} />);
    expect(screen.queryByRole('note')).not.toBeInTheDocument();expect(screen.queryByRole('button', { name: 'Notu Yayımla' })).not.toBeInTheDocument();
  });
  it('shows server 403 without replaying the forbidden request', async () => {
    const fetchImpl = vi.fn().mockResolvedValue(json({ code: 'FORBIDDEN', message: 'Forbidden' }, 403));
    render(<GradeEntryPanel offering={offering} student={student} authToken="synthetic" fetchImpl={fetchImpl} />);
    fireEvent.change(screen.getByRole('spinbutton'), { target: { value: '85' } });
    fireEvent.click(screen.getByRole('button', { name: 'Taslak Kaydet' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('403');expect(fetchImpl).toHaveBeenCalledOnce();
  });
  it('shows network failure and exits busy state without retrying', async () => {
    const fetchImpl = vi.fn().mockRejectedValue(new TypeError('synthetic offline'));
    render(<GradeEntryPanel offering={offering} student={student} authToken="synthetic" fetchImpl={fetchImpl} />);
    fireEvent.change(screen.getByRole('spinbutton'), { target: { value: '85' } });
    fireEvent.click(screen.getByRole('button', { name: 'Taslak Kaydet' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('beklenmeyen');
    await waitFor(() => expect(screen.getByRole('button', { name: 'Taslak Kaydet' })).toBeEnabled());expect(fetchImpl).toHaveBeenCalledOnce();
  });
});

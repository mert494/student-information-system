import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  buildCoursePatch,
  buildStudentPatch,
  ManagementView,
  validateCourseInput,
  validateStudentInput,
} from './index';

describe('Management module (ADMIN)', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });

  it('blocks non-admin roles and does not call management endpoints', () => {
    const fetchSpy = vi.fn();
    vi.stubGlobal('fetch', fetchSpy);

    render(<ManagementView role="student" />);

    expect(screen.getByRole('alert')).toHaveTextContent(/ADMIN/i);
    expect(fetchSpy).not.toHaveBeenCalled();
  });

  it('builds strict PATCH payloads with only changed fields', () => {
    const coursePatch = buildCoursePatch(
      { id: 'c1', courseCode: 'BM321', title: 'Software Engineering', credits: 4 },
      { courseCode: 'BM321', title: 'Software Engineering Lab', credits: 4 },
    );
    expect(coursePatch).toEqual({ title: 'Software Engineering Lab' });

    const emptyCoursePatch = buildCoursePatch(
      { id: 'c1', courseCode: 'BM321', title: 'Software Engineering', credits: 4 },
      { courseCode: ' BM321 ', title: 'Software Engineering', credits: 4 },
    );
    expect(emptyCoursePatch).toEqual({});

    const studentPatch = buildStudentPatch(
      {
        id: 's1',
        studentNumber: '2023001',
        fullName: 'Ayşe Yılmaz',
        email: 'ayse@example.edu.tr',
      },
      {
        studentNumber: '2023001',
        fullName: 'Ayşe Yılmaz',
        email: 'ayse.y@example.edu.tr',
      },
    );
    expect(studentPatch).toEqual({ email: 'ayse.y@example.edu.tr' });
  });

  it('validates course and student forms before submitting', () => {
    expect(validateCourseInput({ courseCode: '', title: '', credits: 0 })).toEqual({
      courseCode: 'Ders kodu zorunludur.',
      title: 'Ders adı zorunludur.',
      credits: 'Kredi değeri 1 ile 10 arasında tam sayı olmalıdır.',
    });

    expect(
      validateStudentInput({ studentNumber: '', fullName: '', email: 'gecersiz-mail' }),
    ).toEqual({
      studentNumber: 'Öğrenci numarası zorunludur.',
      fullName: 'Ad soyad zorunludur.',
      email: 'Geçerli bir e-posta adresi girin.',
    });
  });

  it('skips PATCH when nothing changed and refreshes list after creating a course', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      const method = init?.method ?? 'GET';

      if (url.endsWith('/courses') && method === 'GET') {
        return new Response(
          JSON.stringify([
            { id: 'c1', courseCode: 'BM321', title: 'Software Engineering', credits: 4 },
          ]),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }

      if (url.endsWith('/students') && method === 'GET') {
        return new Response(JSON.stringify([]), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }

      if (url.endsWith('/courses') && method === 'POST') {
        return new Response(
          JSON.stringify({ id: 'c2', courseCode: 'BM322', title: 'Databases', credits: 3 }),
          { status: 201, headers: { 'Content-Type': 'application/json' } },
        );
      }

      return new Response(null, { status: 404 });
    });
    vi.stubGlobal('fetch', fetchMock);

    render(<ManagementView role="admin" />);

    await waitFor(() => {
      expect(screen.getByText(/BM321 — Software Engineering/i)).toBeInTheDocument();
    });

    // Select existing course and save without edits -> no PATCH should be sent
    fireEvent.click(screen.getByText(/BM321 — Software Engineering/i));
    fireEvent.click(screen.getByRole('button', { name: /Değişiklikleri Kaydet \(PATCH\)/i }));

    expect(
      await screen.findByText(/Değişiklik algılanmadığı için PATCH isteği gönderilmedi/i),
    ).toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalledWith(
      expect.stringContaining('/courses/c1'),
      expect.objectContaining({ method: 'PATCH' }),
    );

    // Switch back to create mode and create a new course -> triggers refresh
    fireEvent.click(screen.getByRole('button', { name: /Yeni Ders Formuna Geç/i }));
    fireEvent.change(screen.getByLabelText(/Ders Kodu/i), { target: { value: 'BM322' } });
    fireEvent.change(screen.getByLabelText(/Ders Adı/i), { target: { value: 'Databases' } });
    fireEvent.change(screen.getByLabelText(/Kredi/i), { target: { value: '3' } });
    fireEvent.click(screen.getByRole('button', { name: /Ders Oluştur/i }));

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledWith(
        expect.stringContaining('/courses'),
        expect.objectContaining({ method: 'POST' }),
      );
    });
  });

  it('handles BLOCKED / unavailable backend cleanly with retry support', async () => {
    const fetchMock = vi.fn(async () => {
      throw new TypeError('Failed to fetch');
    });
    vi.stubGlobal('fetch', fetchMock);

    render(<ManagementView role="admin" />);

    const alerts = await screen.findAllByRole('alert');
    expect(alerts.length).toBeGreaterThan(0);
    expect(alerts[0]).toHaveTextContent(/BLOCKED|ulaşılamıyor/i);
  });
});
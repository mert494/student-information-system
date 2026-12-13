import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { getOfferingAvailability } from './enrollmentTypes';
import { EnrollmentView } from './index';

describe('Enrollment module (STUDENT)', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });

  it('blocks non-student roles and does not call enrollment endpoints', () => {
    const fetchSpy = vi.fn();
    vi.stubGlobal('fetch', fetchSpy);

    render(<EnrollmentView role="admin" />);

    expect(screen.getByRole('alert')).toHaveTextContent(/STUDENT/i);
    expect(fetchSpy).not.toHaveBeenCalled();
  });

  it('evaluates offering availability for closed window and full capacity', () => {
    expect(
      getOfferingAvailability({
        id: 'o1',
        courseCode: 'BM321',
        title: 'Software Engineering',
        sectionCode: '01',
        termLabel: '2026-2027 Güz',
        enrolledCount: 10,
        capacity: 30,
        registrationWindowOpen: false,
      }),
    ).toEqual({
      eligible: false,
      reasonCode: 'closed-window',
      reason: 'Ders kayıt tarih aralığı şu anda kapalı.',
    });

    expect(
      getOfferingAvailability({
        id: 'o2',
        courseCode: 'BM322',
        title: 'Database Systems',
        sectionCode: '02',
        termLabel: '2026-2027 Güz',
        enrolledCount: 30,
        capacity: 30,
        registrationWindowOpen: true,
      }),
    ).toEqual({
      eligible: false,
      reasonCode: 'full-capacity',
      reason: 'Kontenjan dolu olduğu için bu şubeye kayıt yapılamıyor.',
    });
  });

  it('lists eligible offerings, submits enrollment, and renders enrollment result', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      const method = init?.method ?? 'GET';

      if (url.endsWith('/enrollments/offerings') && method === 'GET') {
        return new Response(
          JSON.stringify([
            {
              id: 'off-1',
              courseCode: 'BM321',
              title: 'Software Engineering',
              sectionCode: '01',
              termLabel: '2026-2027 Güz',
              enrolledCount: 15,
              capacity: 40,
              registrationWindowOpen: true,
            },
          ]),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }

      if (url.endsWith('/enrollments') && method === 'POST') {
        return new Response(
          JSON.stringify({
            enrollmentId: 'enr-101',
            offeringId: 'off-1',
            status: 'enrolled',
            message: 'Kayıt onaylandı.',
          }),
          { status: 201, headers: { 'Content-Type': 'application/json' } },
        );
      }

      return new Response(null, { status: 404 });
    });
    vi.stubGlobal('fetch', fetchMock);

    render(<EnrollmentView role="student" studentId="stu-42" />);

    await waitFor(() => {
      expect(screen.getByText(/BM321 — Software Engineering/i)).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Derse Kayıt Ol/i }));

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledWith(
        expect.stringContaining('/enrollments'),
        expect.objectContaining({ method: 'POST' }),
      );
    });

    const resultBox = await screen.findByLabelText(/Kayıt sonucu/i);
    expect(resultBox).toHaveTextContent(/enr-101/i);
    expect(resultBox).toHaveTextContent(/Kayıt onaylandı/i);
  });

  it('displays capacity-full, duplicate-enrollment, and outside-registration-window errors', async () => {
    const errorCases: Array<{
      status: number;
      body: Record<string, string>;
      expectedText: RegExp;
    }> = [
      {
        status: 409,
        body: { code: 'CAPACITY_FULL', message: 'Kontenjan dolu' },
        expectedText: /kontenjanı dolu/i,
      },
      {
        status: 409,
        body: { code: 'DUPLICATE_ENROLLMENT', message: 'Zaten kayıtlı' },
        expectedText: /duplicate kayıt/i,
      },
      {
        status: 400,
        body: { code: 'OUTSIDE_REGISTRATION_WINDOW', message: 'Kayıt dönemi dışı' },
        expectedText: /tarih aralığı dışında/i,
      },
    ];

    for (const testCase of errorCases) {
      const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input);
        const method = init?.method ?? 'GET';

        if (url.endsWith('/enrollments/offerings') && method === 'GET') {
          return new Response(
            JSON.stringify([
              {
                id: 'off-1',
                courseCode: 'BM321',
                title: 'Software Engineering',
                sectionCode: '01',
                termLabel: '2026-2027 Güz',
                enrolledCount: 10,
                capacity: 40,
                registrationWindowOpen: true,
              },
            ]),
            { status: 200, headers: { 'Content-Type': 'application/json' } },
          );
        }

        if (url.endsWith('/enrollments') && method === 'POST') {
          return new Response(JSON.stringify(testCase.body), {
            status: testCase.status,
            headers: { 'Content-Type': 'application/json' },
          });
        }

        return new Response(null, { status: 404 });
      });
      vi.stubGlobal('fetch', fetchMock);

      const { unmount } = render(<EnrollmentView role="student" />);

      await waitFor(() => {
        expect(screen.getByText(/BM321 — Software Engineering/i)).toBeInTheDocument();
      });

      fireEvent.click(screen.getByRole('button', { name: /Derse Kayıt Ol/i }));

      const alertBox = await screen.findByLabelText(/Kayıt hatası/i);
      expect(alertBox).toHaveTextContent(testCase.expectedText);

      unmount();
      vi.unstubAllGlobals();
    }
  });

  it('handles BLOCKED / unavailable enrollment endpoint with retry support', async () => {
    const fetchMock = vi.fn(async () => {
      throw new TypeError('Failed to fetch');
    });
    vi.stubGlobal('fetch', fetchMock);

    render(<EnrollmentView role="student" />);

    const alertBox = await screen.findByRole('alert');
    expect(alertBox).toHaveTextContent(/BLOCKED|ulaşılamıyor/i);
  });
});
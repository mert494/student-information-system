import { useCallback, useEffect, useState } from 'react';
import type { UserRole } from '../auth/authTypes';
import {
  EnrollmentApiError,
  listEligibleOfferings,
  submitEnrollment,
} from './enrollmentApi';
import {
  getOfferingAvailability,
  type CourseOffering,
  type EnrollmentResult,
} from './enrollmentTypes';

export interface EnrollmentViewProps {
  readonly role: UserRole | null;
  readonly studentId?: string;
  readonly accessToken?: string | null;
}

type LoadState = 'idle' | 'loading' | 'ready' | 'error';

export function EnrollmentView({
  role,
  studentId,
  accessToken,
}: EnrollmentViewProps) {
  const isStudent = role === 'student';

  const [loadState, setLoadState] = useState<LoadState>('idle');
  const [loadError, setLoadError] = useState<string | null>(null);
  const [offerings, setOfferings] = useState<readonly CourseOffering[]>([]);
  const [selectedOfferingId, setSelectedOfferingId] = useState<string | null>(null);
  const [refreshTick, setRefreshTick] = useState(0);

  const [submittingId, setSubmittingId] = useState<string | null>(null);
  const [enrollmentResult, setEnrollmentResult] = useState<EnrollmentResult | null>(
    null,
  );
  const [submitError, setSubmitError] = useState<string | null>(null);

  const triggerRefresh = useCallback(() => {
    setRefreshTick((prev) => prev + 1);
  }, []);

  useEffect(() => {
    if (!isStudent) {
      setLoadState('idle');
      setOfferings([]);
      return;
    }

    const controller = new AbortController();
    let active = true;

    setLoadState('loading');
    setLoadError(null);

    void listEligibleOfferings({
      role,
      accessToken,
      signal: controller.signal,
    })
      .then((list) => {
        if (!active || controller.signal.aborted) return;
        setOfferings(list);
        setLoadState('ready');
      })
      .catch((err: unknown) => {
        if (!active || controller.signal.aborted) return;
        setLoadState('error');
        setLoadError(
          err instanceof EnrollmentApiError
            ? err.message
            : 'Uygun ders şubeleri yüklenemedi.',
        );
      });

    return () => {
      active = false;
      controller.abort();
    };
  }, [isStudent, role, accessToken, refreshTick]);

  if (!isStudent) {
    return (
      <section aria-labelledby="enrollment-forbidden-heading">
        <h2 id="enrollment-forbidden-heading">Ders Kaydı</h2>
        <p role="alert">
          Ders kayıt ekranına erişim yalnızca STUDENT rolüne sahip kullanıcılar içindir.
        </p>
      </section>
    );
  }

  const selectedOffering =
    offerings.find((item) => item.id === selectedOfferingId) ?? null;

  async function handleEnroll(offering: CourseOffering) {
    if (!isStudent || submittingId !== null) return;

    const availability = getOfferingAvailability(offering);
    if (!availability.eligible) {
      setSubmitError(availability.reason);
      setEnrollmentResult(null);
      return;
    }

    setSelectedOfferingId(offering.id);
    setSubmittingId(offering.id);
    setSubmitError(null);
    setEnrollmentResult(null);

    try {
      const result = await submitEnrollment(
        { offeringId: offering.id, studentId },
        { role, accessToken },
      );
      setEnrollmentResult(result);
      triggerRefresh();
    } catch (err: unknown) {
      setSubmitError(
        err instanceof EnrollmentApiError
          ? err.message
          : 'Ders kaydı tamamlanamadı.',
      );
    } finally {
      setSubmittingId(null);
    }
  }

  return (
    <section aria-labelledby="enrollment-heading">
      <h2 id="enrollment-heading">Ders Kayıt Akışı (STUDENT)</h2>
      <p role="status">
        Enrollment API sözleşmesi kesinleşene kadar canlı entegrasyon BLOCKED durumundadır.
      </p>

      <div>
        <button type="button" onClick={triggerRefresh}>
          Şubeleri Yenile
        </button>
      </div>

      {loadState === 'loading' && (
        <p role="status">Uygun ders şubeleri yükleniyor…</p>
      )}

      {loadState === 'error' && loadError && (
        <div role="alert">
          <p>{loadError}</p>
          <button type="button" onClick={triggerRefresh}>
            Tekrar Dene
          </button>
        </div>
      )}

      {loadState === 'ready' && offerings.length === 0 && (
        <p role="status">Şu anda kayıt açılmış uygun ders şubesi bulunmuyor.</p>
      )}

      {loadState === 'ready' && offerings.length > 0 && (
        <ul>
          {offerings.map((offering) => {
            const availability = getOfferingAvailability(offering);
            const isSubmittingThis = submittingId === offering.id;

            return (
              <li key={offering.id}>
                <div>
                  <strong>
                    {offering.courseCode} — {offering.title}
                  </strong>{' '}
                  (Şube {offering.sectionCode} · {offering.termLabel})
                </div>
                <div>
                  Kontenjan: {offering.enrolledCount} / {offering.capacity}
                </div>
                {!availability.eligible && (
                  <p role="status">Kayıt kapalı: {availability.reason}</p>
                )}
                <button
                  type="button"
                  disabled={!availability.eligible || submittingId !== null}
                  onClick={() => void handleEnroll(offering)}
                >
                  {isSubmittingThis ? 'Kaydediliyor…' : 'Derse Kayıt Ol'}
                </button>
              </li>
            );
          })}
        </ul>
      )}

      {selectedOffering && (
        <div aria-label="Son seçilen şube">
          <h3>Seçilen Şube</h3>
          <p>
            {selectedOffering.courseCode} — {selectedOffering.title} (Şube{' '}
            {selectedOffering.sectionCode})
          </p>
        </div>
      )}

      {enrollmentResult && (
        <div role="status" aria-label="Kayıt sonucu">
          <h3>Kayıt Sonucu</h3>
          <p>{enrollmentResult.message}</p>
          <p>Kayıt No: {enrollmentResult.enrollmentId}</p>
          <p>Şube ID: {enrollmentResult.offeringId}</p>
          <p>Durum: {enrollmentResult.status}</p>
        </div>
      )}

      {submitError && (
        <div role="alert" aria-label="Kayıt hatası">
          <h3>Kayıt Hatası</h3>
          <p>{submitError}</p>
        </div>
      )}
    </section>
  );
}
import React, { useEffect, useMemo, useState } from 'react';
import { GradeApiError, createGradeClient } from '../api/gradeClient';
import type {
  GradeEntryPayload,
  InstructorGradeResponse,
  InstructorOffering,
  RosterStudentItem,
} from './instructorTypes';
import { validateGradeValue } from './instructorTypes';

interface GradeEntryPanelProps {
  offering: InstructorOffering | null;
  student: RosterStudentItem | null;
  existingGrade?: InstructorGradeResponse | null;
  authToken?: string | null;
  fetchImpl?: typeof fetch;
  onSubmitDraft?: (payload: GradeEntryPayload) => Promise<void> | void;
  onGradeUpdated?: (grade: InstructorGradeResponse) => void;
  onClose?: () => void;
}

export const GradeEntryPanel: React.FC<GradeEntryPanelProps> = ({
  offering,
  student,
  existingGrade = null,
  authToken = null,
  fetchImpl,
  onSubmitDraft,
  onGradeUpdated,
  onClose,
}) => {
  const [gradeInput, setGradeInput] = useState<string>('');
  const [reasonInput, setReasonInput] = useState<string>('');
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [requiresReload, setRequiresReload] = useState<boolean>(false);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState<boolean>(false);
  const [publishing, setPublishing] = useState<boolean>(false);

  const client = useMemo(
    () => createGradeClient({ getToken: () => authToken, fetchImpl }),
    [authToken, fetchImpl],
  );

  const isPublishedBefore =
    existingGrade?.status === 'PUBLISHED' || existingGrade?.status === 'CORRECTION_PENDING';
  const isCorrectionPending = existingGrade?.status === 'CORRECTION_PENDING';
  const isExistingGrade = existingGrade !== null && existingGrade !== undefined;
  const canPublish =
    isExistingGrade &&
    Boolean(authToken && authToken.trim().length > 0) &&
    existingGrade.status !== 'PUBLISHED';

  useEffect(() => {
    const initialValue =
      existingGrade?.draftValue !== undefined
        ? String(existingGrade.draftValue)
        : existingGrade?.publishedValue !== null && existingGrade?.publishedValue !== undefined
          ? String(existingGrade.publishedValue)
          : '';
    setGradeInput(initialValue);
    setReasonInput('');
    setErrorMessage(null);
    setRequiresReload(false);
    setStatusMessage(null);
  }, [
    offering?.offeringId,
    student?.registrationId,
    existingGrade?.id,
    existingGrade?.version,
    existingGrade?.draftValue,
    existingGrade?.publishedValue,
  ]);

  if (!offering || !student) {
    return null;
  }

  const studentFullName = `${student.firstName} ${student.lastName}`.trim();

  const applyApiError = (err: unknown, fallbackMessage: string) => {
    if (err instanceof GradeApiError) {
      setRequiresReload(err.requiresReload);
      setErrorMessage(
        err.requiresReload
          ? `${err.message} (${err.status}) — Lütfen güncel not kaydını yeniden yükleyip yeni bir işlem başlatın.`
          : `${err.message} (${err.status})`,
      );
    } else {
      setErrorMessage(fallbackMessage);
    }
  };

  const handleSubmit = async (event: React.FormEvent) => {
    event.preventDefault();
    setErrorMessage(null);
    setStatusMessage(null);
    setRequiresReload(false);

    const checked = validateGradeValue(gradeInput);
    if (!checked.valid || checked.value === undefined) {
      setErrorMessage(checked.error ?? 'Geçersiz not değeri.');
      return;
    }

    const trimmedReason = reasonInput.trim();
    if (isPublishedBefore && !trimmedReason) {
      setErrorMessage('Yayımlanmış notu güncellemek için düzeltme gerekçesi zorunludur.');
      return;
    }

    const payload: GradeEntryPayload = {
      value: checked.value,
      ...(isExistingGrade ? { version: existingGrade.version } : {}),
      ...(trimmedReason ? { reason: trimmedReason } : {}),
    };

    setSubmitting(true);
    try {
      if (authToken && authToken.trim().length > 0) {
        const updated = await client.upsertGrade(
          offering.offeringId,
          student.registrationId,
          payload,
          { isExistingGrade, isPublishedBefore },
        );
        onGradeUpdated?.(updated);
        setStatusMessage(
          `${studentFullName} için not kaydedildi (sürüm v${updated.version}, durum: ${updated.status}).`,
        );
      } else if (onSubmitDraft) {
        await onSubmitDraft(payload);
        setStatusMessage(`${studentFullName} için not taslağı (${checked.value}) hazırlandı.`);
      } else {
        setErrorMessage('Geçerli bir oturum belirteci bulunamadı.');
      }
    } catch (err: unknown) {
      applyApiError(err, 'Not kaydedilirken beklenmeyen bir hata oluştu.');
    } finally {
      setSubmitting(false);
    }
  };

  const handlePublish = async () => {
    if (!existingGrade || !authToken || !authToken.trim()) {
      return;
    }
    setErrorMessage(null);
    setStatusMessage(null);
    setRequiresReload(false);
    setPublishing(true);

    try {
      const published = await client.publishGrade(
        offering.offeringId,
        student.registrationId,
        { version: existingGrade.version },
      );
      onGradeUpdated?.(published);
      setStatusMessage(
        `${studentFullName} için not yayımlandı (sürüm v${published.version}, durum: ${published.status}).`,
      );
    } catch (err: unknown) {
      applyApiError(err, 'Not yayımlanırken beklenmeyen bir hata oluştu.');
    } finally {
      setPublishing(false);
    }
  };

  const busy = submitting || publishing;

  return (
    <section aria-label="Not girişi paneli" className="grade-entry-panel">
      <div className="grade-entry-panel__header">
        <h3>Not Girişi / Düzenleme</h3>
        {onClose && (
          <button type="button" onClick={onClose} aria-label="Not panelini kapat">
            Kapat
          </button>
        )}
      </div>

      <p className="grade-entry-panel__meta">
        Şube: <strong>{offering.courseCode}</strong> ({offering.courseName}) · Öğrenci:{' '}
        <strong>
          {student.studentNumber} — {studentFullName}
        </strong>
      </p>

      {isExistingGrade && (
        <p className="grade-entry-panel__meta">
          Durum: <strong>{existingGrade.status}</strong> · Sürüm: <strong>v{existingGrade.version}</strong> ·
          Yayımlanan: <strong>{existingGrade.publishedValue ?? 'Yok'}</strong>
        </p>
      )}

      {isCorrectionPending && existingGrade.publishedValue !== null && (
        <div role="note" className="grade-entry-panel__notice">
          Düzeltme beklemede: önceki yayımlanan değer (<strong>{existingGrade.publishedValue}</strong>)
          onaylanana kadar korunur.
        </div>
      )}

      <form onSubmit={handleSubmit} noValidate>
        <label htmlFor="grade-value-input">Not (0–100, en fazla 2 ondalık)</label>
        <input
          id="grade-value-input"
          name="gradeValue"
          type="number"
          step="0.01"
          min="0"
          max="100"
          value={gradeInput}
          onChange={(e) => setGradeInput(e.target.value)}
          disabled={busy || requiresReload}
        />

        {isPublishedBefore && (
          <>
            <label htmlFor="grade-reason-input">Düzeltme gerekçesi</label>
            <input
              id="grade-reason-input"
              name="reason"
              type="text"
              value={reasonInput}
              onChange={(e) => setReasonInput(e.target.value)}
              disabled={busy || requiresReload}
            />
          </>
        )}

        {errorMessage && (
          <div role="alert" className="grade-entry-panel__error">
            {errorMessage}
          </div>
        )}

        {statusMessage && (
          <div role="status" className="grade-entry-panel__status">
            {statusMessage}
          </div>
        )}

        <div className="grade-entry-panel__actions">
          <button type="submit" disabled={busy || requiresReload}>
            {submitting ? 'Kaydediliyor...' : isExistingGrade ? 'Notu Güncelle' : 'Taslak Kaydet'}
          </button>

          {canPublish && (
            <button
              type="button"
              onClick={handlePublish}
              disabled={busy || requiresReload}
            >
              {publishing ? 'Yayımlanıyor...' : 'Notu Yayımla'}
            </button>
          )}
        </div>
      </form>
    </section>
  );
};

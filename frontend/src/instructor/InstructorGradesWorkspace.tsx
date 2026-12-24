import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { GradeApiError, createGradeClient } from '../api/gradeClient';
import { GradeEntryPanel } from './GradeEntryPanel';
import type {
  AssignedOffering,
  InstructorGradeResponse,
  InstructorStudent,
} from './instructorTypes';

interface InstructorGradesWorkspaceProps {
  authToken?: string | null;
}

export const InstructorGradesWorkspace: React.FC<InstructorGradesWorkspaceProps> = ({
  authToken = null,
}) => {
  const [offerings, setOfferings] = useState<AssignedOffering[]>([]);
  const [selectedOfferingId, setSelectedOfferingId] = useState<number | null>(null);
  const [students, setStudents] = useState<InstructorStudent[]>([]);
  const [selectedRegistrationId, setSelectedRegistrationId] = useState<number | null>(null);
  const [selectedGrade, setSelectedGrade] = useState<InstructorGradeResponse | null>(null);
  const [loadingOfferings, setLoadingOfferings] = useState<boolean>(false);
  const [loadingStudents, setLoadingStudents] = useState<boolean>(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const client = useMemo(
    () => createGradeClient({ getToken: () => authToken }),
    [authToken],
  );

  const loadGrade = useCallback(
    async (offeringId: number, registrationId: number) => {
      try {
        const grade = await client.getGrade(offeringId, registrationId);
        setSelectedGrade(grade);
      } catch (err: unknown) {
        if (err instanceof GradeApiError && err.status === 404) {
          setSelectedGrade(null);
          return;
        }
        if (err instanceof GradeApiError) {
          setErrorMessage(`${err.message} (${err.status})`);
        } else {
          setErrorMessage('Not kaydı alınırken beklenmeyen bir hata oluştu.');
        }
      }
    },
    [client],
  );

  useEffect(() => {
    if (!authToken || !authToken.trim()) {
      setOfferings([]);
      setStudents([]);
      setSelectedOfferingId(null);
      setSelectedRegistrationId(null);
      setSelectedGrade(null);
      setErrorMessage('Öğretim üyesi not ekranları için oturum açmanız gerekir.');
      return;
    }

    let cancelled = false;
    setLoadingOfferings(true);
    setErrorMessage(null);

    client
      .listAssignedOfferings()
      .then((items) => {
        if (cancelled) return;
        setOfferings(items);
        setSelectedOfferingId((prev) =>
          prev !== null && items.some((o) => o.offeringId === prev)
            ? prev
            : (items[0]?.offeringId ?? null),
        );
      })
      .catch((err: unknown) => {
        if (cancelled) return;
        setErrorMessage(
          err instanceof GradeApiError ? `${err.message} (${err.status})` : 'Şubeler yüklenemedi.',
        );
      })
      .finally(() => {
        if (!cancelled) setLoadingOfferings(false);
      });

    return () => {
      cancelled = true;
    };
  }, [authToken, client]);

  useEffect(() => {
    if (!authToken || !authToken.trim() || selectedOfferingId === null) {
      setStudents([]);
      setSelectedRegistrationId(null);
      setSelectedGrade(null);
      return;
    }

    let cancelled = false;
    setLoadingStudents(true);
    setErrorMessage(null);

    client
      .listOfferingStudents(selectedOfferingId)
      .then((items) => {
        if (cancelled) return;
        setStudents(items);
        setSelectedRegistrationId(null);
        setSelectedGrade(null);
      })
      .catch((err: unknown) => {
        if (cancelled) return;
        setErrorMessage(
          err instanceof GradeApiError
            ? `${err.message} (${err.status})`
            : 'Öğrenci listesi yüklenemedi.',
        );
      })
      .finally(() => {
        if (!cancelled) setLoadingStudents(false);
      });

    return () => {
      cancelled = true;
    };
  }, [authToken, client, selectedOfferingId]);

  const selectedOffering =
    offerings.find((o) => o.offeringId === selectedOfferingId) ?? null;
  const selectedStudent =
    students.find((s) => s.registrationId === selectedRegistrationId) ?? null;

  const handleSelectStudent = async (registrationId: number) => {
    setSelectedRegistrationId(registrationId);
    if (selectedOfferingId !== null) {
      await loadGrade(selectedOfferingId, registrationId);
    }
  };

  return (
    <section aria-label="Öğretim üyesi not yönetimi" className="instructor-grades-workspace">
      <h2>Not Yönetimi</h2>

      {errorMessage && (
        <div role="alert" className="instructor-grades-workspace__error">
          {errorMessage}
        </div>
      )}

      <div className="instructor-grades-workspace__offerings">
        <h3>Atanmış Ders Şubeleri</h3>
        {loadingOfferings && <p role="status">Şubeler yükleniyor...</p>}
        {!loadingOfferings && offerings.length === 0 && (
          <p>Atanmış ders şubesi bulunmuyor.</p>
        )}
        <ul>
          {offerings.map((offering) => (
            <li key={offering.offeringId}>
              <button
                type="button"
                aria-pressed={offering.offeringId === selectedOfferingId}
                onClick={() => setSelectedOfferingId(offering.offeringId)}
              >
                {offering.courseCode} — {offering.courseName} (Dönem #{offering.termId})
              </button>
            </li>
          ))}
        </ul>
      </div>

      <div className="instructor-grades-workspace__roster">
        <h3>Kayıtlı Öğrenciler</h3>
        {loadingStudents && <p role="status">Öğrenciler yükleniyor...</p>}
        {!loadingStudents && selectedOffering && students.length === 0 && (
          <p>Bu şubede kayıtlı öğrenci bulunmuyor.</p>
        )}
        <ul>
          {students.map((student) => (
            <li key={student.registrationId}>
              <button
                type="button"
                aria-pressed={student.registrationId === selectedRegistrationId}
                onClick={() => void handleSelectStudent(student.registrationId)}
              >
                {student.studentNumber} — {student.firstName} {student.lastName}
              </button>
            </li>
          ))}
        </ul>
      </div>

      <GradeEntryPanel
        offering={selectedOffering}
        student={selectedStudent}
        existingGrade={selectedGrade}
        authToken={authToken}
        onGradeUpdated={(updated) => setSelectedGrade(updated)}
        onClose={() => {
          setSelectedRegistrationId(null);
          setSelectedGrade(null);
        }}
      />
    </section>
  );
};

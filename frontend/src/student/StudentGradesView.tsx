import React, { useEffect, useMemo, useState } from 'react';
import { GradeApiError, createGradeClient } from '../api/gradeClient';
import type { StudentPublishedGrade } from '../api/gradeContract';

interface StudentGradesViewProps {
  authToken?: string | null;
  fetchImpl?: typeof fetch;
}

export const StudentGradesView: React.FC<StudentGradesViewProps> = ({ authToken = null, fetchImpl }) => {
  const [grades, setGrades] = useState<StudentPublishedGrade[]>([]);
  const [loading, setLoading] = useState<boolean>(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const client = useMemo(
    () => createGradeClient({ getToken: () => authToken, fetchImpl }),
    [authToken, fetchImpl],
  );

  useEffect(() => {
    if (!authToken || !authToken.trim()) {
      setGrades([]);
      setErrorMessage('Yayımlanmış notlarınızı görmek için oturum açmanız gerekir.');
      return;
    }

    let cancelled = false;
    setLoading(true);
    setErrorMessage(null);

    client
      .listOwnPublishedGrades()
      .then((items) => {
        if (!cancelled) {
          setGrades(items);
        }
      })
      .catch((err: unknown) => {
        if (cancelled) return;
        if (err instanceof GradeApiError) {
          setErrorMessage(`${err.message} (${err.status})`);
        } else {
          setErrorMessage('Notlar yüklenirken beklenmeyen bir hata oluştu.');
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [authToken, client]);

  return (
    <section aria-label="Yayımlanmış notlarım" className="student-grades-view">
      <h2>Yayımlanmış Notlarım</h2>

      {loading && <p role="status">Notlar yükleniyor...</p>}

      {errorMessage && (
        <div role="alert" className="student-grades-view__error">
          {errorMessage}
        </div>
      )}

      {!loading && !errorMessage && grades.length === 0 && (
        <p>Henüz yayımlanmış bir notunuz bulunmuyor.</p>
      )}

      {!loading && !errorMessage && grades.length > 0 && (
        <table>
          <thead>
            <tr>
              <th scope="col">Ders Kodu</th>
              <th scope="col">Ders Adı</th>
              <th scope="col">Not</th>
              <th scope="col">Yayımlanma Tarihi</th>
            </tr>
          </thead>
          <tbody>
            {grades.map((grade) => (
              <tr key={`${grade.courseOfferingId}-${grade.termId}`}>
                <td>{grade.courseCode}</td>
                <td>{grade.courseName}</td>
                <td>{grade.value}</td>
                <td>{grade.publishedAt}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </section>
  );
};

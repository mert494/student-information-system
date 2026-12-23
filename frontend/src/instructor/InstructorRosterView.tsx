import type { UserRole } from '../auth/authTypes';
import type { InstructorOffering, RosterStudentItem } from './instructorTypes';

export type RosterLoadStatus = 'idle' | 'loading' | 'ready' | 'error' | 'expired';

export interface InstructorRosterViewProps {
  readonly role: UserRole | null;
  readonly offerings: readonly InstructorOffering[];
  readonly selectedOfferingId: string | null;
  readonly offeringsStatus: RosterLoadStatus;
  readonly offeringsError?: string | null;
  readonly students: readonly RosterStudentItem[];
  readonly studentsStatus: RosterLoadStatus;
  readonly studentsError?: string | null;
  readonly selectedStudentId: string | null;
  readonly onSelectOffering: (offeringId: string) => void;
  readonly onSelectStudent: (studentId: string) => void;
  readonly onRefresh: () => void;
  readonly onSessionExpired?: () => void;
}

export function InstructorRosterView({
  role,
  offerings,
  selectedOfferingId,
  offeringsStatus,
  offeringsError,
  students,
  studentsStatus,
  studentsError,
  selectedStudentId,
  onSelectOffering,
  onSelectStudent,
  onRefresh,
  onSessionExpired,
}: InstructorRosterViewProps) {
  if (role !== 'instructor') {
    return (
      <section
        aria-labelledby="instructor-roster-forbidden-heading"
        data-testid="instructor-roster-forbidden"
      >
        <h2 id="instructor-roster-forbidden-heading">Eğitmen Şube ve Öğrenci Listesi</h2>
        <p role="alert">
          Bu ekran yalnızca INSTRUCTOR yetkisine sahip kullanıcılar içindir.
        </p>
      </section>
    );
  }

  if (offeringsStatus === 'expired' || studentsStatus === 'expired') {
    return (
      <section
        aria-labelledby="instructor-roster-expired-heading"
        data-testid="instructor-roster-expired"
      >
        <h2 id="instructor-roster-expired-heading">Oturum Süresi Doldu</h2>
        <p role="alert">
          Eğitmen listesine erişmek için oturumunuzu yeniden başlatın.
        </p>
        {onSessionExpired && (
          <button type="button" onClick={onSessionExpired}>
            Yeniden Giriş Yap
          </button>
        )}
      </section>
    );
  }

  const selectedOffering =
    offerings.find((item) => item.id === selectedOfferingId) ?? null;

  return (
    <section
      aria-labelledby="instructor-roster-heading"
      data-testid="instructor-roster-view"
    >
      <h2 id="instructor-roster-heading">Eğitmen Şube ve Öğrenci Listesi</h2>

      <div>
        <button type="button" onClick={onRefresh}>
          Listeyi Yenile
        </button>
      </div>

      <div data-testid="instructor-offerings-section">
        <h3>Sorumlu Olunan Şubeler</h3>
        {offeringsStatus === 'loading' && (
          <p role="status">Şubeler yükleniyor…</p>
        )}
        {offeringsStatus === 'error' && offeringsError && (
          <div role="alert">
            <p>{offeringsError}</p>
            <button type="button" onClick={onRefresh}>
              Tekrar Dene
            </button>
          </div>
        )}
        {offeringsStatus === 'ready' && offerings.length === 0 && (
          <p role="status">Atanmış ders şubesi bulunamadı.</p>
        )}
        {offeringsStatus === 'ready' && offerings.length > 0 && (
          <ul>
            {offerings.map((offering) => {
              const isSelected = offering.id === selectedOfferingId;
              return (
                <li key={offering.id}>
                  <button
                    type="button"
                    aria-pressed={isSelected}
                    onClick={() => onSelectOffering(offering.id)}
                  >
                    {offering.courseCode} — {offering.title} (Şube {offering.sectionCode} ·{' '}
                    {offering.termLabel})
                  </button>
                </li>
              );
            })}
          </ul>
        )}
      </div>

      <div data-testid="instructor-students-section">
        <h3>
          {selectedOffering
            ? `${selectedOffering.courseCode} · Şube ${selectedOffering.sectionCode} (${selectedOffering.termLabel}) — Öğrenci Listesi`
            : 'Öğrenci Listesi'}
        </h3>

        {!selectedOffering && (
          <p role="status">Öğrencileri görmek için önce bir şube seçin.</p>
        )}

        {selectedOffering && studentsStatus === 'loading' && (
          <p role="status">Öğrenci listesi yükleniyor…</p>
        )}

        {selectedOffering && studentsStatus === 'error' && studentsError && (
          <div role="alert">
            <p>{studentsError}</p>
            <button type="button" onClick={onRefresh}>
              Tekrar Dene
            </button>
          </div>
        )}

        {selectedOffering && studentsStatus === 'ready' && students.length === 0 && (
          <p role="status">Bu şubede kayıtlı öğrenci bulunmuyor.</p>
        )}

        {selectedOffering && studentsStatus === 'ready' && students.length > 0 && (
          <ul>
            {students.map((student) => {
              const isSelected = student.studentId === selectedStudentId;
              return (
                <li key={student.enrollmentId}>
                  <button
                    type="button"
                    aria-pressed={isSelected}
                    onClick={() => onSelectStudent(student.studentId)}
                  >
                    {student.studentNumber} — {student.fullName}
                  </button>
                </li>
              );
            })}
          </ul>
        )}
      </div>
    </section>
  );
}
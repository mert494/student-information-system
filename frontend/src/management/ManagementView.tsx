import { useCallback, useEffect, useRef, useState, type FormEvent, type KeyboardEvent } from 'react';
import type { UserRole } from '../auth/authTypes';
import {
  createManagedCourse,
  createManagedStudent,
  listManagedCourses,
  listManagedStudents,
  ManagementApiError,
  patchManagedCourse,
  patchManagedStudent,
} from './managementApi';
import {
  buildCoursePatch,
  buildStudentPatch,
  type CreateCourseInput,
  type CreateStudentInput,
  type FieldErrors,
  type ManagedCourse,
  type ManagedStudent,
  validateCourseInput,
  validateStudentInput,
} from './managementTypes';

export interface ManagementViewProps {
  readonly role: UserRole | null;
  readonly accessToken?: string | null;
}

type EntityTab = 'courses' | 'students';
type LoadStatus = 'idle' | 'loading' | 'ready' | 'error';

const EMPTY_COURSE_FORM: CreateCourseInput = {
  courseCode: '',
  title: '',
  credits: 3,
};

const EMPTY_STUDENT_FORM: CreateStudentInput = {
  studentNumber: '',
  fullName: '',
  email: '',
};

export function ManagementView({ role, accessToken }: ManagementViewProps) {
  const isAdmin = role === 'admin';

  const [activeTab, setActiveTab] = useState<EntityTab>('courses');
  const [refreshTick, setRefreshTick] = useState(0);

  const coursesTabRef = useRef<HTMLButtonElement | null>(null);
  const studentsTabRef = useRef<HTMLButtonElement | null>(null);

  // Courses state
  const [coursesStatus, setCoursesStatus] = useState<LoadStatus>('idle');
  const [coursesError, setCoursesError] = useState<string | null>(null);
  const [courses, setCourses] = useState<readonly ManagedCourse[]>([]);
  const [selectedCourseId, setSelectedCourseId] = useState<string | null>(null);
  const [courseForm, setCourseForm] = useState<CreateCourseInput>(EMPTY_COURSE_FORM);
  const [courseErrors, setCourseErrors] = useState<
    FieldErrors<'courseCode' | 'title' | 'credits'>
  >({});
  const [courseNotice, setCourseNotice] = useState<string | null>(null);
  const [courseSubmitting, setCourseSubmitting] = useState(false);

  // Students state
  const [studentsStatus, setStudentsStatus] = useState<LoadStatus>('idle');
  const [studentsError, setStudentsError] = useState<string | null>(null);
  const [students, setStudents] = useState<readonly ManagedStudent[]>([]);
  const [selectedStudentId, setSelectedStudentId] = useState<string | null>(null);
  const [studentForm, setStudentForm] = useState<CreateStudentInput>(EMPTY_STUDENT_FORM);
  const [studentErrors, setStudentErrors] = useState<
    FieldErrors<'studentNumber' | 'fullName' | 'email'>
  >({});
  const [studentNotice, setStudentNotice] = useState<string | null>(null);
  const [studentSubmitting, setStudentSubmitting] = useState(false);

  const selectedCourse =
    courses.find((course) => course.id === selectedCourseId) ?? null;
  const selectedStudent =
    students.find((student) => student.id === selectedStudentId) ?? null;

  const triggerRefresh = useCallback(() => {
    setRefreshTick((prev) => prev + 1);
  }, []);

  useEffect(() => {
    if (!isAdmin) {
      setCoursesStatus('idle');
      setStudentsStatus('idle');
      return;
    }

    const controller = new AbortController();
    let active = true;

    setCoursesStatus('loading');
    setCoursesError(null);
    setStudentsStatus('loading');
    setStudentsError(null);

    void listManagedCourses({ role, accessToken, signal: controller.signal })
      .then((list) => {
        if (!active || controller.signal.aborted) return;
        setCourses(list);
        setCoursesStatus('ready');
      })
      .catch((err: unknown) => {
        if (!active || controller.signal.aborted) return;
        setCoursesStatus('error');
        setCoursesError(
          err instanceof ManagementApiError
            ? err.message
            : 'Ders yönetimi verileri yüklenemedi.',
        );
      });

    void listManagedStudents({ role, accessToken, signal: controller.signal })
      .then((list) => {
        if (!active || controller.signal.aborted) return;
        setStudents(list);
        setStudentsStatus('ready');
      })
      .catch((err: unknown) => {
        if (!active || controller.signal.aborted) return;
        setStudentsStatus('error');
        setStudentsError(
          err instanceof ManagementApiError
            ? err.message
            : 'Öğrenci yönetimi verileri yüklenemedi.',
        );
      });

    return () => {
      active = false;
      controller.abort();
    };
  }, [isAdmin, role, accessToken, refreshTick]);

  if (!isAdmin) {
    return (
      <section aria-labelledby="management-forbidden-heading">
        <h2 id="management-forbidden-heading">Ders ve Öğrenci Yönetimi</h2>
        <p role="alert">
          Yönetim ekranlarına erişim yalnızca ADMIN yetkisine sahip kullanıcılar içindir.
        </p>
      </section>
    );
  }

  function handleTabKeyDown(event: KeyboardEvent<HTMLButtonElement>, currentTab: EntityTab) {
    if (event.key !== 'ArrowRight' && event.key !== 'ArrowLeft') {
      return;
    }
    event.preventDefault();
    const nextTab: EntityTab =
      currentTab === 'courses' ? 'students' : 'courses';
    setActiveTab(nextTab);
    if (nextTab === 'courses') {
      coursesTabRef.current?.focus();
    } else {
      studentsTabRef.current?.focus();
    }
  }

  function handleSelectCourse(course: ManagedCourse) {
    setSelectedCourseId(course.id);
    setCourseForm({
      courseCode: course.courseCode,
      title: course.title,
      credits: course.credits,
    });
    setCourseErrors({});
    setCourseNotice(null);
  }

  function handleStartNewCourse() {
    setSelectedCourseId(null);
    setCourseForm(EMPTY_COURSE_FORM);
    setCourseErrors({});
    setCourseNotice(null);
  }

  async function handleCourseSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!isAdmin || courseSubmitting) return;

    const validation = validateCourseInput(courseForm);
    setCourseErrors(validation);
    setCourseNotice(null);
    if (Object.keys(validation).length > 0) {
      return;
    }

    setCourseSubmitting(true);
    try {
      if (selectedCourse) {
        const patch = buildCoursePatch(selectedCourse, courseForm);
        if (Object.keys(patch).length === 0) {
          setCourseNotice('Değişiklik algılanmadığı için PATCH isteği gönderilmedi.');
          return;
        }
        await patchManagedCourse(selectedCourse.id, patch, { role, accessToken });
        setCourseNotice('Ders kaydı güncellendi ve liste yenileniyor.');
      } else {
        await createManagedCourse(courseForm, { role, accessToken });
        setCourseNotice('Yeni ders eklendi ve liste yenileniyor.');
        setCourseForm(EMPTY_COURSE_FORM);
      }
      triggerRefresh();
    } catch (err: unknown) {
      setCourseNotice(
        err instanceof ManagementApiError
          ? err.message
          : 'Ders işlemi tamamlanamadı.',
      );
    } finally {
      setCourseSubmitting(false);
    }
  }

  function handleSelectStudent(student: ManagedStudent) {
    setSelectedStudentId(student.id);
    setStudentForm({
      studentNumber: student.studentNumber,
      fullName: student.fullName,
      email: student.email,
    });
    setStudentErrors({});
    setStudentNotice(null);
  }

  function handleStartNewStudent() {
    setSelectedStudentId(null);
    setStudentForm(EMPTY_STUDENT_FORM);
    setStudentErrors({});
    setStudentNotice(null);
  }

  async function handleStudentSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!isAdmin || studentSubmitting) return;

    const validation = validateStudentInput(studentForm);
    setStudentErrors(validation);
    setStudentNotice(null);
    if (Object.keys(validation).length > 0) {
      return;
    }

    setStudentSubmitting(true);
    try {
      if (selectedStudent) {
        const patch = buildStudentPatch(selectedStudent, studentForm);
        if (Object.keys(patch).length === 0) {
          setStudentNotice('Değişiklik algılanmadığı için PATCH isteği gönderilmedi.');
          return;
        }
        await patchManagedStudent(selectedStudent.id, patch, { role, accessToken });
        setStudentNotice('Öğrenci kaydı güncellendi ve liste yenileniyor.');
      } else {
        await createManagedStudent(studentForm, { role, accessToken });
        setStudentNotice('Yeni öğrenci kaydı oluşturuldu ve liste yenileniyor.');
        setStudentForm(EMPTY_STUDENT_FORM);
      }
      triggerRefresh();
    } catch (err: unknown) {
      setStudentNotice(
        err instanceof ManagementApiError
          ? err.message
          : 'Öğrenci işlemi tamamlanamadı.',
      );
    } finally {
      setStudentSubmitting(false);
    }
  }

  return (
    <section aria-labelledby="management-heading">
      <h2 id="management-heading">Ders ve Öğrenci Yönetimi (ADMIN)</h2>
      <p role="status">
        Canlı yönetim endpoint&apos;leri hazır olana kadar ağ istekleri BLOCKED durumundadır.
      </p>

      <div role="tablist" aria-label="Yönetim bölümleri">
        <button
          ref={coursesTabRef}
          type="button"
          role="tab"
          aria-selected={activeTab === 'courses'}
          tabIndex={activeTab === 'courses' ? 0 : -1}
          onClick={() => setActiveTab('courses')}
          onKeyDown={(e) => handleTabKeyDown(e, 'courses')}
        >
          Ders Yönetimi
        </button>
        <button
          ref={studentsTabRef}
          type="button"
          role="tab"
          aria-selected={activeTab === 'students'}
          tabIndex={activeTab === 'students' ? 0 : -1}
          onClick={() => setActiveTab('students')}
          onKeyDown={(e) => handleTabKeyDown(e, 'students')}
        >
          Öğrenci Yönetimi
        </button>
        <button type="button" onClick={triggerRefresh}>
          Listeyi Yenile
        </button>
      </div>

      {activeTab === 'courses' && (
        <div>
          <h3>Ders Listesi ve Detayı</h3>
          {coursesStatus === 'loading' && <p role="status">Dersler yükleniyor…</p>}
          {coursesStatus === 'error' && coursesError && (
            <div role="alert">
              <p>{coursesError}</p>
              <button type="button" onClick={triggerRefresh}>
                Tekrar Dene
              </button>
            </div>
          )}
          {coursesStatus === 'ready' && courses.length === 0 && (
            <p role="status">Kayıtlı ders bulunamadı.</p>
          )}
          {coursesStatus === 'ready' && courses.length > 0 && (
            <ul>
              {courses.map((course) => (
                <li key={course.id}>
                  <button type="button" onClick={() => handleSelectCourse(course)}>
                    {course.courseCode} — {course.title} ({course.credits} AKTS)
                  </button>
                </li>
              ))}
            </ul>
          )}

          {selectedCourse && (
            <div aria-label="Seçili ders detayı">
              <h4>Ders Detayı</h4>
              <p>ID: {selectedCourse.id}</p>
              <p>Kod: {selectedCourse.courseCode}</p>
              <p>Ad: {selectedCourse.title}</p>
              <p>Kredi: {selectedCourse.credits}</p>
            </div>
          )}

          <h3>{selectedCourse ? 'Ders Düzenle (PATCH)' : 'Yeni Ders Oluştur'}</h3>
          {selectedCourse && (
            <button type="button" onClick={handleStartNewCourse}>
              Yeni Ders Formuna Geç
            </button>
          )}

          <form onSubmit={handleCourseSubmit} noValidate>
            <div>
              <label htmlFor="mgmt-course-code">Ders Kodu</label>
              <input
                id="mgmt-course-code"
                type="text"
                value={courseForm.courseCode}
                onChange={(e) =>
                  setCourseForm((prev) => ({ ...prev, courseCode: e.target.value }))
                }
              />
              {courseErrors.courseCode && <p role="alert">{courseErrors.courseCode}</p>}
            </div>

            <div>
              <label htmlFor="mgmt-course-title">Ders Adı</label>
              <input
                id="mgmt-course-title"
                type="text"
                value={courseForm.title}
                onChange={(e) =>
                  setCourseForm((prev) => ({ ...prev, title: e.target.value }))
                }
              />
              {courseErrors.title && <p role="alert">{courseErrors.title}</p>}
            </div>

            <div>
              <label htmlFor="mgmt-course-credits">Kredi</label>
              <input
                id="mgmt-course-credits"
                type="number"
                value={courseForm.credits}
                onChange={(e) =>
                  setCourseForm((prev) => ({
                    ...prev,
                    credits: Number(e.target.value),
                  }))
                }
              />
              {courseErrors.credits && <p role="alert">{courseErrors.credits}</p>}
            </div>

            <button type="submit" disabled={courseSubmitting}>
              {courseSubmitting
                ? 'Kaydediliyor…'
                : selectedCourse
                  ? 'Değişiklikleri Kaydet (PATCH)'
                  : 'Ders Oluştur'}
            </button>
          </form>

          {courseNotice && <p role="status">{courseNotice}</p>}
        </div>
      )}

      {activeTab === 'students' && (
        <div>
          <h3>Öğrenci Listesi ve Detayı</h3>
          {studentsStatus === 'loading' && <p role="status">Öğrenciler yükleniyor…</p>}
          {studentsStatus === 'error' && studentsError && (
            <div role="alert">
              <p>{studentsError}</p>
              <button type="button" onClick={triggerRefresh}>
                Tekrar Dene
              </button>
            </div>
          )}
          {studentsStatus === 'ready' && students.length === 0 && (
            <p role="status">Kayıtlı öğrenci bulunamadı.</p>
          )}
          {studentsStatus === 'ready' && students.length > 0 && (
            <ul>
              {students.map((student) => (
                <li key={student.id}>
                  <button type="button" onClick={() => handleSelectStudent(student)}>
                    {student.studentNumber} — {student.fullName} ({student.email})
                  </button>
                </li>
              ))}
            </ul>
          )}

          {selectedStudent && (
            <div aria-label="Seçili öğrenci detayı">
              <h4>Öğrenci Detayı</h4>
              <p>ID: {selectedStudent.id}</p>
              <p>Numara: {selectedStudent.studentNumber}</p>
              <p>Ad Soyad: {selectedStudent.fullName}</p>
              <p>E-posta: {selectedStudent.email}</p>
            </div>
          )}

          <h3>{selectedStudent ? 'Öğrenci Düzenle (PATCH)' : 'Yeni Öğrenci Ekle'}</h3>
          {selectedStudent && (
            <button type="button" onClick={handleStartNewStudent}>
              Yeni Öğrenci Formuna Geç
            </button>
          )}

          <form onSubmit={handleStudentSubmit} noValidate>
            <div>
              <label htmlFor="mgmt-student-number">Öğrenci Numarası</label>
              <input
                id="mgmt-student-number"
                type="text"
                value={studentForm.studentNumber}
                onChange={(e) =>
                  setStudentForm((prev) => ({
                    ...prev,
                    studentNumber: e.target.value,
                  }))
                }
              />
              {studentErrors.studentNumber && (
                <p role="alert">{studentErrors.studentNumber}</p>
              )}
            </div>

            <div>
              <label htmlFor="mgmt-student-name">Ad Soyad</label>
              <input
                id="mgmt-student-name"
                type="text"
                value={studentForm.fullName}
                onChange={(e) =>
                  setStudentForm((prev) => ({ ...prev, fullName: e.target.value }))
                }
              />
              {studentErrors.fullName && <p role="alert">{studentErrors.fullName}</p>}
            </div>

            <div>
              <label htmlFor="mgmt-student-email">E-posta</label>
              <input
                id="mgmt-student-email"
                type="email"
                value={studentForm.email}
                onChange={(e) =>
                  setStudentForm((prev) => ({ ...prev, email: e.target.value }))
                }
              />
              {studentErrors.email && <p role="alert">{studentErrors.email}</p>}
            </div>

            <button type="submit" disabled={studentSubmitting}>
              {studentSubmitting
                ? 'Kaydediliyor…'
                : selectedStudent
                  ? 'Değişiklikleri Kaydet (PATCH)'
                  : 'Öğrenci Kaydet'}
            </button>
          </form>

          {studentNotice && <p role="status">{studentNotice}</p>}
        </div>
      )}
    </section>
  );
}
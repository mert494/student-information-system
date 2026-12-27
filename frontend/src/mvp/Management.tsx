import { useCallback, useRef, useState, type FormEvent } from 'react';
import { SisApi, courseList, type Course, type CourseDraft, type Offering, type OfferingDraft, type Student, type StudentDraft, type Reference } from '../api/sis';
import { CourseList } from '../courses/CourseList';
import { Input, Problem, ResourceMessage, StatusInput, useResource } from './common';

function ReferenceSelect({ api, kind, value, onChange }: { api: SisApi; kind: 'department' | 'term' | 'instructor' | 'offering'; value: string; onChange: (value: string) => void }) {
  const load = useCallback(async (signal: AbortSignal): Promise<Reference[]> => kind === 'department' ? api.departments(signal) : kind === 'term' ? api.terms(signal) : kind === 'instructor' ? api.instructors(signal) :
    (await api.offerings(signal)).map(row => ({ id: row.id, name: '#' + row.id + ' — Ders #' + row.course + ' — Dönem #' + row.term + ' — Kontenjan ' + row.seats })), [api, kind]);
  const [state, retry] = useResource(load);
  const label = { department: 'Mevcut bölüm kimliği', term: 'Mevcut dönem kimliği', instructor: 'Mevcut öğretim görevlisi kimliği', offering: 'Kayıt yapılacak ders açılışı kimliği' }[kind];
  return <div className="mvp-field"><label htmlFor={'reference-' + kind}>{label}</label>
    <select id={'reference-' + kind} value={value} onChange={event => onChange(event.target.value)} disabled={state.kind !== 'ready'} required>
      <option value="">{state.kind === 'loading' ? 'Yükleniyor…' : state.kind === 'ready' && !state.data.length ? 'Uygun kayıt bulunamadı' : 'Seçin'}</option>
      {state.kind === 'ready' && state.data.map(row => <option key={row.id} value={row.id}>{row.name ?? '#' + row.id}</option>)}
    </select><ResourceMessage state={state} retry={retry} /><button type="button" onClick={retry}>{label} listesini yenile</button>
  </div>;
}
function StudentForm({ api, initial, saved }: { api: SisApi; initial?: Student; saved: () => void }) {
  const [draft, setDraft] = useState<StudentDraft>(initial ?? { number: '', given: '', family: '', email: '', state: 'ACTIVE' });
  const [error, setError] = useState<unknown>(); const [pending, setPending] = useState(false); const busy = useRef(false);
  const set = <K extends keyof StudentDraft>(key: K, value: StudentDraft[K]) => setDraft(old => ({ ...old, [key]: value }));
  async function submit(event: FormEvent) {
    event.preventDefault(); if (busy.current) return; busy.current = true; setPending(true); setError(undefined);
    try { if (initial) await api.updateStudent(initial, draft); else await api.createStudent(draft); saved(); }
    catch (failure) { setError(failure); } finally { busy.current = false; setPending(false); }
  }
  return <form onSubmit={submit} noValidate aria-label={initial ? 'Öğrenci güncelle' : 'Öğrenci oluştur'} aria-busy={pending}>
    <h2>{initial ? 'Öğrenci güncelle' : 'Öğrenci oluştur'}</h2><Problem error={error} />
    <fieldset disabled={pending}>
      <Input label="Öğrenci numarası" value={draft.number} onChange={value => set('number', value)} readOnly={Boolean(initial)} />
      <Input label="Ad" value={draft.given} onChange={value => set('given', value)} />
      <Input label="Soyad" value={draft.family} onChange={value => set('family', value)} />
      <Input label="E-posta" inputMode="email" value={draft.email} onChange={value => set('email', value)} />
      <StatusInput value={draft.state} onChange={value => set('state', value)} />
      <button type="submit">{pending ? 'Kaydediliyor…' : 'Öğrenciyi kaydet'}</button>
    </fieldset>
  </form>;
}
function StudentEdit({ api, id, saved }: { api: SisApi; id: number; saved: () => void }) {
  const load = useCallback((signal: AbortSignal) => api.student(id, signal), [api, id]); const [state, retry] = useResource(load);
  return state.kind === 'ready' ? <StudentForm key={id} api={api} initial={state.data} saved={saved} /> : <ResourceMessage state={state} retry={retry} />;
}
export function Students({ api }: { api: SisApi }) {
  const load = useCallback((signal: AbortSignal) => api.students(signal), [api]); const [state, retry] = useResource(load);
  const [editing, setEditing] = useState<number | null>(null); const [notice, setNotice] = useState(''); const [version, setVersion] = useState(0);
  const saved = () => { setNotice('Öğrenci kaydedildi.'); setEditing(null); setVersion(value => value + 1); retry(); };
  return <section aria-labelledby="students-title"><h1 id="students-title">Öğrenciler</h1><p role="status">{notice}</p>
    <button onClick={retry}>Öğrencileri yenile</button> <button onClick={() => { setEditing(null); setVersion(value => value + 1); }}>Yeni öğrenci</button>
    <ResourceMessage state={state} retry={retry} />
    {state.kind === 'ready' && (state.data.length ? <ul aria-label="Öğrenci listesi">{state.data.map(row => <li key={row.id}>
      {row.number} — {row.given} {row.family} — {row.email} — {row.state === 'ACTIVE' ? 'Aktif' : 'Pasif'}{' '}
      <button onClick={() => setEditing(row.id)} aria-label={row.number + ' öğrencisini düzenle'}>Düzenle</button>
    </li>)}</ul> : <p>Öğrenci bulunamadı.</p>)}
    {editing === null ? <StudentForm key={'new-' + version} api={api} saved={saved} /> : <StudentEdit key={editing} api={api} id={editing} saved={saved} />}
  </section>;
}
function CourseForm({ api, initial, saved }: { api: SisApi; initial?: Course; saved: () => void }) {
  const [draft, setDraft] = useState<CourseDraft>(initial ? { ...initial, department: String(initial.department) } : { code: '', name: '', local: '', ects: '', department: '', state: 'ACTIVE' });
  const [error, setError] = useState<unknown>(); const [pending, setPending] = useState(false); const busy = useRef(false);
  const set = <K extends keyof CourseDraft>(key: K, value: CourseDraft[K]) => setDraft(old => ({ ...old, [key]: value }));
  async function submit(event: FormEvent) {
    event.preventDefault(); if (busy.current) return; busy.current = true; setPending(true); setError(undefined);
    try { if (initial) await api.updateCourse(initial, draft); else await api.createCourse(draft); saved(); }
    catch (failure) { setError(failure); } finally { busy.current = false; setPending(false); }
  }
  return <form onSubmit={submit} noValidate aria-label={initial ? 'Ders güncelle' : 'Ders oluştur'} aria-busy={pending}>
    <h2>{initial ? 'Ders güncelle' : 'Ders oluştur'}</h2><Problem error={error} />
    <fieldset disabled={pending}>
      <Input label="Ders kodu" value={draft.code} onChange={value => set('code', value)} readOnly={Boolean(initial)} />
      <Input label="Ders adı" value={draft.name} onChange={value => set('name', value)} />
      <Input label="Yerel kredi" inputMode="decimal" value={draft.local} onChange={value => set('local', value)} />
      <Input label="AKTS kredisi" inputMode="decimal" value={draft.ects} onChange={value => set('ects', value)} />
      <p>Ondalık değerlerde nokta kullanın. Yerel kredi ve AKTS ayrı kaydedilir.</p>
      <ReferenceSelect api={api} kind="department" value={draft.department} onChange={value => set('department', value)} />
      <StatusInput value={draft.state} onChange={value => set('state', value)} />
      <button type="submit">{pending ? 'Kaydediliyor…' : 'Dersi kaydet'}</button>
    </fieldset>
  </form>;
}
function CourseEdit({ api, id, saved }: { api: SisApi; id: number; saved: () => void }) {
  const load = useCallback((signal: AbortSignal) => api.course(id, signal), [api, id]); const [state, retry] = useResource(load);
  return state.kind === 'ready' ? <CourseForm key={id} api={api} initial={state.data} saved={saved} /> : <ResourceMessage state={state} retry={retry} />;
}
export function Courses({ api }: { api: SisApi }) {
  const load = useCallback((signal: AbortSignal) => api.courses(signal), [api]); const [state, retry] = useResource(load);
  const [editing, setEditing] = useState<number | null>(null); const [notice, setNotice] = useState(''); const [version, setVersion] = useState(0);
  const saved = () => { setNotice('Ders kaydedildi.'); setEditing(null); setVersion(value => value + 1); retry(); };
  return <section aria-label="Ders yönetimi"><p role="status">{notice}</p>
    <CourseList heading="Dersler" state={state.kind === 'ready' ? courseList(state.data) : state.kind === 'loading' ? { status: 'loading' } : { status: 'error', message: 'Dersler yüklenemedi.' }} onRetry={retry} />
    {state.kind === 'error' && <Problem error={state.error} />}
    <button onClick={retry}>Dersleri yenile</button> <button onClick={() => { setEditing(null); setVersion(value => value + 1); }}>Yeni ders</button>
    {state.kind === 'ready' && <div className="mvp-field"><label htmlFor="edit-course">Düzenlenecek ders</label><select id="edit-course" value={editing ?? ''} onChange={event => setEditing(event.target.value ? Number(event.target.value) : null)}><option value="">Yeni ders oluştur</option>{state.data.map(row => <option key={row.id} value={row.id}>{row.code} — {row.name}</option>)}</select></div>}
    {editing === null ? <CourseForm key={'new-' + version} api={api} saved={saved} /> : <CourseEdit key={editing} api={api} id={editing} saved={saved} />}
  </section>;
}
export function Offerings({ api }: { api: SisApi }) {
  const load = useCallback((signal: AbortSignal) => api.courses(signal), [api]); const [courses, retry] = useResource(load);
  const [draft, setDraft] = useState<OfferingDraft>({ course: '', term: '', instructor: '', seats: '', opens: '', closes: '', state: 'ACTIVE' });
  const catalogLoad = useCallback((signal: AbortSignal) => api.offerings(signal), [api]); const [catalog, refreshCatalog] = useResource(catalogLoad);
  const [lookup, setLookup] = useState(''); const [row, setRow] = useState<Offering | null>(null); const [notice, setNotice] = useState('');
  const [error, setError] = useState<unknown>(); const [pending, setPending] = useState(false); const busy = useRef(false);
  const set = <K extends keyof OfferingDraft>(key: K, value: OfferingDraft[K]) => setDraft(old => ({ ...old, [key]: value }));
  async function act(event: FormEvent, create: boolean) {
    event.preventDefault(); if (busy.current) return; busy.current = true; setPending(true); setError(undefined); setRow(null); setNotice('');
    try { setRow(create ? await api.createOffering(draft) : await api.offering(lookup)); setNotice(create ? 'Ders açılışı kaydedildi.' : 'Ders açılışı yüklendi.'); if (create) refreshCatalog(); }
    catch (failure) { setError(failure); } finally { busy.current = false; setPending(false); }
  }
  return <section aria-labelledby="offerings-title"><h1 id="offerings-title">Ders açılışları</h1>
    <ResourceMessage state={catalog} retry={refreshCatalog} />
    {catalog.kind === 'ready' && (catalog.data.length ? <ul aria-label="Ders açılışı listesi">{catalog.data.map(item => <li key={item.id}>#{item.id} — Ders #{item.course} — Dönem #{item.term} — {item.state}</li>)}</ul> : <p>Ders açılışı bulunamadı.</p>)}
    <Problem error={error} /><p role="status">{notice}</p>
    <form onSubmit={event => void act(event, false)} noValidate aria-label="Ders açılışı oku"><fieldset disabled={pending}>
      <Input label="Ders açılışı kimliği" inputMode="numeric" value={lookup} onChange={setLookup} /><button type="submit">Getir</button>
    </fieldset></form>
    {row && <dl aria-label="Ders açılışı sonucu">{[['Kimlik', row.id], ['Ders', row.course], ['Dönem', row.term], ['Öğretim görevlisi', row.instructor], ['Kontenjan', row.seats], ['Başlangıç', row.opens], ['Bitiş', row.closes], ['Durum', row.state]].map(([name, value]) => <div key={name}><dt>{name}</dt><dd>{value}</dd></div>)}</dl>}
    <ResourceMessage state={courses} retry={retry} />
    <form onSubmit={event => void act(event, true)} noValidate aria-label="Ders açılışı oluştur"><h2>Ders açılışı oluştur</h2><fieldset disabled={pending || courses.kind !== 'ready'}>
      <div className="mvp-field"><label htmlFor="offering-course">Aktif ders</label><select id="offering-course" value={draft.course} onChange={event => set('course', event.target.value)} required><option value="">Ders seçin</option>{courses.kind === 'ready' && courses.data.filter(course => course.state === 'ACTIVE').map(course => <option value={course.id} key={course.id}>{course.code} — {course.name}</option>)}</select></div>
      <ReferenceSelect api={api} kind="term" value={draft.term} onChange={value => set('term', value)} />
      <ReferenceSelect api={api} kind="instructor" value={draft.instructor} onChange={value => set('instructor', value)} />
      <Input label="Kontenjan" inputMode="numeric" value={draft.seats} onChange={value => set('seats', value)} />
      <Input label="Kayıt başlangıcı (saat dilimi içeren ISO-8601)" value={draft.opens} onChange={value => set('opens', value)} />
      <Input label="Kayıt bitişi (saat dilimi içeren ISO-8601)" value={draft.closes} onChange={value => set('closes', value)} />
      <p>Saat dilimini açıkça belirtin: Z veya +03:00. Tarih aralığını sunucu doğrular.</p>
      <StatusInput value={draft.state} onChange={value => set('state', value)} /><button type="submit">{pending ? 'İşleniyor…' : 'Ders açılışını kaydet'}</button>
    </fieldset></form>
  </section>;
}
export function Enrollments({ api, admin }: { api: SisApi; admin: boolean }) {
  const ownLoad = useCallback((signal: AbortSignal) => api.myEnrollments(signal), [api]);
  // Separate components ensure ADMIN never calls the Student-only own-list operation.
  return admin ? <AdminEnrollment api={api} /> : <StudentEnrollment api={api} load={ownLoad} />;
}
function StudentEnrollment({ api, load }: { api: SisApi; load: (signal: AbortSignal) => ReturnType<SisApi['myEnrollments']> }) {
  const [state, retry] = useResource(load);
  return <section><h1>Kayıtlarım</h1><EnrollmentForm api={api} saved={retry} />
    <ResourceMessage state={state} retry={retry} />
    {state.kind === 'ready' && (state.data.length ? <ul aria-label="Kendi kayıtlarım">{state.data.map(row => <li key={row.id}>Kayıt #{row.id} — Ders açılışı #{row.offering}</li>)}</ul> : <p>Henüz kaydınız yok.</p>)}
    <button onClick={retry}>Kayıtlarımı yenile</button>
  </section>;
}
function AdminEnrollment({ api }: { api: SisApi }) {
  const load = useCallback((signal: AbortSignal) => api.students(signal), [api]); const [students, retry] = useResource(load);
  return <section><h1>Öğrenci adına kayıt</h1><ResourceMessage state={students} retry={retry} />
    {students.kind === 'ready' && <EnrollmentForm api={api} students={students.data} saved={() => {}} />}
    <p>Genel yönetici kayıt listesi bu sürümde sunulmaz.</p>
  </section>;
}
function EnrollmentForm({ api, students, saved }: { api: SisApi; students?: Student[]; saved: () => void }) {
  const [offering, setOffering] = useState(''); const [owner, setOwner] = useState(''); const [notice, setNotice] = useState('');
  const [error, setError] = useState<unknown>(); const [pending, setPending] = useState(false); const busy = useRef(false);
  async function submit(event: FormEvent) {
    event.preventDefault(); if (busy.current) return; busy.current = true; setPending(true); setError(undefined); setNotice('');
    try { const row = students ? await api.enrollFor(owner, offering) : await api.enroll(offering); setNotice('Kayıt oluşturuldu: #' + row.id + ' — Öğrenci #' + row.owner); saved(); }
    catch (failure) { setError(failure); } finally { busy.current = false; setPending(false); }
  }
  return <form onSubmit={submit} noValidate aria-label="Kayıt oluştur" aria-busy={pending}>
    <p>Sunucunun yetkinize göre sunduğu ders açılışlarından seçin. Kayıt koşulları işlem sırasında tekrar kontrol edilir.</p>
    <Problem error={error} /><p role="status">{notice}</p><fieldset disabled={pending}>
      {students && <div className="mvp-field"><label htmlFor="enrollment-student">Öğrenci</label><select id="enrollment-student" value={owner} onChange={event => setOwner(event.target.value)} required><option value="">Öğrenci seçin</option>{students.map(row => <option key={row.id} value={row.id}>{row.number} — {row.given} {row.family} — {row.state === 'ACTIVE' ? 'Aktif' : 'Pasif'}</option>)}</select></div>}
      <ReferenceSelect api={api} kind="offering" value={offering} onChange={setOffering} />
      <button type="submit">{pending ? 'Kayıt işleniyor…' : 'Kayıt oluştur'}</button>
    </fieldset>
  </form>;
}

import { useEffect, useRef, useState } from 'react';
import { LoginView } from './auth/LoginView';
import { SessionPanel } from './auth/SessionPanel';
import type { AuthUser, LoginCredentials } from './auth/authTypes';
import { RoleNavBar } from './navigation/RoleNavBar';
import { canAccessRoute, type NavItem } from './navigation/navConfig';
import { ApiProblem, SisApi, errorText, type Login } from './api/sis';
import { Courses, Enrollments, Offerings, Students } from './mvp/Management';
import { InstructorGradesWorkspace } from './instructor/InstructorGradesWorkspace';
import { StudentGradesView } from './student/StudentGradesView';
import './auth/auth.css';
import './mvp/mvp.css';

const ITEMS: readonly NavItem[] = [
  { id: 'home', label: 'Ana sayfa', path: '/', allowedRoles: ['admin', 'student', 'instructor'] },
  { id: 'students', label: 'Öğrenciler', path: '/students', allowedRoles: ['admin'] },
  { id: 'courses', label: 'Dersler', path: '/courses', allowedRoles: ['admin'] },
  { id: 'offerings', label: 'Ders açılışları', path: '/offerings', allowedRoles: ['admin'] },
  { id: 'instructor-grades', label: 'Not yönetimi', path: '/instructor/grades', allowedRoles: ['instructor'] },
  { id: 'student-grades', label: 'Notlarım', path: '/me/grades', allowedRoles: ['student'] },
  { id: 'enrollments', label: 'Kayıt işlemleri', path: '/enrollments', allowedRoles: ['admin', 'student'] },
];
type Live = { login: Login; api: SisApi; abort: AbortController; expires: number; gradeFetch: typeof fetch };
const pathFromHash = () => window.location.hash.slice(1) || '/';
export default function MvpApp() {
  const [live, setLive] = useState<Live | null>(null); const [path, setPath] = useState(pathFromHash);
  const [status, setStatus] = useState<'idle' | 'submitting' | 'error' | 'session-expired'>('idle');
  const [notice, setNotice] = useState(''); const [loginError, setLoginError] = useState<string | null>(null); const [loggingOut, setLoggingOut] = useState(false);
  const active = useRef<Live | null>(null); const loginAbort = useRef<AbortController | null>(null); const generation = useRef(0);
  const navigate = (next: string) => { window.location.hash = next; setPath(next); };
  function expire() {
    generation.current++; active.current?.abort.abort(); active.current = null; setLive(null); setLoggingOut(false);
    setStatus('session-expired'); setNotice('Oturumunuz sona erdi veya sunucu tarafından iptal edildi. Tekrar giriş yapın.');
  }
  useEffect(() => {
    const changed = () => setPath(pathFromHash()); window.addEventListener('hashchange', changed);
    return () => { window.removeEventListener('hashchange', changed); generation.current++; loginAbort.current?.abort(); active.current?.abort.abort(); };
  }, []);
  useEffect(() => {
    if (!live) return;
    const check = () => { if (Date.now() >= live.expires && active.current === live) expire(); };
    const timer = window.setTimeout(check, Math.max(0, live.expires - Date.now()));
    document.addEventListener('visibilitychange', check);
    return () => { clearTimeout(timer); document.removeEventListener('visibilitychange', check); };
  }, [live]);
  async function login(credentials: LoginCredentials) {
    loginAbort.current?.abort(); const abort = new AbortController(); loginAbort.current = abort;
    const current = ++generation.current; const started = Date.now(); setStatus('submitting'); setLoginError(null); setNotice('');
    try {
      const result = await new SisApi({ signal: abort.signal }).login(credentials.identifier, credentials.password);
      if (current !== generation.current || abort.signal.aborted) return;
      const sessionAbort = new AbortController();
      const gradeFetch: typeof fetch = async (input, init) => {
        const response = await fetch(input, { ...init, signal: sessionAbort.signal });
        if (response.status === 401 && current === generation.current) expire();
        return response;
      };
      const next: Live = { gradeFetch, login: result, abort: sessionAbort, expires: started + result.lifetime * 1000,
        api: new SisApi({ token: result.token, signal: sessionAbort.signal, onUnauthorized: () => { if (current === generation.current) expire(); } }) };
      active.current = next; setLive(next); setStatus('idle'); navigate('/');
    } catch (failure) {
      if (current !== generation.current || abort.signal.aborted) return;
      setStatus('error'); setLoginError('Giriş başarısız.');
      if (!(failure instanceof ApiProblem) || failure.status !== 401) setNotice(errorText(failure));
    }
  }
  async function logout() {
    const session = active.current; if (!session || loggingOut) return; setLoggingOut(true);
    let unconfirmed = false;
    try { await session.api.logout(); }
    catch (failure) { unconfirmed = !(failure instanceof ApiProblem && failure.status === 401); }
    finally {
      if (active.current !== session) return;
      generation.current++; session.abort.abort(); active.current = null; setLive(null); setLoggingOut(false); setStatus('idle'); setLoginError(null);
      setNotice(unconfirmed ? 'Yerel oturum kapandı; sunucudaki iptal doğrulanamadı. Sunucu oturumu süresi dolana kadar açık kalmış olabilir.' : 'Oturum kapatıldı.');
      navigate('/');
    }
  }
  let user: AuthUser | null = null;
  if (live) {
    const role = { ADMIN: 'admin', STUDENT: 'student', INSTRUCTOR: 'instructor' } as const;
    user = { id: String(live.login.account.id), displayName: 'Hesap #' + live.login.account.id, role: role[live.login.account.role] };
  }
  return <main className="mvp" lang="tr"><a className="mvp-skip" href="#mvp-content" onClick={event => { event.preventDefault(); document.getElementById('mvp-content')?.focus(); }}>İçeriğe geç</a><header><p className="eyebrow">ÖĞRENCİ BİLGİ SİSTEMİ</p></header>
    {!live ? <>
      {notice && <p role="status">{notice}</p>}
      {status === 'session-expired' ? <SessionPanel status="session-expired" user={null} sessionNotice={notice} onLogout={() => {}} onReLogin={() => { setStatus('idle'); setNotice(''); }} /> :
        <LoginView status={status} errorMessage={loginError} onLogin={login} />}
      <p>Oturum anahtarı yalnızca bu sekmenin belleğinde tutulur. Sayfa yenilenince yeniden giriş gerekir.</p>
    </> : <>
      <SessionPanel status="authenticated" user={user} sessionNotice={null} onLogout={logout} onReLogin={() => {}} />
      {loggingOut ? <p role="status">Sunucu oturumu kapatılıyor…</p> : <>
        <RoleNavBar role={user!.role} currentPath={path} items={ITEMS} onNavigate={navigate} />
        <div id="mvp-content" tabIndex={-1} key={live.login.account.id + ':' + live.expires}>
          {!canAccessRoute(user!.role, path, ITEMS) ? <p role="alert">Bu sayfaya erişiminiz yok.</p> :
            path === '/instructor/grades' ? <InstructorGradesWorkspace authToken={live.login.token} fetchImpl={live.gradeFetch} /> :
            path === '/me/grades' ? <StudentGradesView authToken={live.login.token} fetchImpl={live.gradeFetch} /> :
            path === '/students' ? <Students api={live.api} /> : path === '/courses' ? <Courses api={live.api} /> :
            path === '/offerings' ? <Offerings api={live.api} /> : path === '/enrollments' ? <Enrollments api={live.api} admin={live.login.account.role === 'ADMIN'} /> :
            <section><h1>Ana sayfa</h1><p>Yetkili işlemlerinizi menüden seçin. Tüm işlemler sunucu tarafından doğrulanır.</p>
              <p>Ön koşul ve danışman onayı bu teslim kapsamı dışındadır.</p></section>}
        </div>
      </>}
    </>}
  </main>;
}

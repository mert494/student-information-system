import { useEffect, useMemo, useState } from 'react';
import { fetchHealth, type HealthResponse } from './api/health';
import './auth/auth.css';
import type { AuthState, UserRole } from './auth/authTypes';
import { LoginView } from './auth/LoginView';
import { SessionPanel } from './auth/SessionPanel';
import { sessionStore } from './auth/sessionStore';
import { CourseList } from './courses/CourseList';
import { CourseApiError, fetchCourses } from './courses/coursesApi';
import type { CourseListState } from './courses/CourseSummary';
import { EnrollmentView } from './enrollment';
import { ManagementView } from './management';
import { canAccessRoute, NAV_ITEMS, RoleNavBar } from './navigation';

type HealthState =
  | { kind: 'loading' }
  | { kind: 'ready'; health: HealthResponse }
  | { kind: 'error' };

export default function App() {
  const [attempt, setAttempt] = useState(0);
  const [courseAttempt, setCourseAttempt] = useState(0);
  const [state, setState] = useState<HealthState>({ kind: 'loading' });
  const [authState, setAuthState] = useState<AuthState>(() => sessionStore.getState());
  const [currentPath, setCurrentPath] = useState<string>('/');
  const [courseListState, setCourseListState] = useState<CourseListState>({ status: 'loading' });

  useEffect(() => {
    const unsubscribe = sessionStore.subscribe(({ authState: nextAuth }: { authState: AuthState }) => {
      setAuthState(nextAuth);
    });
    return unsubscribe;
  }, []);

  const isAuthenticated = authState.status === 'authenticated' && authState.user !== null;
  const activeRole: UserRole | null = isAuthenticated ? authState.user!.role : null;

  useEffect(() => {
    if (!isAuthenticated) {
      setCurrentPath('/');
      setCourseListState({ status: 'loading' });
    }
  }, [isAuthenticated]);

  const activeNavItem = useMemo(
    () => NAV_ITEMS.find((item) => item.path === currentPath) ?? null,
    [currentPath],
  );

  const hasRouteAccess = useMemo(
    () => (activeRole ? canAccessRoute(activeRole, currentPath) : false),
    [activeRole, currentPath],
  );

  const isCourseAdminRoute = isAuthenticated && activeRole === 'admin' && currentPath === '/courses';

  useEffect(() => {
    if (!isCourseAdminRoute) {
      return;
    }

    const controller = new AbortController();
    let active = true;
    setCourseListState({ status: 'loading' });

    void fetchCourses({
      role: activeRole,
      signal: controller.signal,
    })
      .then((courses) => {
        if (!active || controller.signal.aborted) return;
        setCourseListState({ status: 'success', courses });
      })
      .catch((err: unknown) => {
        if (!active || controller.signal.aborted) return;
        const message =
          err instanceof CourseApiError
            ? err.message
            : 'Ders listesi şu anda yüklenemiyor.';
        setCourseListState({ status: 'error', message });
      });

    return () => {
      active = false;
      controller.abort();
    };
  }, [isCourseAdminRoute, activeRole, courseAttempt]);

  useEffect(() => {
    const controller = new AbortController();
    let active = true;
    setState({ kind: 'loading' });
    const timeout = window.setTimeout(() => {
      controller.abort();
      if (active) setState({ kind: 'error' });
    }, 5_000);
    void fetchHealth(controller.signal)
      .then((health) => {
        window.clearTimeout(timeout);
        if (active && !controller.signal.aborted) setState({ kind: 'ready', health });
      })
      .catch(() => {
        window.clearTimeout(timeout);
        if (active) setState({ kind: 'error' });
      });
    return () => {
      active = false;
      window.clearTimeout(timeout);
      controller.abort();
    };
  }, [attempt]);

  const showLogin =
    authState.status === 'idle' ||
    authState.status === 'submitting' ||
    authState.status === 'error';

  const showSessionPanel =
    authState.status === 'authenticated' ||
    authState.status === 'session-expired';

  return (
    <main className="auth-shell" lang="tr">
      <div style={{ width: '100%', maxWidth: 640, display: 'grid', gap: 16 }}>
        {showLogin && (
          <LoginView
            status={authState.status}
            errorMessage={authState.errorMessage}
            onLogin={async (credentials) => {
              await sessionStore.login(credentials);
            }}
            onClearError={() => sessionStore.clearToLogin()}
          />
        )}

        {showSessionPanel && (
          <SessionPanel
            status={authState.status}
            user={authState.user}
            sessionNotice={authState.sessionNotice}
            onLogout={() => sessionStore.logout()}
            onReLogin={() => sessionStore.clearToLogin()}
          />
        )}

        {isAuthenticated && activeRole && (
          <>
            <RoleNavBar
              role={activeRole}
              currentPath={currentPath}
              onNavigate={(path) => setCurrentPath(path)}
            />

            <section aria-labelledby="route-view-title">
              {hasRouteAccess ? (
                currentPath === '/courses' && activeRole === 'admin' ? (
                  <CourseList
                    state={courseListState}
                    heading={activeNavItem?.label ?? 'Dersler'}
                    onRetry={() => setCourseAttempt((prev) => prev + 1)}
                  />
                ) : currentPath === '/management' && activeRole === 'admin' ? (
                  <ManagementView role={activeRole} />
                ) : currentPath === '/enrollment' && activeRole === 'student' ? (
                  <EnrollmentView
                    role={activeRole}
                    studentId={authState.user?.id}
                  />
                ) : (
                  <>
                    <h2 id="route-view-title">{activeNavItem?.label ?? 'Görünüm'}</h2>
                    <p role="status">Aktif rota: {currentPath}</p>
                  </>
                )
              ) : (
                <>
                  <h2 id="route-view-title">Erişim Engellendi</h2>
                  <p role="alert">
                    Bu sayfaya ({currentPath}) erişim yetkiniz bulunmuyor.
                  </p>
                  <button type="button" onClick={() => setCurrentPath('/')}>
                    Ana Sayfaya Dön
                  </button>
                </>
              )}
            </section>
          </>
        )}

        <section aria-labelledby="health-title">
          <h2 id="health-title">Backend connection</h2>
          {state.kind === 'loading' && <p role="status">Checking backend…</p>}
          {state.kind === 'ready' && (
            <div role="status">
              <p className="connected">Backend connected</p>
              <p>Process uptime: {state.health.uptimeSeconds} seconds</p>
            </div>
          )}
          {state.kind === 'error' && (
            <p role="alert">Backend unavailable. Start the backend and try again.</p>
          )}
          <button
            disabled={state.kind === 'loading'}
            onClick={() => setAttempt((value) => value + 1)}
          >
            Check again
          </button>
        </section>
      </div>
    </main>
  );
}
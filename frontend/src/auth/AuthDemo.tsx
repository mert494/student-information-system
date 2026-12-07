import React, { useEffect, useRef, useState } from 'react';
import './auth.css';
import {
  INITIAL_AUTH_STATE,
  type AuthState,
  type LoginCredentials,
} from './authTypes';
import { LoginView } from './LoginView';
import { SessionPanel } from './SessionPanel';

const DEMO_LOGIN_DELAY_MS = 600;

export const AuthDemo: React.FC = () => {
  const [authState, setAuthState] = useState<AuthState>(INITIAL_AUTH_STATE);
  const attempt = useRef(0);
  const pendingLogin = useRef<{ timer: number; resolve: () => void } | null>(null);

  function cancelPendingLogin() {
    const pending = pendingLogin.current;
    pendingLogin.current = null;
    if (pending) {
      window.clearTimeout(pending.timer);
      pending.resolve();
    }
  }

  useEffect(() => () => {
    attempt.current += 1;
    cancelPendingLogin();
  }, []);

  const resetSession = () => {
    attempt.current += 1;
    cancelPendingLogin();
    setAuthState(INITIAL_AUTH_STATE);
  };

  const handleLogin = async ({ identifier }: LoginCredentials) => {
    const currentAttempt = ++attempt.current;
    cancelPendingLogin();

    setAuthState({
      status: 'submitting',
      user: null,
      errorMessage: null,
      sessionNotice: null,
    });

    await new Promise<void>((resolve) => {
      const timer = window.setTimeout(() => {
        pendingLogin.current = null;
        resolve();
      }, DEMO_LOGIN_DELAY_MS);
      pendingLogin.current = { timer, resolve };
    });
    if (currentAttempt !== attempt.current) return;

    if (identifier.toLowerCase().includes('hata')) {
      setAuthState({
        status: 'error',
        user: null,
        errorMessage: 'Geçersiz kullanıcı adı/e-posta veya şifre.',
        sessionNotice: null,
      });
      return;
    }

    setAuthState({
      status: 'authenticated',
      user: {
        id: 'u-101',
        displayName: identifier,
        role: 'student',
      },
      errorMessage: null,
      sessionNotice: null,
    });
  };

  const simulateExpired = () => {
    attempt.current += 1;
    cancelPendingLogin();
    setAuthState({
      status: 'session-expired',
      user: null,
      errorMessage: null,
      sessionNotice:
        'Oturumunuzun süresi doldu. Devam etmek için yeniden giriş yapın.',
    });
  };

  return (
    <main className="auth-shell" lang="tr">
      <div style={{ width: '100%', maxWidth: 520, display: 'grid', gap: 16 }}>
        <aside className="auth-demo-notice" aria-label="Sentetik önizleme">
          <strong>Yalnızca sentetik UI önizlemesi — gerçek kimlik doğrulama yapılmaz.</strong>
          <p>Örnek değerler kullanın. Şifre doğrulanmaz; adında “hata” geçen örnekler hata durumunu gösterir.</p>
          <p>Çıkış ve süre dolumu yalnızca bu sayfanın yerel durumunu değiştirir.</p>
        </aside>
        <div
          style={{
            display: 'flex',
            flexWrap: 'wrap',
            gap: 8,
            justifyContent: 'center',
          }}
        >
          <button
            type="button"
            className="auth-button auth-button--secondary"
            onClick={resetSession}
          >
            Giriş Ekranı
          </button>
          <button
            type="button"
            className="auth-button auth-button--secondary"
            onClick={simulateExpired}
          >
            Oturum Süresini Bitir
          </button>
        </div>

        {(authState.status === 'idle' ||
          authState.status === 'submitting' ||
          authState.status === 'error') && (
          <LoginView
            status={authState.status}
            errorMessage={authState.errorMessage}
            onLogin={handleLogin}
          />
        )}

        {(authState.status === 'authenticated' ||
          authState.status === 'session-expired') && (
          <SessionPanel
            status={authState.status}
            user={authState.user}
            sessionNotice={authState.sessionNotice}
            onLogout={resetSession}
            onReLogin={resetSession}
          />
        )}
      </div>
    </main>
  );
};
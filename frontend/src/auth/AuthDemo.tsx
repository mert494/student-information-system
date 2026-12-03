import React, { useState } from 'react';
import './auth.css';
import {
  INITIAL_AUTH_STATE,
  type AuthState,
  type LoginCredentials,
} from './authTypes';
import { LoginView } from './LoginView';
import { SessionPanel } from './SessionPanel';

export const AuthDemo: React.FC = () => {
  const [authState, setAuthState] = useState<AuthState>(INITIAL_AUTH_STATE);

  const handleLogin = async ({ identifier }: LoginCredentials) => {
    setAuthState({
      status: 'submitting',
      user: null,
      errorMessage: null,
      sessionNotice: null,
    });

    await new Promise((resolve) => setTimeout(resolve, 600));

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

  const handleLogout = () => {
    setAuthState(INITIAL_AUTH_STATE);
  };

  const simulateExpired = () => {
    setAuthState({
      status: 'session-expired',
      user: null,
      errorMessage: null,
      sessionNotice:
        'Oturumunuzun süresi doldu. Devam etmek için yeniden giriş yapın.',
    });
  };

  const handleReLogin = () => {
    setAuthState(INITIAL_AUTH_STATE);
  };

  return (
    <div className="auth-shell">
      <div style={{ width: '100%', maxWidth: 520, display: 'grid', gap: 16 }}>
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
            onClick={() => setAuthState(INITIAL_AUTH_STATE)}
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
            onLogout={handleLogout}
            onReLogin={handleReLogin}
          />
        )}
      </div>
    </div>
  );
};

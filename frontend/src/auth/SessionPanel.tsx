import React, { useEffect, useRef, useState } from 'react';
import type { AuthStatus, AuthUser } from './authTypes';

export interface SessionPanelProps {
  status: AuthStatus;
  user: AuthUser | null;
  sessionNotice: string | null;
  onLogout: () => void | Promise<void>;
  onReLogin: () => void;
}

const ROLE_LABELS: Record<AuthUser['role'], string> = {
  student: 'Öğrenci',
  instructor: 'Öğretim Elemanı',
  staff: 'Öğrenci İşleri',
  admin: 'Yönetici',
};

export const SessionPanel: React.FC<SessionPanelProps> = ({
  status,
  user,
  sessionNotice,
  onLogout,
  onReLogin,
}) => {
  const heading = useRef<HTMLHeadingElement | null>(null);
  const mounted = useRef(true);
  const [isLoggingOut, setIsLoggingOut] = useState(false);

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  useEffect(() => {
    if (status === 'session-expired' || status === 'authenticated') {
      heading.current?.focus();
    }
  }, [status]);

  if (status === 'session-expired') {
    return (
      <section
        className="auth-card auth-card--expired"
        aria-labelledby="session-expired-heading"
        lang="tr"
      >
        <h1
          id="session-expired-heading"
          className="auth-title"
          ref={heading}
          tabIndex={-1}
          aria-describedby="session-expired-notice"
        >
          Oturum Süresi Doldu
        </h1>
        <p id="session-expired-notice" className="auth-subtitle">
          {sessionNotice ??
            'Güvenliğiniz için oturumunuz sonlandırıldı. İşlemlerinize devam etmek için tekrar giriş yapın.'}
        </p>

        <button
          type="button"
          className="auth-button auth-button--primary"
          onClick={onReLogin}
        >
          Tekrar Giriş Yap
        </button>
      </section>
    );
  }

  if (status !== 'authenticated' || !user) {
    return null;
  }

  const handleLogoutClick = async () => {
    if (isLoggingOut) {
      return;
    }
    setIsLoggingOut(true);
    try {
      await onLogout();
    } catch {
      // Yerel oturum temizligi ust katmanda tamamlanir.
    } finally {
      if (mounted.current) {
        setIsLoggingOut(false);
      }
    }
  };

  return (
    <section className="session-bar" aria-labelledby="session-heading" lang="tr">
      <div className="session-bar__meta">
        <h1 id="session-heading" className="auth-title" ref={heading} tabIndex={-1}>
          Oturum bilgisi
        </h1>
        <span className="session-bar__user">{user.displayName}</span>
        <span className="session-bar__role">{ROLE_LABELS[user.role]}</span>
      </div>

      <button
        type="button"
        className="auth-button auth-button--secondary"
        aria-disabled={isLoggingOut}
        onClick={handleLogoutClick}
      >
        {isLoggingOut ? 'Çıkış yapılıyor...' : 'Çıkış Yap'}
      </button>
    </section>
  );
};
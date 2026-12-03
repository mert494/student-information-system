import React from 'react';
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
  if (status === 'session-expired') {
    return (
      <section
        className="auth-card auth-card--expired"
        aria-labelledby="session-expired-heading"
      >
        <h1 id="session-expired-heading" className="auth-title">
          Oturum Süresi Doldu
        </h1>
        <p className="auth-subtitle" role="status">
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

  return (
    <section className="session-bar" aria-label="Aktif oturum bilgisi">
      <div className="session-bar__meta">
        <span className="session-bar__user">{user.displayName}</span>
        <span className="session-bar__role">{ROLE_LABELS[user.role]}</span>
      </div>

      <button
        type="button"
        className="auth-button auth-button--secondary"
        onClick={onLogout}
      >
        Çıkış Yap
      </button>
    </section>
  );
};

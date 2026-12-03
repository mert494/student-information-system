import React, { useState } from 'react';
import type { AuthStatus, LoginCredentials } from './authTypes';

export interface LoginViewProps {
  status: AuthStatus;
  errorMessage: string | null;
  onLogin: (credentials: LoginCredentials) => void | Promise<void>;
}

export const LoginView: React.FC<LoginViewProps> = ({
  status,
  errorMessage,
  onLogin,
}) => {
  const [identifier, setIdentifier] = useState('');
  const [password, setPassword] = useState('');
  const [validationError, setValidationError] = useState<string | null>(null);

  const isSubmitting = status === 'submitting';

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();

    const trimmedId = identifier.trim();
    if (!trimmedId || !password.trim()) {
      setValidationError('Lütfen kullanıcı adı/e-posta ve şifre alanlarını doldurun.');
      return;
    }

    setValidationError(null);
    await onLogin({ identifier: trimmedId, password });
  };

  const activeError = validationError ?? errorMessage;

  return (
    <section className="auth-card" aria-labelledby="login-heading">
      <h1 id="login-heading" className="auth-title">
        Öğrenci Bilgi Sistemi Giriş
      </h1>
      <p className="auth-subtitle">
        Devam etmek için kurumsal hesabınızla oturum açın.
      </p>

      {activeError && (
        <div className="auth-alert auth-alert--error" role="alert">
          {activeError}
        </div>
      )}

      <form onSubmit={handleSubmit} className="auth-form" noValidate>
        <div className="auth-field">
          <label htmlFor="login-identifier" className="auth-label">
            E-posta veya Kullanıcı Adı
          </label>
          <input
            id="login-identifier"
            name="identifier"
            type="text"
            autoComplete="username"
            className="auth-input"
            value={identifier}
            disabled={isSubmitting}
            onChange={(e) => setIdentifier(e.target.value)}
            placeholder="ornek@universite.edu.tr"
          />
        </div>

        <div className="auth-field">
          <label htmlFor="login-password" className="auth-label">
            Şifre
          </label>
          <input
            id="login-password"
            name="password"
            type="password"
            autoComplete="current-password"
            className="auth-input"
            value={password}
            disabled={isSubmitting}
            onChange={(e) => setPassword(e.target.value)}
            placeholder="••••••••"
          />
        </div>

        <button
          type="submit"
          className="auth-button auth-button--primary"
          disabled={isSubmitting}
        >
          {isSubmitting ? 'Giriş yapılıyor...' : 'Giriş Yap'}
        </button>
      </form>
    </section>
  );
};

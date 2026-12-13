import React, { useEffect, useRef, useState } from 'react';
import type { AuthApiRequestError } from '../api/authApi';
import type { AuthStatus, LoginCredentials } from './authTypes';

const GENERIC_LOGIN_ERROR = 'Geçersiz kullanıcı adı/e-posta veya şifre.';

export interface LoginViewProps {
  status: AuthStatus;
  errorMessage: string | null;
  onLogin: (credentials: LoginCredentials) => void | Promise<void>;
  onClearError?: () => void;
}

export const LoginView: React.FC<LoginViewProps> = ({
  status,
  errorMessage,
  onLogin,
  onClearError,
}) => {
  const [identifier, setIdentifier] = useState('');
  const [password, setPassword] = useState('');
  const [validationError, setValidationError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const [submissionFailed, setSubmissionFailed] = useState(false);
  const [submissionErrorMessage, setSubmissionErrorMessage] = useState<string | null>(null);
  const submissionInFlight = useRef(false);
  const mounted = useRef(true);
  const heading = useRef<HTMLHeadingElement>(null);

  useEffect(() => {
    mounted.current = true;
    heading.current?.focus();
    return () => {
      mounted.current = false;
    };
  }, []);

  const isSubmitting = status === 'submitting' || pending;

  const clearInvalidState = () => {
    if (validationError) {
      setValidationError(null);
    }
    if (submissionFailed || submissionErrorMessage) {
      setSubmissionFailed(false);
      setSubmissionErrorMessage(null);
    }
    if (errorMessage && onClearError) {
      onClearError();
    }
  };

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (isSubmitting || submissionInFlight.current) return;

    const trimmedId = identifier.trim();
    if (!trimmedId || !password.trim()) {
      setValidationError('Lütfen kullanıcı adı/e-posta ve şifre alanlarını doldurun.');
      return;
    }

    setValidationError(null);
    setSubmissionFailed(false);
    setSubmissionErrorMessage(null);
    submissionInFlight.current = true;
    setPending(true);
    try {
      await onLogin({ identifier: trimmedId, password });
    } catch (err) {
      if (mounted.current) {
        const apiErr = err as Partial<AuthApiRequestError> | undefined;
        setSubmissionFailed(true);
        if (apiErr?.kind === 'network' || apiErr?.kind === 'server') {
          setSubmissionErrorMessage(
            apiErr.message?.trim() ||
              'Giriş işlemi şu anda tamamlanamıyor. Lütfen tekrar deneyin.',
          );
        } else {
          setSubmissionErrorMessage(GENERIC_LOGIN_ERROR);
        }
      }
    } finally {
      submissionInFlight.current = false;
      if (mounted.current) setPending(false);
    }
  };

  const activeError =
    validationError ??
    (submissionFailed
      ? submissionErrorMessage ?? GENERIC_LOGIN_ERROR
      : errorMessage
        ? GENERIC_LOGIN_ERROR
        : null);

  return (
    <section className="auth-card" aria-labelledby="login-heading" lang="tr">
      <h1 id="login-heading" className="auth-title" ref={heading} tabIndex={-1}>
        Öğrenci Bilgi Sistemi Giriş
      </h1>
      <p className="auth-subtitle">
        Devam etmek için kurumsal hesabınızla oturum açın.
      </p>

      {activeError && (
        <div id="login-error" className="auth-alert auth-alert--error" role="alert">
          {activeError}
        </div>
      )}

      <form onSubmit={handleSubmit} className="auth-form" noValidate aria-busy={isSubmitting}>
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
            readOnly={isSubmitting}
            aria-disabled={isSubmitting}
            aria-invalid={Boolean(activeError)}
            aria-describedby={activeError ? 'login-error' : undefined}
            onChange={(e) => {
              if (!isSubmitting) {
                setIdentifier(e.target.value);
                clearInvalidState();
              }
            }}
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
            readOnly={isSubmitting}
            aria-disabled={isSubmitting}
            aria-invalid={Boolean(activeError)}
            aria-describedby={activeError ? 'login-error' : undefined}
            onChange={(e) => {
              if (!isSubmitting) {
                setPassword(e.target.value);
                clearInvalidState();
              }
            }}
          />
        </div>

        <button
          type="submit"
          className="auth-button auth-button--primary"
          aria-disabled={isSubmitting}
        >
          {isSubmitting ? 'Giriş yapılıyor...' : 'Giriş Yap'}
        </button>
        <p className="auth-submission-status" role="status">
          {isSubmitting ? 'Giriş isteği işleniyor.' : ''}
        </p>
      </form>
    </section>
  );
};
import {
  loginRequest,
  logoutRequest,
  normalizeBackendRole,
  type AuthApiRequestError,
  type LoginResponse,
} from '../api/authApi';
import {
  INITIAL_AUTH_STATE,
  type AuthState,
  type AuthUser,
  type LoginCredentials,
} from './authTypes';

export interface InMemoryTokenSession {
  accessToken: string;
  tokenType: string;
  expiresAt: number;
}

export type SessionListener = (snapshot: {
  authState: AuthState;
  isAuthenticated: boolean;
}) => void;

class InMemoryAuthManager {
  private tokenSession: InMemoryTokenSession | null = null;
  private authState: AuthState = INITIAL_AUTH_STATE;
  private expiryTimer: number | null = null;
  private listeners = new Set<SessionListener>();

  subscribe(listener: SessionListener): () => void {
    this.listeners.add(listener);
    listener({
      authState: this.authState,
      isAuthenticated: this.hasValidToken(),
    });
    return () => {
      this.listeners.delete(listener);
    };
  }

  private emit(): void {
    const snapshot = {
      authState: this.authState,
      isAuthenticated: this.hasValidToken(),
    };
    this.listeners.forEach((listener) => listener(snapshot));
  }

  private clearExpiryTimer(): void {
    if (this.expiryTimer !== null) {
      window.clearTimeout(this.expiryTimer);
      this.expiryTimer = null;
    }
  }

  private scheduleExpiry(expiresAt: number): void {
    this.clearExpiryTimer();
    const remainingMs = Math.max(0, expiresAt - Date.now());
    this.expiryTimer = window.setTimeout(() => {
      this.expireSession('Oturumunuzun süresi doldu. Devam etmek için tekrar giriş yapın.');
    }, remainingMs);
  }

  hasValidToken(): boolean {
    if (!this.tokenSession) return false;
    if (Date.now() >= this.tokenSession.expiresAt) {
      return false;
    }
    return true;
  }

  getAccessToken(): string | null {
    if (!this.hasValidToken() || !this.tokenSession) {
      return null;
    }
    return this.tokenSession.accessToken;
  }

  getTokenType(): string {
    return this.tokenSession?.tokenType ?? 'Bearer';
  }

  getState(): AuthState {
    return this.authState;
  }

  private mapAccountToUser(
    response: LoginResponse,
    fallbackIdentifier: string,
  ): AuthUser {
    const rawDisplay =
      response.account.displayName?.trim() ||
      response.account.username?.trim() ||
      response.account.email?.trim() ||
      fallbackIdentifier.trim();

    const mappedRole = normalizeBackendRole(response.account.role);
    if (!mappedRole) {
      throw new Error('Desteklenmeyen hesap rolü.');
    }

    return {
      id: String(response.account.id),
      displayName: rawDisplay || String(response.account.id),
      role: mappedRole,
    };
  }

  async login(credentials: LoginCredentials): Promise<AuthUser> {
    this.clearExpiryTimer();
    this.tokenSession = null;
    this.authState = {
      status: 'submitting',
      user: null,
      errorMessage: null,
      sessionNotice: null,
    };
    this.emit();

    try {
      const response = await loginRequest(credentials);
      const expiresAt = Date.now() + response.expiresIn * 1000;
      const user = this.mapAccountToUser(response, credentials.identifier);

      this.tokenSession = {
        accessToken: response.accessToken,
        tokenType: response.tokenType,
        expiresAt,
      };
      this.scheduleExpiry(expiresAt);

      this.authState = {
        status: 'authenticated',
        user,
        errorMessage: null,
        sessionNotice: null,
      };
      this.emit();
      return user;
    } catch (error) {
      const apiErr = error as Partial<AuthApiRequestError>;
      const message =
        typeof apiErr?.message === 'string' && apiErr.message.trim()
          ? apiErr.message
          : 'Geçersiz kullanıcı adı/e-posta veya şifre.';

      this.tokenSession = null;
      this.authState = {
        status: 'error',
        user: null,
        errorMessage: message,
        sessionNotice: null,
      };
      this.emit();
      throw error;
    }
  }

  expireSession(
    notice = 'Güvenliğiniz için oturumunuz sonlandırıldı. İşlemlerinize devam etmek için tekrar giriş yapın.',
  ): void {
    this.clearExpiryTimer();
    this.tokenSession = null;
    this.authState = {
      status: 'session-expired',
      user: null,
      errorMessage: null,
      sessionNotice: notice,
    };
    this.emit();
  }

  handleUnauthorized(): void {
    this.expireSession('Oturumunuzun süresi doldu veya geçersiz hale geldi. Lütfen tekrar giriş yapın.');
  }

  clearToLogin(): void {
    this.clearExpiryTimer();
    this.tokenSession = null;
    this.authState = INITIAL_AUTH_STATE;
    this.emit();
  }

  async logout(): Promise<void> {
    const token = this.tokenSession?.accessToken ?? null;
    const tokenType = this.tokenSession?.tokenType ?? 'Bearer';

    this.clearExpiryTimer();
    this.tokenSession = null;

    try {
      await logoutRequest(token, tokenType);
    } catch {
      // Backend'e ulasilamasa bile bellek ici oturum temizlenir.
    } finally {
      this.authState = INITIAL_AUTH_STATE;
      this.emit();
    }
  }
}

export const sessionStore = new InMemoryAuthManager();
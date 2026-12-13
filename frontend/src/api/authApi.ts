import type { UserRole } from '../auth/authTypes';

export interface BackendAccount {
  id: string | number;
  role: string;
  displayName?: string;
  username?: string;
  email?: string;
}

export interface LoginResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  account: BackendAccount;
}

export interface AuthApiRequestError extends Error {
  status?: number;
  kind: 'invalid_credentials' | 'unauthorized' | 'network' | 'server';
}

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL as string | undefined)?.replace(/\/+$/, '') ?? '';

function buildApiUrl(path: string): string {
  return API_BASE_URL ? `${API_BASE_URL}${path}` : path;
}

export function normalizeBackendRole(rawRole: string): UserRole | null {
  const normalized = rawRole.trim().toLowerCase();
  if (normalized === 'admin') return 'admin';
  if (normalized === 'student') return 'student';
  if (normalized === 'instructor') return 'instructor';
  if (normalized === 'staff') return 'staff';
  return null;
}

function createAuthError(
  kind: AuthApiRequestError['kind'],
  message: string,
  status?: number,
): AuthApiRequestError {
  const err = new Error(message) as AuthApiRequestError;
  err.name = 'AuthApiRequestError';
  err.kind = kind;
  err.status = status;
  return err;
}

export async function loginRequest(credentials: {
  identifier: string;
  password: string;
}): Promise<LoginResponse> {
  let response: Response;
  try {
    response = await fetch(buildApiUrl('/api/v1/auth/login'), {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json',
      },
      body: JSON.stringify({
        identifier: credentials.identifier,
        username: credentials.identifier,
        email: credentials.identifier,
        password: credentials.password,
      }),
    });
  } catch {
    throw createAuthError(
      'network',
      'Sunucuya bağlanılamadı. Lütfen bağlantınızı kontrol edin.',
    );
  }

  if (response.status === 401) {
    throw createAuthError(
      'invalid_credentials',
      'Geçersiz kullanıcı adı/e-posta veya şifre.',
      401,
    );
  }

  if (!response.ok) {
    throw createAuthError(
      'server',
      'Giriş işlemi şu anda tamamlanamıyor. Lütfen tekrar deneyin.',
      response.status,
    );
  }

  let data: unknown;
  try {
    data = await response.json();
  } catch {
    throw createAuthError(
      'server',
      'Sunucudan geçersiz yanıt alındı.',
      response.status,
    );
  }

  const payload = data as Partial<LoginResponse>;
  const mappedRole =
    payload.account && typeof payload.account.role === 'string'
      ? normalizeBackendRole(payload.account.role)
      : null;

  if (
    typeof payload.accessToken !== 'string' ||
    !payload.accessToken.trim() ||
    typeof payload.expiresIn !== 'number' ||
    !Number.isFinite(payload.expiresIn) ||
    payload.expiresIn <= 0 ||
    !payload.account ||
    (typeof payload.account.id !== 'string' && typeof payload.account.id !== 'number') ||
    !mappedRole
  ) {
    throw createAuthError(
      'server',
      'Kimlik doğrulama yanıtı beklenen biçimde değil.',
      response.status,
    );
  }

  return {
    accessToken: payload.accessToken,
    tokenType: typeof payload.tokenType === 'string' && payload.tokenType.trim()
      ? payload.tokenType
      : 'Bearer',
    expiresIn: payload.expiresIn,
    account: {
      ...payload.account,
      role: mappedRole,
    },
  };
}

export async function logoutRequest(
  accessToken: string | null,
  tokenType = 'Bearer',
): Promise<void> {
  const headers: Record<string, string> = {
    Accept: 'application/json',
  };

  if (accessToken) {
    headers.Authorization = `${tokenType} ${accessToken}`;
  }

  try {
    const response = await fetch(buildApiUrl('/api/v1/auth/logout'), {
      method: 'POST',
      headers,
    });

    if (response.status === 401) {
      throw createAuthError('unauthorized', 'Oturum zaten sonlanmış.', 401);
    }

    if (!response.ok) {
      throw createAuthError(
        'server',
        'Çıkış isteği sunucuda tamamlanamadı.',
        response.status,
      );
    }
  } catch (error) {
    if ((error as AuthApiRequestError)?.kind) {
      throw error;
    }
    throw createAuthError(
      'network',
      'Çıkış isteği gönderilirken ağ hatası oluştu.',
    );
  }
}

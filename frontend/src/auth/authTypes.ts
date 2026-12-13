export type AuthStatus =
  | 'idle'
  | 'submitting'
  | 'authenticated'
  | 'session-expired'
  | 'error';

export type UserRole = 'student' | 'instructor' | 'staff' | 'admin';

export interface AuthUser {
  id: string;
  displayName: string;
  role: UserRole;
}

export interface LoginCredentials {
  identifier: string;
  password: string;
}

export interface AuthState {
  status: AuthStatus;
  user: AuthUser | null;
  errorMessage: string | null;
  sessionNotice: string | null;
}

export const INITIAL_AUTH_STATE: AuthState = {
  status: 'idle',
  user: null,
  errorMessage: null,
  sessionNotice: null,
};

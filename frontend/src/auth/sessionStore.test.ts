import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { sessionStore } from './sessionStore';

describe('sessionStore & authApi integration (#61)', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    sessionStore.clearToLogin();
    localStorage.clear();
    sessionStorage.clear();
  });

  afterEach(() => {
    sessionStore.clearToLogin();
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('logs in with backend contract fields without persisting tokens to storage', async () => {
    const fetchMock = vi.fn().mockResolvedValue(
      new Response(
        JSON.stringify({
          accessToken: 'secret-access-token',
          tokenType: 'Bearer',
          expiresIn: 60,
          account: {
            id: 42,
            role: 'STUDENT',
            displayName: 'Ayşe Yılmaz',
          },
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } },
      ),
    );
    vi.stubGlobal('fetch', fetchMock);

    const user = await sessionStore.login({
      identifier: 'ayse@example.edu',
      password: 'Password123!',
    });

    expect(fetchMock).toHaveBeenCalledWith(
      '/api/v1/auth/login',
      expect.objectContaining({ method: 'POST' }),
    );
    expect(user).toEqual({
      id: '42',
      displayName: 'Ayşe Yılmaz',
      role: 'student',
    });
    expect(sessionStore.getAccessToken()).toBe('secret-access-token');
    expect(sessionStore.getState().status).toBe('authenticated');
    expect(localStorage.length).toBe(0);
    expect(sessionStorage.length).toBe(0);
  });

  it('expires session automatically after expiresIn seconds', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        new Response(
          JSON.stringify({
            accessToken: 'expiring-token',
            tokenType: 'Bearer',
            expiresIn: 10,
            account: { id: 'u-1', role: 'ADMIN' },
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        ),
      ),
    );

    await sessionStore.login({ identifier: 'admin', password: 'secret' });
    expect(sessionStore.getAccessToken()).toBe('expiring-token');

    await vi.advanceTimersByTimeAsync(10_000);

    expect(sessionStore.getAccessToken()).toBeNull();
    expect(sessionStore.getState().status).toBe('session-expired');
  });

  it('handles 401 unauthorized and allows re-login', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            accessToken: 'token-1',
            tokenType: 'Bearer',
            expiresIn: 120,
            account: { id: 'u-2', role: 'INSTRUCTOR' },
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        ),
      )
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            accessToken: 'token-2',
            tokenType: 'Bearer',
            expiresIn: 120,
            account: { id: 'u-2', role: 'INSTRUCTOR' },
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        ),
      );
    vi.stubGlobal('fetch', fetchMock);

    await sessionStore.login({ identifier: 'inst', password: 'pw1' });
    sessionStore.handleUnauthorized();

    expect(sessionStore.getAccessToken()).toBeNull();
    expect(sessionStore.getState().status).toBe('session-expired');

    sessionStore.clearToLogin();
    expect(sessionStore.getState().status).toBe('idle');

    await sessionStore.login({ identifier: 'inst', password: 'pw2' });
    expect(sessionStore.getAccessToken()).toBe('token-2');
    expect(sessionStore.getState().status).toBe('authenticated');
  });

  it('calls logout endpoint and clears in-memory session', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            accessToken: 'logout-token',
            tokenType: 'Bearer',
            expiresIn: 120,
            account: { id: 'u-3', role: 'STUDENT' },
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        ),
      )
      .mockResolvedValueOnce(new Response(null, { status: 200 }));
    vi.stubGlobal('fetch', fetchMock);

    await sessionStore.login({ identifier: 'std', password: 'pw' });
    await sessionStore.logout();

    expect(fetchMock).toHaveBeenLastCalledWith(
      '/api/v1/auth/logout',
      expect.objectContaining({
        method: 'POST',
        headers: expect.objectContaining({
          Authorization: 'Bearer logout-token',
        }),
      }),
    );
    expect(sessionStore.getAccessToken()).toBeNull();
    expect(sessionStore.getState().status).toBe('idle');
  });
});
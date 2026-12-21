import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import MvpApp from './MvpApp';
import { LoginView } from './auth/LoginView';

// Component regressions only. Controlled transport is never E2E-02 evidence.
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });
const fill = () => {
  fireEvent.change(screen.getByLabelText('E-posta veya Kullanıcı Adı'), { target: { value: 'unknown-local' } });
  fireEvent.change(screen.getByLabelText('Şifre'), { target: { value: 'dummy-secret' } });
};
it.skip('clears local validation on edit and keeps an actually empty password without fake bullets', () => {
  render(<LoginView status="idle" errorMessage={null} onLogin={vi.fn()} />);
  expect(screen.getByLabelText('Şifre')).toHaveValue('');
  expect(screen.getByLabelText('Şifre')).not.toHaveAttribute('placeholder');
  fireEvent.click(screen.getByRole('button', { name: 'Giriş Yap' }));
  expect(screen.getByRole('alert')).toBeInTheDocument();
  fill(); expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  expect(screen.getByLabelText('Şifre')).toHaveAttribute('aria-invalid', 'false');
});
it.each([401, 500, 'network'])('clears parent error and matching failure notice after %s without another request', async status => {
  const request = vi.fn(async () => {
    if (status === 'network') throw new TypeError('network');
    return new Response(JSON.stringify({ code: 'UNAUTHORIZED' }), { status: Number(status) });
  });
  vi.stubGlobal('fetch', request); render(<MvpApp />); fill();
  fireEvent.click(screen.getByRole('button', { name: 'Giriş Yap' }));
  await screen.findByRole('alert');
  await waitFor(() => expect(screen.getByLabelText('Şifre')).not.toHaveAttribute('readonly'));
  expect(screen.getByLabelText('Şifre')).toHaveAttribute('aria-invalid', 'true');
  const password = screen.getByLabelText('Şifre');
  password.focus();
  fireEvent.change(screen.getByLabelText('Şifre'), { target: { value: 'edited-dummy' } });
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  expect(screen.getAllByRole('status').every(x => x.textContent === '')).toBe(true);
  expect(request).toHaveBeenCalledTimes(1);
  expect(password).toHaveAttribute('aria-invalid', 'false');
  expect(password).toHaveFocus();
});
it('preserves pending single flight and prevents credential edits', async () => {
  let release!: (response: Response) => void;
  const request = vi.fn(() => new Promise<Response>(resolve => { release = resolve; }));
  vi.stubGlobal('fetch', request); render(<MvpApp />); fill();
  const button = screen.getByRole('button', { name: 'Giriş Yap' });
  fireEvent.click(button); fireEvent.click(button);
  fireEvent.change(screen.getByLabelText('Şifre'), { target: { value: 'ignored' } });
  expect(screen.getByLabelText('Şifre')).toHaveValue('dummy-secret');
  expect(request).toHaveBeenCalledTimes(1);
  release(new Response('{}', { status: 401 })); await screen.findByRole('alert');
});

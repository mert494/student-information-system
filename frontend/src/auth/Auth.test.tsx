import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { AuthDemo } from './AuthDemo';
import { LoginView } from './LoginView';
import { SessionPanel } from './SessionPanel';

const genericError = 'Geçersiz kullanıcı adı/e-posta veya şifre.';
type User = ReturnType<typeof userEvent.setup>;

async function fillCredentials(user: User, identifier = 'sample.user', password = 'demo-password') {
  await user.type(screen.getByLabelText(/e-posta veya kullanıcı adı/i), identifier);
  await user.type(screen.getByLabelText(/^şifre$/i), password);
}

function deferred() {
  let resolve!: () => void;
  const promise = new Promise<void>((done) => { resolve = done; });
  return { promise, resolve };
}

describe('Auth / Session UI (#61)', () => {
  it('focuses the Turkish login heading and labels both inputs', () => {
    render(<LoginView status="idle" errorMessage={null} onLogin={vi.fn()} />);
    const heading = screen.getByRole('heading', { name: /öğrenci bilgi sistemi giriş/i });
    expect(heading).toHaveFocus();
    expect(heading.closest('section')).toHaveAttribute('lang', 'tr');
    expect(screen.getByLabelText(/e-posta veya kullanıcı adı/i)).toHaveAttribute('autocomplete', 'username');
    expect(screen.getByLabelText(/^şifre$/i)).toHaveAttribute('autocomplete', 'current-password');
  });

  it('shows a validation message when fields are empty', async () => {
    const user = userEvent.setup();
    const onLogin = vi.fn();
    render(<LoginView status="idle" errorMessage={null} onLogin={onLogin} />);
    await user.click(screen.getByRole('button', { name: /giriş yap$/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/kullanıcı adı\/e-posta ve şifre/i);
    expect(onLogin).not.toHaveBeenCalled();
    expect(screen.getByLabelText(/^şifre$/i)).toHaveAttribute('aria-invalid', 'true');
  });

  it('rejects a whitespace-only password', async () => {
    const user = userEvent.setup();
    const onLogin = vi.fn();
    render(<LoginView status="idle" errorMessage={null} onLogin={onLogin} />);
    await fillCredentials(user, 'sample.user', '   ');
    await user.click(screen.getByRole('button', { name: /giriş yap$/i }));
    expect(screen.getByRole('alert')).toBeInTheDocument();
    expect(onLogin).not.toHaveBeenCalled();
  });

  it('submits valid credentials with Enter from the password field', async () => {
    const user = userEvent.setup();
    const onLogin = vi.fn();
    render(<LoginView status="idle" errorMessage={null} onLogin={onLogin} />);
    await fillCredentials(user);
    await user.keyboard('{Enter}');
    expect(onLogin).toHaveBeenCalledExactlyOnceWith({
      identifier: 'sample.user', password: 'demo-password',
    });
  });

  it('trims the identifier while preserving every password character', async () => {
    const user = userEvent.setup();
    const onLogin = vi.fn();
    render(<LoginView status="idle" errorMessage={null} onLogin={onLogin} />);
    await fillCredentials(user, '  sample.user  ', '  demo pass  ');
    await user.click(screen.getByRole('button', { name: /giriş yap$/i }));
    expect(onLogin).toHaveBeenCalledExactlyOnceWith({
      identifier: 'sample.user', password: '  demo pass  ',
    });
  });

  it('renders a generic server error without leaking the supplied account detail', () => {
    render(<LoginView status="error" errorMessage="Account sample.user does not exist" onLogin={vi.fn()} />);
    expect(screen.getByRole('alert')).toHaveTextContent(genericError);
    expect(screen.queryByText(/does not exist/i)).not.toBeInTheDocument();
    expect(screen.getByLabelText(/^şifre$/i)).toHaveAccessibleDescription(genericError);
  });

  it('handles a rejected login callback with the same generic error', async () => {
    const user = userEvent.setup();
    const onLogin = vi.fn().mockRejectedValue(new Error('Private server diagnostic'));
    render(<LoginView status="idle" errorMessage={null} onLogin={onLogin} />);
    await fillCredentials(user);
    await user.click(screen.getByRole('button', { name: /giriş yap$/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent(genericError);
    expect(screen.queryByText(/private server diagnostic/i)).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /giriş yap$/i })).toHaveAttribute('aria-disabled', 'false');
  });

  it('preserves focus and prevents duplicate clicks and Enter submissions while pending', async () => {
    const user = userEvent.setup();
    const pending = deferred();
    const onLogin = vi.fn(() => pending.promise);
    render(<LoginView status="idle" errorMessage={null} onLogin={onLogin} />);
    await fillCredentials(user);
    const button = screen.getByRole('button', { name: /giriş yap$/i });
    await user.click(button);

    expect(button).toHaveFocus();
    expect(button).not.toBeDisabled();
    expect(button).toHaveAttribute('aria-disabled', 'true');
    expect(button).toHaveTextContent('Giriş yapılıyor...');
    expect(screen.getByLabelText(/^şifre$/i)).toHaveAttribute('readonly');
    expect(screen.getByLabelText(/^şifre$/i)).not.toBeDisabled();
    expect(screen.getByRole('status')).toHaveTextContent('Giriş isteği işleniyor.');
    await user.dblClick(button);
    await user.keyboard('{Enter}');
    expect(onLogin).toHaveBeenCalledTimes(1);

    await act(async () => pending.resolve());
    expect(button).toHaveFocus();
    expect(button).toHaveTextContent('Giriş Yap');
    expect(button).toHaveAttribute('aria-disabled', 'false');
    expect(screen.getByLabelText(/^şifre$/i)).not.toHaveAttribute('readonly');
  });

  it('retains input focus when an external submitting state arrives', async () => {
    const user = userEvent.setup();
    const onLogin = vi.fn();
    const view = render(<LoginView status="idle" errorMessage={null} onLogin={onLogin} />);
    await fillCredentials(user);
    const password = screen.getByLabelText(/^şifre$/i);
    expect(password).toHaveFocus();
    view.rerender(<LoginView status="submitting" errorMessage={null} onLogin={onLogin} />);
    expect(password).toHaveFocus();
    expect(password).toHaveAttribute('readonly');
    await user.type(password, 'ignored');
    expect(password).toHaveValue('demo-password');
    await user.click(screen.getByRole('button', { name: /giriş yapılıyor/i }));
    expect(onLogin).not.toHaveBeenCalled();
  });

  it('renders an active session, focuses its heading and triggers logout', async () => {
    const user = userEvent.setup();
    const onLogout = vi.fn();
    render(<SessionPanel status="authenticated"
      user={{ id: 'sample-1', displayName: 'Sample Student', role: 'student' }}
      sessionNotice={null} onLogout={onLogout} onReLogin={vi.fn()} />);
    const heading = screen.getByRole('heading', { name: 'Oturum bilgisi' });
    expect(heading).toHaveFocus();
    expect(heading.closest('section')).toHaveAttribute('lang', 'tr');
    expect(screen.getByText('Sample Student')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /çıkış yap/i }));
    expect(onLogout).toHaveBeenCalledTimes(1);
  });

  it('focuses the expired heading with its notice as an accessible description', async () => {
    const user = userEvent.setup();
    const onReLogin = vi.fn();
    const props = { onLogout: vi.fn(), onReLogin };
    const view = render(<SessionPanel {...props} status="authenticated"
      user={{ id: 'sample-1', displayName: 'Sample Student', role: 'student' }}
      sessionNotice={null} />);
    view.rerender(<SessionPanel {...props} status="session-expired" user={null}
      sessionNotice="Oturumunuz sona erdi." />);
    const heading = screen.getByRole('heading', { name: /oturum süresi doldu/i });
    expect(heading).toHaveFocus();
    expect(heading).toHaveAccessibleDescription('Oturumunuz sona erdi.');
    expect(heading.closest('section')).toHaveAttribute('lang', 'tr');
    await user.click(screen.getByRole('button', { name: /tekrar giriş yap/i }));
    expect(onReLogin).toHaveBeenCalledTimes(1);
  });

  it('provides an accessible default expired notice', () => {
    render(<SessionPanel status="session-expired" user={null} sessionNotice={null}
      onLogout={vi.fn()} onReLogin={vi.fn()} />);
    expect(screen.getByRole('heading', { name: /oturum süresi doldu/i }))
      .toHaveAccessibleDescription(/güvenliğiniz için oturumunuz sonlandırıldı/i);
  });

  it('does not render an active session for an idle state', () => {
    render(<SessionPanel status="idle" user={null} sessionNotice={null}
      onLogout={vi.fn()} onReLogin={vi.fn()} />);
    expect(screen.queryByRole('button', { name: /çıkış yap/i })).not.toBeInTheDocument();
  });
});

describe('Synthetic AuthDemo preview (#61)', () => {
  async function loginDemo(user: User, identifier = 'sample.user') {
    await fillCredentials(user, identifier);
    await user.click(screen.getByRole('button', { name: /giriş yap$/i }));
  }

  it('labels the simulation, handles local login/logout and restores focus without a request', async () => {
    const user = userEvent.setup();
    const fetch = vi.fn();
    vi.stubGlobal('fetch', fetch);
    render(<AuthDemo />);
    expect(screen.getByRole('main')).toHaveAttribute('lang', 'tr');
    expect(screen.getByRole('complementary', { name: 'Sentetik önizleme' }))
      .toHaveTextContent(/gerçek kimlik doğrulama yapılmaz/i);
    await loginDemo(user);
    const heading = await screen.findByRole('heading', { name: 'Oturum bilgisi' });
    // Finding the heading does not wait for its passive focus effect.
    await waitFor(() => expect(heading).toHaveFocus());
    await user.click(screen.getByRole('button', { name: /çıkış yap/i }));
    expect(screen.getByRole('heading', { name: /öğrenci bilgi sistemi giriş/i })).toHaveFocus();
    expect(screen.getByLabelText(/^şifre$/i)).toHaveValue('');
    expect(fetch).not.toHaveBeenCalled();
  });

  it('shows the synthetic generic error and can retry successfully', async () => {
    const user = userEvent.setup();
    render(<AuthDemo />);
    await loginDemo(user, 'hata.ornek');
    expect(await screen.findByRole('alert')).toHaveTextContent(genericError);
    const identifier = screen.getByLabelText(/e-posta veya kullanıcı adı/i);
    await user.clear(identifier);
    await user.type(identifier, 'sample.user');
    await user.click(screen.getByRole('button', { name: /giriş yap$/i }));
    await waitFor(() =>
      expect(screen.getByRole('heading', { name: 'Oturum bilgisi' })).toHaveFocus(),
    );
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('handles synthetic expiry and re-login with focus on the new view', async () => {
    const user = userEvent.setup();
    render(<AuthDemo />);
    await loginDemo(user);
    await screen.findByRole('heading', { name: 'Oturum bilgisi' });
    await user.click(screen.getByRole('button', { name: /oturum süresini bitir/i }));
    const expired = screen.getByRole('heading', { name: /oturum süresi doldu/i });
    expect(expired).toHaveFocus();
    expect(expired).toHaveAccessibleDescription(/yeniden giriş yapın/i);
    await user.click(screen.getByRole('button', { name: /tekrar giriş yap/i }));
    expect(screen.getByRole('heading', { name: /öğrenci bilgi sistemi giriş/i })).toHaveFocus();
  });

  it('does not resurrect a pending synthetic session after expiry', async () => {
    const user = userEvent.setup();
    render(<AuthDemo />);
    await loginDemo(user);
    await user.click(screen.getByRole('button', { name: /oturum süresini bitir/i }));
    await act(async () => { await new Promise((resolve) => window.setTimeout(resolve, 650)); });
    expect(screen.getByRole('heading', { name: /oturum süresi doldu/i })).toHaveFocus();
    expect(screen.queryByRole('heading', { name: 'Oturum bilgisi' })).not.toBeInTheDocument();
  });

  it('cancels a pending demo login when reset and allows another submission', async () => {
    const user = userEvent.setup();
    render(<AuthDemo />);
    await loginDemo(user);
    await user.click(screen.getByRole('button', { name: /giriş ekranı/i }));
    await act(async () => { await new Promise((resolve) => window.setTimeout(resolve, 650)); });
    const button = screen.getByRole('button', { name: /giriş yap$/i });
    await waitFor(() => expect(button).toHaveAttribute('aria-disabled', 'false'));
    await user.click(button);
    await waitFor(() =>
      expect(screen.getByRole('heading', { name: 'Oturum bilgisi' })).toHaveFocus(),
    );
  });

  it('cancels its pending timer when unmounted', async () => {
    const user = userEvent.setup();
    const setTimer = vi.spyOn(window, 'setTimeout');
    const clearTimer = vi.spyOn(window, 'clearTimeout');
    const view = render(<AuthDemo />);
    await loginDemo(user);
    const timerIndex = setTimer.mock.calls.findIndex((args) => args[1] === 600);
    expect(timerIndex).toBeGreaterThanOrEqual(0);
    const timer = setTimer.mock.results[timerIndex].value;
    view.unmount();
    expect(clearTimer).toHaveBeenCalledWith(timer);
  });
});

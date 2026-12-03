import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { LoginView } from './LoginView';
import { SessionPanel } from './SessionPanel';

describe('Auth / Session UI (#61)', () => {
  it('shows a validation message when fields are empty', async () => {
    const onLogin = vi.fn();
    render(<LoginView status="idle" errorMessage={null} onLogin={onLogin} />);

    fireEvent.click(screen.getByRole('button', { name: /giriş yap/i }));

    expect(
      await screen.findByRole('alert')
    ).toHaveTextContent(/kullanıcı adı\/e-posta ve şifre/i);
    expect(onLogin).not.toHaveBeenCalled();
  });

  it('submits valid credentials', async () => {
    const onLogin = vi.fn();
    render(<LoginView status="idle" errorMessage={null} onLogin={onLogin} />);

    fireEvent.change(screen.getByLabelText(/e-posta veya kullanıcı adı/i), {
      target: { value: 'azra@test.edu.tr' },
    });
    fireEvent.change(screen.getByLabelText(/şifre/i), {
      target: { value: '123456' },
    });
    fireEvent.click(screen.getByRole('button', { name: /giriş yap/i }));

    await waitFor(() => {
      expect(onLogin).toHaveBeenCalledWith({
        identifier: 'azra@test.edu.tr',
        password: '123456',
      });
    });
  });

  it('renders active session and triggers logout', () => {
    const onLogout = vi.fn();
    const onReLogin = vi.fn();

    render(
      <SessionPanel
        status="authenticated"
        user={{ id: '1', displayName: 'Azra', role: 'student' }}
        sessionNotice={null}
        onLogout={onLogout}
        onReLogin={onReLogin}
      />
    );

    expect(screen.getByText('Azra')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /çıkış yap/i }));
    expect(onLogout).toHaveBeenCalledTimes(1);
  });

  it('renders session-expired state and triggers re-login', () => {
    const onLogout = vi.fn();
    const onReLogin = vi.fn();

    render(
      <SessionPanel
        status="session-expired"
        user={null}
        sessionNotice="Oturumunuz sona erdi."
        onLogout={onLogout}
        onReLogin={onReLogin}
      />
    );

    expect(screen.getByText(/oturum süresi doldu/i)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /tekrar giriş yap/i }));
    expect(onReLogin).toHaveBeenCalledTimes(1);
  });
});

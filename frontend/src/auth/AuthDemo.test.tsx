import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { AuthDemo } from './AuthDemo';

describe('AuthDemo flow (#72)', () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('logs in a user, shows session bar, and logs back out', async () => {
    render(<AuthDemo />);

    fireEvent.change(screen.getByLabelText(/e-posta veya kullanıcı adı/i), {
      target: { value: 'azra@universite.edu.tr' },
    });
    fireEvent.change(screen.getByLabelText(/şifre/i), {
      target: { value: '123456' },
    });
    fireEvent.click(screen.getByRole('button', { name: /giriş yap/i }));

    expect(screen.getByRole('button', { name: /giriş yapılıyor/i })).toHaveAttribute(
      'aria-disabled',
      'true'
    );

    await act(async () => {
      await vi.advanceTimersByTimeAsync(600);
    });

    expect(screen.getByText('azra@universite.edu.tr')).toBeInTheDocument();
    expect(screen.getByText('Öğrenci')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /çıkış yap/i }));
    expect(screen.getByRole('heading', { name: /öğrenci bilgi sistemi giriş/i })).toBeInTheDocument();
  });

  it('shows error alert when identifier contains hata', async () => {
    render(<AuthDemo />);

    fireEvent.change(screen.getByLabelText(/e-posta veya kullanıcı adı/i), {
      target: { value: 'hata-test' },
    });
    fireEvent.change(screen.getByLabelText(/şifre/i), {
      target: { value: '123456' },
    });
    fireEvent.click(screen.getByRole('button', { name: /giriş yap/i }));

    await act(async () => {
      await vi.advanceTimersByTimeAsync(600);
    });

    expect(screen.getByRole('alert')).toHaveTextContent(
      /geçersiz kullanıcı adı\/e-posta veya şifre/i
    );
  });

  it('handles session expiry and re-login flow', () => {
    render(<AuthDemo />);

    fireEvent.click(screen.getByRole('button', { name: /oturum süresini bitir/i }));
    expect(
      screen.getByRole('heading', { name: /oturum süresi doldu/i })
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /tekrar giriş yap/i }));
    expect(
      screen.getByRole('heading', { name: /öğrenci bilgi sistemi giriş/i })
    ).toBeInTheDocument();
  });
});
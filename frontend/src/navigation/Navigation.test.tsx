import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { RoleNavBar } from './RoleNavBar';
import { canAccessRoute } from './navConfig';

describe('Role-based navigation (#63)', () => {
  it('renders only allowed navigation items for student role', () => {
    const onNavigate = vi.fn();
    render(
      <RoleNavBar
        role="student"
        currentPath="/"
        onNavigate={onNavigate}
      />
    );

    expect(screen.getByRole('button', { name: /ana sayfa/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /dersler/i })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /not girişi/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /kullanıcı yönetimi/i })).not.toBeInTheDocument();
  });

  it('renders admin navigation items and marks active route', () => {
    const onNavigate = vi.fn();
    render(
      <RoleNavBar
        role="admin"
        currentPath="/admin/users"
        onNavigate={onNavigate}
      />
    );

    const usersBtn = screen.getByRole('button', { name: /kullanıcı yönetimi/i });
    expect(usersBtn).toBeInTheDocument();
    expect(usersBtn).toHaveAttribute('aria-current', 'page');

    fireEvent.click(screen.getByRole('button', { name: /dersler/i }));
    expect(onNavigate).toHaveBeenCalledWith('/courses');
  });

  it('checks route access accurately per role', () => {
    expect(canAccessRoute(null, '/')).toBe(false);
    expect(canAccessRoute('student', '/courses')).toBe(true);
    expect(canAccessRoute('student', '/admin/users')).toBe(false);
    expect(canAccessRoute('instructor', '/grading')).toBe(true);
    expect(canAccessRoute('instructor', '/records')).toBe(false);
    expect(canAccessRoute('admin', '/admin/users')).toBe(true);
  });
});

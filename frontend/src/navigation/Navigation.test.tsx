import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { RoleNavBar } from './RoleNavBar';
import { canAccessRoute, type NavItem } from './navConfig';

describe('Role-based UI navigation (#63; final permission matrix remains with #52)', () => {
  it('renders the student menu without staff or admin items', () => {
    render(<RoleNavBar role="student" currentPath="/" onNavigate={vi.fn()} />);
    expect(screen.getByRole('button', { name: /ana sayfa/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /dersler/i })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /not girişi/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /kullanıcı yönetimi/i })).not.toBeInTheDocument();
    expect(screen.getByRole('navigation')).toHaveAttribute('lang', 'tr');
  });

  it('renders the admin menu, marks the active item and navigates with the keyboard', async () => {
    const user = userEvent.setup();
    const onNavigate = vi.fn();
    render(<RoleNavBar role="admin" currentPath="/admin/users" onNavigate={onNavigate} />);
    expect(screen.getByRole('button', { name: /kullanıcı yönetimi/i })).toHaveAttribute('aria-current', 'page');
    screen.getByRole('button', { name: /dersler/i }).focus();
    await user.keyboard('{Enter}');
    expect(onNavigate).toHaveBeenCalledWith('/courses');
  });

  it('shows staff records but not user administration', () => {
    render(<RoleNavBar role="staff" currentPath="/records" onNavigate={vi.fn()} />);
    expect(screen.getByRole('button', { name: 'Kayıt İşlemleri' })).toHaveAttribute('aria-current', 'page');
    expect(screen.getByRole('button', { name: /dersler/i })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /kullanıcı yönetimi/i })).not.toBeInTheDocument();
  });

  it('shows the configured instructor menu without staff records', () => {
    render(<RoleNavBar role="instructor" currentPath="/courses" onNavigate={vi.fn()} />);
    expect(screen.getByRole('button', { name: /dersler/i })).toHaveAttribute('aria-current', 'page');
    expect(screen.getByRole('button', { name: /not girişi/i })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Kayıt İşlemleri' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /kullanıcı yönetimi/i })).not.toBeInTheDocument();
  });

  it('allows listed routes only for their configured UI roles', () => {
    expect(canAccessRoute(null, '/')).toBe(false);
    expect(canAccessRoute('student', '/courses')).toBe(true);
    expect(canAccessRoute('student', '/admin/users')).toBe(false);
    expect(canAccessRoute('instructor', '/grading')).toBe(true);
    expect(canAccessRoute('instructor', '/records')).toBe(false);
    expect(canAccessRoute('staff', '/records')).toBe(true);
    expect(canAccessRoute('staff', '/admin/users')).toBe(false);
    expect(canAccessRoute('admin', '/admin/users')).toBe(true);
    expect(canAccessRoute('admin', '/unknown-route')).toBe(false);
  });

  it.each(['student', 'instructor', 'staff', 'admin'] as const)(
    'denies an unknown route for %s', (role) => {
      expect(canAccessRoute(role, '/anything-new')).toBe(false);
      expect(canAccessRoute(role, '/courses/unknown')).toBe(false);
    },
  );

  it('does not allow a normally listed path when the host supplies an empty menu', () => {
    expect(canAccessRoute('admin', '/courses', [])).toBe(false);
    expect(canAccessRoute(null, '/anything-new')).toBe(false);
  });

  it('respects an explicit host-provided menu without granting other paths', async () => {
    const user = userEvent.setup();
    const onNavigate = vi.fn();
    const items: readonly NavItem[] = [
      { id: 'example', label: 'Örnek', path: '/preview', allowedRoles: ['staff'] },
    ];
    render(<RoleNavBar role="staff" currentPath="/preview" items={items} onNavigate={onNavigate} />);
    expect(canAccessRoute('staff', '/preview', items)).toBe(true);
    expect(canAccessRoute('student', '/preview', items)).toBe(false);
    expect(canAccessRoute('staff', '/courses', items)).toBe(false);
    await user.click(screen.getByRole('button', { name: 'Örnek' }));
    expect(onNavigate).toHaveBeenCalledWith('/preview');
  });

  it('renders no navigation without a role or authorized menu items', () => {
    const view = render(<RoleNavBar role={null} currentPath="/" onNavigate={vi.fn()} />);
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
    view.rerender(<RoleNavBar role="student" currentPath="/" items={[]} onNavigate={vi.fn()} />);
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
  });
});

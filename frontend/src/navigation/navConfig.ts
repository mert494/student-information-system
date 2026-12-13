import type { UserRole } from '../auth/authTypes';

export interface NavItem {
  id: string;
  label: string;
  path: string;
  allowedRoles: readonly UserRole[];
}

export const NAV_ITEMS: readonly NavItem[] = [
  {
    id: 'dashboard',
    label: 'Ana Sayfa',
    path: '/',
    allowedRoles: ['student', 'instructor', 'staff', 'admin'],
  },
  {
    id: 'courses',
    label: 'Dersler',
    path: '/courses',
    allowedRoles: ['student', 'instructor', 'staff', 'admin'],
  },
  {
    id: 'enrollment',
    label: 'Ders Kaydı',
    path: '/enrollment',
    allowedRoles: ['student'],
  },
  {
    id: 'management',
    label: 'Ders ve Öğrenci Yönetimi',
    path: '/management',
    allowedRoles: ['admin'],
  },
  {
    id: 'grading',
    label: 'Not Girişi',
    path: '/grading',
    // Provisional UI visibility only; the final permission matrix belongs to #52.
    allowedRoles: ['instructor', 'staff', 'admin'],
  },
  {
    id: 'records',
    label: 'Kayıt İşlemleri',
    path: '/records',
    allowedRoles: ['staff', 'admin'],
  },
  {
    id: 'users',
    label: 'Kullanıcı Yönetimi',
    path: '/admin/users',
    allowedRoles: ['admin'],
  },
];

export function getNavItemsForRole(
  role: UserRole | null,
  items: readonly NavItem[] = NAV_ITEMS
): NavItem[] {
  if (!role) {
    return [];
  }
  return items.filter((item) => item.allowedRoles.includes(role));
}

/** UI navigation hint only. Every protected backend request still needs authorization. */
export function canAccessRoute(
  role: UserRole | null,
  path: string,
  items: readonly NavItem[] = NAV_ITEMS
): boolean {
  if (!role) {
    return false;
  }
  const matched = items.find((item) => item.path === path);
  if (!matched) {
    return false;
  }
  return matched.allowedRoles.includes(role);
}
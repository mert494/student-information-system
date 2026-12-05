import React from 'react';
import type { UserRole } from '../auth/authTypes';
import { NAV_ITEMS, getNavItemsForRole, type NavItem } from './navConfig';

export interface RoleNavBarProps {
  role: UserRole | null;
  currentPath: string;
  items?: readonly NavItem[];
  onNavigate: (path: string) => void;
}

export const RoleNavBar: React.FC<RoleNavBarProps> = ({
  role,
  currentPath,
  items = NAV_ITEMS,
  onNavigate,
}) => {
  const visibleItems = getNavItemsForRole(role, items);

  if (!role || visibleItems.length === 0) {
    return null;
  }

  return (
    <nav className="role-nav" aria-label="Rol bazlı navigasyon" lang="tr">
      <ul className="role-nav__list">
        {visibleItems.map((item) => {
          const isActive = item.path === currentPath;
          return (
            <li key={item.id} className="role-nav__item">
              <button
                type="button"
                className={`role-nav__link ${
                  isActive ? 'role-nav__link--active' : ''
                }`}
                aria-current={isActive ? 'page' : undefined}
                onClick={() => onNavigate(item.path)}
              >
                {item.label}
              </button>
            </li>
          );
        })}
      </ul>
    </nav>
  );
};

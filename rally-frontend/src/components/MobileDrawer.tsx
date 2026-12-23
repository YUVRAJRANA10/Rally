import { useEffect, type ReactNode } from 'react';
import { X } from 'lucide-react';
import { NavLink } from 'react-router';
import { BrandLogo } from './BrandLogo';

export interface NavItem {
  to: string;
  label: string;
  end?: boolean;
  icon?: ReactNode;
  badge?: number;
  badgeLabel?: string;
}

interface MobileDrawerProps {
  open: boolean;
  onClose: () => void;
  title?: string;
  items: NavItem[];
  footerActions?: React.ReactNode;
}

export function MobileDrawer({
  open,
  onClose,
  title = 'Navigation',
  items,
  footerActions,
}: MobileDrawerProps) {
  useEffect(() => {
    if (!open) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [open, onClose]);

  if (!open) return null;

  return (
    <div
      className="drawer-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label={title}
      onClick={onClose}
    >
      <div className="drawer-panel" onClick={(e) => e.stopPropagation()}>
        <div className="drawer-head">
          <BrandLogo size="sm" />
          <button
            type="button"
            className="mobile-menu-btn"
            style={{ display: 'inline-flex' }}
            onClick={onClose}
            aria-label="Close navigation menu"
          >
            <X size={20} aria-hidden="true" />
          </button>
        </div>

        <nav className="drawer-nav" aria-label={title}>
          {items.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              onClick={onClose}
              className={({ isActive }) => (isActive ? 'drawer-link active' : 'drawer-link')}
            >
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 9 }}>
                {item.icon}
                <span>{item.label}</span>
              </span>
              {typeof item.badge === 'number' && item.badge > 0 && (
                <span className="nav-badge" aria-label={`${item.badge} unread`}>
                  {item.badge > 99 ? '99+' : item.badge}
                </span>
              )}
              {item.badgeLabel && (
                <span className="chip chip-success" style={{ padding: '2px 8px', fontSize: 11 }}>
                  {item.badgeLabel}
                </span>
              )}
            </NavLink>
          ))}
        </nav>

        {footerActions && <div className="drawer-footer">{footerActions}</div>}
      </div>
    </div>
  );
}

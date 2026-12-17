import { useMemo, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { LogOut, Menu } from 'lucide-react';
import { Link, NavLink, Outlet, useNavigate } from 'react-router';
import { fetchUnreadNotificationCount } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import { getInitials } from '../utils/formatters';
import { BrandLogo } from '../components/BrandLogo';
import { ErrorBanner } from '../components/Feedback';
import { MobileDrawer, type NavItem } from '../components/MobileDrawer';

export function AppLayout() {
  const { user, isAuthenticated, isInitializing, signOut } = useAuth();
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [signOutError, setSignOutError] = useState<string | null>(null);
  const navigate = useNavigate();

  const unreadQuery = useQuery({
    queryKey: ['notifications-unread-count', user?.id ?? 'anon'],
    queryFn: ({ signal }) => fetchUnreadNotificationCount(signal),
    enabled: !isInitializing && isAuthenticated,
    staleTime: 30_000,
    retry: false,
  });

  const unreadCount = unreadQuery.data?.unreadCount ?? 0;

  const appNavItems: NavItem[] = useMemo(
    () => [
      { to: '/discover', label: 'Discover' },
      { to: '/my-rallies', label: 'My Rallies' },
      { to: '/applications', label: 'Applications' },
      { to: '/invitations', label: 'Invitations' },
      { to: '/notifications', label: 'Notifications', badge: unreadCount },
      { to: '/profile', label: 'Profile' },
    ],
    [unreadCount]
  );

  const handleSignOut = async () => {
    setDrawerOpen(false);
    setSignOutError(null);
    try {
      await signOut();
      navigate('/');
    } catch (err) {
      setSignOutError(
        err instanceof Error
          ? err.message
          : 'Could not reach Rally to sign out and clear session cookies.'
      );
    }
  };

  return (
    <div className="app-shell">
      <header className="app-header">
        <div className="container header-inner">
          <div className="header-left">
            <Link to="/discover" aria-label="Rally Discover">
              <BrandLogo size="sm" />
            </Link>
            <nav className="nav-links" aria-label="Signed-in navigation">
              {appNavItems.map((item) => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  className={({ isActive }) => (isActive ? 'nav-link active' : 'nav-link')}
                >
                  <span>{item.label}</span>
                  {typeof item.badge === 'number' && item.badge > 0 && (
                    <span className="nav-badge" aria-label={`${item.badge} unread`}>
                      {item.badge > 99 ? '99+' : item.badge}
                    </span>
                  )}
                </NavLink>
              ))}
            </nav>
          </div>

          <div className="header-actions">
            <Link to="/rallies/new" className="btn btn-primary btn-sm desktop-only">
              Start a Rally
            </Link>
            {user && (
              <Link
                to="/profile"
                className="avatar-initials desktop-only"
                title={user.displayName}
                aria-label={`Profile for ${user.displayName}`}
              >
                {getInitials(user.displayName)}
              </Link>
            )}
            <button
              type="button"
              onClick={handleSignOut}
              className="btn-text desktop-only"
              title="Sign Out"
              aria-label="Sign Out"
            >
              <LogOut size={16} aria-hidden="true" />
              <span>Sign Out</span>
            </button>

            <button
              type="button"
              className="mobile-menu-btn"
              onClick={() => setDrawerOpen(true)}
              aria-label="Open application menu"
            >
              <Menu size={20} aria-hidden="true" />
            </button>
          </div>
        </div>
      </header>

      <MobileDrawer
        open={drawerOpen}
        onClose={() => setDrawerOpen(false)}
        title="Signed-in navigation"
        items={appNavItems}
        footerActions={
          <>
            {user && (
              <div style={{ fontSize: 13.5, color: 'var(--ink-muted)' }}>
                Signed in as <strong>{user.displayName}</strong>
              </div>
            )}
            <Link
              to="/rallies/new"
              onClick={() => setDrawerOpen(false)}
              className="btn btn-primary btn-block"
            >
              Start a Rally
            </Link>
            <button type="button" onClick={handleSignOut} className="btn btn-secondary btn-block">
              Sign Out
            </button>
          </>
        }
      />

      <main className="app-main">
        {signOutError && (
          <div className="container" style={{ paddingTop: 16 }}>
            <ErrorBanner title="Sign out incomplete" message={signOutError} onRetry={handleSignOut} />
          </div>
        )}
        <Outlet />
      </main>
    </div>
  );
}

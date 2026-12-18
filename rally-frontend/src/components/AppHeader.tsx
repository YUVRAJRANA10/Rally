import { useMemo, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { LogOut, Menu } from 'lucide-react';
import { Link, NavLink, useNavigate } from 'react-router';
import { fetchUnreadNotificationCount } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import { BrandLogo } from './BrandLogo';
import { BuilderAvatar } from './BuilderAvatar';
import { ErrorBanner } from './Feedback';
import { MobileDrawer, type NavItem } from './MobileDrawer';

export function AppHeader() {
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

  const signedInNavItems: NavItem[] = useMemo(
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

  const signedInDrawerItems: NavItem[] = useMemo(
    () => [{ to: '/', label: 'Home', end: true }, ...signedInNavItems],
    [signedInNavItems]
  );

  const signedOutDrawerItems: NavItem[] = [
    { to: '/', label: 'Home', end: true },
    { to: '/discover', label: 'Discover Rallies' },
    { to: '/signin', label: 'Sign In' },
    { to: '/signup', label: 'Create Account' },
  ];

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

  if (isInitializing) {
    return (
      <header className="app-header">
        <div className="container header-inner">
          <div className="header-left">
            <Link to="/" aria-label="Rally Home">
              <BrandLogo size="sm" />
            </Link>
            <div className="nav-links" aria-hidden="true">
              <div className="skeleton" style={{ width: 68, height: 28, borderRadius: 999 }} />
              <div className="skeleton" style={{ width: 82, height: 28, borderRadius: 999 }} />
              <div className="skeleton" style={{ width: 92, height: 28, borderRadius: 999 }} />
            </div>
          </div>
          <div className="header-actions" aria-hidden="true">
            <div className="skeleton desktop-only" style={{ width: 104, height: 32, borderRadius: 999 }} />
          </div>
        </div>
      </header>
    );
  }

  return (
    <>
      <header className={isAuthenticated ? 'app-header' : 'site-header'}>
        <div className="container header-inner">
          <div className="header-left">
            <Link to="/" aria-label="Rally Home">
              <BrandLogo size="sm" />
            </Link>

            {isAuthenticated ? (
              <nav className="nav-links" aria-label="Main navigation">
                {signedInNavItems.map((item) => (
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
            ) : (
              <nav className="nav-links" aria-label="Public navigation">
                <NavLink
                  to="/discover"
                  className={({ isActive }) => (isActive ? 'nav-link active' : 'nav-link')}
                >
                  Discover
                </NavLink>
                <a href="/#how-it-works" className="nav-link">
                  How It Works
                </a>
                <a href="/#categories" className="nav-link">
                  Categories
                </a>
              </nav>
            )}
          </div>

          <div className="header-actions">
            {isAuthenticated && user ? (
              <>
                <Link to="/rallies/new" className="btn btn-primary btn-sm desktop-only">
                  Start a Rally
                </Link>
                <Link
                  to="/profile"
                  className="header-avatar-link desktop-only"
                  title={user.username ? `${user.displayName} (@${user.username})` : user.displayName}
                  aria-label={`Profile for ${user.displayName}`}
                >
                  <BuilderAvatar
                    displayName={user.displayName}
                    avatarUrl={user.avatarUrl}
                    size="md"
                  />
                </Link>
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
              </>
            ) : (
              <>
                <Link to="/signin" className="btn btn-secondary btn-sm desktop-only">
                  Sign In
                </Link>
                <Link
                  to="/rallies/new"
                  state={{ from: '/rallies/new', reason: 'Sign in to create and host a Rally.' }}
                  className="btn btn-primary btn-sm desktop-only"
                >
                  Start a Rally
                </Link>
              </>
            )}

            <button
              type="button"
              className="mobile-menu-btn header-menu-btn"
              onClick={() => setDrawerOpen(true)}
              aria-label="Open navigation menu"
            >
              <Menu size={20} aria-hidden="true" />
            </button>
          </div>
        </div>
      </header>

      <MobileDrawer
        open={drawerOpen}
        onClose={() => setDrawerOpen(false)}
        title={isAuthenticated ? 'Signed-in navigation' : 'Public navigation'}
        items={isAuthenticated ? signedInDrawerItems : signedOutDrawerItems}
        footerActions={
          isAuthenticated ? (
            <>
              {user && (
                <div style={{ display: 'flex', alignItems: 'center', gap: 10, fontSize: 13.5, color: 'var(--ink-muted)' }}>
                  <BuilderAvatar
                    displayName={user.displayName}
                    avatarUrl={user.avatarUrl}
                    size="sm"
                  />
                  <div>
                    Signed in as <strong>{user.displayName}</strong>{' '}
                    {user.username && <span className="mono-meta">@{user.username}</span>}
                  </div>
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
          ) : (
            <Link
              to="/rallies/new"
              state={{ from: '/rallies/new', reason: 'Sign in to create and host a Rally.' }}
              onClick={() => setDrawerOpen(false)}
              className="btn btn-primary btn-block"
            >
              Start a Rally
            </Link>
          )
        }
      />

      {signOutError && (
        <div className="container" style={{ paddingTop: 16 }}>
          <ErrorBanner title="Sign out incomplete" message={signOutError} onRetry={handleSignOut} />
        </div>
      )}
    </>
  );
}

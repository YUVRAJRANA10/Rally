import { useState } from 'react';
import { Menu } from 'lucide-react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { getInitials } from '../utils/formatters';
import { BrandLogo } from '../components/BrandLogo';
import { ErrorBanner } from '../components/Feedback';
import { MobileDrawer, type NavItem } from '../components/MobileDrawer';

export function PublicLayout() {
  const { user, isAuthenticated, signOut } = useAuth();
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [signOutError, setSignOutError] = useState<string | null>(null);
  const navigate = useNavigate();
  const location = useLocation();
  const showFooter = !isAuthenticated || location.pathname === '/';

  const publicNavItems: NavItem[] = isAuthenticated
    ? [
        { to: '/discover', label: 'Discover' },
        { to: '/my-rallies', label: 'My Rallies' },
        { to: '/applications', label: 'Applications' },
        { to: '/invitations', label: 'Invitations' },
      ]
    : [{ to: '/discover', label: 'Discover' }];

  const drawerItems: NavItem[] = isAuthenticated
    ? [
        { to: '/', label: 'Home', end: true },
        { to: '/discover', label: 'Discover Rallies' },
        { to: '/my-rallies', label: 'My Rallies' },
        { to: '/applications', label: 'My Applications' },
        { to: '/invitations', label: 'Invitations' },
        { to: '/notifications', label: 'Notifications' },
        { to: '/profile', label: 'Profile' },
      ]
    : [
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

  return (
    <div className="app-shell">
      <header className="site-header">
        <div className="container header-inner">
          <div className="header-left">
            <Link to="/" aria-label="Rally Home">
              <BrandLogo />
            </Link>
            <nav className="nav-links" aria-label="Public navigation">
              {publicNavItems.map((item) => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  end={item.end}
                  className={({ isActive }) => (isActive ? 'nav-link active' : 'nav-link')}
                >
                  {item.label}
                </NavLink>
              ))}
              {!isAuthenticated && (
                <>
                  <a href="/#how-it-works" className="nav-link">
                    How It Works
                  </a>
                  <a href="/#categories" className="nav-link">
                    Categories
                  </a>
                </>
              )}
            </nav>
          </div>

          <div className="header-actions">
            {isAuthenticated && user ? (
              <>
                <Link to="/rallies/new" className="btn btn-primary desktop-only">
                  Start a Rally
                </Link>
                <Link
                  to="/profile"
                  className="avatar-initials desktop-only"
                  title={user.displayName}
                  aria-label={`Signed in as ${user.displayName}`}
                >
                  {getInitials(user.displayName)}
                </Link>
              </>
            ) : (
              <>
                <Link to="/signin" className="btn btn-secondary desktop-only">
                  Sign In
                </Link>
                <Link
                  to="/rallies/new"
                  state={{ from: '/rallies/new', reason: 'Sign in to create and host a Rally.' }}
                  className="btn btn-primary desktop-only"
                >
                  Start a Rally
                </Link>
              </>
            )}

            <button
              type="button"
              className="mobile-menu-btn"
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
        title="Public navigation"
        items={drawerItems}
        footerActions={
          isAuthenticated ? (
            <>
              <Link
                to="/rallies/new"
                onClick={() => setDrawerOpen(false)}
                className="btn btn-primary btn-block"
              >
                Start a Rally
              </Link>
              <button
                type="button"
                onClick={handleSignOut}
                className="btn btn-secondary btn-block"
              >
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

      <main className="app-main">
        {signOutError && (
          <div className="container" style={{ paddingTop: 16 }}>
            <ErrorBanner title="Sign out incomplete" message={signOutError} onRetry={handleSignOut} />
          </div>
        )}
        <Outlet />
      </main>

      {showFooter && (
        <footer className="site-footer">
          <div className="container footer-inner">
            <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
              <BrandLogo variant="mono-light" size="sm" />
              <p style={{ fontSize: 13.5, color: '#CDC6B8' }}>
                Find project teammates and build together in one focused workspace.
              </p>
            </div>
            <nav className="footer-links" aria-label="Footer navigation">
              <Link to="/discover" className="footer-link">
                Discover Rallies
              </Link>
              <a href="/#how-it-works" className="footer-link">
                How It Works
              </a>
              {isAuthenticated ? (
                <Link to="/applications" className="footer-link">
                  My Applications
                </Link>
              ) : (
                <>
                  <Link to="/signin" className="footer-link">
                    Sign In
                  </Link>
                  <Link to="/signup" className="footer-link">
                    Create Account
                  </Link>
                </>
              )}
            </nav>
          </div>
        </footer>
      )}
    </div>
  );
}

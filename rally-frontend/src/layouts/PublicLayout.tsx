import { Link, Outlet, useLocation } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { AppHeader } from '../components/AppHeader';
import { BrandLogo } from '../components/BrandLogo';

export function PublicLayout() {
  const { isAuthenticated } = useAuth();
  const location = useLocation();
  const showFooter = !isAuthenticated || location.pathname === '/';

  return (
    <div className="app-shell">
      <AppHeader />

      <main className="app-main">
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
                <>
                  <Link to="/my-rallies" className="footer-link">
                    My Rallies
                  </Link>
                  <Link to="/notifications" className="footer-link">
                    Notifications
                  </Link>
                  <Link to="/profile" className="footer-link">
                    Profile
                  </Link>
                </>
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

import { Mail } from 'lucide-react';
import { Link, Outlet, useLocation } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { AppHeader } from '../components/AppHeader';
import { BrandLogo } from '../components/BrandLogo';
import { GitHubIcon } from '../components/BrandIcons';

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
          <div className="container">
            <div className="footer-inner">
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

            <div className="footer-bottom">
              <div className="footer-maker-credit">
                <span className="footer-signature-prefix">Crafted with care by</span>{' '}
                <a
                  href="https://github.com/YUVRAJRANA10"
                  target="_blank"
                  rel="noopener noreferrer"
                  className="footer-signature-name"
                >
                  Yuvraj Singh
                </a>
                <span className="footer-credit-dot" aria-hidden="true">
                  ·
                </span>
                <span className="footer-copyright">© {new Date().getFullYear()} Rally</span>
              </div>

              <div className="footer-contact-links" aria-label="Maker links and feedback">
                <a
                  href="https://github.com/YUVRAJRANA10"
                  target="_blank"
                  rel="noopener noreferrer"
                  className="footer-pill-link"
                >
                  <GitHubIcon size={14} />
                  <span>GitHub</span>
                </a>
                <a
                  href="mailto:yuvraj.r0810@gmail.com?subject=Rally%20Feedback"
                  className="footer-pill-link is-feedback"
                >
                  <Mail size={14} aria-hidden="true" />
                  <span>Send Feedback</span>
                </a>
                <a href="mailto:yuvraj.r0810@gmail.com" className="footer-email-link">
                  yuvraj.r0810@gmail.com
                </a>
              </div>
            </div>
          </div>
        </footer>
      )}
    </div>
  );
}

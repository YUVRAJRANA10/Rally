import { ArrowLeft } from 'lucide-react';
import { Link, Outlet, useLocation } from 'react-router';
import type { AuthRedirectState } from '../auth/pendingIntent';
import { BrandLogo } from '../components/BrandLogo';

export function AuthLayout() {
  const location = useLocation();
  const state = location.state as AuthRedirectState | null;
  const backTarget = state?.from?.startsWith('/rallies/') ? state.from : '/discover';
  const backLabel = state?.from?.startsWith('/rallies/')
    ? 'Back to Rally'
    : 'Back to Discover';

  return (
    <div className="app-shell">
      <header className="auth-header">
        <Link to="/" aria-label="Rally Home">
          <BrandLogo />
        </Link>
        <Link to={backTarget} className="back-link">
          <ArrowLeft size={16} aria-hidden="true" />
          {backLabel}
        </Link>
      </header>

      <main className="auth-main">
        <Outlet />
      </main>
    </div>
  );
}

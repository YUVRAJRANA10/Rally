import { ArrowLeft } from 'lucide-react';
import { Link, Outlet, useLocation } from 'react-router';
import { isPublicRallyDetailPath, type AuthRedirectState } from '../auth/pendingIntent';
import { BrandLogo } from '../components/BrandLogo';
import { ThemePullLamp } from '../components/ThemePullLamp';

export function AuthLayout() {
  const location = useLocation();
  const state = location.state as AuthRedirectState | null;
  const hasPublicRallyBack = isPublicRallyDetailPath(state?.from);
  const backTarget = hasPublicRallyBack ? (state?.from as string) : '/discover';
  const backLabel = hasPublicRallyBack ? 'Back to Rally' : 'Back to Discover';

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
        <ThemePullLamp variant="auth" />
      </header>

      <main className="auth-main">
        <Outlet />
      </main>
    </div>
  );
}

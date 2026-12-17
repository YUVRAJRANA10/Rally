import { Navigate, Outlet, useLocation } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { getSafeAuthRedirectTarget, type AuthRedirectState } from '../auth/pendingIntent';

export function RequireAuth() {
  const { isAuthenticated, isInitializing } = useAuth();
  const location = useLocation();

  if (isInitializing) {
    return (
      <div className="container" style={{ padding: '56px 32px' }}>
        <div className="card" style={{ maxWidth: 420 }}>
          <div className="skeleton" style={{ width: '55%', height: 22 }} />
          <div className="skeleton" style={{ width: '90%', height: 14 }} />
          <div className="skeleton" style={{ width: '75%', height: 14 }} />
        </div>
      </div>
    );
  }

  if (!isAuthenticated) {
    const from = `${location.pathname}${location.search}${location.hash}`;
    const existingState = (location.state as AuthRedirectState | null) ?? undefined;
    return (
      <Navigate
        to="/signin"
        replace
        state={{
          from,
          reason: existingState?.reason,
          pendingIntent: existingState?.pendingIntent,
        } satisfies AuthRedirectState}
      />
    );
  }

  return <Outlet />;
}

export function RedirectIfAuthenticated() {
  const { isAuthenticated, isInitializing } = useAuth();
  const location = useLocation();

  if (isInitializing) {
    return null;
  }

  if (isAuthenticated) {
    const state = location.state as AuthRedirectState | null;
    const destination = getSafeAuthRedirectTarget(state?.from);
    return <Navigate to={destination} replace state={state} />;
  }

  return <Outlet />;
}

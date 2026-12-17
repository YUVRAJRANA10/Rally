import { useEffect } from 'react';
import { useNavigate } from 'react-router';
import { broadcastSessionUpdated } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { consumeOAuthReturnTo } from '../auth/pendingIntent';

export function OAuthCallbackPage() {
  const { user, isAuthenticated, isInitializing } = useAuth();
  const navigate = useNavigate();

  useEffect(() => {
    if (isInitializing) {
      return;
    }

    if (isAuthenticated && user) {
      broadcastSessionUpdated(user);
      const destination = consumeOAuthReturnTo();
      navigate(destination, { replace: true });
      return;
    }

    navigate('/signin?oauth_error=session_missing', { replace: true });
  }, [isInitializing, isAuthenticated, user, navigate]);

  return (
    <section className="auth-card" aria-label="Completing Google sign-in">
      <div>
        <h1
          style={{
            fontFamily: 'var(--font-display)',
            fontSize: 28,
            fontWeight: 800,
            lineHeight: 1.15,
          }}
        >
          Signing you in...
        </h1>
        <p style={{ fontSize: 14.5, color: 'var(--ink-muted)', marginTop: 6 }}>
          Completing your Rally session and loading your account.
        </p>
      </div>
      <div className="skeleton" style={{ width: '100%', height: 38 }} />
    </section>
  );
}

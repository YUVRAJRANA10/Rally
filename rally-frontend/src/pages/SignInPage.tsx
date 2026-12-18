import { useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router';
import { ApiError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { getSafeAuthRedirectTarget, type AuthRedirectState } from '../auth/pendingIntent';
import { ErrorBanner } from '../components/Feedback';
import { GoogleAuthButton } from '../components/GoogleAuthButton';

const OAUTH_ERROR_MESSAGES: Record<string, string> = {
  cancelled: 'Google sign-in was cancelled before finishing.',
  account_disabled: 'Your Rally account is currently disabled.',
  unverified_email: 'Your Google account must have a verified primary email address.',
  session_missing: 'Google sign-in finished, but no session cookie was received. Please try again.',
  oauth_failed: 'Unable to complete Google sign-in right now. Please try again.',
  provider_error: 'Unable to verify Google account details.',
};

export function SignInPage() {
  const { signIn } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [searchParams] = useSearchParams();
  const redirectState = location.state as AuthRedirectState | null;
  const oauthErrorCode = searchParams.get('oauth_error') ?? '';
  const oauthErrorMessage = oauthErrorCode
    ? OAUTH_ERROR_MESSAGES[oauthErrorCode] ?? 'Google sign-in could not be completed.'
    : null;

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [serverError, setServerError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const validate = (): boolean => {
    const errors: Record<string, string> = {};
    if (!email.trim()) {
      errors.email = 'Email is required.';
    } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      errors.email = 'Enter a valid email address.';
    }
    if (!password) {
      errors.password = 'Password is required.';
    }
    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setServerError(null);
    if (!validate()) return;

    setIsSubmitting(true);
    try {
      await signIn({ email: email.trim(), password });
      navigate(getSafeAuthRedirectTarget(redirectState?.from), { replace: true });
    } catch (err) {
      if (err instanceof ApiError && err.error === 'EMAIL_NOT_VERIFIED') {
        navigate('/verify-email', {
          state: {
            ...redirectState,
            email: email.trim(),
            reason: err.message,
          },
        });
        return;
      }
      if (err instanceof ApiError) {
        const mapped: Record<string, string> = {};
        for (const v of err.violations) {
          mapped[v.field] = v.message;
        }
        if (Object.keys(mapped).length > 0) {
          setFieldErrors(mapped);
        }
        setServerError(err.message);
      } else {
        setServerError('Unable to sign in right now. Please try again.');
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <section className="auth-card" aria-labelledby="signin-title">
      <div>
        <h1
          id="signin-title"
          style={{ fontFamily: 'var(--font-display)', fontSize: 32, fontWeight: 800, lineHeight: 1.1 }}
        >
          Sign in to Rally
        </h1>
        <p style={{ fontSize: 14.5, color: 'var(--ink-muted)', marginTop: 6 }}>
          Continue to your Rallies, applications, and team workspaces.
        </p>
      </div>

      {redirectState?.reason && (
        <div className="alert alert-info" role="status">
          <span>{redirectState.reason}</span>
        </div>
      )}

      {(serverError || oauthErrorMessage) && (
        <ErrorBanner title="Sign in failed" message={serverError ?? oauthErrorMessage!} />
      )}

      <GoogleAuthButton redirectFrom={redirectState?.from} />

      <form onSubmit={handleSubmit} noValidate style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
        <div className="field">
          <label className="field-label" htmlFor="signin-email">
            Email address
          </label>
          <input
            id="signin-email"
            type="email"
            autoComplete="email"
            className={`control${fieldErrors.email ? ' is-error' : ''}`}
            placeholder="you@example.com"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
          />
          {fieldErrors.email && <span className="field-error">{fieldErrors.email}</span>}
        </div>

        <div className="field">
          <div className="label-row">
            <label className="field-label" htmlFor="signin-password">
              Password
            </label>
            <Link
              to="/forgot-password"
              style={{ fontSize: 13, color: 'var(--brand-evergreen)', fontWeight: 600 }}
            >
              Forgot password?
            </Link>
          </div>
          <input
            id="signin-password"
            type="password"
            autoComplete="current-password"
            className={`control${fieldErrors.password ? ' is-error' : ''}`}
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
          />
          {fieldErrors.password && <span className="field-error">{fieldErrors.password}</span>}
        </div>

        <button type="submit" className="btn btn-primary btn-block" disabled={isSubmitting}>
          {isSubmitting ? 'Signing In...' : 'Sign In'}
        </button>
      </form>

      <p style={{ fontSize: 14, color: 'var(--ink-muted)', textAlign: 'center' }}>
        New to Rally?{' '}
        <Link
          to="/signup"
          state={redirectState}
          style={{ color: 'var(--brand-evergreen)', fontWeight: 700 }}
        >
          Create an account
        </Link>
      </p>
    </section>
  );
}

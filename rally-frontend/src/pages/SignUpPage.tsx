import { useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate } from 'react-router';
import { ApiError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { getSafeAuthRedirectTarget, type AuthRedirectState } from '../auth/pendingIntent';
import { ErrorBanner } from '../components/Feedback';
import { GoogleAuthButton } from '../components/GoogleAuthButton';

export function SignUpPage() {
  const { signUp } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const redirectState = location.state as AuthRedirectState | null;

  const [displayName, setDisplayName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [serverError, setServerError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const validate = (): boolean => {
    const errors: Record<string, string> = {};
    const trimmedName = displayName.trim();
    const trimmedEmail = email.trim();

    if (!trimmedName) {
      errors.displayName = 'Display name is required.';
    } else if (trimmedName.length < 2 || trimmedName.length > 80) {
      errors.displayName = 'Display name must be between 2 and 80 characters.';
    }

    if (!trimmedEmail) {
      errors.email = 'Email is required.';
    } else if (trimmedEmail.length > 254) {
      errors.email = 'Email must not exceed 254 characters.';
    } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
      errors.email = 'Enter a valid email address.';
    }

    if (!password) {
      errors.password = 'Password is required.';
    } else if (password.length < 8 || password.length > 72) {
      errors.password = 'Password must be between 8 and 72 characters.';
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
      const auth = await signUp({
        displayName: displayName.trim(),
        email: email.trim(),
        password,
      });
      if (auth.verificationRequired) {
        navigate('/verify-email', {
          replace: true,
          state: {
            ...redirectState,
            email: email.trim(),
            autoSent: true,
          },
        });
        return;
      }
      navigate(getSafeAuthRedirectTarget(redirectState?.from), { replace: true });
    } catch (err) {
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
        setServerError('Unable to create your account right now. Please try again.');
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <section className="auth-card" aria-labelledby="signup-title">
      <div>
        <h1
          id="signup-title"
          style={{ fontFamily: 'var(--font-display)', fontSize: 32, fontWeight: 800, lineHeight: 1.1 }}
        >
          Create your Rally account
        </h1>
        <p style={{ fontSize: 14.5, color: 'var(--ink-muted)', marginTop: 6 }}>
          Join teams, apply for open roles, or start a Rally of your own.
        </p>
      </div>

      {redirectState?.reason && (
        <div className="alert alert-info" role="status">
          <span>{redirectState.reason}</span>
        </div>
      )}

      {serverError && <ErrorBanner title="Registration failed" message={serverError} />}

      <GoogleAuthButton redirectFrom={redirectState?.from} />

      <form onSubmit={handleSubmit} noValidate style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
        <div className="field">
          <label className="field-label" htmlFor="signup-name">
            Display name
          </label>
          <input
            id="signup-name"
            type="text"
            autoComplete="name"
            className={`control${fieldErrors.displayName ? ' is-error' : ''}`}
            placeholder="Your name or handle"
            value={displayName}
            onChange={(e) => setDisplayName(e.target.value)}
            required
          />
          {fieldErrors.displayName ? (
            <span className="field-error">{fieldErrors.displayName}</span>
          ) : (
            <span className="field-hint">2–80 characters, shown to Rally teams.</span>
          )}
        </div>

        <div className="field">
          <label className="field-label" htmlFor="signup-email">
            Email address
          </label>
          <input
            id="signup-email"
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
          <label className="field-label" htmlFor="signup-password">
            Password
          </label>
          <input
            id="signup-password"
            type="password"
            autoComplete="new-password"
            className={`control${fieldErrors.password ? ' is-error' : ''}`}
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
          />
          {fieldErrors.password ? (
            <span className="field-error">{fieldErrors.password}</span>
          ) : (
            <span className="field-hint">Must be 8–72 characters.</span>
          )}
        </div>

        <button type="submit" className="btn btn-primary btn-block" disabled={isSubmitting}>
          {isSubmitting ? 'Creating Account...' : 'Create Account'}
        </button>
      </form>

      <p style={{ fontSize: 14, color: 'var(--ink-muted)', textAlign: 'center' }}>
        Already have an account?{' '}
        <Link
          to="/signin"
          state={redirectState}
          style={{ color: 'var(--brand-evergreen)', fontWeight: 700 }}
        >
          Sign in
        </Link>
      </p>
    </section>
  );
}

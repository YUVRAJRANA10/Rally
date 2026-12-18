import { useEffect, useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router';
import { ApiError } from '../api/client';
import { resendVerificationEmail, verifyEmailAccount } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import { getSafeAuthRedirectTarget, type AuthRedirectState } from '../auth/pendingIntent';
import { ErrorBanner } from '../components/Feedback';

interface VerifyLocationState extends AuthRedirectState {
  email?: string;
  autoSent?: boolean;
}

export function VerifyEmailPage() {
  const { verifyEmail, applyAuthSession } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [searchParams] = useSearchParams();
  const locationState = location.state as VerifyLocationState | null;

  const initialEmail = searchParams.get('email') || locationState?.email || '';
  const initialCode = searchParams.get('code') || '';

  const [email, setEmail] = useState(initialEmail);
  const [code, setCode] = useState(initialCode);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isResending, setIsResending] = useState(false);
  const [serverError, setServerError] = useState<string | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(
    locationState?.autoSent
      ? `We sent a 6-digit verification code to ${initialEmail || 'your email'}.`
      : null
  );

  useEffect(() => {
    if (initialEmail && !email) setEmail(initialEmail);
    if (initialCode && !code) setCode(initialCode);
  }, [initialEmail, initialCode]);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setServerError(null);
    setStatusMessage(null);

    const trimmedEmail = email.trim();
    const trimmedCode = code.trim();
    if (!trimmedEmail || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
      setServerError('Enter the email address associated with your Rally account.');
      return;
    }
    if (!/^\d{6}$/.test(trimmedCode)) {
      setServerError('Enter the 6-digit verification code from your email.');
      return;
    }

    setIsSubmitting(true);
    try {
      const auth = verifyEmail
        ? await verifyEmail({ email: trimmedEmail, code: trimmedCode })
        : await verifyEmailAccount({ email: trimmedEmail, code: trimmedCode });
      applyAuthSession?.(auth);
      navigate(getSafeAuthRedirectTarget(locationState?.from), { replace: true });
    } catch (err) {
      if (err instanceof ApiError) {
        setServerError(err.message);
      } else {
        setServerError('Unable to verify your email right now. Please try again.');
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleResend = async () => {
    setServerError(null);
    const trimmedEmail = email.trim();
    if (!trimmedEmail || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
      setServerError('Enter your email address first so we know where to send the code.');
      return;
    }
    setIsResending(true);
    try {
      const res = await resendVerificationEmail({ email: trimmedEmail });
      setStatusMessage(res.message);
    } catch (err) {
      setServerError(err instanceof Error ? err.message : 'Unable to resend code right now.');
    } finally {
      setIsResending(false);
    }
  };

  return (
    <section className="auth-card" aria-labelledby="verify-email-title">
      <div>
        <h1
          id="verify-email-title"
          style={{ fontFamily: 'var(--font-display)', fontSize: 32, fontWeight: 800, lineHeight: 1.1 }}
        >
          Verify your email
        </h1>
        <p style={{ fontSize: 14.5, color: 'var(--ink-muted)', marginTop: 6 }}>
          Enter the 6-digit code sent to your inbox to activate your Rally account.
        </p>
      </div>

      {statusMessage && (
        <div className="alert alert-success" role="status">
          <span>{statusMessage}</span>
        </div>
      )}

      {serverError && <ErrorBanner title="Verification failed" message={serverError} />}

      <form onSubmit={handleSubmit} noValidate style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
        <div className="field">
          <label className="field-label" htmlFor="verify-email-input">
            Email address
          </label>
          <input
            id="verify-email-input"
            type="email"
            autoComplete="email"
            className="control"
            placeholder="you@example.com"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
          />
        </div>

        <div className="field">
          <label className="field-label" htmlFor="verify-code-input">
            6-digit code
          </label>
          <input
            id="verify-code-input"
            type="text"
            inputMode="numeric"
            maxLength={6}
            className="control"
            placeholder="123456"
            value={code}
            onChange={(e) => setCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
            required
          />
        </div>

        <button type="submit" className="btn btn-primary btn-block" disabled={isSubmitting}>
          {isSubmitting ? 'Verifying...' : 'Verify & Continue'}
        </button>

        <button
          type="button"
          className="btn btn-secondary btn-block"
          disabled={isResending}
          onClick={handleResend}
        >
          {isResending ? 'Sending Fresh Code...' : 'Resend verification code'}
        </button>
      </form>

      <p style={{ fontSize: 14, color: 'var(--ink-muted)', textAlign: 'center' }}>
        <Link to="/signin" style={{ color: 'var(--brand-evergreen)', fontWeight: 700 }}>
          Back to Sign In
        </Link>
      </p>
    </section>
  );
}

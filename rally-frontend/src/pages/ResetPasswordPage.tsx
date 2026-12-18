import { useEffect, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router';
import { ApiError } from '../api/client';
import { resetPassword } from '../api/endpoints';
import { ErrorBanner } from '../components/Feedback';

export function ResetPasswordPage() {
  const [searchParams] = useSearchParams();
  const initialEmail = searchParams.get('email') || '';
  const initialCode = searchParams.get('code') || '';

  const [email, setEmail] = useState(initialEmail);
  const [code, setCode] = useState(initialCode);
  const [newPassword, setNewPassword] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [serverError, setServerError] = useState<string | null>(null);
  const [completedMessage, setCompletedMessage] = useState<string | null>(null);

  useEffect(() => {
    if (initialEmail && !email) setEmail(initialEmail);
    if (initialCode && !code) setCode(initialCode);
  }, [initialEmail, initialCode]);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setServerError(null);

    const trimmedEmail = email.trim();
    const trimmedCode = code.trim();
    if (!trimmedEmail || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
      setServerError('Enter a valid email address.');
      return;
    }
    if (!/^\d{6}$/.test(trimmedCode)) {
      setServerError('Enter the 6-digit code from your reset email.');
      return;
    }
    if (newPassword.length < 8 || newPassword.length > 72) {
      setServerError('New password must be between 8 and 72 characters.');
      return;
    }

    setIsSubmitting(true);
    try {
      const res = await resetPassword({
        email: trimmedEmail,
        code: trimmedCode,
        newPassword,
      });
      setCompletedMessage(res.message);
      setNewPassword('');
    } catch (err) {
      setServerError(
        err instanceof ApiError ? err.message : 'Unable to reset your password right now.'
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <section className="auth-card" aria-labelledby="reset-password-title">
      <div>
        <h1
          id="reset-password-title"
          style={{ fontFamily: 'var(--font-display)', fontSize: 32, fontWeight: 800, lineHeight: 1.1 }}
        >
          Choose a new password
        </h1>
        <p style={{ fontSize: 14.5, color: 'var(--ink-muted)', marginTop: 6 }}>
          Enter the 6-digit code from your email and your new password.
        </p>
      </div>

      {completedMessage ? (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="alert alert-success" role="status">
            <span>{completedMessage}</span>
          </div>
          <Link to="/signin" className="btn btn-primary btn-block">
            Continue to Sign In
          </Link>
        </div>
      ) : (
        <>
          {serverError && <ErrorBanner title="Password reset failed" message={serverError} />}

          <form onSubmit={handleSubmit} noValidate style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            <div className="field">
              <label className="field-label" htmlFor="reset-email">
                Email address
              </label>
              <input
                id="reset-email"
                type="email"
                autoComplete="email"
                className="control"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                required
              />
            </div>

            <div className="field">
              <label className="field-label" htmlFor="reset-code">
                6-digit reset code
              </label>
              <input
                id="reset-code"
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

            <div className="field">
              <label className="field-label" htmlFor="reset-new-password">
                New password
              </label>
              <input
                id="reset-new-password"
                type="password"
                autoComplete="new-password"
                className="control"
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                required
              />
              <span className="field-hint">8–72 characters. Signing in will revoke older sessions.</span>
            </div>

            <button type="submit" className="btn btn-primary btn-block" disabled={isSubmitting}>
              {isSubmitting ? 'Updating Password...' : 'Update Password'}
            </button>
          </form>

          <p style={{ fontSize: 14, color: 'var(--ink-muted)', textAlign: 'center' }}>
            Need another code?{' '}
            <Link to="/forgot-password" style={{ color: 'var(--brand-evergreen)', fontWeight: 700 }}>
              Request reset email
            </Link>
          </p>
        </>
      )}
    </section>
  );
}

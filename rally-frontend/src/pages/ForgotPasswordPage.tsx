import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import { ApiError } from '../api/client';
import { forgotPassword } from '../api/endpoints';
import { ErrorBanner } from '../components/Feedback';

export function ForgotPasswordPage() {
  const navigate = useNavigate();
  const [email, setEmail] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [serverError, setServerError] = useState<string | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setServerError(null);
    setStatusMessage(null);

    const trimmed = email.trim();
    if (!trimmed || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmed)) {
      setServerError('Enter a valid email address.');
      return;
    }

    setIsSubmitting(true);
    try {
      const res = await forgotPassword({ email: trimmed });
      setStatusMessage(res.message);
      window.setTimeout(() => {
        navigate(`/reset-password?email=${encodeURIComponent(trimmed)}`);
      }, 900);
    } catch (err) {
      setServerError(
        err instanceof ApiError ? err.message : 'Unable to send reset code right now.'
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <section className="auth-card" aria-labelledby="forgot-password-title">
      <div>
        <h1
          id="forgot-password-title"
          style={{ fontFamily: 'var(--font-display)', fontSize: 32, fontWeight: 800, lineHeight: 1.1 }}
        >
          Reset your password
        </h1>
        <p style={{ fontSize: 14.5, color: 'var(--ink-muted)', marginTop: 6 }}>
          We will send a 6-digit reset code to your Rally account email.
        </p>
      </div>

      {statusMessage && (
        <div className="alert alert-success" role="status">
          <span>{statusMessage}</span>
        </div>
      )}

      {serverError && <ErrorBanner title="Request failed" message={serverError} />}

      <form onSubmit={handleSubmit} noValidate style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
        <div className="field">
          <label className="field-label" htmlFor="forgot-email">
            Email address
          </label>
          <input
            id="forgot-email"
            type="email"
            autoComplete="email"
            className="control"
            placeholder="you@example.com"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
          />
        </div>

        <button type="submit" className="btn btn-primary btn-block" disabled={isSubmitting}>
          {isSubmitting ? 'Sending Code...' : 'Send Reset Code'}
        </button>
      </form>

      <p style={{ fontSize: 14, color: 'var(--ink-muted)', textAlign: 'center' }}>
        Remembered your password?{' '}
        <Link to="/signin" style={{ color: 'var(--brand-evergreen)', fontWeight: 700 }}>
          Sign in
        </Link>
      </p>
    </section>
  );
}

import { Link } from 'react-router';

export function NotFoundPage() {
  return (
    <div className="container" style={{ padding: '56px 32px' }}>
      <div className="card card-lg" style={{ maxWidth: 580 }}>
        <h1 className="page-title" style={{ fontSize: 32 }}>
          Page not found
        </h1>
        <p style={{ color: 'var(--ink-muted)' }}>
          The page you tried to open does not exist or may have moved.
        </p>
        <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap' }}>
          <Link to="/" className="btn btn-primary btn-sm">
            Go Home
          </Link>
          <Link to="/discover" className="btn btn-secondary btn-sm">
            Discover Rallies
          </Link>
        </div>
      </div>
    </div>
  );
}

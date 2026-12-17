import type { ReactNode } from 'react';

export function ErrorBanner({
  title = 'Something went wrong',
  message,
  onRetry,
}: {
  title?: string;
  message: string;
  onRetry?: () => void;
}) {
  return (
    <div className="alert alert-error" role="alert">
      <div>
        <strong>{title}</strong>
        <p style={{ marginTop: 2 }}>{message}</p>
      </div>
      {onRetry && (
        <button type="button" className="btn btn-secondary btn-sm" onClick={onRetry}>
          Try Again
        </button>
      )}
    </div>
  );
}

export function EmptyState({
  title,
  description,
  action,
}: {
  title: string;
  description: string;
  action?: ReactNode;
}) {
  return (
    <div className="card" style={{ alignItems: 'flex-start', padding: 28 }}>
      <h2 className="section-h2">{title}</h2>
      <p style={{ color: 'var(--ink-muted)', maxWidth: 520 }}>{description}</p>
      {action}
    </div>
  );
}

export function CardSkeletonList({ count = 4 }: { count?: number }) {
  return (
    <div className="rallies-grid" aria-label="Loading">
      {Array.from({ length: count }).map((_, idx) => (
        <div key={idx} className="card" style={{ gap: 12 }}>
          <div className="skeleton" style={{ width: '42%', height: 18 }} />
          <div className="skeleton" style={{ width: '78%', height: 26 }} />
          <div className="skeleton" style={{ width: '55%', height: 14 }} />
          <div className="skeleton" style={{ width: '100%', height: 36 }} />
          <div style={{ display: 'flex', gap: 8 }}>
            <div className="skeleton" style={{ width: 64, height: 22 }} />
            <div className="skeleton" style={{ width: 72, height: 22 }} />
          </div>
        </div>
      ))}
    </div>
  );
}

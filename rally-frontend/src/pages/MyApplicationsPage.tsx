import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowRight } from 'lucide-react';
import { Link } from 'react-router';
import { fetchMyApplications, withdrawRallyApplication } from '../api/endpoints';
import { ApplicationStatusChip } from '../components/Chips';
import { EmptyState, ErrorBanner } from '../components/Feedback';
import { formatDateShort } from '../utils/formatters';

export function MyApplicationsPage() {
  const queryClient = useQueryClient();
  const [confirmWithdrawId, setConfirmWithdrawId] = useState<string | null>(null);
  const [actionFeedback, setActionFeedback] = useState<string | null>(null);

  const appsQuery = useQuery({
    queryKey: ['my-applications'],
    queryFn: ({ signal }) => fetchMyApplications(signal),
  });

  const withdrawMutation = useMutation({
    mutationFn: ({ rallyId, applicationId }: { rallyId: string; applicationId: string }) =>
      withdrawRallyApplication(rallyId, applicationId),
    onSuccess: () => {
      setConfirmWithdrawId(null);
      setActionFeedback('Application withdrawn. Your previous record remains in your history.');
      queryClient.invalidateQueries({ queryKey: ['my-applications'] });
    },
  });

  return (
    <div className="container">
      <div className="page-head">
        <div>
          <h1 className="page-title">My Applications</h1>
          <p className="page-sub">
            Track every Rally application you have submitted, withdraw pending requests, or step
            into accepted workspaces.
          </p>
        </div>
        <Link to="/discover" className="btn btn-secondary btn-sm">
          Discover More Rallies
        </Link>
      </div>

      {actionFeedback && (
        <div className="alert alert-success" role="status" style={{ marginBottom: 16 }}>
          <span>{actionFeedback}</span>
          <button
            type="button"
            className="btn-text"
            onClick={() => setActionFeedback(null)}
            aria-label="Dismiss message"
          >
            Dismiss
          </button>
        </div>
      )}

      {withdrawMutation.isError && (
        <div style={{ marginBottom: 16 }}>
          <ErrorBanner
            title="Could not withdraw application"
            message={withdrawMutation.error.message}
          />
        </div>
      )}

      {appsQuery.isPending && (
        <div className="list-stack" aria-label="Loading applications">
          {[1, 2, 3].map((n) => (
            <div key={n} className="app-row">
              <div style={{ display: 'flex', flexDirection: 'column', gap: 8, width: '60%' }}>
                <div className="skeleton" style={{ width: '50%', height: 22 }} />
                <div className="skeleton" style={{ width: '80%', height: 14 }} />
              </div>
              <div className="skeleton" style={{ width: 110, height: 32 }} />
            </div>
          ))}
        </div>
      )}

      {appsQuery.isError && (
        <ErrorBanner
          title="Could not load your applications"
          message={appsQuery.error.message}
          onRetry={() => appsQuery.refetch()}
        />
      )}

      {appsQuery.data && appsQuery.data.length === 0 && (
        <EmptyState
          title="You have not applied to any Rallies yet"
          description="Browse public projects in Discover, inspect their open roles, and send an application to join a team."
          action={
            <Link to="/discover" className="btn btn-primary">
              <span>Browse Discover</span>
              <ArrowRight size={15} aria-hidden="true" />
            </Link>
          }
        />
      )}

      {appsQuery.data && appsQuery.data.length > 0 && (
        <section className="list-stack" aria-label="Submitted applications">
          {appsQuery.data.map((app) => {
            const isConfirming = confirmWithdrawId === app.id;
            const isWithdrawingThis =
              withdrawMutation.isPending && withdrawMutation.variables?.applicationId === app.id;

            return (
              <article key={app.id} className="app-row">
                <div style={{ display: 'flex', flexDirection: 'column', gap: 6, minWidth: 0 }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
                    <h2
                      style={{
                        fontFamily: 'var(--font-display)',
                        fontSize: 22,
                        fontWeight: 700,
                        lineHeight: 1.2,
                      }}
                    >
                      <Link
                        to={`/rallies/${app.rallyId}`}
                        style={{ textDecoration: 'none' }}
                      >
                        {app.rallyTitle}
                      </Link>
                    </h2>
                    <ApplicationStatusChip status={app.status} />
                  </div>

                  <div
                    style={{
                      display: 'flex',
                      flexWrap: 'wrap',
                      alignItems: 'center',
                      gap: 10,
                      fontSize: 13.5,
                      color: 'var(--ink-muted)',
                    }}
                  >
                    <span>
                      Role: <strong>{app.openRoleTitle || 'General Team Application'}</strong>
                    </span>
                    <span aria-hidden="true">·</span>
                    <span>Submitted {formatDateShort(app.createdAt)}</span>
                    {app.reviewedAt && (
                      <>
                        <span aria-hidden="true">·</span>
                        <span>Reviewed {formatDateShort(app.reviewedAt)}</span>
                      </>
                    )}
                  </div>

                  {app.message && (
                    <p
                      style={{
                        fontSize: 13.5,
                        color: 'var(--ink-muted)',
                        marginTop: 2,
                        maxWidth: 680,
                      }}
                    >
                      &ldquo;{app.message}&rdquo;
                    </p>
                  )}
                </div>

                <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
                  {app.status === 'PENDING' && !isConfirming && (
                    <>
                      <Link to={`/rallies/${app.rallyId}`} className="btn btn-secondary btn-sm">
                        View Rally
                      </Link>
                      <button
                        type="button"
                        className="btn btn-destructive-outline btn-sm"
                        onClick={() => {
                          setActionFeedback(null);
                          setConfirmWithdrawId(app.id);
                        }}
                      >
                        Withdraw
                      </button>
                    </>
                  )}

                  {app.status === 'PENDING' && isConfirming && (
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                      <button
                        type="button"
                        className="btn btn-destructive-outline btn-sm"
                        disabled={isWithdrawingThis}
                        onClick={() =>
                          withdrawMutation.mutate({
                            rallyId: app.rallyId,
                            applicationId: app.id,
                          })
                        }
                      >
                        {isWithdrawingThis ? 'Withdrawing...' : 'Confirm Withdraw'}
                      </button>
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        disabled={isWithdrawingThis}
                        onClick={() => setConfirmWithdrawId(null)}
                      >
                        Cancel
                      </button>
                    </div>
                  )}

                  {app.status === 'ACCEPTED' && (
                    <>
                      <Link to={`/rallies/${app.rallyId}`} className="btn btn-secondary btn-sm">
                        View Rally
                      </Link>
                      <Link
                        to={`/rallies/${app.rallyId}/workspace`}
                        className="btn btn-primary btn-sm"
                      >
                        Open Workspace
                      </Link>
                    </>
                  )}

                  {(app.status === 'REJECTED' || app.status === 'WITHDRAWN') && (
                    <Link to={`/rallies/${app.rallyId}`} className="btn btn-secondary btn-sm">
                      View Rally / Reapply
                    </Link>
                  )}
                </div>
              </article>
            );
          })}
        </section>
      )}
    </div>
  );
}

import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, CheckCircle2 } from 'lucide-react';
import { Link, useParams } from 'react-router';
import { ApiError } from '../api/client';
import {
  acceptRallyApplication,
  fetchRallyApplications,
  fetchRallyDetail,
  rejectRallyApplication,
} from '../api/endpoints';
import type { ApplicationStatus } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import {
  ApplicationStatusChip,
  CategoryChip,
  RallyStatusChip,
  RecruitmentChip,
} from '../components/Chips';
import { EmptyState, ErrorBanner } from '../components/Feedback';
import { BuilderAvatar } from '../components/BuilderAvatar';
import { BuilderIdentityLink } from '../components/HandleBadge';
import {
  formatDateShort,
  formatRecruitmentStatus,
} from '../utils/formatters';

const STATUS_FILTERS: Array<{ value: ApplicationStatus | ''; label: string }> = [
  { value: '', label: 'All' },
  { value: 'PENDING', label: 'Pending Review' },
  { value: 'ACCEPTED', label: 'Accepted' },
  { value: 'REJECTED', label: 'Not Selected' },
  { value: 'WITHDRAWN', label: 'Withdrawn' },
];

export function ReviewApplicationsPage() {
  const { rallyId = '' } = useParams<{ rallyId: string }>();
  const { isAuthenticated, isInitializing } = useAuth();
  const queryClient = useQueryClient();

  const [statusFilter, setStatusFilter] = useState<ApplicationStatus | ''>('');
  const [decisionBanner, setDecisionBanner] = useState<{
    message: string;
    showWorkspaceLink: boolean;
  } | null>(null);

  const rallyQuery = useQuery({
    queryKey: ['rally', rallyId, isAuthenticated],
    queryFn: ({ signal }) => fetchRallyDetail(rallyId, signal),
    enabled: Boolean(rallyId) && !isInitializing,
    retry: (failureCount, err) => {
      if (err instanceof ApiError && (err.status === 401 || err.status === 403 || err.status === 404)) {
        return false;
      }
      return failureCount < 1;
    },
  });

  const isOwner = rallyQuery.data?.currentUserRole === 'OWNER';

  const appsQuery = useQuery({
    queryKey: ['rally-applications', rallyId, statusFilter],
    queryFn: ({ signal }) => fetchRallyApplications(rallyId, statusFilter || undefined, signal),
    enabled: Boolean(rallyId) && !isInitializing && isOwner,
    retry: (failureCount, err) => {
      if (err instanceof ApiError && (err.status === 401 || err.status === 403 || err.status === 404)) {
        return false;
      }
      return failureCount < 1;
    },
  });

  const invalidateAfterDecision = () => {
    queryClient.invalidateQueries({ queryKey: ['rally-applications', rallyId] });
    queryClient.invalidateQueries({ queryKey: ['rally', rallyId] });
    queryClient.invalidateQueries({ queryKey: ['my-rallies'] });
    queryClient.invalidateQueries({ queryKey: ['rallies'] });
    queryClient.invalidateQueries({ queryKey: ['notifications'] });
    queryClient.invalidateQueries({ queryKey: ['notifications-unread-count'] });
  };

  const acceptMutation = useMutation({
    mutationFn: (applicationId: string) => acceptRallyApplication(rallyId, applicationId),
    onMutate: () => {
      setDecisionBanner(null);
      rejectMutation.reset();
    },
    onSuccess: (updated) => {
      invalidateAfterDecision();
      setDecisionBanner({
        message: `${updated.applicantDisplayName} has been accepted into ${updated.rallyTitle}.`,
        showWorkspaceLink: true,
      });
    },
  });

  const rejectMutation = useMutation({
    mutationFn: (applicationId: string) => rejectRallyApplication(rallyId, applicationId),
    onMutate: () => {
      setDecisionBanner(null);
      acceptMutation.reset();
    },
    onSuccess: (updated) => {
      invalidateAfterDecision();
      setDecisionBanner({
        message: `Application from ${updated.applicantDisplayName} was marked as not selected.`,
        showWorkspaceLink: false,
      });
    },
  });

  if (isInitializing || rallyQuery.isPending) {
    return (
      <div className="container" style={{ paddingBottom: 56 }}>
        <div className="page-head">
          <div style={{ width: '100%' }}>
            <div className="skeleton" style={{ width: 140, height: 18, marginBottom: 12 }} />
            <div className="skeleton" style={{ width: 280, height: 36 }} />
            <div className="skeleton" style={{ width: 340, height: 18, marginTop: 10 }} />
          </div>
        </div>
        <div className="review-list" aria-label="Loading applications">
          {[1, 2].map((n) => (
            <div key={n} className="review-card">
              <div className="skeleton" style={{ width: '40%', height: 22 }} />
              <div className="skeleton" style={{ width: '100%', height: 48 }} />
            </div>
          ))}
        </div>
      </div>
    );
  }

  if (rallyQuery.isError) {
    const err = rallyQuery.error;
    const apiErr = err instanceof ApiError ? err : null;

    return (
      <div className="container" style={{ paddingTop: 32, paddingBottom: 56 }}>
        <Link to="/my-rallies" className="back-link" style={{ marginBottom: 16 }}>
          <ArrowLeft size={15} aria-hidden="true" />
          Back to My Rallies
        </Link>
        <ErrorBanner
          title={apiErr?.status === 404 ? 'Rally not found' : 'Could not load Rally'}
          message={err.message}
          onRetry={
            apiErr && (apiErr.status === 401 || apiErr.status === 403 || apiErr.status === 404)
              ? undefined
              : () => rallyQuery.refetch()
          }
        />
      </div>
    );
  }

  const rally = rallyQuery.data;
  if (!rally) return null;

  if (!isOwner) {
    return (
      <div className="container" style={{ paddingTop: 32, paddingBottom: 56 }}>
        <Link to={`/rallies/${rally.id}`} className="back-link" style={{ marginBottom: 16 }}>
          <ArrowLeft size={15} aria-hidden="true" />
          Back to Rally Detail
        </Link>
        <div className="card" style={{ maxWidth: 620 }}>
          <h1 className="page-title" style={{ fontSize: 30 }}>
            Owner access required
          </h1>
          <p style={{ color: 'var(--ink-muted)' }}>
            Only the organizer who created this Rally can review incoming builder applications.
          </p>
          <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
            <Link to={`/rallies/${rally.id}`} className="btn btn-primary btn-sm">
              View Rally Detail
            </Link>
            <Link to="/my-rallies" className="btn btn-secondary btn-sm">
              Back to My Rallies
            </Link>
          </div>
        </div>
      </div>
    );
  }

  const actionError = acceptMutation.error || rejectMutation.error;
  const applications = appsQuery.data ?? [];
  const isAtCapacity = rally.currentMemberCount >= rally.maxMembers;

  return (
    <div className="container">
      <div className="page-head">
        <div>
          <Link to={`/rallies/${rally.id}`} className="back-link" style={{ marginBottom: 8 }}>
            <ArrowLeft size={15} aria-hidden="true" />
            Back to Rally Detail
          </Link>
          <h1 className="page-title">Review Applications</h1>
          <p className="page-sub">
            Incoming applications for <strong>{rally.title}</strong> ({rally.currentMemberCount} /{' '}
            {rally.maxMembers} members · {formatRecruitmentStatus(rally.recruitmentStatus)})
          </p>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
          <CategoryChip category={rally.category} />
          <RallyStatusChip status={rally.status} />
          <RecruitmentChip status={rally.recruitmentStatus} />
          <Link to={`/rallies/${rally.id}/invitations`} className="btn btn-secondary btn-sm">
            Invite Builders
          </Link>
          <Link to={`/rallies/${rally.id}/workspace`} className="btn btn-secondary btn-sm">
            Open Workspace
          </Link>
        </div>
      </div>

      {decisionBanner && (
        <div className="alert alert-success" role="status" style={{ marginBottom: 18 }}>
          <div>
            <strong style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
              <CheckCircle2 size={16} aria-hidden="true" />
              {decisionBanner.message}
            </strong>
            {decisionBanner.showWorkspaceLink && (
              <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', marginTop: 10 }}>
                <Link to={`/rallies/${rally.id}/workspace`} className="btn btn-primary btn-sm">
                  Open Workspace
                </Link>
                <Link to={`/rallies/${rally.id}/edit`} className="btn btn-secondary btn-sm">
                  Manage Rally
                </Link>
              </div>
            )}
          </div>
          <button
            type="button"
            className="btn-text"
            onClick={() => setDecisionBanner(null)}
            aria-label="Dismiss status message"
            style={{ color: 'var(--success-ink)' }}
          >
            Dismiss
          </button>
        </div>
      )}

      {actionError && (
        <div style={{ marginBottom: 18 }}>
          <ErrorBanner title="Could not update application" message={actionError.message} />
        </div>
      )}

      {isAtCapacity && (
        <div className="alert alert-info" role="status" style={{ marginBottom: 18 }}>
          <span>
            This Rally has reached its {rally.maxMembers}-member capacity ({rally.currentMemberCount} /{' '}
            {rally.maxMembers}). You can still decline pending applications or update capacity in{' '}
            <Link to={`/rallies/${rally.id}/edit`} style={{ fontWeight: 700 }}>
              Edit Rally
            </Link>
            .
          </span>
        </div>
      )}

      <div className="filter-pills" role="group" aria-label="Filter applications by status">
        {STATUS_FILTERS.map((filter) => {
          const active = statusFilter === filter.value;
          return (
            <button
              key={filter.label}
              type="button"
              className={`filter-pill${active ? ' active' : ''}`}
              aria-pressed={active}
              onClick={() => setStatusFilter(filter.value)}
            >
              {filter.label}
            </button>
          );
        })}
      </div>

      {appsQuery.isPending && (
        <div className="review-list" aria-label="Loading applications">
          {[1, 2, 3].map((n) => (
            <div key={n} className="review-card">
              <div className="skeleton" style={{ width: '35%', height: 22 }} />
              <div className="skeleton" style={{ width: '100%', height: 52 }} />
            </div>
          ))}
        </div>
      )}

      {appsQuery.isError && (
        <ErrorBanner
          title="Could not load applications"
          message={appsQuery.error.message}
          onRetry={() => appsQuery.refetch()}
        />
      )}

      {appsQuery.data && applications.length === 0 && (
        <EmptyState
          title={statusFilter ? 'No matching applications' : 'No incoming applications yet'}
          description={
            statusFilter
              ? `No applications for ${rally.title} are currently marked ${STATUS_FILTERS.find((f) => f.value === statusFilter)?.label.toLowerCase()}.`
              : `Applications submitted by builders looking to join ${rally.title} will appear here.`
          }
          action={
            statusFilter ? (
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => setStatusFilter('')}
              >
                Show All Applications
              </button>
            ) : (
              <Link to={`/rallies/${rally.id}`} className="btn btn-secondary btn-sm">
                View Rally Detail
              </Link>
            )
          }
        />
      )}

      {appsQuery.data && applications.length > 0 && (
        <section className="review-list" aria-label="Incoming applications">
          {applications.map((app) => {
            const isMutatingThis =
              (acceptMutation.isPending && acceptMutation.variables === app.id) ||
              (rejectMutation.isPending && rejectMutation.variables === app.id);
            const isAcceptingThis =
              acceptMutation.isPending && acceptMutation.variables === app.id;
            const isRejectingThis =
              rejectMutation.isPending && rejectMutation.variables === app.id;

            return (
              <article key={app.id} className="review-card">
                <div className="review-top">
                  <div className="applicant-id">
                    <BuilderAvatar
                      displayName={app.applicantDisplayName}
                      avatarUrl={app.applicantAvatarUrl}
                    />
                    <div style={{ minWidth: 0 }}>
                      <h2 className="review-card-title">
                        <BuilderIdentityLink
                          userId={app.applicantId}
                          displayName={app.applicantDisplayName}
                          username={app.applicantUsername}
                          className=""
                        />
                      </h2>
                      <p style={{ fontSize: 13.5, color: 'var(--ink-muted)' }}>
                        Role: <strong>{app.openRoleTitle || 'General Team Application'}</strong> ·
                        Applied {formatDateShort(app.createdAt)}
                        {app.reviewedAt && ` · Reviewed ${formatDateShort(app.reviewedAt)}`}
                      </p>
                    </div>
                  </div>
                  <ApplicationStatusChip status={app.status} />
                </div>

                {app.message ? (
                  <p className="message-box">&ldquo;{app.message}&rdquo;</p>
                ) : (
                  <p style={{ fontSize: 13.5, color: 'var(--ink-subtle)' }}>
                    No cover note was included with this application.
                  </p>
                )}

                {app.status === 'PENDING' && (
                  <div className="review-actions">
                    <button
                      type="button"
                      className="btn btn-destructive-outline btn-sm"
                      disabled={isMutatingThis}
                      onClick={() => rejectMutation.mutate(app.id)}
                    >
                      {isRejectingThis ? 'Rejecting...' : 'Reject'}
                    </button>
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      disabled={isMutatingThis}
                      onClick={() => acceptMutation.mutate(app.id)}
                    >
                      {isAcceptingThis ? 'Accepting...' : 'Accept'}
                    </button>
                  </div>
                )}

                {app.status === 'ACCEPTED' && (
                  <div className="review-actions">
                    <Link
                      to={`/rallies/${rally.id}/workspace`}
                      className="btn btn-secondary btn-sm"
                    >
                      Open Workspace
                    </Link>
                  </div>
                )}
              </article>
            );
          })}
        </section>
      )}
    </div>
  );
}

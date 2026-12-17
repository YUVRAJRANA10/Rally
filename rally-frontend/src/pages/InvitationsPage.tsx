import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowRight } from 'lucide-react';
import { Link, useNavigate } from 'react-router';
import {
  acceptInvitation,
  declineInvitation,
  fetchMyInvitations,
} from '../api/endpoints';
import type { InvitationStatus } from '../api/types';
import { InvitationStatusChip } from '../components/Chips';
import { EmptyState, ErrorBanner } from '../components/Feedback';
import { BuilderIdentityLink } from '../components/HandleBadge';
import { formatDateShort } from '../utils/formatters';

const INVITATION_FILTERS: Array<{ value: InvitationStatus | ''; label: string }> = [
  { value: '', label: 'All' },
  { value: 'PENDING', label: 'Pending' },
  { value: 'ACCEPTED', label: 'Accepted' },
  { value: 'DECLINED', label: 'Declined' },
  { value: 'EXPIRED', label: 'Expired' },
  { value: 'CANCELLED', label: 'Cancelled' },
];

export function InvitationsPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const [statusFilter, setStatusFilter] = useState<InvitationStatus | ''>('');
  const [actionBanner, setActionBanner] = useState<string | null>(null);

  const invitationsQuery = useQuery({
    queryKey: ['my-invitations', statusFilter],
    queryFn: ({ signal }) => fetchMyInvitations(statusFilter || undefined, signal),
  });

  const invalidateAfterResponse = (rallyId: string) => {
    queryClient.invalidateQueries({ queryKey: ['my-invitations'] });
    queryClient.invalidateQueries({ queryKey: ['my-rallies'] });
    queryClient.invalidateQueries({ queryKey: ['rally', rallyId] });
    queryClient.invalidateQueries({ queryKey: ['rallies'] });
    queryClient.invalidateQueries({ queryKey: ['notifications'] });
    queryClient.invalidateQueries({ queryKey: ['notifications-unread-count'] });
  };

  const acceptMutation = useMutation({
    mutationFn: (invitationId: string) => acceptInvitation(invitationId),
    onMutate: () => {
      setActionBanner(null);
      declineMutation.reset();
    },
    onSuccess: (updated) => {
      invalidateAfterResponse(updated.rallyId);
      navigate(`/rallies/${updated.rallyId}/workspace`, {
        state: {
          flashNotice: `You accepted the invitation and joined ${updated.rallyTitle}.`,
        },
      });
    },
  });

  const declineMutation = useMutation({
    mutationFn: (invitationId: string) => declineInvitation(invitationId),
    onMutate: () => {
      setActionBanner(null);
      acceptMutation.reset();
    },
    onSuccess: (updated) => {
      invalidateAfterResponse(updated.rallyId);
      setActionBanner(`Invitation to ${updated.rallyTitle} was declined.`);
    },
  });

  const actionError = acceptMutation.error || declineMutation.error;
  const invitations = invitationsQuery.data ?? [];

  return (
    <div className="container">
      <div className="page-head">
        <div>
          <h1 className="page-title">My Invitations</h1>
          <p className="page-sub">
            Review direct invitations from Rally organizers and respond to join their teams.
          </p>
        </div>
        <Link to="/discover" className="btn btn-secondary btn-sm">
          Discover Rallies
        </Link>
      </div>

      {actionBanner && (
        <div className="alert alert-success" role="status" style={{ marginBottom: 18 }}>
          <span>{actionBanner}</span>
          <button
            type="button"
            className="btn-text"
            onClick={() => setActionBanner(null)}
            aria-label="Dismiss message"
            style={{ color: 'var(--success-ink)' }}
          >
            Dismiss
          </button>
        </div>
      )}

      {actionError && (
        <div style={{ marginBottom: 18 }}>
          <ErrorBanner title="Could not respond to invitation" message={actionError.message} />
        </div>
      )}

      <div className="filter-pills" role="group" aria-label="Filter invitations by status">
        {INVITATION_FILTERS.map((filter) => {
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

      {invitationsQuery.isPending && (
        <div className="review-list" aria-label="Loading invitations">
          {[1, 2, 3].map((n) => (
            <div key={n} className="review-card">
              <div className="skeleton" style={{ width: '48%', height: 24 }} />
              <div className="skeleton" style={{ width: '75%', height: 16 }} />
              <div className="skeleton" style={{ width: '100%', height: 48 }} />
            </div>
          ))}
        </div>
      )}

      {invitationsQuery.isError && (
        <ErrorBanner
          title="Could not load invitations"
          message={invitationsQuery.error.message}
          onRetry={() => invitationsQuery.refetch()}
        />
      )}

      {invitationsQuery.data && invitations.length === 0 && (
        <EmptyState
          title={statusFilter ? 'No matching invitations' : 'No invitations right now'}
          description={
            statusFilter
              ? `You have no invitations with status ${INVITATION_FILTERS.find((f) => f.value === statusFilter)?.label.toLowerCase()}.`
              : 'When a Rally owner invites you directly to join a team, the invitation will appear here.'
          }
          action={
            statusFilter ? (
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => setStatusFilter('')}
              >
                Show All Invitations
              </button>
            ) : (
              <Link to="/discover" className="btn btn-primary">
                <span>Browse Discover</span>
                <ArrowRight size={15} aria-hidden="true" />
              </Link>
            )
          }
        />
      )}

      {invitationsQuery.data && invitations.length > 0 && (
        <section className="review-list" aria-label="Received invitations">
          {invitations.map((inv) => {
            const isAcceptingThis =
              acceptMutation.isPending && acceptMutation.variables === inv.id;
            const isDecliningThis =
              declineMutation.isPending && declineMutation.variables === inv.id;
            const isMutatingThis = isAcceptingThis || isDecliningThis;
            const isPastExpiry =
              inv.status === 'PENDING' &&
              Boolean(inv.expiresAt) &&
              new Date(inv.expiresAt as string).getTime() <= Date.now();

            return (
              <article key={inv.id} className="review-card">
                <div className="review-top">
                  <div style={{ minWidth: 0 }}>
                    <h2 className="review-card-title">
                      <Link to={`/rallies/${inv.rallyId}`}>{inv.rallyTitle}</Link>
                    </h2>
                    <p style={{ fontSize: 13.5, color: 'var(--ink-muted)', marginTop: 4 }}>
                      Invited by{' '}
                      <BuilderIdentityLink
                        userId={inv.invitedBy}
                        displayName={inv.invitedByDisplayName}
                        username={inv.invitedByUsername}
                      />{' '}
                      · Invited Role: <strong>{inv.openRoleTitle || 'General Member'}</strong> ·{' '}
                      Received {formatDateShort(inv.createdAt)}
                      {inv.expiresAt &&
                        ` · ${isPastExpiry ? 'Expired' : 'Expires'} ${formatDateShort(inv.expiresAt)}`}
                    </p>
                  </div>

                  <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                    <InvitationStatusChip status={inv.status} />
                    {isPastExpiry && <span className="chip chip-destructive">Past Expiry</span>}
                  </div>
                </div>

                {inv.message && <p className="message-box">&ldquo;{inv.message}&rdquo;</p>}

                {inv.status === 'PENDING' && (
                  <div className="review-actions">
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      disabled={isMutatingThis}
                      onClick={() => declineMutation.mutate(inv.id)}
                    >
                      {isDecliningThis ? 'Declining...' : 'Decline'}
                    </button>
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      disabled={isMutatingThis}
                      onClick={() => acceptMutation.mutate(inv.id)}
                    >
                      {isAcceptingThis ? 'Accepting...' : 'Accept Invitation'}
                    </button>
                  </div>
                )}

                {inv.status === 'ACCEPTED' && (
                  <div className="review-actions">
                    <Link
                      to={`/rallies/${inv.rallyId}/workspace`}
                      className="btn btn-secondary btn-sm"
                    >
                      <span>Open Workspace</span>
                      <ArrowRight size={14} aria-hidden="true" />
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

import { useEffect, useMemo, useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, CheckCircle2, Search, Send, UserPlus, X } from 'lucide-react';
import { Link, useParams } from 'react-router';
import { ApiError } from '../api/client';
import {
  cancelRallyInvitation,
  fetchRallyDetail,
  fetchRallyInvitations,
  searchBuilders,
  sendRallyInvitation,
} from '../api/endpoints';
import type { BuilderSummaryResponse, InvitationStatus } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import {
  CategoryChip,
  InvitationStatusChip,
  RallyStatusChip,
  RecruitmentChip,
  SkillChip,
} from '../components/Chips';
import { EmptyState, ErrorBanner } from '../components/Feedback';
import { BuilderAvatar } from '../components/BuilderAvatar';
import { BuilderIdentityLink } from '../components/HandleBadge';
import { ShareableInviteLinkCard } from '../components/ShareableInviteLinkCard';
import {
  formatAvailability,
  formatDateShort,
  formatRecruitmentStatus,
  localDateTimeInputToIso,
} from '../utils/formatters';

const MESSAGE_MAX = 2000;

const INVITE_FILTERS: Array<{ value: InvitationStatus | ''; label: string }> = [
  { value: '', label: 'All' },
  { value: 'PENDING', label: 'Pending' },
  { value: 'ACCEPTED', label: 'Accepted' },
  { value: 'DECLINED', label: 'Declined' },
  { value: 'EXPIRED', label: 'Expired' },
  { value: 'CANCELLED', label: 'Cancelled' },
];

export function RallyInvitationsPage() {
  const { rallyId = '' } = useParams<{ rallyId: string }>();
  const { user, isAuthenticated, isInitializing } = useAuth();
  const queryClient = useQueryClient();

  const [statusFilter, setStatusFilter] = useState<InvitationStatus | ''>('');
  const [searchInput, setSearchInput] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  const [selectedBuilder, setSelectedBuilder] = useState<BuilderSummaryResponse | null>(null);
  const [openRoleId, setOpenRoleId] = useState('');
  const [message, setMessage] = useState('');
  const [expiresAt, setExpiresAt] = useState('');
  const [formError, setFormError] = useState<string | null>(null);
  const [actionBanner, setActionBanner] = useState<string | null>(null);
  const [confirmCancelId, setConfirmCancelId] = useState<string | null>(null);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedQuery(searchInput.trim());
    }, 220);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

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

  const invitationsQuery = useQuery({
    queryKey: ['rally-invitations', rallyId, statusFilter],
    queryFn: ({ signal }) => fetchRallyInvitations(rallyId, statusFilter || undefined, signal),
    enabled: Boolean(rallyId) && !isInitializing && isOwner,
    retry: (failureCount, err) => {
      if (err instanceof ApiError && (err.status === 401 || err.status === 403 || err.status === 404)) {
        return false;
      }
      return failureCount < 1;
    },
  });

  // Always check all pending invitations for duplicate guard even when filtered list is narrowed.
  const pendingInvitationsQuery = useQuery({
    queryKey: ['rally-invitations', rallyId, 'PENDING'],
    queryFn: ({ signal }) => fetchRallyInvitations(rallyId, 'PENDING', signal),
    enabled: Boolean(rallyId) && !isInitializing && isOwner,
  });

  const builderSearchQuery = useQuery({
    queryKey: ['builder-search', debouncedQuery],
    queryFn: ({ signal }) => searchBuilders(debouncedQuery, 10, signal),
    enabled: isOwner && debouncedQuery.length >= 2,
    staleTime: 15_000,
  });

  const invalidateInviteQueries = () => {
    queryClient.invalidateQueries({ queryKey: ['rally-invitations', rallyId] });
    queryClient.invalidateQueries({ queryKey: ['rally', rallyId] });
    queryClient.invalidateQueries({ queryKey: ['my-rallies'] });
  };

  const sendMutation = useMutation({
    mutationFn: () => {
      if (!selectedBuilder) {
        throw new Error('Select a builder to invite first.');
      }
      return sendRallyInvitation(rallyId, {
        inviteeId: selectedBuilder.userId,
        openRoleId: openRoleId || null,
        message: message.trim() || null,
        expiresAt: localDateTimeInputToIso(expiresAt),
      });
    },
    onMutate: () => {
      setActionBanner(null);
      setFormError(null);
    },
    onSuccess: (created) => {
      setSelectedBuilder(null);
      setSearchInput('');
      setDebouncedQuery('');
      setOpenRoleId('');
      setMessage('');
      setExpiresAt('');
      setActionBanner(`Invitation sent to ${created.inviteeDisplayName}.`);
      invalidateInviteQueries();
    },
  });

  const cancelMutation = useMutation({
    mutationFn: (invitationId: string) => cancelRallyInvitation(rallyId, invitationId),
    onMutate: () => {
      setActionBanner(null);
    },
    onSuccess: () => {
      setConfirmCancelId(null);
      setActionBanner('Invitation cancelled.');
      invalidateInviteQueries();
    },
  });

  const activeMemberIds = useMemo(() => {
    return new Set((rallyQuery.data?.members ?? []).map((m) => m.userId));
  }, [rallyQuery.data?.members]);

  const pendingInviteeIds = useMemo(() => {
    return new Set((pendingInvitationsQuery.data ?? []).map((inv) => inv.inviteeId));
  }, [pendingInvitationsQuery.data]);

  if (isInitializing || rallyQuery.isPending) {
    return (
      <div className="container" style={{ paddingBottom: 56 }}>
        <div className="page-head">
          <div style={{ width: '100%' }}>
            <div className="skeleton" style={{ width: 150, height: 18, marginBottom: 12 }} />
            <div className="skeleton" style={{ width: 280, height: 36 }} />
          </div>
        </div>
        <div className="resources-layout">
          <div className="card">
            <div className="skeleton" style={{ width: '45%', height: 24 }} />
            <div className="skeleton" style={{ width: '100%', height: 70 }} />
          </div>
          <div className="card">
            <div className="skeleton" style={{ width: '55%', height: 24 }} />
            <div className="skeleton" style={{ width: '100%', height: 140 }} />
          </div>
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
            Only the organizer who created this Rally can send or manage team invitations.
          </p>
          <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
            <Link to={`/rallies/${rally.id}`} className="btn btn-primary btn-sm">
              View Rally Detail
            </Link>
            <Link to="/invitations" className="btn btn-secondary btn-sm">
              My Received Invitations
            </Link>
          </div>
        </div>
      </div>
    );
  }

  const canInviteNow =
    rally.status === 'ACTIVE' &&
    rally.recruitmentStatus === 'OPEN' &&
    rally.currentMemberCount < rally.maxMembers;

  const handleSendSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!canInviteNow) return;

    if (!selectedBuilder) {
      setFormError('Search and select a builder above before sending an invitation.');
      return;
    }

    const trimmedMsg = message.trim();
    if (trimmedMsg.length > MESSAGE_MAX) {
      setFormError(`Message must not exceed ${MESSAGE_MAX} characters.`);
      return;
    }

    if (expiresAt.trim()) {
      const iso = localDateTimeInputToIso(expiresAt);
      if (!iso || new Date(iso).getTime() <= Date.now()) {
        setFormError('Expiration date must be in the future.');
        return;
      }
    }

    sendMutation.mutate();
  };

  const invitations = invitationsQuery.data ?? [];
  const searchResults = builderSearchQuery.data ?? [];

  return (
    <div className="container">
      <div className="page-head">
        <div>
          <Link to={`/rallies/${rally.id}`} className="back-link" style={{ marginBottom: 8 }}>
            <ArrowLeft size={15} aria-hidden="true" />
            Back to Rally Detail
          </Link>
          <h1 className="page-title">Manage Invitations</h1>
          <p className="page-sub">
            Invite builders directly to <strong>{rally.title}</strong> ({rally.currentMemberCount} /{' '}
            {rally.maxMembers} members · {formatRecruitmentStatus(rally.recruitmentStatus)})
          </p>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
          <CategoryChip category={rally.category} />
          <RallyStatusChip status={rally.status} />
          <RecruitmentChip status={rally.recruitmentStatus} />
          <Link to={`/rallies/${rally.id}/applications`} className="btn btn-secondary btn-sm">
            Review Applications
          </Link>
        </div>
      </div>

      {actionBanner && (
        <div className="alert alert-success" role="status" style={{ marginBottom: 18 }}>
          <strong style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
            <CheckCircle2 size={16} aria-hidden="true" />
            {actionBanner}
          </strong>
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

      {(sendMutation.error || cancelMutation.error) && (
        <div style={{ marginBottom: 18 }}>
          <ErrorBanner
            title="Invitation update failed"
            message={(sendMutation.error || cancelMutation.error)?.message ?? 'Request failed.'}
          />
        </div>
      )}

      {!canInviteNow && (
        <div className="alert alert-info" role="status" style={{ marginBottom: 18 }}>
          <span>
            New invitations cannot be sent while this Rally is{' '}
            <strong>{rally.status.toLowerCase()}</strong>, recruitment is{' '}
            <strong>{rally.recruitmentStatus.toLowerCase()}</strong>, or team capacity is full. You
            can update recruitment or capacity in{' '}
            <Link to={`/rallies/${rally.id}/edit`} style={{ fontWeight: 700 }}>
              Edit Rally
            </Link>{' '}
            or{' '}
            <Link to={`/rallies/${rally.id}/workspace`} style={{ fontWeight: 700 }}>
              Workspace Overview
            </Link>
            .
          </span>
        </div>
      )}

      <ShareableInviteLinkCard
        rallyId={rally.id}
        rallyTitle={rally.title}
        isReadOnly={rally.status === 'ARCHIVED' || rally.status === 'CANCELLED'}
        canRecruit={canInviteNow}
      />

      <div className="resources-layout">
        {/* Left: Sent Invitations List */}
        <section style={{ display: 'flex', flexDirection: 'column', gap: 14 }} aria-label="Sent invitations">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 12, flexWrap: 'wrap' }}>
            <h2 className="section-h2">Sent Invitations</h2>
          </div>

          <div className="filter-pills" role="group" aria-label="Filter sent invitations by status" style={{ marginBottom: 4 }}>
            {INVITE_FILTERS.map((filter) => {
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
            <div className="review-list" style={{ paddingBottom: 0 }}>
              {[1, 2].map((n) => (
                <div key={n} className="review-card">
                  <div className="skeleton" style={{ width: '45%', height: 22 }} />
                  <div className="skeleton" style={{ width: '100%', height: 42 }} />
                </div>
              ))}
            </div>
          )}

          {invitationsQuery.isError && (
            <ErrorBanner
              title="Could not load sent invitations"
              message={invitationsQuery.error.message}
              onRetry={() => invitationsQuery.refetch()}
            />
          )}

          {invitationsQuery.data && invitations.length === 0 && (
            <EmptyState
              title={statusFilter ? 'No matching invitations' : 'No invitations sent yet'}
              description={
                statusFilter
                  ? 'No invitations match the selected status filter.'
                  : 'Search for a builder on the right to invite them directly into this Rally.'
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
                ) : undefined
              }
            />
          )}

          {invitationsQuery.data && invitations.length > 0 && (
            <div className="review-list" style={{ paddingBottom: 0 }}>
              {invitations.map((inv) => {
                const isConfirmingCancel = confirmCancelId === inv.id;
                const isCancellingThis =
                  cancelMutation.isPending && cancelMutation.variables === inv.id;

                return (
                  <article key={inv.id} className="review-card">
                    <div className="review-top">
                      <div className="applicant-id">
                        <BuilderAvatar
                          displayName={inv.inviteeDisplayName}
                          avatarUrl={inv.inviteeAvatarUrl}
                        />
                        <div style={{ minWidth: 0 }}>
                          <h3 className="review-card-title" style={{ fontSize: 20 }}>
                            <BuilderIdentityLink
                              userId={inv.inviteeId}
                              displayName={inv.inviteeDisplayName}
                              username={inv.inviteeUsername}
                              className=""
                            />
                          </h3>
                          <p style={{ fontSize: 13.5, color: 'var(--ink-muted)' }}>
                            Role: <strong>{inv.openRoleTitle || 'General Member'}</strong> · Sent{' '}
                            {formatDateShort(inv.createdAt)}
                            {inv.expiresAt && ` · Expires ${formatDateShort(inv.expiresAt)}`}
                          </p>
                        </div>
                      </div>

                      <InvitationStatusChip status={inv.status} />
                    </div>

                    {inv.message && <p className="message-box">&ldquo;{inv.message}&rdquo;</p>}

                    {inv.status === 'PENDING' && !isConfirmingCancel && (
                      <div className="review-actions">
                        <Link
                          to={`/builders/${inv.inviteeId}`}
                          className="btn btn-secondary btn-sm"
                        >
                          View Profile
                        </Link>
                        <button
                          type="button"
                          className="btn btn-destructive-outline btn-sm"
                          onClick={() => setConfirmCancelId(inv.id)}
                        >
                          Cancel Invitation
                        </button>
                      </div>
                    )}

                    {isConfirmingCancel && (
                      <div className="confirm-box" role="alert">
                        <span className="confirm-text">
                          Cancel invitation for {inv.inviteeDisplayName}?
                        </span>
                        <div style={{ display: 'flex', gap: 8 }}>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            disabled={isCancellingThis}
                            onClick={() => setConfirmCancelId(null)}
                          >
                            Keep
                          </button>
                          <button
                            type="button"
                            className="btn btn-destructive-outline btn-sm"
                            disabled={isCancellingThis}
                            onClick={() => cancelMutation.mutate(inv.id)}
                          >
                            {isCancellingThis ? 'Cancelling...' : 'Confirm Cancel'}
                          </button>
                        </div>
                      </div>
                    )}
                  </article>
                );
              })}
            </div>
          )}
        </section>

        {/* Right: Search & Send Invitation Form */}
        <aside className="card" aria-label="Send an invitation">
          <div>
            <h2 className="section-h2" style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
              <UserPlus size={20} aria-hidden="true" />
              <span>Invite a Builder</span>
            </h2>
            <p className="field-hint" style={{ marginTop: 4 }}>
              Search active Rally accounts by @username, display name, or exact email address.
            </p>
          </div>

          <form onSubmit={handleSendSubmit} noValidate style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            {!selectedBuilder ? (
              <div className="field">
                <label htmlFor="invite-builder-search" className="field-label">
                  Find builder
                </label>
                <div style={{ position: 'relative' }}>
                  <Search
                    size={15}
                    aria-hidden="true"
                    style={{
                      position: 'absolute',
                      left: 11,
                      top: '50%',
                      transform: 'translateY(-50%)',
                      color: 'var(--ink-subtle)',
                      pointerEvents: 'none',
                    }}
                  />
                  <input
                    id="invite-builder-search"
                    type="search"
                    className="control"
                    style={{ paddingLeft: 34 }}
                    value={searchInput}
                    disabled={!canInviteNow}
                    onChange={(e) => {
                      setSearchInput(e.target.value);
                      setFormError(null);
                    }}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter') e.preventDefault();
                    }}
                    placeholder="Type @username, display name, or full email..."
                  />
                </div>

                {debouncedQuery.length === 1 && (
                  <span className="field-hint">Type at least 2 characters to search.</span>
                )}

                {debouncedQuery.length >= 2 && (
                  <div className="builder-results-box" role="region" aria-label="Matching builders">
                    {builderSearchQuery.isPending && (
                      <div className="skeleton" style={{ width: '70%', height: 18 }} />
                    )}

                    {builderSearchQuery.isError && (
                      <span className="field-error">
                        {builderSearchQuery.error.message}
                      </span>
                    )}

                    {builderSearchQuery.data && searchResults.length === 0 && (() => {
                      const normalizedQuery = debouncedQuery.trim().toLowerCase();
                      const handleQuery = normalizedQuery.startsWith('@')
                        ? normalizedQuery.slice(1).trim()
                        : normalizedQuery;
                      const matchesSelf = Boolean(
                        user &&
                          handleQuery.length >= 2 &&
                          (user.username?.toLowerCase().includes(handleQuery) ||
                            user.email.toLowerCase() === normalizedQuery ||
                            (!normalizedQuery.startsWith('@') &&
                              user.displayName.toLowerCase().includes(handleQuery)))
                      );

                      return (
                        <span className="field-hint">
                          {matchesSelf && user
                            ? `That matches your own account (${user.username ? `@${user.username}` : user.displayName}) — you cannot invite yourself to a Rally. Register or search for another builder account.`
                            : `No matching active builders found for “${debouncedQuery}”.`}
                        </span>
                      );
                    })()}

                    {searchResults.map((builder) => {
                      const alreadyMember = activeMemberIds.has(builder.userId);
                      const alreadyInvited = pendingInviteeIds.has(builder.userId);

                      return (
                        <div key={builder.userId} className="builder-result-row">
                          <div style={{ display: 'flex', alignItems: 'center', gap: 10, minWidth: 0 }}>
                            <BuilderAvatar
                              displayName={builder.displayName}
                              avatarUrl={builder.avatarUrl}
                              size="sm"
                            />
                            <div style={{ minWidth: 0 }}>
                              <div style={{ fontWeight: 700, fontSize: 14, overflowWrap: 'anywhere' }}>
                                <Link
                                  to={`/builders/${builder.userId}`}
                                  target="_blank"
                                  rel="noopener noreferrer"
                                >
                                  {builder.displayName}
                                </Link>{' '}
                                {builder.username && (
                                  <span className="mono-meta" style={{ fontWeight: 600 }}>
                                    @{builder.username}
                                  </span>
                                )}
                              </div>
                              <div className="field-hint" style={{ fontSize: 12 }}>
                                {builder.availability
                                  ? formatAvailability(builder.availability)
                                  : 'Availability not set'}
                                {builder.skills.length > 0 &&
                                  ` · ${builder.skills
                                    .slice(0, 3)
                                    .map((s) => s.name)
                                    .join(', ')}`}
                              </div>
                            </div>
                          </div>

                          {alreadyMember ? (
                            <span className="chip chip-neutral">Member</span>
                          ) : alreadyInvited ? (
                            <span className="chip chip-marigold">Invited</span>
                          ) : (
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={() => {
                                setSelectedBuilder(builder);
                                setFormError(null);
                              }}
                            >
                              Select
                            </button>
                          )}
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>
            ) : (
              <div className="callout-inset">
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                    <BuilderAvatar
                      displayName={selectedBuilder.displayName}
                      avatarUrl={selectedBuilder.avatarUrl}
                      size="sm"
                    />
                    <div>
                      <strong>{selectedBuilder.displayName}</strong>{' '}
                      {selectedBuilder.username && (
                        <span className="mono-meta">@{selectedBuilder.username}</span>
                      )}
                      <div className="field-hint" style={{ fontSize: 12 }}>
                        {formatAvailability(selectedBuilder.availability)}
                      </div>
                    </div>
                  </div>
                  <button
                    type="button"
                    className="btn-text"
                    onClick={() => setSelectedBuilder(null)}
                    aria-label="Clear selected builder"
                  >
                    <X size={15} aria-hidden="true" />
                    <span>Change</span>
                  </button>
                </div>

                {selectedBuilder.skills.length > 0 && (
                  <div className="skills-wrap" style={{ marginTop: 4 }}>
                    {selectedBuilder.skills.slice(0, 5).map((s) => (
                      <SkillChip key={s.id} name={s.name} />
                    ))}
                  </div>
                )}
              </div>
            )}

            <div className="field">
              <label htmlFor="invite-role" className="field-label">
                Open role (optional)
              </label>
              <select
                id="invite-role"
                className="control"
                value={openRoleId}
                disabled={!canInviteNow}
                onChange={(e) => setOpenRoleId(e.target.value)}
              >
                <option value="">General Member</option>
                {rally.openRoles.map((role) => (
                  <option key={role.id} value={role.id} disabled={role.isFilled}>
                    {role.title} {role.isFilled ? '(Filled)' : `(${role.slotsAvailable} open)`}
                  </option>
                ))}
              </select>
            </div>

            <div className="field">
              <div className="label-row">
                <label htmlFor="invite-message" className="field-label">
                  Message (optional)
                </label>
                <span className="mono-meta">
                  {message.trim().length}/{MESSAGE_MAX}
                </span>
              </div>
              <textarea
                id="invite-message"
                rows={3}
                className="control"
                disabled={!canInviteNow}
                value={message}
                onChange={(e) => setMessage(e.target.value)}
                placeholder="Share what you are building and why you think they would be a great fit..."
              />
            </div>

            <div className="field">
              <label htmlFor="invite-expiry" className="field-label">
                Expires at (optional)
              </label>
              <input
                id="invite-expiry"
                type="datetime-local"
                className="control"
                disabled={!canInviteNow}
                value={expiresAt}
                onChange={(e) => setExpiresAt(e.target.value)}
              />
              <span className="field-hint">Defaults to 7 days from now if left blank.</span>
            </div>

            {formError && <span className="field-error">{formError}</span>}

            <button
              type="submit"
              className="btn btn-primary btn-block"
              disabled={!canInviteNow || sendMutation.isPending}
            >
              <Send size={15} aria-hidden="true" />
              <span>{sendMutation.isPending ? 'Sending Invitation...' : 'Send Invitation'}</span>
            </button>
          </form>
        </aside>
      </div>
    </div>
  );
}

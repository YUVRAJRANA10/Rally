import { useEffect, useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowRight, CheckCircle2, Link2, Lock, Users } from 'lucide-react';
import { Link, useParams } from 'react-router';
import { ApiError } from '../api/client';
import { applyViaInviteLink, fetchInviteLinkPreview } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import {
  clearPendingInviteJoin,
  readPendingInviteJoin,
  savePendingInviteJoin,
  type AuthRedirectState,
} from '../auth/pendingIntent';
import { BuilderAvatar } from '../components/BuilderAvatar';
import { CategoryChip, RallyStatusChip, RecruitmentChip } from '../components/Chips';
import { ErrorBanner } from '../components/Feedback';
import { BuilderIdentityLink } from '../components/HandleBadge';
import { RallyLogo } from '../components/RallyLogo';

export function InviteJoinPage() {
  const { token = '' } = useParams<{ token: string }>();
  const { isAuthenticated, isInitializing } = useAuth();
  const queryClient = useQueryClient();

  const [selectedRoleId, setSelectedRoleId] = useState('');
  const [message, setMessage] = useState('');
  const [submittedSuccess, setSubmittedSuccess] = useState(false);

  const previewQuery = useQuery({
    queryKey: ['invite-link-preview', token, isAuthenticated],
    queryFn: ({ signal }) => fetchInviteLinkPreview(token, signal),
    enabled: Boolean(token) && !isInitializing,
    retry: (failureCount, err) => {
      if (err instanceof ApiError && (err.status === 404 || err.status === 403)) {
        return false;
      }
      return failureCount < 1;
    },
  });

  useEffect(() => {
    if (!token) return;
    const saved = readPendingInviteJoin(token);
    if (saved) {
      setSelectedRoleId(saved.openRoleId);
      setMessage(saved.message);
    }
  }, [token]);

  const applyMutation = useMutation({
    mutationFn: () =>
      applyViaInviteLink(token, {
        openRoleId: selectedRoleId || null,
        message: message.trim() || null,
      }),
    onSuccess: () => {
      clearPendingInviteJoin();
      setSubmittedSuccess(true);
      setMessage('');
      queryClient.invalidateQueries({ queryKey: ['my-applications'] });
      queryClient.invalidateQueries({ queryKey: ['invite-link-preview', token] });
    },
  });

  if (isInitializing || previewQuery.isPending) {
    return (
      <div className="container" style={{ maxWidth: 740, paddingBottom: 56 }}>
        <div className="card">
          <div className="skeleton" style={{ width: '40%', height: 22 }} />
          <div className="skeleton" style={{ width: '75%', height: 34 }} />
          <div className="skeleton" style={{ width: '100%', height: 100 }} />
        </div>
      </div>
    );
  }

  if (previewQuery.isError) {
    const isNotFound =
      previewQuery.error instanceof ApiError && previewQuery.error.status === 404;

    if (isNotFound) {
      return (
        <div className="container" style={{ maxWidth: 640, paddingBottom: 56 }}>
          <div className="card" style={{ gap: 14 }}>
            <span className="chip chip-neutral" style={{ alignSelf: 'flex-start' }}>
              <Link2 size={13} aria-hidden="true" /> Link Inactive
            </span>
            <h1 className="page-title" style={{ fontSize: 30 }}>
              This invite link is no longer active
            </h1>
            <p style={{ color: 'var(--ink-muted)' }}>
              The Rally owner may have reset or revoked this link, or the URL may be incomplete.
              Ask your teammate for a fresh link or browse public teams in Discover.
            </p>
            <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
              <Link to="/discover" className="btn btn-primary btn-sm">
                Discover Public Rallies
              </Link>
              <Link to="/" className="btn btn-secondary btn-sm">
                Go to Home
              </Link>
            </div>
          </div>
        </div>
      );
    }

    return (
      <div className="container" style={{ maxWidth: 740, paddingBottom: 56 }}>
        <ErrorBanner
          title="Could not load team invite"
          message={previewQuery.error.message}
          onRetry={() => previewQuery.refetch()}
        />
      </div>
    );
  }

  const preview = previewQuery.data;
  if (!preview) return null;

  const returnPath = `/join/${token}`;
  const buildAuthState = (reason: string): AuthRedirectState => ({
    from: returnPath,
    reason,
  });

  const handlePersistDraft = () => {
    savePendingInviteJoin({
      token,
      openRoleId: selectedRoleId,
      message,
    });
  };

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!isAuthenticated || !preview.canApply) return;
    applyMutation.mutate();
  };

  return (
    <div className="container" style={{ maxWidth: 740, paddingBottom: 56 }}>
      <section className="card" style={{ gap: 18 }} aria-label="Team invite preview">
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center' }}>
          <span className="chip chip-evergreen">
            <Link2 size={12} aria-hidden="true" /> Team Invite Link
          </span>
          <CategoryChip category={preview.category} />
          <RallyStatusChip status={preview.status} />
          <RecruitmentChip status={preview.recruitmentStatus} />
          {!preview.isPublic && (
            <span className="chip chip-neutral">
              <Lock size={12} aria-hidden="true" /> Private Team
            </span>
          )}
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: 14, flexWrap: 'wrap' }}>
          <RallyLogo title={preview.title} logoUrl={preview.logoUrl} size="md" />
          <div style={{ minWidth: 0 }}>
            <h1 className="page-title" style={{ fontSize: 'clamp(26px, 4vw, 34px)' }}>
              {preview.title}
            </h1>
            <div
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: 8,
                flexWrap: 'wrap',
                marginTop: 6,
                fontSize: 13.5,
                color: 'var(--ink-muted)',
              }}
            >
              <BuilderAvatar
                displayName={preview.owner.displayName}
                avatarUrl={preview.owner.avatarUrl}
                size="sm"
              />
              <span>
                Hosted by{' '}
                <BuilderIdentityLink
                  userId={preview.owner.id}
                  displayName={preview.owner.displayName}
                  username={preview.owner.username}
                />
              </span>
              <span>·</span>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                <Users size={14} aria-hidden="true" />
                {preview.currentMemberCount} / {preview.maxMembers} members
              </span>
            </div>
          </div>
        </div>

        <p style={{ color: 'var(--ink-body)', whiteSpace: 'pre-wrap' }}>{preview.description}</p>

        <div style={{ borderTop: '1px solid var(--border-subtle)', paddingTop: 16 }}>
          {preview.isMember ? (
            <div className="alert alert-success" role="status">
              <div>
                <strong>You are already on this team</strong>
                <div style={{ fontSize: 13.5, marginTop: 2 }}>
                  Jump straight into the Rally workspace for tasks, chat, resources, and live calls.
                </div>
              </div>
              <Link to={`/rallies/${preview.rallyId}/workspace`} className="btn btn-primary btn-sm">
                <span>Open Workspace</span>
                <ArrowRight size={14} aria-hidden="true" />
              </Link>
            </div>
          ) : submittedSuccess || preview.hasPendingApplication ? (
            <div className="alert alert-success" role="status">
              <div>
                <strong style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                  <CheckCircle2 size={16} aria-hidden="true" />
                  Join request sent!
                </strong>
                <div style={{ fontSize: 13.5, marginTop: 3 }}>
                  The owner of <strong>{preview.title}</strong> has been notified and can accept
                  you from Applications.
                </div>
              </div>
              <Link to="/applications" className="btn btn-secondary btn-sm">
                View My Applications
              </Link>
            </div>
          ) : isAuthenticated && !preview.canApply ? (
            <div className="alert alert-info" role="status">
              <span>{preview.cannotApplyReason || 'Requests cannot be submitted right now.'}</span>
            </div>
          ) : (
            <form onSubmit={handleSubmit} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
              <div>
                <h2 className="section-h2">Request to Join</h2>
                <p className="field-hint" style={{ marginTop: 3 }}>
                  Send a join request to the team owner. Once accepted, you will gain full workspace
                  access.
                </p>
              </div>

              {applyMutation.isError && (
                <ErrorBanner
                  title="Could not submit join request"
                  message={applyMutation.error.message}
                />
              )}

              <div className="field">
                <label className="field-label" htmlFor="invite-join-role">
                  Role you are interested in (optional)
                </label>
                <select
                  id="invite-join-role"
                  className="control"
                  value={selectedRoleId}
                  onChange={(e) => setSelectedRoleId(e.target.value)}
                >
                  <option value="">General Team Member</option>
                  {preview.openRoles.map((role) => (
                    <option key={role.id} value={role.id} disabled={role.isFilled}>
                      {role.title} {role.isFilled ? '(Filled)' : `(${role.slotsAvailable} open)`}
                    </option>
                  ))}
                </select>
              </div>

              <div className="field">
                <div className="label-row">
                  <label className="field-label" htmlFor="invite-join-note">
                    Short intro note (optional)
                  </label>
                  <span className="mono-meta">{message.length}/2000</span>
                </div>
                <textarea
                  id="invite-join-note"
                  rows={3}
                  maxLength={2000}
                  className="control"
                  value={message}
                  onChange={(e) => setMessage(e.target.value)}
                  placeholder="Say hi or share how you plan to contribute to the project..."
                />
              </div>

              {isAuthenticated ? (
                <button
                  type="submit"
                  className="btn btn-primary btn-block"
                  disabled={applyMutation.isPending}
                >
                  {applyMutation.isPending ? 'Sending Request...' : 'Request to Join Team'}
                </button>
              ) : (
                <div className="callout-inset" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                  <div>
                    <strong>Sign in or create a free Rally account to request joining</strong>
                    <p className="field-hint" style={{ marginTop: 2 }}>
                      Your role selection and intro note will stay saved and bring you right back
                      here.
                    </p>
                  </div>
                  <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
                    <Link
                      to="/signin"
                      state={buildAuthState(`Sign in to request joining "${preview.title}".`)}
                      onClick={handlePersistDraft}
                      className="btn btn-primary"
                    >
                      Sign In to Request Join
                    </Link>
                    <Link
                      to="/signup"
                      state={buildAuthState(`Create a Rally account to request joining "${preview.title}".`)}
                      onClick={handlePersistDraft}
                      className="btn btn-secondary"
                    >
                      Create Account
                    </Link>
                  </div>
                </div>
              )}
            </form>
          )}
        </div>
      </section>
    </div>
  );
}

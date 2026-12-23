import { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowRight, Download, ExternalLink } from 'lucide-react';
import { Link, useNavigate } from 'react-router';
import {
  downloadWorkspaceResource,
  fetchDiscordStatus,
  fetchWorkspaceActivity,
  leaveRally,
  removeRallyMember,
  transferRallyOwnership,
  updateRallyStatus,
  updateRecruitmentStatus,
} from '../api/endpoints';
import type { ActivityEventResponse, RallyStatus, RecruitmentStatus } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { DiscordIcon, GitHubIcon } from '../components/BrandIcons';
import { ErrorBanner } from '../components/Feedback';
import { BuilderAvatar } from '../components/BuilderAvatar';
import { BuilderIdentityLink } from '../components/HandleBadge';
import { RallyShowcaseGallery } from '../components/RallyShowcaseGallery';
import { useWorkspaceOverview } from '../layouts/WorkspaceLayout';
import { useMeetingSession } from '../meeting/MeetingSessionContext';
import {
  formatDateShort,
  formatDateTimeShort,
  isValidHttpUrl,
} from '../utils/formatters';

export function WorkspaceOverviewPage() {
  const { overview } = useWorkspaceOverview();
  const { user } = useAuth();
  const { activeCall, leaveCall } = useMeetingSession();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const { rally, members, taskCounts, resources, recentActivity } = overview;
  const isOwner = rally.currentUserRole === 'OWNER';
  const isAtCapacity = rally.currentMemberCount >= rally.maxMembers;

  const discordStatusQuery = useQuery({
    queryKey: ['discord-status', rally.id],
    queryFn: ({ signal }) => fetchDiscordStatus(rally.id, signal),
    staleTime: 30_000,
    retry: false,
  });

  const [extraActivity, setExtraActivity] = useState<ActivityEventResponse[]>([]);
  const [activityPage, setActivityPage] = useState(0);
  const [hasMoreActivity, setHasMoreActivity] = useState(recentActivity.length >= 20);
  const [loadingMoreActivity, setLoadingMoreActivity] = useState(false);
  const [activityError, setActivityError] = useState<string | null>(null);

  const [confirmRemoveUserId, setConfirmRemoveUserId] = useState<string | null>(null);
  const [confirmTransferUserId, setConfirmTransferUserId] = useState<string | null>(null);
  const [confirmLeave, setConfirmLeave] = useState(false);
  const [confirmStatusTarget, setConfirmStatusTarget] = useState<RallyStatus | null>(null);
  const [actionNotice, setActionNotice] = useState<string | null>(null);

  useEffect(() => {
    setExtraActivity([]);
    setActivityPage(0);
    setHasMoreActivity(recentActivity.length >= 20);
  }, [recentActivity]);

  const invalidateRallyWorkspace = () => {
    queryClient.invalidateQueries({ queryKey: ['workspace-overview', rally.id] });
    queryClient.invalidateQueries({ queryKey: ['rally', rally.id] });
    queryClient.invalidateQueries({ queryKey: ['my-rallies'] });
    queryClient.invalidateQueries({ queryKey: ['rallies'] });
    queryClient.invalidateQueries({ queryKey: ['notifications'] });
    queryClient.invalidateQueries({ queryKey: ['notifications-unread-count'] });
  };

  const removeMemberMutation = useMutation({
    mutationFn: (memberUserId: string) => removeRallyMember(rally.id, memberUserId),
    onMutate: () => {
      setActionNotice(null);
    },
    onSuccess: () => {
      setConfirmRemoveUserId(null);
      setActionNotice('Member removed from this Rally. Reopen recruitment manually if needed.');
      invalidateRallyWorkspace();
    },
  });

  const leaveMutation = useMutation({
    mutationFn: () => leaveRally(rally.id),
    onSuccess: () => {
      if (activeCall?.rallyId === rally.id) {
        leaveCall('You left the Rally and were disconnected from the meeting.');
      }
      queryClient.invalidateQueries({ queryKey: ['my-rallies'] });
      queryClient.invalidateQueries({ queryKey: ['rallies'] });
      queryClient.invalidateQueries({ queryKey: ['rally', rally.id] });
      navigate('/my-rallies', { replace: true });
    },
  });

  const recruitmentMutation = useMutation({
    mutationFn: (nextStatus: RecruitmentStatus) => updateRecruitmentStatus(rally.id, nextStatus),
    onMutate: () => {
      setActionNotice(null);
    },
    onSuccess: (updated) => {
      setActionNotice(
        updated.recruitmentStatus === 'OPEN'
          ? 'Recruitment is now open for new applications.'
          : 'Recruitment has been closed.'
      );
      invalidateRallyWorkspace();
    },
  });

  const statusMutation = useMutation({
    mutationFn: (nextStatus: RallyStatus) => updateRallyStatus(rally.id, nextStatus),
    onMutate: () => {
      setActionNotice(null);
    },
    onSuccess: (updated) => {
      setConfirmStatusTarget(null);
      setActionNotice(`Rally status updated to ${updated.status.toLowerCase()}.`);
      invalidateRallyWorkspace();
    },
  });

  const transferOwnershipMutation = useMutation({
    mutationFn: (newOwnerUserId: string) =>
      transferRallyOwnership(rally.id, { newOwnerUserId }),
    onMutate: () => {
      setActionNotice(null);
    },
    onSuccess: (updated) => {
      setConfirmTransferUserId(null);
      setActionNotice(
        `Ownership transferred to ${updated.owner.displayName}. You are now a Member.`
      );
      invalidateRallyWorkspace();
    },
  });

  const handleLoadMoreActivity = async () => {
    setLoadingMoreActivity(true);
    setActivityError(null);
    try {
      const nextPage = activityPage + 1;
      const paged = await fetchWorkspaceActivity(rally.id, { page: nextPage, size: 20 });
      setExtraActivity((prev) => {
        const seen = new Set([...recentActivity, ...prev].map((e) => e.id));
        const unique = paged.content.filter((e) => !seen.has(e.id));
        return [...prev, ...unique];
      });
      setActivityPage(nextPage);
      setHasMoreActivity(!paged.last);
    } catch (err) {
      setActivityError(err instanceof Error ? err.message : 'Could not load older activity.');
    } finally {
      setLoadingMoreActivity(false);
    }
  };

  const allActivity = [...recentActivity, ...extraActivity];
  const combinedError =
    removeMemberMutation.error ||
    leaveMutation.error ||
    recruitmentMutation.error ||
    statusMutation.error ||
    transferOwnershipMutation.error;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      {actionNotice && (
        <div className="alert alert-success" role="status">
          <span>{actionNotice}</span>
          <button
            type="button"
            className="btn-text"
            onClick={() => setActionNotice(null)}
            aria-label="Dismiss message"
            style={{ color: 'var(--success-ink)' }}
          >
            Dismiss
          </button>
        </div>
      )}

      {combinedError && (
        <ErrorBanner title="Action could not be completed" message={combinedError.message} />
      )}

      <div className="ws-grid">
        {/* Left Column: Task Summary, Shared Resources, Recent Activity */}
        <div className="col-stack">
          <section className="card" aria-label="Task status summary">
            <div className="card-head">
              <h2 className="section-h2">Tasks Summary</h2>
              <Link to={`/rallies/${rally.id}/workspace/tasks`} className="btn-text">
                Go to Tasks →
              </Link>
            </div>
            <div className="tasks-summary">
              <div className="task-stat">
                <span className="stat-num">{taskCounts.todo}</span>
                <span className="stat-label">To do</span>
              </div>
              <div className="task-stat task-stat-progress">
                <span className="stat-num" style={{ color: '#805600' }}>
                  {taskCounts.inProgress}
                </span>
                <span className="stat-label">In progress</span>
              </div>
              <div className="task-stat task-stat-done">
                <span className="stat-num" style={{ color: 'var(--brand-evergreen)' }}>
                  {taskCounts.done}
                </span>
                <span className="stat-label">Done</span>
              </div>
            </div>
          </section>

          <section className="card" aria-label="Shared resources summary">
            <div className="card-head">
              <h2 className="section-h2">Shared Resources</h2>
              <Link to={`/rallies/${rally.id}/workspace/resources`} className="btn-text">
                Go to Resources →
              </Link>
            </div>
            {resources.length === 0 ? (
              <p className="field-hint">
                No resource links pinned yet. Add documentation or repository links in Resources.
              </p>
            ) : (
              <div className="resource-list">
                {resources.slice(0, 5).map((res) =>
                  res.isFile ? (
                    <div key={res.id} className="resource-row">
                      <strong style={{ overflowWrap: 'anywhere' }}>{res.title}</strong>
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        onClick={() =>
                          void downloadWorkspaceResource(
                            rally.id,
                            res.id,
                            res.fileName ?? res.title
                          )
                        }
                      >
                        <Download size={13} aria-hidden="true" />
                        <span>Download file</span>
                      </button>
                    </div>
                  ) : res.url && isValidHttpUrl(res.url) ? (
                    <a
                      key={res.id}
                      href={res.url}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="resource-row"
                    >
                      <strong style={{ overflowWrap: 'anywhere' }}>{res.title}</strong>
                      <span
                        className="resource-url"
                        style={{ display: 'inline-flex', alignItems: 'center', gap: 4, flexShrink: 0 }}
                      >
                        <span>Open link</span>
                        <ExternalLink size={12} aria-hidden="true" />
                      </span>
                    </a>
                  ) : (
                    <div key={res.id} className="resource-row">
                      <strong>{res.title}</strong>
                      <span className="mono-meta">Invalid URL</span>
                    </div>
                  )
                )}
              </div>
            )}
          </section>

          <section className="card" aria-label="Workspace integrations">
            <div className="card-head">
              <h2 className="section-h2">Connected Apps</h2>
              <span className="mono-meta">TEAM WORKFLOWS</span>
            </div>

            <div className="integration-row-list">
              <Link to={`/rallies/${rally.id}/workspace/github`} className="integration-summary-row">
                <div style={{ display: 'flex', alignItems: 'center', gap: 11, minWidth: 0 }}>
                  <span className="brand-icon-well is-github">
                    <GitHubIcon size={17} />
                  </span>
                  <div style={{ minWidth: 0 }}>
                    <div style={{ fontWeight: 700, fontSize: 14 }}>GitHub</div>
                    <div className="field-hint" style={{ overflowWrap: 'anywhere' }}>
                      {rally.githubRepoUrl
                        ? rally.githubRepoUrl.replace(/^https?:\/\/github\.com\//i, '')
                        : isOwner
                          ? 'Link your repository for commits, PRs & issues'
                          : 'No repository linked yet'}
                    </div>
                  </div>
                </div>
                <span className={`chip ${rally.githubRepoUrl ? 'chip-evergreen' : 'chip-neutral'}`}>
                  {rally.githubRepoUrl ? 'Linked' : 'Set up'}
                </span>
              </Link>

              <Link to={`/rallies/${rally.id}/workspace/discord`} className="integration-summary-row">
                <div style={{ display: 'flex', alignItems: 'center', gap: 11, minWidth: 0 }}>
                  <span className="brand-icon-well is-discord">
                    <DiscordIcon size={17} />
                  </span>
                  <div style={{ minWidth: 0 }}>
                    <div style={{ fontWeight: 700, fontSize: 14 }}>Discord</div>
                    <div className="field-hint">
                      {discordStatusQuery.data?.configured && discordStatusQuery.data?.enabled
                        ? 'Channel updates active for tasks & meetings'
                        : isOwner
                          ? 'Stream applications, tasks & meeting alerts'
                          : 'Not configured by owner yet'}
                    </div>
                  </div>
                </div>
                <span
                  className={`chip ${
                    discordStatusQuery.data?.configured && discordStatusQuery.data?.enabled
                      ? 'chip-evergreen'
                      : 'chip-neutral'
                  }`}
                >
                  {discordStatusQuery.data?.configured
                    ? discordStatusQuery.data?.enabled
                      ? 'Connected'
                      : 'Paused'
                    : 'Set up'}
                </span>
              </Link>
            </div>
          </section>

          <RallyShowcaseGallery title="Project Showcase" mediaItems={rally.mediaItems} compact />

          <section className="card" aria-label="Recent workspace activity">
            <div className="card-head">
              <h2 className="section-h2">Recent Activity</h2>
              <Link to={`/rallies/${rally.id}/workspace/chat`} className="btn-text">
                Open Chat →
              </Link>
            </div>

            {allActivity.length === 0 ? (
              <p className="field-hint">
                Team activity such as joined members, created or completed tasks, and added resources
                will appear here.
              </p>
            ) : (
              <div className="activity-list">
                {allActivity.map((event) => (
                  <div key={event.id} className="activity-item">
                    <span style={{ overflowWrap: 'anywhere' }}>{event.summary}</span>
                    <span className="mono-meta" style={{ whiteSpace: 'nowrap' }}>
                      {formatDateTimeShort(event.createdAt)}
                    </span>
                  </div>
                ))}
              </div>
            )}

            {activityError && <span className="field-error">{activityError}</span>}

            {hasMoreActivity && (
              <div>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={loadingMoreActivity}
                  onClick={handleLoadMoreActivity}
                >
                  {loadingMoreActivity ? 'Loading...' : 'Load older activity'}
                </button>
              </div>
            )}
          </section>
        </div>

        {/* Right Column: Active Members, Lifecycle Controls, Quick Destinations */}
        <div className="col-stack">
          <section className="card" aria-label="Active team members">
            <div className="card-head">
              <h2 className="section-h2">Team Members</h2>
              <span className="mono-meta">
                {members.length} / {rally.maxMembers} MEMBERS
              </span>
            </div>

            <div className="member-list">
              {members.map((member) => {
                const isSelf = user?.id === member.userId;
                const canRemove = isOwner && member.role !== 'OWNER';
                const canTransfer = isOwner && rally.status === 'ACTIVE' && member.role !== 'OWNER';
                const isConfirmingRemove = confirmRemoveUserId === member.userId;
                const isConfirmingTransfer = confirmTransferUserId === member.userId;

                return (
                  <div key={member.userId} style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                    <div className="member-row">
                      <div className="member-left">
                        <BuilderAvatar
                          displayName={member.displayName}
                          avatarUrl={member.avatarUrl}
                          size="sm"
                        />
                        <div style={{ minWidth: 0 }}>
                          <div style={{ fontWeight: 700, overflowWrap: 'anywhere' }}>
                            <BuilderIdentityLink
                              userId={member.userId}
                              displayName={member.displayName}
                              username={member.username}
                            />
                            {isSelf ? ' (You)' : ''}
                          </div>
                          <div className="mono-meta">Joined {formatDateShort(member.joinedAt)}</div>
                        </div>
                      </div>

                      <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                        <span
                          className={`chip ${
                            member.role === 'OWNER' ? 'chip-evergreen' : 'chip-neutral'
                          }`}
                        >
                          {member.role === 'OWNER' ? 'Owner' : 'Member'}
                        </span>
                        {canTransfer && !isConfirmingTransfer && !isConfirmingRemove && (
                          <button
                            type="button"
                            className="btn-text"
                            onClick={() => {
                              setConfirmRemoveUserId(null);
                              setConfirmTransferUserId(member.userId);
                            }}
                          >
                            Make Owner
                          </button>
                        )}
                        {canRemove && !isConfirmingRemove && !isConfirmingTransfer && (
                          <button
                            type="button"
                            className="btn-text"
                            style={{ color: 'var(--destructive)' }}
                            onClick={() => {
                              setConfirmTransferUserId(null);
                              setConfirmRemoveUserId(member.userId);
                            }}
                          >
                            Remove
                          </button>
                        )}
                      </div>
                    </div>

                    {isConfirmingTransfer && (
                      <div className="confirm-box" role="alert">
                        <span className="confirm-text">
                          Transfer ownership of {rally.title} to {member.displayName}? You will
                          remain an active Member.
                        </span>
                        <div style={{ display: 'flex', gap: 8 }}>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            disabled={transferOwnershipMutation.isPending}
                            onClick={() => setConfirmTransferUserId(null)}
                          >
                            Cancel
                          </button>
                          <button
                            type="button"
                            className="btn btn-primary btn-sm"
                            disabled={transferOwnershipMutation.isPending}
                            onClick={() => transferOwnershipMutation.mutate(member.userId)}
                          >
                            {transferOwnershipMutation.isPending
                              ? 'Transferring...'
                              : 'Confirm Transfer'}
                          </button>
                        </div>
                      </div>
                    )}

                    {isConfirmingRemove && (
                      <div className="confirm-box" role="alert">
                        <span className="confirm-text">
                          Remove {member.displayName} from this Rally?
                        </span>
                        <div style={{ display: 'flex', gap: 8 }}>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            disabled={removeMemberMutation.isPending}
                            onClick={() => setConfirmRemoveUserId(null)}
                          >
                            Cancel
                          </button>
                          <button
                            type="button"
                            className="btn btn-destructive-outline btn-sm"
                            disabled={removeMemberMutation.isPending}
                            onClick={() => removeMemberMutation.mutate(member.userId)}
                          >
                            {removeMemberMutation.isPending ? 'Removing...' : 'Confirm Remove'}
                          </button>
                        </div>
                      </div>
                    )}
                  </div>
                );
              })}
            </div>

            {!isOwner && (
              <div style={{ paddingTop: 6, borderTop: '1px solid var(--border-subtle)' }}>
                {!confirmLeave ? (
                  <button
                    type="button"
                    className="btn btn-destructive-outline btn-sm"
                    onClick={() => setConfirmLeave(true)}
                  >
                    Leave Rally
                  </button>
                ) : (
                  <div className="confirm-box" role="alert">
                    <span className="confirm-text">
                      Leave {rally.title}? You can only rejoin later by applying or receiving a new
                      invitation.
                    </span>
                    <div style={{ display: 'flex', gap: 8 }}>
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        disabled={leaveMutation.isPending}
                        onClick={() => setConfirmLeave(false)}
                      >
                        Stay
                      </button>
                      <button
                        type="button"
                        className="btn btn-destructive-outline btn-sm"
                        disabled={leaveMutation.isPending}
                        onClick={() => leaveMutation.mutate()}
                      >
                        {leaveMutation.isPending ? 'Leaving...' : 'Confirm Leave'}
                      </button>
                    </div>
                  </div>
                )}
              </div>
            )}
          </section>

          {isOwner && (
            <section className="card" aria-label="Owner rally controls">
              <h2 className="section-h2">Owner Controls</h2>

              {rally.status === 'ACTIVE' && (
                <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
                    <span style={{ fontSize: 13.5, color: 'var(--ink-muted)' }}>
                      Recruitment:{' '}
                      <strong>
                        {rally.recruitmentStatus === 'OPEN' ? 'Open' : 'Closed'}
                      </strong>
                    </span>
                    {rally.recruitmentStatus === 'OPEN' ? (
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        disabled={recruitmentMutation.isPending}
                        onClick={() => recruitmentMutation.mutate('CLOSED')}
                      >
                        {recruitmentMutation.isPending ? 'Updating...' : 'Close Recruitment'}
                      </button>
                    ) : (
                      <button
                        type="button"
                        className="btn btn-primary btn-sm"
                        disabled={isAtCapacity || recruitmentMutation.isPending}
                        onClick={() => recruitmentMutation.mutate('OPEN')}
                      >
                        {recruitmentMutation.isPending ? 'Updating...' : 'Reopen Recruitment'}
                      </button>
                    )}
                  </div>
                  {rally.recruitmentStatus === 'CLOSED' && isAtCapacity && (
                    <span className="field-hint">
                      Team is full ({rally.currentMemberCount} / {rally.maxMembers}). Increase max
                      members in Edit Rally or remove a member before reopening recruitment.
                    </span>
                  )}

                  <div
                    style={{
                      display: 'flex',
                      gap: 8,
                      flexWrap: 'wrap',
                      paddingTop: 10,
                      borderTop: '1px solid var(--border-subtle)',
                    }}
                  >
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => setConfirmStatusTarget('COMPLETED')}
                    >
                      Mark Completed
                    </button>
                    <button
                      type="button"
                      className="btn btn-destructive-outline btn-sm"
                      onClick={() => setConfirmStatusTarget('CANCELLED')}
                    >
                      Cancel Rally
                    </button>
                  </div>
                </div>
              )}

              {(rally.status === 'COMPLETED' || rally.status === 'CANCELLED') && (
                <div>
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={() => setConfirmStatusTarget('ARCHIVED')}
                  >
                    Archive Rally
                  </button>
                </div>
              )}

              {rally.status === 'ARCHIVED' && (
                <p className="field-hint">This Rally is archived. Settings and status are locked.</p>
              )}

              {confirmStatusTarget && (
                <div className="confirm-box" role="alert">
                  <span className="confirm-text">
                    {confirmStatusTarget === 'COMPLETED' &&
                      'Mark this Rally as Completed? Recruitment will close.'}
                    {confirmStatusTarget === 'CANCELLED' &&
                      'Cancel this Rally? Recruitment will close.'}
                    {confirmStatusTarget === 'ARCHIVED' &&
                      'Archive this Rally? Archived Rallies cannot be edited.'}
                  </span>
                  <div style={{ display: 'flex', gap: 8 }}>
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      disabled={statusMutation.isPending}
                      onClick={() => setConfirmStatusTarget(null)}
                    >
                      Back
                    </button>
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      disabled={statusMutation.isPending}
                      onClick={() => statusMutation.mutate(confirmStatusTarget)}
                    >
                      {statusMutation.isPending ? 'Saving...' : 'Confirm'}
                    </button>
                  </div>
                </div>
              )}

              <div
                style={{
                  display: 'flex',
                  gap: 10,
                  flexWrap: 'wrap',
                  paddingTop: 10,
                  borderTop: '1px solid var(--border-subtle)',
                }}
              >
                <Link to={`/rallies/${rally.id}/applications`} className="btn btn-secondary btn-sm">
                  Review Applications
                </Link>
                <Link to={`/rallies/${rally.id}/invitations`} className="btn btn-secondary btn-sm">
                  Manage Invitations
                </Link>
                <Link to={`/rallies/${rally.id}/edit`} className="btn btn-secondary btn-sm">
                  Edit Rally Settings
                </Link>
              </div>
            </section>
          )}

          <section className="card" aria-label="Workspace destinations">
            <h2 className="section-h2">Workspace Areas</h2>
            <div className="quick-links">
              <Link to={`/rallies/${rally.id}/workspace/tasks`} className="quick-link-card">
                <span>Tasks Board</span>
                <ArrowRight size={15} aria-hidden="true" />
              </Link>
              <Link to={`/rallies/${rally.id}/workspace/resources`} className="quick-link-card">
                <span>Shared Resources</span>
                <ArrowRight size={15} aria-hidden="true" />
              </Link>
              <Link to={`/rallies/${rally.id}/workspace/github`} className="quick-link-card">
                <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
                  <GitHubIcon size={15} />
                  <span>GitHub Repository</span>
                </span>
                <ArrowRight size={15} aria-hidden="true" />
              </Link>
              <Link to={`/rallies/${rally.id}/workspace/discord`} className="quick-link-card">
                <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
                  <DiscordIcon size={15} />
                  <span>Discord Channel</span>
                </span>
                <ArrowRight size={15} aria-hidden="true" />
              </Link>
              <Link to={`/rallies/${rally.id}/workspace/chat`} className="quick-link-card">
                <span>Team Chat</span>
                <ArrowRight size={15} aria-hidden="true" />
              </Link>
              <Link to={`/rallies/${rally.id}/workspace/meetings`} className="quick-link-card">
                <span>Team Meetings</span>
                <ArrowRight size={15} aria-hidden="true" />
              </Link>
            </div>
          </section>
        </div>
      </div>
    </div>
  );
}

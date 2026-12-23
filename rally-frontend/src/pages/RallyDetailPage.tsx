import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, CalendarPlus, CheckCircle2, Download, ExternalLink, FolderGit2, Lock } from 'lucide-react';
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router';
import { ApiError } from '../api/client';
import { fetchMyApplications, fetchRallyDetail, submitRallyApplication } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import {
  clearPendingIntent,
  readPendingIntentForRally,
  savePendingIntent,
  type AuthRedirectState,
} from '../auth/pendingIntent';
import {
  CategoryChip,
  RallyStatusChip,
  RecruitmentChip,
  SkillChip,
} from '../components/Chips';
import { ErrorBanner } from '../components/Feedback';
import { BuilderAvatar } from '../components/BuilderAvatar';
import { BuilderIdentityLink } from '../components/HandleBadge';
import { RallyLogo } from '../components/RallyLogo';
import { RallyShowcaseGallery } from '../components/RallyShowcaseGallery';
import { buildGoogleCalendarUrl, downloadCalendarIcs } from '../utils/calendarLinks';
import { formatDateShort, isValidHttpUrl } from '../utils/formatters';

export function RallyDetailPage() {
  const { rallyId = '' } = useParams<{ rallyId: string }>();
  const [searchParams, setSearchParams] = useSearchParams();
  const { isAuthenticated, isInitializing, user } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const flashNotice = (location.state as { notice?: string } | null)?.notice ?? null;
  const [dismissedNotice, setDismissedNotice] = useState(false);

  const [selectedRoleId, setSelectedRoleId] = useState<string>('');
  const [message, setMessage] = useState<string>('');
  const [resumedIntentBanner, setResumedIntentBanner] = useState<boolean>(false);
  const [submittedAppSuccess, setSubmittedAppSuccess] = useState<boolean>(false);

  const applySectionRef = useRef<HTMLElement | null>(null);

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

  const myApplicationsQuery = useQuery({
    queryKey: ['my-applications'],
    queryFn: ({ signal }) => fetchMyApplications(signal),
    enabled:
      Boolean(rallyQuery.data) &&
      isAuthenticated &&
      !isInitializing &&
      !rallyQuery.data?.isMember,
    staleTime: 30_000,
  });

  // Restore pending application draft if the visitor just returned from Sign In / Sign Up
  useEffect(() => {
    if (!rallyId) return;
    const saved = readPendingIntentForRally(rallyId);
    if (saved) {
      setSelectedRoleId(saved.openRoleId);
      setMessage(saved.message);
      if (isAuthenticated || searchParams.get('intent') === 'apply') {
        setResumedIntentBanner(true);
        setTimeout(() => {
          applySectionRef.current?.scrollIntoView({ behavior: 'smooth', block: 'center' });
        }, 80);
      }
    }
  }, [rallyId, isAuthenticated, searchParams]);

  const applyMutation = useMutation({
    mutationFn: (payload: { openRoleId?: string | null; message?: string | null }) =>
      submitRallyApplication(rallyId, payload),
    onSuccess: () => {
      clearPendingIntent();
      setResumedIntentBanner(false);
      setSubmittedAppSuccess(true);
      setMessage('');
      if (searchParams.has('intent')) {
        const next = new URLSearchParams(searchParams);
        next.delete('intent');
        setSearchParams(next, { replace: true });
      }
      queryClient.invalidateQueries({ queryKey: ['my-applications'] });
    },
  });

  const redirectToSignInForApply = (roleIdOverride?: string, roleTitleOverride?: string | null) => {
    if (!rallyQuery.data) return;
    const chosenRoleId = roleIdOverride ?? selectedRoleId;
    const chosenRoleTitle =
      roleTitleOverride ??
      rallyQuery.data.openRoles.find((r) => r.id === chosenRoleId)?.title ??
      null;

    const intent = {
      type: 'apply' as const,
      rallyId: rallyQuery.data.id,
      rallyTitle: rallyQuery.data.title,
      openRoleId: chosenRoleId,
      openRoleTitle: chosenRoleTitle,
      message,
    };

    savePendingIntent(intent);

    navigate('/signin', {
      state: {
        from: `/rallies/${rallyQuery.data.id}?intent=apply`,
        reason: chosenRoleTitle
          ? `Sign in or create an account to apply for "${chosenRoleTitle}" on ${rallyQuery.data.title}.`
          : `Sign in or create an account to submit your application to ${rallyQuery.data.title}.`,
        pendingIntent: intent,
      } satisfies AuthRedirectState,
    });
  };

  const handleApplySubmit = (e: FormEvent) => {
    e.preventDefault();
    if (!isAuthenticated) {
      redirectToSignInForApply();
      return;
    }

    setSubmittedAppSuccess(false);
    applyMutation.mutate({
      openRoleId: selectedRoleId || null,
      message: message.trim() || null,
    });
  };

  const handlePickRole = (roleId: string, roleTitle: string) => {
    setSelectedRoleId(roleId);
    if (!isAuthenticated) {
      redirectToSignInForApply(roleId, roleTitle);
      return;
    }
    applySectionRef.current?.scrollIntoView({ behavior: 'smooth', block: 'center' });
  };

  if (isInitializing || rallyQuery.isPending) {
    return (
      <div className="container" style={{ paddingTop: 28, paddingBottom: 56 }}>
        <div className="skeleton" style={{ width: 140, height: 18, marginBottom: 20 }} />
        <div className="detail-grid">
          <div className="card">
            <div className="skeleton" style={{ width: '40%', height: 22 }} />
            <div className="skeleton" style={{ width: '75%', height: 34 }} />
            <div className="skeleton" style={{ width: '100%', height: 84 }} />
          </div>
          <div className="card">
            <div className="skeleton" style={{ width: '60%', height: 24 }} />
            <div className="skeleton" style={{ width: '100%', height: 96 }} />
          </div>
        </div>
      </div>
    );
  }

  if (rallyQuery.isError) {
    const err = rallyQuery.error;
    const apiErr = err instanceof ApiError ? err : null;

    // Never reveal title, open roles, or capacity on private 401/403 responses
    if (apiErr?.status === 401) {
      return (
        <div className="container" style={{ padding: '40px 32px 64px' }}>
          <Link to="/discover" className="back-link" style={{ marginBottom: 18 }}>
            <ArrowLeft size={16} aria-hidden="true" />
            Back to Discover
          </Link>
          <div className="card card-lg" style={{ maxWidth: 620 }}>
            <span className="chip chip-neutral" style={{ alignSelf: 'flex-start' }}>
              <Lock size={13} aria-hidden="true" /> Private Rally
            </span>
            <h1 className="page-title" style={{ fontSize: 30 }}>
              Sign in required to view this Rally
            </h1>
            <p style={{ color: 'var(--ink-muted)' }}>
              Private Rallies are invite-only and visible only to active members. Sign in with an
              invited member account to check access.
            </p>
            <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap' }}>
              <Link
                to="/signin"
                state={{
                  from: `/rallies/${rallyId}`,
                  reason: 'Sign in to view this Rally if you are a member.',
                } satisfies AuthRedirectState}
                className="btn btn-primary"
              >
                Sign In
              </Link>
              <Link to="/discover" className="btn btn-secondary">
                Browse Public Rallies
              </Link>
            </div>
          </div>
        </div>
      );
    }

    if (apiErr?.status === 403) {
      return (
        <div className="container" style={{ padding: '40px 32px 64px' }}>
          <Link to="/discover" className="back-link" style={{ marginBottom: 18 }}>
            <ArrowLeft size={16} aria-hidden="true" />
            Back to Discover
          </Link>
          <div className="card card-lg" style={{ maxWidth: 620 }}>
            <span className="chip chip-destructive" style={{ alignSelf: 'flex-start' }}>
              <Lock size={13} aria-hidden="true" /> Invite-Only Access
            </span>
            <h1 className="page-title" style={{ fontSize: 30 }}>
              This Rally is private
            </h1>
            <p style={{ color: 'var(--ink-muted)' }}>
              {apiErr.message ||
                'Private Rallies are invite-only. You must be an active member or accept an invitation to view details.'}
            </p>
            <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap' }}>
              <Link to="/invitations" className="btn btn-primary">
                Check My Invitations
              </Link>
              <Link to="/discover" className="btn btn-secondary">
                Browse Public Rallies
              </Link>
            </div>
          </div>
        </div>
      );
    }

    return (
      <div className="container" style={{ padding: '40px 32px 64px' }}>
        <Link to="/discover" className="back-link" style={{ marginBottom: 18 }}>
          <ArrowLeft size={16} aria-hidden="true" />
          Back to Discover
        </Link>
        <ErrorBanner
          title={apiErr?.status === 404 ? 'Rally not found' : 'Unable to load Rally'}
          message={err.message}
          onRetry={apiErr?.status === 404 ? undefined : () => rallyQuery.refetch()}
        />
      </div>
    );
  }

  const rally = rallyQuery.data;
  if (!rally) return null;

  const allSkills = new Map<number, string>();
  for (const role of rally.openRoles) {
    for (const skill of role.requiredSkills) {
      allSkills.set(skill.id, skill.name);
    }
  }

  const totalOpenSlots = rally.openRoles.reduce((acc, role) => acc + role.slotsAvailable, 0);
  const canApply =
    rally.isPublic &&
    rally.status === 'ACTIVE' &&
    rally.recruitmentStatus === 'OPEN' &&
    !rally.isMember;

  const myRallyApps = (myApplicationsQuery.data ?? []).filter((app) => app.rallyId === rally.id);
  const existingPendingApp = myRallyApps.find((app) => app.status === 'PENDING') ?? null;
  const previousClosedApp =
    !existingPendingApp
      ? myRallyApps.find((app) => app.status === 'REJECTED' || app.status === 'WITHDRAWN') ?? null
      : null;

  return (
    <div className="container" style={{ paddingBottom: 64 }}>
      <div
        style={{
          padding: '22px 0 18px',
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          flexWrap: 'wrap',
          gap: 12,
        }}
      >
        <Link to="/discover" className="back-link">
          <ArrowLeft size={16} aria-hidden="true" />
          Back to Discover
        </Link>

        {rally.isMember && (
          <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
            {rally.currentUserRole === 'OWNER' && (
              <>
                <Link to={`/rallies/${rally.id}/applications`} className="btn btn-secondary btn-sm">
                  Review Applications
                </Link>
                <Link to={`/rallies/${rally.id}/invitations`} className="btn btn-secondary btn-sm">
                  Invite Builders
                </Link>
                <Link to={`/rallies/${rally.id}/edit`} className="btn btn-secondary btn-sm">
                  Edit Rally
                </Link>
              </>
            )}
            <Link to={`/rallies/${rally.id}/workspace`} className="btn btn-primary btn-sm">
              Open Workspace
            </Link>
          </div>
        )}
      </div>

      {flashNotice && !dismissedNotice && (
        <div className="alert alert-success" role="status" style={{ marginBottom: 20 }}>
          <div>
            <strong style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
              <CheckCircle2 size={16} aria-hidden="true" />
              {flashNotice}
            </strong>
            <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', marginTop: 10 }}>
              <Link to="/my-rallies" className="btn btn-secondary btn-sm">
                View in My Rallies
              </Link>
              {rally.currentUserRole === 'OWNER' && (
                <Link to={`/rallies/${rally.id}/edit`} className="btn btn-secondary btn-sm">
                  Edit Rally
                </Link>
              )}
            </div>
          </div>
          <button
            type="button"
            className="btn-text"
            onClick={() => setDismissedNotice(true)}
            aria-label="Dismiss notification"
          >
            Dismiss
          </button>
        </div>
      )}

      <div className="detail-grid">
        {/* Left Column: Summary & Open Roles */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
          <section className="card">
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
              <CategoryChip category={rally.category} />
              <RallyStatusChip status={rally.status} />
              <RecruitmentChip status={rally.recruitmentStatus} />
              {!rally.isPublic && (
                <span className="chip chip-neutral">
                  <Lock size={12} aria-hidden="true" /> Private (Invite-Only)
                </span>
              )}
            </div>

            <div className="rally-title-with-logo">
              <RallyLogo title={rally.title} logoUrl={rally.logoUrl} size="lg" />
              <h1 className="page-title" style={{ fontSize: 'clamp(28px, 4vw, 36px)' }}>
                {rally.title}
              </h1>
            </div>

            <div
              style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: 12,
                flexWrap: 'wrap',
              }}
            >
              <div
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: 10,
                  fontSize: 14,
                  color: 'var(--ink-muted)',
                }}
              >
                <BuilderAvatar
                  displayName={rally.owner.displayName}
                  avatarUrl={rally.owner.avatarUrl}
                  size="sm"
                />
                <span>
                  Organized by{' '}
                  <BuilderIdentityLink
                    userId={rally.owner.id}
                    displayName={rally.owner.displayName}
                    username={rally.owner.username}
                  />
                </span>
              </div>

              {rally.githubRepoUrl && isValidHttpUrl(rally.githubRepoUrl) && (
                <a
                  href={rally.githubRepoUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="btn btn-secondary btn-sm"
                >
                  <FolderGit2 size={14} aria-hidden="true" />
                  <span>{rally.githubRepoUrl.replace(/^https?:\/\/github\.com\//i, '')}</span>
                  <ExternalLink size={12} aria-hidden="true" />
                </a>
              )}
            </div>

            <p style={{ fontSize: 15.5, whiteSpace: 'pre-line', color: 'var(--ink-primary)' }}>
              {rally.description}
            </p>

            {allSkills.size > 0 && (
              <div>
                <div
                  style={{
                    fontSize: 12.5,
                    fontWeight: 700,
                    marginBottom: 8,
                    color: 'var(--ink-primary)',
                  }}
                >
                  Skills Needed Across Roles
                </div>
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
                  {Array.from(allSkills.entries()).map(([id, name]) => (
                    <SkillChip key={id} name={name} />
                  ))}
                </div>
              </div>
            )}
          </section>

          <RallyShowcaseGallery title="Project Mockups & Showcase" mediaItems={rally.mediaItems} />

          <section className="card">
            <div
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'baseline',
                gap: 10,
                flexWrap: 'wrap',
              }}
            >
              <h2 className="section-h2">Open Roles</h2>
              <span className="mono-meta">
                {rally.openRoles.length} {rally.openRoles.length === 1 ? 'ROLE' : 'ROLES'} ·{' '}
                {totalOpenSlots} {totalOpenSlots === 1 ? 'SLOT' : 'SLOTS'} AVAILABLE
              </span>
            </div>

            {rally.openRoles.length === 0 ? (
              <p style={{ fontSize: 14.5, color: 'var(--ink-muted)' }}>
                This Rally has not listed specific sub-roles. You can still submit a general team
                application while recruitment is open.
              </p>
            ) : (
              rally.openRoles.map((role) => (
                <article key={role.id} className="role-card">
                  <div
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      gap: 10,
                      flexWrap: 'wrap',
                    }}
                  >
                    <h3
                      style={{
                        fontFamily: 'var(--font-display)',
                        fontSize: 20,
                        fontWeight: 700,
                      }}
                    >
                      {role.title}
                    </h3>
                    <span className={`chip ${role.isFilled ? 'chip-neutral' : 'chip-marigold'}`}>
                      {role.isFilled
                        ? 'Role Filled'
                        : `${role.slotsAvailable} ${
                            role.slotsAvailable === 1 ? 'slot' : 'slots'
                          } remaining`}
                    </span>
                  </div>

                  {role.description && (
                    <p style={{ fontSize: 14, color: 'var(--ink-muted)' }}>{role.description}</p>
                  )}

                  <div
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      gap: 12,
                      flexWrap: 'wrap',
                      paddingTop: 8,
                      borderTop: '1px solid var(--border-subtle)',
                    }}
                  >
                    <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
                      {role.requiredSkills.map((skill) => (
                        <SkillChip key={skill.id} name={skill.name} />
                      ))}
                    </div>

                    {canApply && !role.isFilled && (
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        onClick={() => handlePickRole(role.id, role.title)}
                      >
                        {isAuthenticated ? 'Select Role' : 'Apply for Role'}
                      </button>
                    )}
                  </div>
                </article>
              ))
            )}
          </section>
        </div>

        {/* Right Column: Team Details & Apply Form */}
        <aside style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
          <section className="card">
            <h2 className="section-h2">Team &amp; Deadlines</h2>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
              <div className="kv-row">
                <span style={{ color: 'var(--ink-muted)' }}>Team capacity</span>
                <strong>
                  {rally.currentMemberCount} / {rally.maxMembers} members
                </strong>
              </div>
              <div className="kv-row">
                <span style={{ color: 'var(--ink-muted)' }}>Application deadline</span>
                <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'flex-end', gap: 4 }}>
                  <strong>{formatDateShort(rally.recruitmentDeadline)}</strong>
                  {rally.recruitmentDeadline && (
                    <div className="calendar-mini-links">
                      <a
                        href={buildGoogleCalendarUrl({
                          uid: `${rally.id}-recruit`,
                          title: `${rally.title} — Application Deadline`,
                          description: `Final date to apply to ${rally.title} on Rally.`,
                          location: `${window.location.origin}/rallies/${rally.id}`,
                          startAt: rally.recruitmentDeadline,
                          durationMinutes: 60,
                        })}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="calendar-mini-link"
                      >
                        <CalendarPlus size={11} aria-hidden="true" />
                        <span>Google Cal</span>
                      </a>
                      <button
                        type="button"
                        className="calendar-mini-link"
                        onClick={() =>
                          downloadCalendarIcs(
                            {
                              uid: `${rally.id}-recruit`,
                              title: `${rally.title} — Application Deadline`,
                              description: `Final date to apply to ${rally.title} on Rally.`,
                              location: `${window.location.origin}/rallies/${rally.id}`,
                              startAt: rally.recruitmentDeadline!,
                              durationMinutes: 60,
                            },
                            `rally-application-deadline-${rally.id.slice(0, 8)}.ics`
                          )
                        }
                      >
                        <Download size={11} aria-hidden="true" />
                        <span>.ics</span>
                      </button>
                    </div>
                  )}
                </div>
              </div>
              <div className="kv-row">
                <span style={{ color: 'var(--ink-muted)' }}>Project milestone</span>
                <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'flex-end', gap: 4 }}>
                  <strong>{formatDateShort(rally.projectDeadline)}</strong>
                  {rally.projectDeadline && (
                    <div className="calendar-mini-links">
                      <a
                        href={buildGoogleCalendarUrl({
                          uid: `${rally.id}-milestone`,
                          title: `${rally.title} — Project Milestone`,
                          description: `Target project milestone for ${rally.title} on Rally.`,
                          location: `${window.location.origin}/rallies/${rally.id}`,
                          startAt: rally.projectDeadline,
                          durationMinutes: 60,
                        })}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="calendar-mini-link"
                      >
                        <CalendarPlus size={11} aria-hidden="true" />
                        <span>Google Cal</span>
                      </a>
                      <button
                        type="button"
                        className="calendar-mini-link"
                        onClick={() =>
                          downloadCalendarIcs(
                            {
                              uid: `${rally.id}-milestone`,
                              title: `${rally.title} — Project Milestone`,
                              description: `Target project milestone for ${rally.title} on Rally.`,
                              location: `${window.location.origin}/rallies/${rally.id}`,
                              startAt: rally.projectDeadline!,
                              durationMinutes: 60,
                            },
                            `rally-milestone-${rally.id.slice(0, 8)}.ics`
                          )
                        }
                      >
                        <Download size={11} aria-hidden="true" />
                        <span>.ics</span>
                      </button>
                    </div>
                  )}
                </div>
              </div>
              <div className="kv-row">
                <span style={{ color: 'var(--ink-muted)' }}>Visibility</span>
                <strong>{rally.isPublic ? 'Public Discovery' : 'Private (Invite-Only)'}</strong>
              </div>
            </div>

            {rally.members && rally.members.length > 0 && (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 8, paddingTop: 6 }}>
                <span style={{ fontSize: 12.5, fontWeight: 700, color: 'var(--ink-primary)' }}>
                  Current Active Team
                </span>
                {rally.members.map((member) => (
                  <div
                    key={member.userId}
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      gap: 10,
                      padding: '8px 10px',
                      background: 'var(--bg-page)',
                      border: '1px solid var(--border-subtle)',
                      borderRadius: 8,
                      fontSize: 13.5,
                    }}
                  >
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                      <BuilderAvatar
                        displayName={member.displayName}
                        avatarUrl={member.avatarUrl}
                        size="sm"
                      />
                      <BuilderIdentityLink
                        userId={member.userId}
                        displayName={member.displayName}
                        username={member.username}
                      />
                    </div>
                    <span
                      className={`chip ${member.role === 'OWNER' ? 'chip-evergreen' : 'chip-neutral'}`}
                    >
                      {member.role === 'OWNER' ? 'Owner' : 'Member'}
                    </span>
                  </div>
                ))}
              </div>
            )}
          </section>

          <section id="apply-panel" ref={applySectionRef} className="card">
            <h2 className="section-h2">Apply to Join</h2>

            {rally.isMember && (
              <div className="callout-inset">
                <strong>You are a member of this Rally</strong>
                <p style={{ color: 'var(--ink-muted)' }}>
                  Active members cannot submit another application. Collaborate with your team inside
                  the workspace.
                </p>
                <div style={{ marginTop: 6 }}>
                  <Link to={`/rallies/${rally.id}/workspace`} className="btn btn-primary btn-sm">
                    Open Workspace
                  </Link>
                </div>
              </div>
            )}

            {!rally.isMember && !rally.isPublic && (
              <div className="callout-inset">
                <strong>Private Rally (Invite-Only)</strong>
                <p style={{ color: 'var(--ink-muted)' }}>
                  Private Rallies do not accept direct applications. Only invited members may join.
                </p>
              </div>
            )}

            {!rally.isMember && rally.isPublic && (rally.status !== 'ACTIVE' || rally.recruitmentStatus !== 'OPEN') && (
              <div className="callout-inset">
                <strong>Recruitment is currently closed</strong>
                <p style={{ color: 'var(--ink-muted)' }}>
                  This Rally is not accepting new applications right now.
                </p>
              </div>
            )}

            {canApply && (
              <>
                {submittedAppSuccess ? (
                  <div className="alert alert-success" role="status">
                    <div>
                      <strong style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                        <CheckCircle2 size={16} aria-hidden="true" />
                        Application submitted!
                      </strong>
                      <p style={{ marginTop: 4 }}>
                        The Rally owner can now review your application.
                      </p>
                      <div style={{ marginTop: 10 }}>
                        <Link to="/applications" className="btn btn-primary btn-sm">
                          View My Applications
                        </Link>
                      </div>
                    </div>
                  </div>
                ) : existingPendingApp ? (
                  <div className="callout-inset" role="status">
                    <strong>You already have a pending application</strong>
                    <p style={{ color: 'var(--ink-muted)' }}>
                      Applied for{' '}
                      <strong>
                        {existingPendingApp.openRoleTitle || 'General Team Application'}
                      </strong>{' '}
                      on {formatDateShort(existingPendingApp.createdAt)}. You can review or
                      withdraw your pending request in My Applications.
                    </p>
                    <div style={{ marginTop: 6 }}>
                      <Link to="/applications" className="btn btn-primary btn-sm">
                        Manage in My Applications
                      </Link>
                    </div>
                  </div>
                ) : (
                  <>
                    {previousClosedApp && (
                      <div className="alert alert-info" role="status">
                        <span>
                          A previous application was{' '}
                          {previousClosedApp.status === 'REJECTED' ? 'not selected' : 'withdrawn'}.
                          You can submit a new application below.
                        </span>
                      </div>
                    )}

                    {resumedIntentBanner && isAuthenticated && (
                      <div className="alert alert-info" role="status">
                        <div>
                          <strong>Signed in as {user?.displayName}</strong>
                          <p style={{ marginTop: 2 }}>
                            Your selected role and note have been restored. Review and click Submit
                            Application below.
                          </p>
                        </div>
                      </div>
                    )}

                    {applyMutation.isError && (
                      <ErrorBanner
                        title="Application could not be submitted"
                        message={applyMutation.error.message}
                      />
                    )}

                    <form
                      onSubmit={handleApplySubmit}
                      style={{ display: 'flex', flexDirection: 'column', gap: 14 }}
                    >
                      <div className="field">
                        <label className="field-label" htmlFor="apply-role">
                          Role (optional)
                        </label>
                        <select
                          id="apply-role"
                          className="control"
                          value={selectedRoleId}
                          onChange={(e) => setSelectedRoleId(e.target.value)}
                        >
                          <option value="">General Team Application</option>
                          {rally.openRoles.map((role) => (
                            <option key={role.id} value={role.id} disabled={role.isFilled}>
                              {role.title}{' '}
                              {role.isFilled ? '(Filled)' : `(${role.slotsAvailable} available)`}
                            </option>
                          ))}
                        </select>
                      </div>

                      <div className="field">
                        <div
                          style={{
                            display: 'flex',
                            justifyContent: 'space-between',
                            alignItems: 'center',
                          }}
                        >
                          <label className="field-label" htmlFor="apply-message">
                            Short message (optional)
                          </label>
                          <span className="mono-meta">{message.length}/2000</span>
                        </div>
                        <textarea
                          id="apply-message"
                          rows={4}
                          maxLength={2000}
                          className="control"
                          placeholder="Share what you would like to build and relevant experience..."
                          value={message}
                          onChange={(e) => setMessage(e.target.value)}
                        />
                      </div>

                      <button
                        type="submit"
                        className="btn btn-primary btn-block"
                        disabled={applyMutation.isPending}
                      >
                        {applyMutation.isPending
                          ? 'Submitting Application...'
                          : isAuthenticated
                            ? 'Submit Application'
                            : 'Sign In to Apply'}
                      </button>
                    </form>

                    {!isAuthenticated && (
                      <div className="callout-inset">
                        <strong>Account needed to submit</strong>
                        <p style={{ color: 'var(--ink-muted)' }}>
                          You can choose a role and write your note first. Clicking{' '}
                          <strong>Sign In to Apply</strong> brings you straight back to finish
                          this submission.
                        </p>
                      </div>
                    )}
                  </>
                )}
              </>
            )}
          </section>
        </aside>
      </div>
    </div>
  );
}

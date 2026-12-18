import { useEffect, useMemo, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ArrowLeft, CheckCircle2, Lock, Menu } from 'lucide-react';
import { Link, NavLink, Outlet, useLocation, useOutletContext, useParams } from 'react-router';
import { ApiError } from '../api/client';
import { fetchChatUnreadCount, fetchRallyMeetings, fetchWorkspaceOverview } from '../api/endpoints';
import type { WorkspaceOverviewResponse } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { CategoryChip, RallyStatusChip, RecruitmentChip } from '../components/Chips';
import { ErrorBanner } from '../components/Feedback';
import { MobileDrawer, type NavItem } from '../components/MobileDrawer';
import { RallyLogo } from '../components/RallyLogo';
import { useMeetingSession } from '../meeting/MeetingSessionContext';

interface WorkspaceLocationState {
  flashNotice?: string;
}

export interface WorkspaceOutletContext {
  overview: WorkspaceOverviewResponse;
}

export function useWorkspaceOverview(): WorkspaceOutletContext {
  return useOutletContext<WorkspaceOutletContext>();
}

export function WorkspaceLayout() {
  const { rallyId = '' } = useParams<{ rallyId: string }>();
  const { isAuthenticated, isInitializing } = useAuth();
  const { activeCall } = useMeetingSession();
  const location = useLocation();
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [dismissedNotice, setDismissedNotice] = useState(false);

  const locationState = location.state as WorkspaceLocationState | null;
  const flashNotice = locationState?.flashNotice;

  useEffect(() => {
    setDismissedNotice(false);
  }, [flashNotice]);

  const overviewQuery = useQuery({
    queryKey: ['workspace-overview', rallyId],
    queryFn: ({ signal }) => fetchWorkspaceOverview(rallyId, signal),
    enabled: Boolean(rallyId) && !isInitializing && isAuthenticated,
    retry: (failureCount, err) => {
      if (err instanceof ApiError && (err.status === 401 || err.status === 403 || err.status === 404)) {
        return false;
      }
      return failureCount < 1;
    },
  });

  const unreadChatQuery = useQuery({
    queryKey: ['workspace-chat-unread', rallyId],
    queryFn: ({ signal }) => fetchChatUnreadCount(rallyId, signal),
    enabled: Boolean(rallyId) && overviewQuery.isSuccess,
    staleTime: 20_000,
    retry: false,
  });

  const meetingsQuery = useQuery({
    queryKey: ['workspace-meetings', rallyId],
    queryFn: ({ signal }) => fetchRallyMeetings(rallyId, signal),
    enabled: Boolean(rallyId) && overviewQuery.isSuccess,
    staleTime: 10_000,
    refetchInterval: (query) => (query.state.data?.activeMeeting ? 15_000 : false),
    retry: false,
  });

  const unreadChatCount = unreadChatQuery.data?.unreadCount ?? 0;
  const hasLiveMeeting = activeCall?.rallyId === rallyId || Boolean(meetingsQuery.data?.activeMeeting);
  const hasGithubRepo = Boolean(overviewQuery.data?.rally.githubRepoUrl);

  const workspaceTabs: NavItem[] = useMemo(
    () => [
      { to: `/rallies/${rallyId}/workspace`, label: 'Overview', end: true },
      { to: `/rallies/${rallyId}/workspace/tasks`, label: 'Tasks' },
      { to: `/rallies/${rallyId}/workspace/resources`, label: 'Resources' },
      {
        to: `/rallies/${rallyId}/workspace/github`,
        label: 'GitHub',
        badgeLabel: hasGithubRepo ? 'Repo' : undefined,
      },
      { to: `/rallies/${rallyId}/workspace/chat`, label: 'Chat', badge: unreadChatCount },
      {
        to: `/rallies/${rallyId}/workspace/meetings`,
        label: 'Meetings',
        badgeLabel: hasLiveMeeting ? 'Live' : undefined,
      },
    ],
    [rallyId, unreadChatCount, hasLiveMeeting, hasGithubRepo]
  );

  if (isInitializing || overviewQuery.isPending) {
    return (
      <div className="container" style={{ paddingBottom: 56 }}>
        <div className="ws-head">
          <div style={{ width: '100%' }}>
            <div className="skeleton" style={{ width: 140, height: 16, marginBottom: 12 }} />
            <div className="skeleton" style={{ width: 300, height: 38 }} />
          </div>
        </div>
        <div className="ws-grid" aria-label="Loading workspace">
          <div className="col-stack">
            <div className="card">
              <div className="skeleton" style={{ width: '40%', height: 22 }} />
              <div className="skeleton" style={{ width: '100%', height: 76 }} />
            </div>
            <div className="card">
              <div className="skeleton" style={{ width: '45%', height: 22 }} />
              <div className="skeleton" style={{ width: '100%', height: 90 }} />
            </div>
          </div>
          <div className="card">
            <div className="skeleton" style={{ width: '50%', height: 22 }} />
            <div className="skeleton" style={{ width: '100%', height: 110 }} />
          </div>
        </div>
      </div>
    );
  }

  if (overviewQuery.isError) {
    const err = overviewQuery.error;
    const apiErr = err instanceof ApiError ? err : null;

    if (apiErr?.status === 403) {
      return (
        <div className="container" style={{ paddingTop: 32, paddingBottom: 56 }}>
          <Link to="/my-rallies" className="back-link" style={{ marginBottom: 16 }}>
            <ArrowLeft size={15} aria-hidden="true" />
            Back to My Rallies
          </Link>
          <div className="card" style={{ maxWidth: 620 }}>
            <span className="chip chip-destructive" style={{ alignSelf: 'flex-start' }}>
              <Lock size={13} aria-hidden="true" /> Members Only
            </span>
            <h1 className="page-title" style={{ fontSize: 30 }}>
              Active membership required
            </h1>
            <p style={{ color: 'var(--ink-muted)' }}>
              {apiErr.message ||
                'Only active members of this Rally can view tasks, shared resources, and team chat.'}
            </p>
            <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
              <Link to={`/rallies/${rallyId}`} className="btn btn-primary btn-sm">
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

    return (
      <div className="container" style={{ paddingTop: 32, paddingBottom: 56 }}>
        <Link to="/my-rallies" className="back-link" style={{ marginBottom: 16 }}>
          <ArrowLeft size={15} aria-hidden="true" />
          Back to My Rallies
        </Link>
        <ErrorBanner
          title={apiErr?.status === 404 ? 'Rally not found' : 'Could not open Workspace'}
          message={err.message}
          onRetry={apiErr?.status === 404 ? undefined : () => overviewQuery.refetch()}
        />
      </div>
    );
  }

  const overview = overviewQuery.data;
  if (!overview) return null;

  const { rally } = overview;
  const isOwner = rally.currentUserRole === 'OWNER';
  const isReadOnly = rally.status === 'ARCHIVED' || rally.status === 'CANCELLED';

  return (
    <div className="container">
      <div className="ws-head">
        <div>
          <Link to="/my-rallies" className="back-link">
            <ArrowLeft size={15} aria-hidden="true" />
            Back to My Rallies
          </Link>
          <div className="ws-title-row">
            <RallyLogo title={rally.title} logoUrl={rally.logoUrl} size="md" />
            <h1 className="page-title" style={{ fontSize: 'clamp(28px, 3.8vw, 36px)' }}>
              {rally.title}
            </h1>
            <CategoryChip category={rally.category} />
            <RallyStatusChip status={rally.status} />
            <RecruitmentChip status={rally.recruitmentStatus} />
          </div>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
          <Link to={`/rallies/${rally.id}`} className="btn btn-secondary btn-sm">
            Rally Detail
          </Link>
          {isOwner && (
            <Link to={`/rallies/${rally.id}/applications`} className="btn btn-secondary btn-sm">
              Applications
            </Link>
          )}
          <button
            type="button"
            className="mobile-menu-btn ws-menu-btn"
            onClick={() => setDrawerOpen(true)}
            aria-label="Open workspace sections"
          >
            <Menu size={20} aria-hidden="true" />
          </button>
        </div>
      </div>

      <nav className="ws-tabs" aria-label="Workspace navigation">
        {workspaceTabs.map((tab) => (
          <NavLink
            key={tab.to}
            to={tab.to}
            end={tab.end}
            className={({ isActive }) => (isActive ? 'ws-tab active' : 'ws-tab')}
          >
            <span style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
              <span>{tab.label}</span>
              {typeof tab.badge === 'number' && tab.badge > 0 && (
                <span className="nav-badge" aria-label={`${tab.badge} unread messages`}>
                  {tab.badge > 99 ? '99+' : tab.badge}
                </span>
              )}
              {tab.badgeLabel && (
                <span className="chip chip-success" style={{ padding: '2px 8px', fontSize: 11 }}>
                  {tab.badgeLabel}
                </span>
              )}
            </span>
          </NavLink>
        ))}
      </nav>

      <MobileDrawer
        open={drawerOpen}
        onClose={() => setDrawerOpen(false)}
        title="Workspace sections"
        items={workspaceTabs}
        footerActions={
          <Link
            to={`/rallies/${rally.id}`}
            onClick={() => setDrawerOpen(false)}
            className="btn btn-secondary btn-block"
          >
            View Rally Detail
          </Link>
        }
      />

      {flashNotice && !dismissedNotice && (
        <div className="alert alert-success" role="status" style={{ marginBottom: 20 }}>
          <strong style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
            <CheckCircle2 size={16} aria-hidden="true" />
            {flashNotice}
          </strong>
          <button
            type="button"
            className="btn-text"
            onClick={() => setDismissedNotice(true)}
            aria-label="Dismiss notice"
            style={{ color: 'var(--success-ink)' }}
          >
            Dismiss
          </button>
        </div>
      )}

      {isReadOnly && (
        <div className="alert alert-info" role="status" style={{ marginBottom: 20 }}>
          <span>
            <Lock size={14} aria-hidden="true" style={{ verticalAlign: 'middle', marginRight: 6 }} />
            This Rally is {rally.status.toLowerCase()}. Workspace tasks, resources, GitHub links,
            and chat are read-only for preservation.
          </span>
        </div>
      )}

      <Outlet context={{ overview } satisfies WorkspaceOutletContext} />
    </div>
  );
}

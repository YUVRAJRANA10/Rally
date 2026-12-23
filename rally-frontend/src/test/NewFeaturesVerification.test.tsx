import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router';
import { beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import * as Endpoints from '../api/endpoints';
import type {
  NotificationResponse,
  RallyResponse,
  WorkspaceOverviewResponse,
} from '../api/types';
import * as AuthModule from '../auth/AuthContext';
import { AppHeader } from '../components/AppHeader';
import { LiveKitMeetingRoom } from '../components/LiveKitMeetingRoom';
import { RealtimeNotifications } from '../components/RealtimeNotifications';
import { MeetingSessionProvider } from '../meeting/MeetingSessionContext';
import { InviteJoinPage } from '../pages/InviteJoinPage';
import { RallyInvitationsPage } from '../pages/RallyInvitationsPage';
import { WorkspaceResourcesPage } from '../pages/WorkspaceResourcesPage';

let latestStompCallback: ((frame: { body: string }) => void) | null = null;

vi.mock('@stomp/stompjs', () => ({
  Client: class MockStompClient {
    config: { onConnect?: () => void };
    constructor(config: { onConnect?: () => void }) {
      this.config = config;
    }
    activate() {
      this.config.onConnect?.();
    }
    deactivate() {
      return Promise.resolve();
    }
    subscribe(destination: string, cb: (frame: { body: string }) => void) {
      if (destination === '/user/queue/notifications') {
        latestStompCallback = cb;
      }
      return { unsubscribe() {} };
    }
  },
}));

beforeAll(() => {
  globalThis.ResizeObserver = class {
    observe() {}
    unobserve() {}
    disconnect() {}
  };
  Object.defineProperty(window, 'matchMedia', {
    writable: true,
    value: vi.fn().mockImplementation((query: string) => ({
      matches: false,
      media: query,
      onchange: null,
      addListener: vi.fn(),
      removeListener: vi.fn(),
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
      dispatchEvent: vi.fn(),
    })),
  });
});

function makeClient() {
  return new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } },
  });
}

function mockOwnerAuth() {
  return vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
    user: {
      id: 'user-owner-1',
      email: 'yuvraj@example.com',
      displayName: 'Yuvraj Singh',
      username: 'yuvraj-singh',
      avatarUrl: null,
      emailVerified: true,
      hasPassword: true,
      createdAt: '2026-12-18T00:00:00Z',
    },
    isAuthenticated: true,
    isInitializing: false,
    oauthProviders: [],
    mediaUploadConfigured: true,
    signIn: vi.fn(),
    signUp: vi.fn(),
    signOut: vi.fn(),
    syncUserProfile: vi.fn(),
  });
}

function mockGuestAuth() {
  return vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
    user: null,
    isAuthenticated: false,
    isInitializing: false,
    oauthProviders: [],
    mediaUploadConfigured: false,
    signIn: vi.fn(),
    signUp: vi.fn(),
    signOut: vi.fn(),
    syncUserProfile: vi.fn(),
  });
}

const sampleOverview: WorkspaceOverviewResponse = {
  rally: {
    id: 'rally-1',
    title: 'CrossSense',
    description: 'Accessible product workspace',
    owner: { id: 'user-owner-1', displayName: 'Yuvraj Singh', username: 'yuvraj-singh' },
    category: 'STARTUP',
    status: 'ACTIVE',
    recruitmentStatus: 'OPEN',
    maxMembers: 5,
    currentMemberCount: 2,
    recruitmentDeadline: null,
    projectDeadline: null,
    isPublic: false,
    isMember: true,
    currentUserRole: 'OWNER',
    openRoles: [
      {
        id: 'role-1',
        title: 'Frontend Engineer',
        description: null,
        slotsTotal: 1,
        slotsFilled: 0,
        slotsAvailable: 1,
        isFilled: false,
        requiredSkills: [],
      },
    ],
    members: [],
    createdAt: '2026-12-18T00:00:00Z',
    updatedAt: '2026-12-18T00:00:00Z',
  },
  members: [],
  taskCounts: { todo: 0, inProgress: 0, done: 0 },
  resources: [],
  recentActivity: [],
};

describe('Five product upgrades verification', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    latestStompCallback = null;
  });

  it('toggles live meeting Maximize button and exits via Escape', () => {
    const fakeHeader = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }));
    const fakePayload = btoa(
      JSON.stringify({
        iss: 'APITest',
        sub: 'user-owner-1',
        exp: Math.floor(Date.now() / 1000) + 3600,
        video: { roomJoin: true, room: 'rally-1-meet' },
      })
    );
    const fakeToken = `${fakeHeader}.${fakePayload}.sig`;

    const { container } = render(
      <MemoryRouter>
        <LiveKitMeetingRoom
          joinData={{
            meeting: {
              id: 'meet-1',
              rallyId: 'rally-1',
              createdBy: 'user-owner-1',
              createdByDisplayName: 'Yuvraj Singh',
              createdByUsername: 'yuvraj-singh',
              endedBy: null,
              endedByDisplayName: null,
              endedByUsername: null,
              livekitRoom: 'rally-1-meet',
              title: 'Sprint Sync',
              startedAt: '2026-12-18T10:00:00Z',
              endedAt: null,
              isActive: true,
              canManage: true,
            },
            livekitUrl: 'wss://rally-test.livekit.cloud',
            livekitToken: fakeToken,
            expiresAt: '2026-12-18T11:00:00Z',
            canManage: true,
          }}
          rallyTitle="CrossSense"
          initialAudioOnly={false}
          initialMicOn={true}
          initialCameraOn={false}
          currentUserId="user-owner-1"
          isEnding={false}
          onLeave={vi.fn()}
          onEndMeeting={vi.fn().mockResolvedValue(undefined)}
          onRemoveParticipant={vi.fn().mockResolvedValue(undefined)}
        />
      </MemoryRouter>
    );

    const maxBtn = screen.getByRole('button', { name: /^Maximize$/i });
    expect(maxBtn).toHaveAttribute('aria-pressed', 'false');
    expect(container.querySelector('.lk-rally-shell.is-maximized')).toBeNull();

    fireEvent.click(maxBtn);
    expect(screen.getByRole('button', { name: /Exit Maximize/i })).toHaveAttribute(
      'aria-pressed',
      'true'
    );
    expect(container.querySelector('.lk-rally-shell.is-maximized')).not.toBeNull();

    fireEvent.keyDown(window, { key: 'Escape' });
    expect(container.querySelector('.lk-rally-shell.is-maximized')).toBeNull();
  });

  it('renders Notification bell in top-right header beside profile and surfaces meeting-start live pings', async () => {
    mockOwnerAuth();

    const meetingNotification: NotificationResponse = {
      id: 'notif-meet-1',
      rallyId: 'rally-1',
      type: 'MEETING_STARTED',
      title: 'Meeting started: CrossSense',
      body: 'Asha Patel started "Sprint Sync" in the workspace.',
      isRead: false,
      createdAt: new Date().toISOString(),
      readAt: null,
      metadata: { meetingId: 'meet-1' },
    };

    vi.spyOn(Endpoints, 'fetchUnreadNotificationCount').mockResolvedValue({ unreadCount: 1 });
    vi.spyOn(Endpoints, 'fetchNotifications').mockResolvedValue({
      content: [meetingNotification],
      page: 0,
      size: 12,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });

    render(
      <QueryClientProvider client={makeClient()}>
        <MemoryRouter>
          <MeetingSessionProvider>
            <AppHeader />
            <RealtimeNotifications />
          </MeetingSessionProvider>
        </MemoryRouter>
      </QueryClientProvider>
    );

    const topNav = screen.getByRole('navigation', { name: 'Main navigation' });
    expect(within(topNav).queryByText('Notifications')).not.toBeInTheDocument();

    const fabButton = await screen.findByRole('button', { name: /Notifications \(1 unread\)/i });
    expect(fabButton).toBeInTheDocument();

    fireEvent.click(fabButton);
    const dialog = await screen.findByRole('dialog', { name: 'Notifications' });
    expect(within(dialog).getByText('Meeting started: CrossSense')).toBeInTheDocument();
    expect(within(dialog).getByRole('link', { name: 'Join Meeting' })).toHaveAttribute(
      'href',
      '/rallies/rally-1/workspace/meetings'
    );

    // Simulate incoming STOMP notification frame -> shows live toast immediately
    expect(latestStompCallback).not.toBeNull();
    latestStompCallback?.({
      body: JSON.stringify({
        ...meetingNotification,
        id: 'notif-meet-live-2',
        title: 'Meeting started: CrossSense Live',
      }),
    });

    const liveRegion = await screen.findByLabelText('Live notifications');
    expect(within(liveRegion).getByText('Meeting started: CrossSense Live')).toBeInTheDocument();
  });

  it('keeps private resource files download-only without exposing Cloudinary URLs', async () => {
    mockOwnerAuth();

    vi.spyOn(Endpoints, 'fetchWorkspaceResources').mockResolvedValue([
      {
        id: 'res-file-1',
        rallyId: 'rally-1',
        addedBy: 'user-owner-1',
        addedByDisplayName: 'Yuvraj Singh',
        addedByUsername: 'yuvraj-singh',
        title: 'Architecture Spec',
        url: null,
        description: 'Confidential system diagram',
        createdAt: '2026-12-18T00:00:00Z',
        isFile: true,
        fileName: 'ADI_ttoslp.pdf',
        fileSizeBytes: 245760,
        downloadPath: '/api/v1/rallies/rally-1/resources/res-file-1/download',
      },
    ]);

    const downloadSpy = vi
      .spyOn(Endpoints, 'downloadWorkspaceResource')
      .mockResolvedValue('ADI_ttoslp.pdf');

    const { container } = render(
      <QueryClientProvider client={makeClient()}>
        <MemoryRouter initialEntries={['/rallies/rally-1/workspace/resources']}>
          <Routes>
            <Route
              path="/rallies/rally-1/workspace"
              element={<Outlet context={{ overview: sampleOverview }} />}
            >
              <Route path="resources" element={<WorkspaceResourcesPage />} />
            </Route>
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    expect(await screen.findByText('Architecture Spec')).toBeInTheDocument();
    expect(screen.getByText(/ADI_ttoslp\.pdf/i)).toBeInTheDocument();
    expect(container.textContent).not.toMatch(/res\.cloudinary\.com/i);

    fireEvent.click(screen.getByRole('button', { name: /Download File/i }));
    await waitFor(() => {
      expect(downloadSpy).toHaveBeenCalledWith('rally-1', 'res-file-1', 'ADI_ttoslp.pdf');
    });
  });

  it('supports owner shareable invite links and applicant request-to-join flow', async () => {
    mockOwnerAuth();

    const sampleRally: RallyResponse = sampleOverview.rally;
    vi.spyOn(Endpoints, 'fetchRallyDetail').mockResolvedValue(sampleRally);
    vi.spyOn(Endpoints, 'fetchRallyInvitations').mockResolvedValue([]);
    vi.spyOn(Endpoints, 'fetchRallyInviteLink').mockResolvedValue({
      active: false,
      id: null,
      rallyId: 'rally-1',
      token: null,
      createdAt: null,
    });
    const createLinkSpy = vi.spyOn(Endpoints, 'createRallyInviteLink').mockResolvedValue({
      active: true,
      id: 'link-1',
      rallyId: 'rally-1',
      token: 'shareTokenXYZ123',
      createdAt: '2026-12-18T00:00:00Z',
    });

    const { unmount } = render(
      <QueryClientProvider client={makeClient()}>
        <MemoryRouter initialEntries={['/rallies/rally-1/invitations']}>
          <Routes>
            <Route path="/rallies/:rallyId/invitations" element={<RallyInvitationsPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    fireEvent.click(await screen.findByRole('button', { name: /Generate Invite Link/i }));
    await waitFor(() => expect(createLinkSpy).toHaveBeenCalledWith('rally-1'));
    expect(await screen.findByLabelText('Shareable invite link URL')).toHaveValue(
      `${window.location.origin}/join/shareTokenXYZ123`
    );
    unmount();

    // Signed-out recipient opening /join/:token sees private team preview + Sign In prompt
    mockGuestAuth();
    vi.spyOn(Endpoints, 'fetchInviteLinkPreview').mockResolvedValue({
      token: 'shareTokenXYZ123',
      rallyId: 'rally-1',
      title: 'CrossSense',
      description: 'Private team invite preview',
      category: 'STARTUP',
      status: 'ACTIVE',
      recruitmentStatus: 'OPEN',
      maxMembers: 5,
      currentMemberCount: 2,
      isPublic: false,
      logoUrl: null,
      owner: { id: 'user-owner-1', displayName: 'Yuvraj Singh', username: 'yuvraj-singh' },
      openRoles: sampleRally.openRoles,
      isMember: false,
      hasPendingApplication: false,
      canApply: true,
      cannotApplyReason: null,
    });

    const { unmount: unmountGuest } = render(
      <QueryClientProvider client={makeClient()}>
        <MemoryRouter initialEntries={['/join/shareTokenXYZ123']}>
          <Routes>
            <Route path="/join/:token" element={<InviteJoinPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    expect(await screen.findByRole('heading', { name: 'CrossSense' })).toBeInTheDocument();
    expect(screen.getByText(/^Private Team$/i)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Sign In to Request Join/i })).toBeInTheDocument();
    unmountGuest();

    // Signed-in recipient submits Request to Join Team for owner approval
    mockOwnerAuth();
    const applySpy = vi.spyOn(Endpoints, 'applyViaInviteLink').mockResolvedValue({
      id: 'app-invite-1',
      rallyId: 'rally-1',
      rallyTitle: 'CrossSense',
      applicantId: 'user-joiner-2',
      applicantDisplayName: 'Asha Patel',
      applicantUsername: 'asha-patel',
      openRoleId: 'role-1',
      openRoleTitle: 'Frontend Engineer',
      message: 'Happy to help!',
      status: 'PENDING',
      reviewedBy: null,
      reviewedAt: null,
      createdAt: '2026-12-18T00:00:00Z',
      updatedAt: '2026-12-18T00:00:00Z',
    });

    render(
      <QueryClientProvider client={makeClient()}>
        <MemoryRouter initialEntries={['/join/shareTokenXYZ123']}>
          <Routes>
            <Route path="/join/:token" element={<InviteJoinPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    fireEvent.click(await screen.findByRole('button', { name: /Request to Join Team/i }));
    await waitFor(() => expect(applySpy).toHaveBeenCalledWith('shareTokenXYZ123', {
      openRoleId: null,
      message: null,
    }));
    expect(await screen.findByText(/Join request sent!/i)).toBeInTheDocument();
  });
});

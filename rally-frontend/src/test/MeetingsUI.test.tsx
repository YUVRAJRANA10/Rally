import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { Link, MemoryRouter, Outlet, Route, Routes, useLocation } from 'react-router';
import { beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import * as Endpoints from '../api/endpoints';
import type { NotificationResponse, WorkspaceOverviewResponse } from '../api/types';
import * as AuthModule from '../auth/AuthContext';
import { PersistentCallHost } from '../components/PersistentCallHost';
import { MeetingSessionProvider } from '../meeting/MeetingSessionContext';
import { WorkspaceMeetingsPage } from '../pages/WorkspaceMeetingsPage';
import { resolveNotificationDestination } from '../utils/notifications';

vi.mock('@stomp/stompjs', () => ({
  Client: class MockStompClient {
    activate() {}
    deactivate() {
      return Promise.resolve();
    }
    subscribe() {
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

function createOverview(rallyId: string, title: string): WorkspaceOverviewResponse {
  return {
    rally: {
      id: rallyId,
      title,
      description: 'Accessible computer vision prototype',
      owner: { id: 'user-owner-1', displayName: 'Yuvraj Singh', username: 'yuvraj-singh' },
      category: 'STARTUP',
      status: 'ACTIVE',
      recruitmentStatus: 'OPEN',
      maxMembers: 5,
      currentMemberCount: 2,
      recruitmentDeadline: null,
      projectDeadline: null,
      isPublic: true,
      isMember: true,
      currentUserRole: 'OWNER',
      openRoles: [],
      members: [],
      createdAt: '2026-12-17T00:00:00Z',
      updatedAt: '2026-12-17T00:00:00Z',
    },
    members: [],
    taskCounts: { todo: 0, inProgress: 0, done: 0 },
    resources: [],
    recentActivity: [],
  };
}

const overviews: Record<string, WorkspaceOverviewResponse> = {
  'rally-meet-1': createOverview('rally-meet-1', 'CrossSense'),
  'rally-meet-2': createOverview('rally-meet-2', 'Atlas'),
};

function createFakeJwt(roomName: string): string {
  const header = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }));
  const payload = btoa(
    JSON.stringify({
      iss: 'APITest',
      sub: 'user-owner-1',
      exp: Math.floor(Date.now() / 1000) + 3600,
      video: { roomJoin: true, room: roomName },
    })
  );
  return `${header}.${payload}.sig`;
}

function renderMeetingsApp(initialEntries: string[] = ['/rallies/rally-meet-1/workspace/meetings']) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } },
  });

  function MockWorkspaceOutlet() {
    const location = useLocation();
    const overview = location.pathname.includes('rally-meet-2')
      ? overviews['rally-meet-2']
      : overviews['rally-meet-1'];
    return (
      <div>
        <nav aria-label="Test workspace links">
          <Link to="/rallies/rally-meet-1/workspace/tasks">Go to Tasks</Link>
          <Link to="/rallies/rally-meet-1/workspace/meetings">Go to CrossSense Meetings</Link>
          <Link to="/rallies/rally-meet-2/workspace/meetings">Go to Atlas Meetings</Link>
        </nav>
        <Outlet context={{ overview }} />
      </div>
    );
  }

  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={initialEntries}>
        <MeetingSessionProvider>
          <Routes>
            <Route path="/rallies/rally-meet-1/workspace" element={<MockWorkspaceOutlet />}>
              <Route path="meetings" element={<WorkspaceMeetingsPage />} />
              <Route path="tasks" element={<div>Tasks Board View</div>} />
            </Route>
            <Route
              path="/rallies/rally-meet-2/workspace"
              element={
                <div>
                  <Outlet context={{ overview: overviews['rally-meet-2'] }} />
                </div>
              }
            >
              <Route path="meetings" element={<WorkspaceMeetingsPage />} />
            </Route>
          </Routes>
          <PersistentCallHost />
        </MeetingSessionProvider>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

describe('Rally Meet UI and persistent call lifecycle', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    window.sessionStorage.clear();
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: {
        id: 'user-owner-1',
        email: 'yuvraj@example.com',
        displayName: 'Yuvraj Singh',
        username: 'yuvraj-singh',
        createdAt: '2026-12-17T00:00:00Z',
      },
      isAuthenticated: true,
      isInitializing: false,
      oauthProviders: [],
      signIn: vi.fn(),
      signUp: vi.fn(),
      signOut: vi.fn(),
      syncUserProfile: vi.fn(),
    });
  });

  it('shows unconfigured server notice and disables Start Meeting when LiveKit env vars are unset', async () => {
    vi.spyOn(Endpoints, 'fetchRallyMeetings').mockResolvedValue({
      livekitConfigured: false,
      activeMeeting: null,
      liveParticipants: [],
      history: [],
    });

    renderMeetingsApp();

    await waitFor(() =>
      expect(
        screen.getByText(/Live audio & video meetings are not enabled on this server yet/i)
      ).toBeInTheDocument()
    );
    expect(screen.getByRole('button', { name: /Start Meeting/i })).toBeDisabled();
    expect(screen.getByText('No meetings recorded yet')).toBeInTheDocument();
  });

  it('keeps call alive across Tasks/Meetings tabs via MiniCallDock and guards switching Rally calls', async () => {
    vi.spyOn(Endpoints, 'fetchRallyMeetings').mockImplementation(async (rallyId: string) => {
      if (rallyId === 'rally-meet-2') {
        return {
          livekitConfigured: true,
          activeMeeting: {
            id: 'meet-200',
            rallyId: 'rally-meet-2',
            createdBy: 'user-owner-1',
            createdByDisplayName: 'Yuvraj Singh',
            createdByUsername: 'yuvraj-singh',
            endedBy: null,
            endedByDisplayName: null,
            endedByUsername: null,
            livekitRoom: 'rally-rally-meet-2-xyz',
            title: 'Atlas Kickoff',
            startedAt: '2026-12-18T10:05:00Z',
            endedAt: null,
            isActive: true,
            canManage: true,
          },
          liveParticipants: [],
          history: [],
        };
      }
      return {
        livekitConfigured: true,
        activeMeeting: null,
        liveParticipants: [],
        history: [],
      };
    });

    vi.spyOn(Endpoints, 'startRallyMeeting').mockResolvedValue({
      meeting: {
        id: 'meet-100',
        rallyId: 'rally-meet-1',
        createdBy: 'user-owner-1',
        createdByDisplayName: 'Yuvraj Singh',
        createdByUsername: 'yuvraj-singh',
        endedBy: null,
        endedByDisplayName: null,
        endedByUsername: null,
        livekitRoom: 'rally-rally-meet-1-abc',
        title: 'Sprint Sync',
        startedAt: '2026-12-18T10:00:00Z',
        endedAt: null,
        isActive: true,
        canManage: true,
      },
      livekitUrl: 'wss://rally-test.livekit.cloud',
      livekitToken: createFakeJwt('rally-rally-meet-1-abc'),
      expiresAt: '2026-12-18T11:00:00Z',
      canManage: true,
    });

    renderMeetingsApp();

    await waitFor(() => expect(screen.getByLabelText(/Meeting topic/i)).toBeInTheDocument());
    fireEvent.change(screen.getByLabelText(/Meeting topic/i), { target: { value: 'Sprint Sync' } });
    fireEvent.click(screen.getByRole('button', { name: /Start Meeting/i }));

    // Full room stage renders inside the Meetings portal slot
    await waitFor(() => expect(screen.getByLabelText('Live meeting room')).toBeInTheDocument());
    expect(screen.getByText('Sprint Sync')).toBeInTheDocument();

    // Navigate to Tasks tab: full stage swaps cleanly to the persistent MiniCallDock
    fireEvent.click(screen.getByRole('link', { name: 'Go to Tasks' }));
    await waitFor(() => expect(screen.getByText('Tasks Board View')).toBeInTheDocument());
    expect(screen.queryByLabelText('Live meeting room')).not.toBeInTheDocument();
    const dock = screen.getByLabelText('Ongoing call controls');
    expect(dock).toBeInTheDocument();
    expect(dock).toHaveTextContent('CrossSense');
    expect(dock).toHaveTextContent('Sprint Sync');

    // Mock dock rect so viewport clamping calculations have non-zero geometry in jsdom
    vi.spyOn(dock, 'getBoundingClientRect').mockReturnValue({
      left: 24,
      top: 400,
      width: 370,
      height: 110,
      right: 394,
      bottom: 510,
      x: 24,
      y: 400,
      toJSON: () => ({}),
    } as DOMRect);

    const dragHandle = screen.getByRole('button', {
      name: /Move call controls bar/i,
    });

    // Pointer drag repositions the dock with viewport clamping and persists to sessionStorage
    fireEvent.pointerDown(dragHandle, { button: 0, clientX: 100, clientY: 430, pointerId: 1 });
    expect(dock).toHaveClass('is-dragging');
    fireEvent.pointerMove(window, { clientX: 220, clientY: 230, pointerId: 1 });
    fireEvent.pointerUp(window, { clientX: 220, clientY: 230, pointerId: 1 });

    expect(dock).not.toHaveClass('is-dragging');
    expect(dock).toHaveClass('is-positioned');
    expect(dock.style.left).toBe('144px');
    expect(dock.style.top).toBe('200px');
    expect(window.sessionStorage.getItem('rally.miniCallDockPos')).toBe(
      JSON.stringify({ left: 144, top: 200 }),
    );

    // Keyboard arrow nudge moves by 28px and Home resets to default anchored position
    fireEvent.keyDown(dragHandle, { key: 'ArrowRight' });
    fireEvent.keyDown(dragHandle, { key: 'ArrowDown' });
    expect(dock.style.left).toBe('172px');
    expect(dock.style.top).toBe('228px');

    fireEvent.keyDown(dragHandle, { key: 'Home' });
    expect(dock).not.toHaveClass('is-positioned');
    expect(window.sessionStorage.getItem('rally.miniCallDockPos')).toBeNull();

    // Drag again and verify double-click also resets position
    fireEvent.pointerDown(dragHandle, { button: 0, clientX: 100, clientY: 430, pointerId: 2 });
    fireEvent.pointerMove(window, { clientX: 160, clientY: 380, pointerId: 2 });
    fireEvent.pointerUp(window, { clientX: 160, clientY: 380, pointerId: 2 });
    expect(dock).toHaveClass('is-positioned');
    fireEvent.doubleClick(dragHandle);
    expect(dock).not.toHaveClass('is-positioned');
    expect(window.sessionStorage.getItem('rally.miniCallDockPos')).toBeNull();

    // Clicking Return jumps back to Meetings tab without reconnecting
    fireEvent.click(screen.getByRole('link', { name: /Return/i }));
    await waitFor(() => expect(screen.getByLabelText('Live meeting room')).toBeInTheDocument());
    expect(screen.queryByLabelText('Ongoing call controls')).not.toBeInTheDocument();

    // Navigating to a second Rally keeps MiniCallDock alive and confirms before switching calls
    fireEvent.click(screen.getByRole('link', { name: 'Go to Atlas Meetings' }));
    await waitFor(() => expect(screen.getByText('Atlas Kickoff')).toBeInTheDocument());
    expect(screen.getByLabelText('Ongoing call controls')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Join Meeting/i }));
    expect(screen.getByText(/You are currently connected to/i)).toBeInTheDocument();
  });

  it('routes MEETING_STARTED notifications to the Rally Meetings tab', () => {
    const notification: NotificationResponse = {
      id: 'notif-meet-1',
      rallyId: 'rally-meet-1',
      type: 'MEETING_STARTED',
      title: 'Meeting started in CrossSense',
      body: 'Yuvraj Singh started "Sprint Sync".',
      isRead: false,
      createdAt: '2026-12-18T10:00:00Z',
      readAt: null,
      metadata: null,
    };

    expect(resolveNotificationDestination(notification)).toEqual({
      to: '/rallies/rally-meet-1/workspace/meetings',
      label: 'Join Meeting',
    });
  });

  it('displays live empty-room auto-close countdown and auto-closed history label', async () => {
    const futureCloseIso = new Date(Date.now() + 45_000).toISOString();
    vi.spyOn(Endpoints, 'fetchRallyMeetings').mockResolvedValue({
      livekitConfigured: true,
      activeMeeting: {
        id: 'meet-auto-1',
        rallyId: 'rally-meet-1',
        createdBy: 'user-owner-1',
        createdByDisplayName: 'Yuvraj Singh',
        createdByUsername: 'yuvraj-singh',
        endedBy: null,
        endedByDisplayName: null,
        endedByUsername: null,
        livekitRoom: 'rally-rally-meet-1-auto',
        title: 'Standup',
        startedAt: '2026-12-18T10:00:00Z',
        endedAt: null,
        isActive: true,
        canManage: true,
        emptySince: '2026-12-18T10:01:00Z',
        autoCloseAt: futureCloseIso,
      },
      liveParticipants: [],
      history: [
        {
          id: 'meet-old-1',
          rallyId: 'rally-meet-1',
          createdBy: 'user-owner-1',
          createdByDisplayName: 'Yuvraj Singh',
          createdByUsername: 'yuvraj-singh',
          endedBy: null,
          endedByDisplayName: null,
          endedByUsername: null,
          livekitRoom: 'rally-rally-meet-1-prev',
          title: 'Earlier Huddle',
          startedAt: '2026-12-18T08:00:00Z',
          endedAt: '2026-12-18T08:10:00Z',
          isActive: false,
          canManage: true,
        },
      ],
    });

    renderMeetingsApp();

    await waitFor(() =>
      expect(
        screen.getByText(/No one is in the call right now · Closing automatically in \d+s unless someone joins\./i)
      ).toBeInTheDocument()
    );
    expect(screen.getByText(/\(auto-closed\)/i)).toBeInTheDocument();
  });
});

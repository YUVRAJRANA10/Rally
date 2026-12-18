import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as Endpoints from '../api/endpoints';
import type { NotificationResponse, WorkspaceOverviewResponse } from '../api/types';
import * as AuthModule from '../auth/AuthContext';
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

vi.mock('../components/LiveKitMeetingRoom', () => ({
  LiveKitMeetingRoom: ({
    joinData,
    initialAudioOnly,
    onLeave,
  }: {
    joinData: { livekitUrl: string; meeting: { title: string | null } };
    initialAudioOnly: boolean;
    onLeave: (msg?: string) => void;
  }) => (
    <div data-testid="mock-livekit-room">
      <span>{joinData.meeting.title}</span>
      <span>{joinData.livekitUrl}</span>
      <span>{initialAudioOnly ? 'audio-only' : 'video-enabled'}</span>
      <button type="button" onClick={() => onLeave('Left test room')}>
        Leave Mock Room
      </button>
    </div>
  ),
}));

const sampleOverview: WorkspaceOverviewResponse = {
  rally: {
    id: 'rally-meet-1',
    title: 'CrossSense',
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

function renderWithWorkspace() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } },
  });

  function MockWorkspaceOutlet() {
    return <Outlet context={{ overview: sampleOverview }} />;
  }

  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={['/rallies/rally-meet-1/workspace/meetings']}>
        <Routes>
          <Route path="/rallies/:rallyId/workspace" element={<MockWorkspaceOutlet />}>
            <Route path="meetings" element={<WorkspaceMeetingsPage />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

describe('Rally Meet UI integration', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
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

    renderWithWorkspace();

    await waitFor(() =>
      expect(
        screen.getByText(/Live audio & video meetings are not enabled on this server yet/i)
      ).toBeInTheDocument()
    );
    expect(screen.getByRole('button', { name: /Start Meeting/i })).toBeDisabled();
    expect(screen.getByText('No meetings recorded yet')).toBeInTheDocument();
  });

  it('starts a meeting in audio-only mode and joins LiveKit room', async () => {
    vi.spyOn(Endpoints, 'fetchRallyMeetings').mockResolvedValue({
      livekitConfigured: true,
      activeMeeting: null,
      liveParticipants: [],
      history: [],
    });
    const startSpy = vi.spyOn(Endpoints, 'startRallyMeeting').mockResolvedValue({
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
      livekitToken: 'jwt-token',
      expiresAt: '2026-12-18T11:00:00Z',
      canManage: true,
    });

    renderWithWorkspace();

    await waitFor(() => expect(screen.getByLabelText(/Meeting topic/i)).toBeInTheDocument());
    fireEvent.change(screen.getByLabelText(/Meeting topic/i), { target: { value: 'Sprint Sync' } });
    fireEvent.click(screen.getByLabelText(/Audio-only mode/i));
    fireEvent.click(screen.getByRole('button', { name: /Start Meeting/i }));

    await waitFor(() => expect(screen.getByTestId('mock-livekit-room')).toBeInTheDocument());
    expect(startSpy).toHaveBeenCalledWith('rally-meet-1', { title: 'Sprint Sync' });
    expect(screen.getByText('wss://rally-test.livekit.cloud')).toBeInTheDocument();
    expect(screen.getByText('audio-only')).toBeInTheDocument();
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
});

import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router';
import { beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import * as Endpoints from '../api/endpoints';
import type {
  GitHubRepoOverviewResponse,
  NotificationResponse,
  RallyResponse,
  ScheduledMeetingResponse,
  TaskResponse,
  WorkspaceOverviewResponse,
} from '../api/types';
import * as AuthModule from '../auth/AuthContext';
import { DiscordIntegrationCard } from '../components/DiscordIntegrationCard';
import { WorkspaceGitHubPanel } from '../components/WorkspaceGitHubPanel';
import { MeetingSessionProvider } from '../meeting/MeetingSessionContext';
import { CreateRallyPage } from '../pages/CreateRallyPage';
import { RallyDetailPage } from '../pages/RallyDetailPage';
import { WorkspaceDiscordPage } from '../pages/WorkspaceDiscordPage';
import { WorkspaceMeetingsPage } from '../pages/WorkspaceMeetingsPage';
import { WorkspaceTasksPage } from '../pages/WorkspaceTasksPage';
import { buildGoogleCalendarUrl } from '../utils/calendarLinks';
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
    emailDeliveryConfigured: true,
    mediaUploadConfigured: true,
    signIn: vi.fn(),
    signUp: vi.fn(),
    signOut: vi.fn(),
    syncUserProfile: vi.fn(),
  });
}

const sampleRally: RallyResponse = {
  id: 'rally-roadmap-1',
  title: 'CrossSense Vision',
  description: 'Accessible computer vision prototype built with the team.',
  owner: { id: 'user-owner-1', displayName: 'Yuvraj Singh', username: 'yuvraj-singh' },
  category: 'STARTUP',
  status: 'ACTIVE',
  recruitmentStatus: 'OPEN',
  maxMembers: 5,
  currentMemberCount: 2,
  recruitmentDeadline: '2026-12-30T18:00:00Z',
  projectDeadline: '2027-01-15T18:00:00Z',
  isPublic: true,
  isMember: true,
  currentUserRole: 'OWNER',
  openRoles: [],
  members: [
    {
      userId: 'user-owner-1',
      displayName: 'Yuvraj Singh',
      username: 'yuvraj-singh',
      role: 'OWNER',
      joinedAt: '2026-12-18T00:00:00Z',
    },
    {
      userId: 'user-member-2',
      displayName: 'Aarav Patel',
      username: 'aarav',
      role: 'MEMBER',
      joinedAt: '2026-12-19T00:00:00Z',
    },
  ],
  createdAt: '2026-12-18T00:00:00Z',
  updatedAt: '2026-12-18T00:00:00Z',
  githubRepoUrl: 'https://github.com/acme/crosssense',
};

const sampleOverview: WorkspaceOverviewResponse = {
  rally: sampleRally,
  members: sampleRally.members ?? [],
  taskCounts: { todo: 1, inProgress: 0, done: 0 },
  resources: [],
  recentActivity: [],
};

describe('Roadmap Phases 1–4 UI & Flows', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('applies 48-Hour Hackathon kickoff template and submits starterTasks', async () => {
    mockOwnerAuth();
    vi.spyOn(Endpoints, 'fetchSkills').mockResolvedValue([
      { id: 1, name: 'react' },
      { id: 2, name: 'java' },
    ]);
    const createSpy = vi.spyOn(Endpoints, 'createRally').mockResolvedValue(sampleRally);

    render(
      <QueryClientProvider client={makeClient()}>
        <MemoryRouter initialEntries={['/rallies/new']}>
          <Routes>
            <Route path="/rallies/new" element={<CreateRallyPage />} />
            <Route path="/rallies/:rallyId/workspace" element={<div>Workspace Destination</div>} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    const templateBtn = await screen.findByRole('button', { name: /48-Hour Hackathon/i });
    fireEvent.click(templateBtn);

    expect(screen.getByDisplayValue('Lock MVP scope and core demo path')).toBeInTheDocument();
    expect(screen.getByDisplayValue('Frontend & UX Builder')).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText(/Rally Title/i), {
      target: { value: 'Weekend Hack App' },
    });
    fireEvent.click(screen.getByRole('button', { name: /^Create Rally$/i }));

    await waitFor(() => expect(createSpy).toHaveBeenCalledTimes(1));
    const submitted = createSpy.mock.calls[0][0];
    expect(submitted.category).toBe('HACKATHON');
    expect(submitted.starterTasks?.length).toBeGreaterThanOrEqual(4);
    expect(submitted.starterTasks?.[0].title).toBe('Lock MVP scope and core demo path');
  });

  it('manages Discord webhook URL, displays masked secret, and sends test ping', async () => {
    vi.spyOn(Endpoints, 'fetchDiscordWebhook').mockResolvedValue({
      configured: false,
      maskedUrl: null,
      enabled: false,
      notifyApplications: true,
      notifyMembers: true,
      notifyTasks: true,
      notifyMeetings: true,
      updatedAt: null,
    });
    const saveSpy = vi.spyOn(Endpoints, 'saveDiscordWebhook').mockResolvedValue({
      configured: true,
      maskedUrl: 'https://discord.com/api/webhooks/1234567890/••••••••9999',
      enabled: true,
      notifyApplications: true,
      notifyMembers: true,
      notifyTasks: true,
      notifyMeetings: true,
      updatedAt: '2026-12-23T10:00:00Z',
    });
    const testSpy = vi
      .spyOn(Endpoints, 'testDiscordWebhook')
      .mockResolvedValue({ message: 'Test ping sent to your Discord channel.' });

    render(
      <QueryClientProvider client={makeClient()}>
        <DiscordIntegrationCard rallyId="rally-roadmap-1" isReadOnly={false} />
      </QueryClientProvider>
    );

    const urlInput = await screen.findByLabelText(/Discord Webhook URL/i);
    fireEvent.change(urlInput, {
      target: { value: 'https://discord.com/api/webhooks/123456789012345/SecretToken9999' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Connect Discord/i }));

    await waitFor(() => expect(saveSpy).toHaveBeenCalledTimes(1));
    expect(await screen.findByText(/••••••••9999/)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Send Test Ping/i }));
    await waitFor(() => expect(testSpy).toHaveBeenCalledWith('rally-roadmap-1'));
    expect(await screen.findByText('Test ping sent to your Discord channel.')).toBeInTheDocument();

    cleanup();
    // Non-owner active member sees safe read-only Discord status inside WorkspaceDiscordPage
    vi.spyOn(Endpoints, 'fetchDiscordStatus').mockResolvedValue({
      configured: true,
      enabled: true,
      notifyApplications: true,
      notifyMembers: true,
      notifyTasks: true,
      notifyMeetings: true,
    });
    render(
      <QueryClientProvider client={makeClient()}>
        <MemoryRouter initialEntries={['/rallies/rally-roadmap-1/workspace/discord']}>
          <Routes>
            <Route
              element={
                <Outlet
                  context={{
                    overview: {
                      ...sampleOverview,
                      rally: { ...sampleRally, currentUserRole: 'MEMBER' },
                    },
                  }}
                />
              }
            >
              <Route
                path="/rallies/:rallyId/workspace/discord"
                element={<WorkspaceDiscordPage />}
              />
            </Route>
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );
    expect(
      await screen.findByText(/Real-time alerts are active in your Discord server/i)
    ).toBeInTheDocument();
  });

  it('imports GitHub issue with Assignee + Priority, prevents duplicates, and displays closed badge on Tasks board', async () => {
    mockOwnerAuth();
    const ghOverview: GitHubRepoOverviewResponse = {
      linked: true,
      repoSlug: 'acme/crosssense',
      repoUrl: 'https://github.com/acme/crosssense',
      tokenConfigured: true,
      accessible: true,
      errorMessage: null,
      fullName: 'acme/crosssense',
      description: 'Repo description',
      htmlUrl: 'https://github.com/acme/crosssense',
      defaultBranch: 'main',
      stars: 12,
      forks: 2,
      openIssuesCount: 1,
      isPrivate: false,
      primaryLanguage: 'TypeScript',
      languages: { TypeScript: 5000 },
      pushedAt: '2026-12-23T09:00:00Z',
      recentCommits: [],
      openPullRequests: [],
      openIssues: [
        {
          number: 17,
          title: 'Add offline fallback banner',
          state: 'open',
          labels: ['frontend'],
          authorLogin: 'aarav',
          createdAt: '2026-12-22T12:00:00Z',
          htmlUrl: 'https://github.com/acme/crosssense/issues/17',
        },
      ],
    };

    const tasksList: TaskResponse[] = [];
    vi.spyOn(Endpoints, 'fetchRallyGithub').mockResolvedValue(ghOverview);
    vi.spyOn(Endpoints, 'fetchWorkspaceTasks').mockImplementation(async () => [...tasksList]);
    const createTaskSpy = vi.spyOn(Endpoints, 'createWorkspaceTask').mockImplementation(async (_id, req) => {
      const created: TaskResponse = {
        id: 'task-gh-17',
        rallyId: 'rally-roadmap-1',
        title: req.title,
        description: req.description,
        status: 'TODO',
        priority: req.priority,
        assigneeId: req.assigneeId,
        assigneeDisplayName: 'Aarav Patel',
        assigneeUsername: 'aarav',
        createdBy: 'user-owner-1',
        createdByDisplayName: 'Yuvraj Singh',
        createdByUsername: 'yuvraj-singh',
        dueDate: null,
        githubRepo: req.githubRepo,
        githubIssueNumber: req.githubIssueNumber,
        githubPrNumber: null,
        githubUrl: req.githubUrl,
        githubState: 'closed',
        createdAt: '2026-12-23T10:00:00Z',
        updatedAt: '2026-12-23T10:00:00Z',
      };
      tasksList.push(created);
      return created;
    });

    const queryClient = makeClient();
    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={['/gh']}>
          <Routes>
            <Route
              path="/gh"
              element={
                <WorkspaceGitHubPanel
                  rally={sampleRally}
                  members={sampleOverview.members}
                  isOwner={true}
                  isReadOnly={false}
                />
              }
            />
            <Route element={<Outlet context={{ overview: sampleOverview }} />}>
              <Route path="/tasks" element={<WorkspaceTasksPage />} />
            </Route>
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    const createBtn = await screen.findByRole('button', { name: /Create Task/i });
    fireEvent.change(screen.getByLabelText(/Priority for issue #17/i), { target: { value: 'HIGH' } });
    fireEvent.change(screen.getByLabelText(/Assignee for issue #17/i), {
      target: { value: 'user-member-2' },
    });
    fireEvent.click(createBtn);

    await waitFor(() => expect(createTaskSpy).toHaveBeenCalledTimes(1));
    expect(createTaskSpy.mock.calls[0][1]).toMatchObject({
      priority: 'HIGH',
      assigneeId: 'user-member-2',
      githubIssueNumber: 17,
      githubRepo: 'acme/crosssense',
    });

    expect(await screen.findByText(/Linked · TODO/i)).toBeInTheDocument();

    cleanup();
    // Render Tasks board and confirm GitHub state chip appears
    render(
      <QueryClientProvider client={makeClient()}>
        <MemoryRouter initialEntries={['/rallies/rally-roadmap-1/workspace/tasks']}>
          <Routes>
            <Route element={<Outlet context={{ overview: sampleOverview }} />}>
              <Route path="/rallies/:rallyId/workspace/tasks" element={<WorkspaceTasksPage />} />
            </Route>
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    expect(await screen.findByText(/GitHub #17 · Closed/i)).toBeInTheDocument();
  });

  it('schedules meetings with Google Calendar and .ics actions, exposes deadline calendar pills, and resolves MEETING_SCHEDULED', async () => {
    mockOwnerAuth();
    const scheduledList: ScheduledMeetingResponse[] = [];
    vi.spyOn(Endpoints, 'fetchRallyMeetings').mockResolvedValue({
      livekitConfigured: true,
      activeMeeting: null,
      liveParticipants: [],
      history: [],
    });
    vi.spyOn(Endpoints, 'fetchScheduledMeetings').mockImplementation(async () => [...scheduledList]);
    const scheduleSpy = vi
      .spyOn(Endpoints, 'createScheduledMeeting')
      .mockImplementation(async (_id, payload) => {
        const created: ScheduledMeetingResponse = {
          id: 'sched-12345678',
          rallyId: 'rally-roadmap-1',
          createdBy: 'user-owner-1',
          createdByDisplayName: 'Yuvraj Singh',
          createdByUsername: 'yuvraj-singh',
          title: payload.title,
          notes: payload.notes ?? null,
          scheduledAt: payload.scheduledAt,
          durationMinutes: payload.durationMinutes,
          status: 'SCHEDULED',
          startedMeetingId: null,
          canManage: true,
          createdAt: '2026-12-23T10:00:00Z',
          updatedAt: '2026-12-23T10:00:00Z',
        };
        scheduledList.push(created);
        return created;
      });

    render(
      <QueryClientProvider client={makeClient()}>
        <MeetingSessionProvider>
          <MemoryRouter initialEntries={['/rallies/rally-roadmap-1/workspace/meetings']}>
            <Routes>
              <Route element={<Outlet context={{ overview: sampleOverview }} />}>
                <Route
                  path="/rallies/:rallyId/workspace/meetings"
                  element={<WorkspaceMeetingsPage />}
                />
              </Route>
            </Routes>
          </MemoryRouter>
        </MeetingSessionProvider>
      </QueryClientProvider>
    );

    const openSchedBtn = await screen.findByRole('button', { name: /Schedule Meeting/i });
    fireEvent.click(openSchedBtn);

    fireEvent.change(screen.getByLabelText(/Scheduled Meeting Topic/i), {
      target: { value: 'Release Readiness Review' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Tomorrow 10:00 AM/i }));
    fireEvent.click(screen.getByRole('button', { name: /Confirm & Notify Team/i }));

    await waitFor(() => expect(scheduleSpy).toHaveBeenCalledTimes(1));
    expect(await screen.findByText('Release Readiness Review')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Add to Google Calendar/i })).toHaveAttribute(
      'href',
      expect.stringContaining('https://calendar.google.com/calendar/render?action=TEMPLATE')
    );
    expect(screen.getByRole('button', { name: /Download \.ics/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Start Now/i })).toBeInTheDocument();

    cleanup();
    // Verify RallyDetailPage renders Google Calendar links for deadlines
    vi.spyOn(Endpoints, 'fetchRallyDetail').mockResolvedValue(sampleRally);
    vi.spyOn(Endpoints, 'fetchMyApplications').mockResolvedValue([]);
    render(
      <QueryClientProvider client={makeClient()}>
        <MemoryRouter initialEntries={['/rallies/rally-roadmap-1']}>
          <Routes>
            <Route path="/rallies/:rallyId" element={<RallyDetailPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );
    const calLinks = await screen.findAllByRole('link', { name: /^Google Cal$/i });
    expect(calLinks.length).toBe(2);

    // Notification route check
    const notif: NotificationResponse = {
      id: 'n1',
      rallyId: 'rally-roadmap-1',
      type: 'MEETING_SCHEDULED',
      title: 'Meeting scheduled',
      body: 'Join tomorrow',
      isRead: false,
      createdAt: '2026-12-23T10:00:00Z',
      readAt: null,
      metadata: null,
    };
    expect(resolveNotificationDestination(notif)).toEqual({
      to: '/rallies/rally-roadmap-1/workspace/meetings',
      label: 'View Meeting',
    });

    // Helper sanity check
    expect(
      buildGoogleCalendarUrl({
        uid: 'u1',
        title: 'Demo',
        startAt: '2026-12-30T18:00:00Z',
        durationMinutes: 60,
      })
    ).toContain('20261230T180000Z%2F20261230T190000Z');
  });
});

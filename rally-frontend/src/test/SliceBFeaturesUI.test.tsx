import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as Endpoints from '../api/endpoints';
import type { RallyStatus, WorkspaceOverviewResponse } from '../api/types';
import * as AuthModule from '../auth/AuthContext';
import { RallyForm } from '../components/RallyForm';
import { WorkspaceGitHubPanel } from '../components/WorkspaceGitHubPanel';
import { MeetingSessionProvider } from '../meeting/MeetingSessionContext';
import { RallyDetailPage } from '../pages/RallyDetailPage';
import { WorkspaceChatPage } from '../pages/WorkspaceChatPage';
import { WorkspaceOverviewPage } from '../pages/WorkspaceOverviewPage';
import { WorkspaceResourcesPage } from '../pages/WorkspaceResourcesPage';
import { WorkspaceTasksPage } from '../pages/WorkspaceTasksPage';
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

function makeClient() {
  return new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } },
  });
}

function makeOverview(status: RallyStatus = 'ACTIVE'): WorkspaceOverviewResponse {
  return {
    rally: {
      id: 'rally-b-1',
      title: 'CrossSense',
      description: 'Assistive AI project for independent builders.',
      owner: { id: 'owner-1', displayName: 'Yuvraj Singh', username: 'yuvraj-singh' },
      category: 'STARTUP',
      status,
      recruitmentStatus: status === 'ACTIVE' ? 'OPEN' : 'CLOSED',
      maxMembers: 5,
      currentMemberCount: 2,
      recruitmentDeadline: null,
      projectDeadline: null,
      isPublic: true,
      isMember: true,
      currentUserRole: 'OWNER',
      openRoles: [],
      members: [
        {
          userId: 'owner-1',
          displayName: 'Yuvraj Singh',
          username: 'yuvraj-singh',
          role: 'OWNER',
          joinedAt: '2026-12-17T00:00:00Z',
        },
        {
          userId: 'member-2',
          displayName: 'Asha Patel',
          username: 'asha-patel',
          role: 'MEMBER',
          joinedAt: '2026-12-18T00:00:00Z',
        },
      ],
      createdAt: '2026-12-17T00:00:00Z',
      updatedAt: '2026-12-18T00:00:00Z',
      logoUrl: 'https://cdn.example.com/crosssense-logo.png',
      githubRepoUrl: 'https://github.com/yuvraj/crosssense',
      mediaItems: [
        {
          id: 'media-1',
          imageUrl: 'https://cdn.example.com/mockup-1.png',
          caption: 'Mobile navigation mockup',
          displayOrder: 0,
        },
      ],
    },
    members: [
      {
        userId: 'owner-1',
        displayName: 'Yuvraj Singh',
        username: 'yuvraj-singh',
        role: 'OWNER',
        joinedAt: '2026-12-17T00:00:00Z',
      },
      {
        userId: 'member-2',
        displayName: 'Asha Patel',
        username: 'asha-patel',
        role: 'MEMBER',
        joinedAt: '2026-12-18T00:00:00Z',
      },
    ],
    taskCounts: { todo: 1, inProgress: 0, done: 0 },
    resources: [
      {
        id: 'res-1',
        rallyId: 'rally-b-1',
        title: 'Repo Spec',
        url: 'https://github.com/yuvraj/crosssense',
        description: 'Main architecture',
        addedBy: 'owner-1',
        addedByDisplayName: 'Yuvraj Singh',
        addedByUsername: 'yuvraj-singh',
        createdAt: '2026-12-18T00:00:00Z',
      },
    ],
    recentActivity: [],
  };
}

function mockOwnerAuth() {
  vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
    user: {
      id: 'owner-1',
      email: 'yuvraj@example.com',
      displayName: 'Yuvraj Singh',
      username: 'yuvraj-singh',
      emailVerified: true,
      hasPassword: true,
      createdAt: '2026-12-17T00:00:00Z',
    },
    isAuthenticated: true,
    isInitializing: false,
    mediaUploadConfigured: true,
    oauthProviders: [],
    signIn: vi.fn(),
    signUp: vi.fn(),
    verifyEmail: vi.fn(),
    applyAuthSession: vi.fn(),
    signOut: vi.fn(),
    syncUserProfile: vi.fn(),
  });
}

describe('Slice B Rally branding, GitHub workspace, ownership transfer, and archived guards', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('displays GitHub feed and converts an open GitHub issue into a Rally task', async () => {
    mockOwnerAuth();
    const overview = makeOverview();

    vi.spyOn(Endpoints, 'fetchRallyGithub').mockResolvedValue({
      linked: true,
      repoSlug: 'yuvraj/crosssense',
      repoUrl: 'https://github.com/yuvraj/crosssense',
      tokenConfigured: true,
      accessible: true,
      errorMessage: null,
      fullName: 'yuvraj/crosssense',
      description: 'Assistive sensory web app',
      htmlUrl: 'https://github.com/yuvraj/crosssense',
      defaultBranch: 'main',
      stars: 24,
      forks: 3,
      openIssuesCount: 1,
      isPrivate: false,
      primaryLanguage: 'TypeScript',
      languages: { TypeScript: 9000, Java: 1000 },
      pushedAt: '2026-12-18T00:00:00Z',
      recentCommits: [
        {
          sha: '1234567890',
          shortSha: '1234567',
          message: 'Add scene recognition overlay',
          authorName: 'Yuvraj',
          authorAvatarUrl: null,
          committedAt: '2026-12-18T00:00:00Z',
          htmlUrl: 'https://github.com/yuvraj/crosssense/commit/1234567',
        },
      ],
      openPullRequests: [],
      openIssues: [
        {
          number: 42,
          title: 'Add offline voice guidance',
          state: 'open',
          labels: ['accessibility'],
          authorLogin: 'yuvraj',
          createdAt: '2026-12-18T00:00:00Z',
          htmlUrl: 'https://github.com/yuvraj/crosssense/issues/42',
        },
      ],
    });

    const createTaskSpy = vi.spyOn(Endpoints, 'createWorkspaceTask').mockResolvedValue({
      id: 'task-new',
      rallyId: 'rally-b-1',
      title: '#42: Add offline voice guidance',
      description: 'Imported from GitHub issue #42 by @yuvraj',
      status: 'TODO',
      priority: 'MEDIUM',
      assigneeId: null,
      assigneeDisplayName: null,
      assigneeUsername: null,
      createdBy: 'owner-1',
      createdByDisplayName: 'Yuvraj Singh',
      createdByUsername: 'yuvraj-singh',
      dueDate: null,
      createdAt: '2026-12-18T00:00:00Z',
      updatedAt: '2026-12-18T00:00:00Z',
    });

    render(
      <QueryClientProvider client={makeClient()}>
        <MemoryRouter>
          <WorkspaceGitHubPanel rally={overview.rally} isOwner isReadOnly={false} />
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => expect(screen.getByText('yuvraj/crosssense')).toBeInTheDocument());
    expect(screen.getByText('Add scene recognition overlay')).toBeInTheDocument();
    expect(screen.getByText('Add offline voice guidance')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Create Task/i }));

    await waitFor(() =>
      expect(createTaskSpy).toHaveBeenCalledWith(
        'rally-b-1',
        expect.objectContaining({
          title: '#42: Add offline voice guidance',
          priority: 'MEDIUM',
        })
      )
    );
    expect(screen.getByText(/Created Rally task from GitHub issue #42/i)).toBeInTheDocument();
  });

  it('transfers Rally ownership with confirmation and routes OWNERSHIP_TRANSFERRED notifications', async () => {
    mockOwnerAuth();
    const overview = makeOverview();
    const transferSpy = vi.spyOn(Endpoints, 'transferRallyOwnership').mockResolvedValue({
      ...overview.rally,
      owner: { id: 'member-2', displayName: 'Asha Patel', username: 'asha-patel' },
      currentUserRole: 'MEMBER',
    });

    render(
      <QueryClientProvider client={makeClient()}>
        <MemoryRouter initialEntries={['/rallies/rally-b-1/workspace']}>
          <MeetingSessionProvider>
            <Routes>
              <Route element={<Outlet context={{ overview }} />}>
                <Route path="/rallies/:rallyId/workspace" element={<WorkspaceOverviewPage />} />
              </Route>
            </Routes>
          </MeetingSessionProvider>
        </MemoryRouter>
      </QueryClientProvider>
    );

    fireEvent.click(screen.getByRole('button', { name: 'Make Owner' }));
    expect(screen.getByText(/Transfer ownership of CrossSense to Asha Patel/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Confirm Transfer' }));

    await waitFor(() =>
      expect(transferSpy).toHaveBeenCalledWith('rally-b-1', { newOwnerUserId: 'member-2' })
    );
    expect(screen.getByText(/Ownership transferred to Asha Patel/i)).toBeInTheDocument();

    expect(
      resolveNotificationDestination({
        id: 'notif-1',
        rallyId: 'rally-b-1',
        type: 'OWNERSHIP_TRANSFERRED',
        title: 'You are now owner',
        body: 'Transferred',
        isRead: false,
        createdAt: '2026-12-18T00:00:00Z',
        readAt: null,
        metadata: null,
      })
    ).toEqual({
      to: '/rallies/rally-b-1/workspace',
      label: 'Open Workspace',
    });
  });

  it('keeps ARCHIVED workspaces read-only across Tasks, Resources, and Chat', async () => {
    mockOwnerAuth();
    const archivedOverview = makeOverview('ARCHIVED');

    vi.spyOn(Endpoints, 'fetchWorkspaceTasks').mockResolvedValue([]);
    vi.spyOn(Endpoints, 'fetchWorkspaceResources').mockResolvedValue(archivedOverview.resources);
    vi.spyOn(Endpoints, 'fetchChatHistory').mockResolvedValue({
      messages: [],
      hasMore: false,
      nextCursor: null,
    });
    vi.spyOn(Endpoints, 'fetchChatUnreadCount').mockResolvedValue({
      unreadCount: 0,
      lastReadAt: null,
    });
    vi.spyOn(Endpoints, 'markChatAsRead').mockResolvedValue({ unreadCount: 0, lastReadAt: null });

    const client = makeClient();

    render(
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/rallies/rally-b-1/workspace/tasks']}>
          <Routes>
            <Route element={<Outlet context={{ overview: archivedOverview }} />}>
              <Route path="/rallies/:rallyId/workspace/tasks" element={<WorkspaceTasksPage />} />
            </Route>
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => expect(screen.getByText('No workspace tasks yet')).toBeInTheDocument());
    expect(screen.queryByRole('button', { name: /Create Task/i })).not.toBeInTheDocument();

    render(
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/rallies/rally-b-1/workspace/resources']}>
          <Routes>
            <Route element={<Outlet context={{ overview: archivedOverview }} />}>
              <Route
                path="/rallies/:rallyId/workspace/resources"
                element={<WorkspaceResourcesPage />}
              />
            </Route>
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => expect(screen.getByText('Repo Spec')).toBeInTheDocument());
    expect(screen.getByText('GitHub')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Workspace Read-Only' })).toBeDisabled();

    render(
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/rallies/rally-b-1/workspace/chat']}>
          <Routes>
            <Route element={<Outlet context={{ overview: archivedOverview }} />}>
              <Route path="/rallies/:rallyId/workspace/chat" element={<WorkspaceChatPage />} />
            </Route>
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => expect(screen.getByText(/Chat is read-only/i)).toBeInTheDocument());
    expect(screen.queryByLabelText('Message your team')).not.toBeInTheDocument();
  });

  it('submits branding logo, GitHub repo, and showcase media in RallyForm and renders Showcase gallery on RallyDetailPage', async () => {
    mockOwnerAuth();
    const overview = makeOverview();
    const onSubmit = vi.fn();

    render(
      <RallyForm
        mode="create"
        initialValues={{
          title: 'CrossSense App',
          description: 'Helping teams collaborate cleanly across disciplines.',
          category: 'STARTUP',
          maxMembers: '5',
          recruitmentDeadline: '',
          projectDeadline: '',
          isPublic: true,
          logoUrl: 'https://cdn.example.com/logo.png',
          githubRepoUrl: 'https://github.com/yuvraj/crosssense',
          mediaItems: [
            {
              clientId: 'm1',
              imageUrl: 'https://cdn.example.com/screen.png',
              caption: 'UI Flow',
            },
          ],
          openRoles: [],
        }}
        currentMemberCount={1}
        skills={[]}
        skillsLoading={false}
        skillsError={null}
        isSubmitting={false}
        serverError={null}
        onSubmit={onSubmit}
        onCancel={vi.fn()}
      />
    );

    fireEvent.click(screen.getByRole('button', { name: 'Create Rally' }));

    await waitFor(() =>
      expect(onSubmit).toHaveBeenCalledWith(
        expect.objectContaining({
          logoUrl: 'https://cdn.example.com/logo.png',
          githubRepoUrl: 'https://github.com/yuvraj/crosssense',
          mediaItems: [{ imageUrl: 'https://cdn.example.com/screen.png', caption: 'UI Flow' }],
        })
      )
    );

    vi.spyOn(Endpoints, 'fetchRallyDetail').mockResolvedValue(overview.rally);
    vi.spyOn(Endpoints, 'fetchMyApplications').mockResolvedValue([]);

    render(
      <QueryClientProvider client={makeClient()}>
        <MemoryRouter initialEntries={['/rallies/rally-b-1']}>
          <Routes>
            <Route path="/rallies/:rallyId" element={<RallyDetailPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => expect(screen.getByText('Project Mockups & Showcase')).toBeInTheDocument());
    expect(screen.getByText('Mobile navigation mockup')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'CrossSense logo' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /yuvraj\/crosssense/i })).toHaveAttribute(
      'href',
      'https://github.com/yuvraj/crosssense'
    );
  });
});

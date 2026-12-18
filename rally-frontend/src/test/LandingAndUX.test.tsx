import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Link, MemoryRouter, Outlet, Route, Routes } from 'react-router';
import { beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import * as Endpoints from '../api/endpoints';
import type { WorkspaceOverviewResponse } from '../api/types';
import * as AuthModule from '../auth/AuthContext';
import { RouteUXHelper } from '../components/RouteUXHelper';
import { WorkspaceGitHubPanel } from '../components/WorkspaceGitHubPanel';
import { LandingPage } from '../pages/LandingPage';
import { WorkspaceChatPage } from '../pages/WorkspaceChatPage';

let lastStompConfig: { onConnect?: () => void; onWebSocketClose?: () => void } | null = null;

vi.mock('@stomp/stompjs', () => ({
  Client: class MockStompClient {
    constructor(config: { onConnect?: () => void; onWebSocketClose?: () => void }) {
      lastStompConfig = config;
    }
    activate() {
      lastStompConfig?.onConnect?.();
    }
    deactivate() {
      return Promise.resolve();
    }
    subscribe() {
      return { unsubscribe() {} };
    }
    publish() {}
  },
}));

beforeAll(() => {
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

function mockAuth(authenticated: boolean) {
  return vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
    user: authenticated
      ? {
          id: 'user-owner-1',
          email: 'yuvraj@example.com',
          displayName: 'Yuvraj Singh',
          username: 'yuvraj-singh',
          avatarUrl: null,
          emailVerified: true,
          hasPassword: true,
          createdAt: '2026-12-17T00:00:00Z',
        }
      : null,
    isAuthenticated: authenticated,
    isInitializing: false,
    oauthProviders: [],
    signIn: vi.fn(),
    signUp: vi.fn(),
    signOut: vi.fn(),
    syncUserProfile: vi.fn(),
  });
}

function createOverview(): WorkspaceOverviewResponse {
  return {
    rally: {
      id: 'rally-ux-1',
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
}

describe('Landing showcase and smooth route UX', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    lastStompConfig = null;
  });

  it('switches interactive workspace stories and keeps copy free of internal setup terms', () => {
    mockAuth(false);

    const { container } = render(
      <MemoryRouter>
        <LandingPage />
      </MemoryRouter>
    );

    expect(screen.getByRole('heading', { name: /find builders who follow through/i })).toBeInTheDocument();
    const capabilities = within(screen.getByLabelText('Core Rally capabilities'));
    expect(capabilities.getByText('Role-Based Teaming')).toBeInTheDocument();
    expect(capabilities.getByText('Persistent Live Calls')).toBeInTheDocument();
    expect(capabilities.getByText('GitHub Repo Sync')).toBeInTheDocument();
    expect(capabilities.getByText('Visual Showcases')).toBeInTheDocument();

    const meetTab = screen.getByRole('tab', { name: /live rally meet/i });
    const githubTab = screen.getByRole('tab', { name: /github & tasks/i });
    const showcaseTab = screen.getByRole('tab', { name: /showcases & teaming/i });

    expect(meetTab).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByRole('img', { name: /live rally audio and video workspace call/i })).toHaveAttribute(
      'src',
      '/images/story-live-meeting.jpg'
    );

    fireEvent.click(githubTab);
    expect(githubTab).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByRole('heading', { name: /turn real github activity into team momentum/i })).toBeInTheDocument();
    expect(screen.getByRole('img', { name: /connecting a github repository/i })).toHaveAttribute(
      'src',
      '/images/story-github-tasks.jpg'
    );

    fireEvent.click(showcaseTab);
    expect(showcaseTab).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByRole('heading', { name: /recruit clearly with real roles and project visuals/i })).toBeInTheDocument();
    expect(screen.getByRole('img', { name: /sharing project mockups, team logos/i })).toHaveAttribute(
      'src',
      '/images/story-showcase-launch.jpg'
    );

    const text = container.textContent ?? '';
    expect(text).not.toMatch(/LIVEKIT|CLOUDINARY|GITHUB_API_TOKEN|HTTP send ready|Live connected/i);
  });

  it('restores scroll position on route transitions and reveals Back to top button after scrolling', () => {
    const scrollToSpy = vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
    Object.defineProperty(window, 'scrollY', { value: 0, writable: true, configurable: true });

    render(
      <MemoryRouter initialEntries={['/']}>
        <RouteUXHelper />
        <Link to="/discover">Browse Discover</Link>
        <Link to="/#inside-workspace">Jump Inside</Link>
        <Routes>
          <Route
            path="/"
            element={<section id="inside-workspace">Workspace Showcase Anchor</section>}
          />
          <Route path="/discover" element={<div>Discover View</div>} />
        </Routes>
      </MemoryRouter>
    );

    expect(scrollToSpy).toHaveBeenCalledWith({ top: 0, behavior: 'auto' });
    expect(screen.queryByRole('button', { name: 'Back to top' })).not.toBeInTheDocument();

    Object.defineProperty(window, 'scrollY', { value: 640, writable: true, configurable: true });
    fireEvent.scroll(window);

    const topBtn = screen.getByRole('button', { name: 'Back to top' });
    expect(topBtn).toBeInTheDocument();

    scrollToSpy.mockClear();
    fireEvent.click(topBtn);
    expect(scrollToSpy).toHaveBeenCalledWith({ top: 0, behavior: 'smooth' });

    const target = document.getElementById('inside-workspace');
    expect(target).not.toBeNull();
    const scrollIntoViewMock = vi.fn();
    if (target) {
      target.scrollIntoView = scrollIntoViewMock;
    }

    fireEvent.click(screen.getByRole('link', { name: 'Jump Inside' }));
    expect(scrollIntoViewMock).toHaveBeenCalledWith({ behavior: 'smooth', block: 'start' });

    scrollToSpy.mockClear();
    fireEvent.click(screen.getByRole('link', { name: 'Browse Discover' }));
    expect(screen.getByText('Discover View')).toBeInTheDocument();
    expect(scrollToSpy).toHaveBeenCalledWith({ top: 0, behavior: 'auto' });
  });

  it('displays user-friendly Team Chat presence labels instead of developer transport copy', async () => {
    mockAuth(true);
    vi.spyOn(Endpoints, 'fetchChatHistory').mockResolvedValue({
      messages: [],
      hasMore: false,
      nextCursor: null,
    });
    vi.spyOn(Endpoints, 'markChatAsRead').mockResolvedValue({
      unreadCount: 0,
      lastReadAt: null,
    });
    vi.spyOn(Endpoints, 'fetchChatUnreadCount').mockResolvedValue({
      unreadCount: 0,
      lastReadAt: null,
    });

    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } },
    });

    const overview = createOverview();

    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={['/rallies/rally-ux-1/workspace/chat']}>
          <Routes>
            <Route
              path="/rallies/rally-ux-1/workspace"
              element={<Outlet context={{ overview }} />}
            >
              <Route path="chat" element={<WorkspaceChatPage />} />
            </Route>
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('Team Chat')).toBeInTheDocument();
    });
    expect(screen.queryByText(/Live connected/i)).not.toBeInTheDocument();

    lastStompConfig?.onWebSocketClose?.();
    await waitFor(() => {
      expect(screen.getByText('Reconnecting… messages still send')).toBeInTheDocument();
    });
    expect(screen.queryByText(/HTTP send ready/i)).not.toBeInTheDocument();
  });

  it('keeps GitHub panel unconfigured notice free of backend environment variable names', async () => {
    const overview = createOverview();
    vi.spyOn(Endpoints, 'fetchRallyGithub').mockResolvedValue({
      linked: true,
      repoSlug: 'acme/rally',
      repoUrl: 'https://github.com/acme/rally',
      tokenConfigured: false,
      accessible: false,
      errorMessage: 'Private or unavailable repository',
      fullName: null,
      description: null,
      htmlUrl: null,
      defaultBranch: null,
      stars: 0,
      forks: 0,
      openIssuesCount: 0,
      isPrivate: true,
      primaryLanguage: null,
      languages: {},
      pushedAt: null,
      recentCommits: [],
      openPullRequests: [],
      openIssues: [],
    });

    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } },
    });

    const { container } = render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter>
          <WorkspaceGitHubPanel rally={overview.rally} isOwner={true} isReadOnly={false} />
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByText(/private or unavailable repository/i)).toBeInTheDocument();
    });

    expect(container.textContent ?? '').not.toMatch(/GITHUB_API_TOKEN/i);
  });
});

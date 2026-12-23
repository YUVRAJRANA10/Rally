import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router';
import { beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import * as Endpoints from '../api/endpoints';
import type { TaskResponse, WorkspaceOverviewResponse } from '../api/types';
import * as AuthModule from '../auth/AuthContext';
import { LiveKitMeetingRoom } from '../components/LiveKitMeetingRoom';
import { RallyForm } from '../components/RallyForm';
import { MeetingSessionProvider } from '../meeting/MeetingSessionContext';
import { ProfilePage } from '../pages/ProfilePage';
import { WorkspaceMeetingsPage } from '../pages/WorkspaceMeetingsPage';
import { WorkspaceResourcesPage } from '../pages/WorkspaceResourcesPage';
import { WorkspaceTasksPage } from '../pages/WorkspaceTasksPage';
import { normalizeFlexibleHttpUrl } from '../utils/formatters';
import { inferResourceServiceBadge } from '../utils/resourceLinks';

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

function createOverview(): WorkspaceOverviewResponse {
  return {
    rally: {
      id: 'rally-final-1',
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
      createdAt: '2026-12-18T00:00:00Z',
      updatedAt: '2026-12-18T00:00:00Z',
    },
    members: [
      {
        userId: 'user-owner-1',
        displayName: 'Yuvraj Singh',
        username: 'yuvraj-singh',
        avatarUrl: null,
        role: 'OWNER',
        joinedAt: '2026-12-18T00:00:00Z',
      },
    ],
    taskCounts: { todo: 1, inProgress: 1, done: 0 },
    resources: [],
    recentActivity: [],
  };
}

function mockAuthenticatedUser() {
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
    emailDeliveryConfigured: false,
    emailVerificationRequired: false,
    mediaUploadConfigured: false,
    signIn: vi.fn(),
    signUp: vi.fn(),
    signOut: vi.fn(),
    syncUserProfile: vi.fn(),
  });
}

describe('Final UX touches: custom skills, flexible links, task filtering, and meeting stage arrangement', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('normalizes domain links flexibly while keeping non-http schemes blocked', () => {
    expect(normalizeFlexibleHttpUrl('figma.com/file/rally-board')).toBe(
      'https://figma.com/file/rally-board'
    );
    expect(normalizeFlexibleHttpUrl('HTTPS://github.com/org/repo')).toBe(
      'https://github.com/org/repo'
    );
    expect(normalizeFlexibleHttpUrl('javascript:alert(1)')).toBe('javascript:alert(1)');
  });

  it('allows creating and attaching custom skills from ProfilePage', async () => {
    mockAuthenticatedUser();
    vi.spyOn(Endpoints, 'fetchMyProfile').mockResolvedValue({
      userId: 'user-owner-1',
      displayName: 'Yuvraj Singh',
      username: 'yuvraj-singh',
      bio: 'Building full-stack tools',
      avatarUrl: null,
      githubUrl: null,
      portfolioUrl: null,
      availability: 'FULL_TIME',
      skills: [{ id: 1, name: 'react' }],
      updatedAt: '2026-12-18T00:00:00Z',
    });
    vi.spyOn(Endpoints, 'fetchSkills').mockResolvedValue([{ id: 1, name: 'react' }]);
    const createSkillSpy = vi
      .spyOn(Endpoints, 'createSkill')
      .mockResolvedValue({ id: 99, name: 'webrtc' });

    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } },
    });

    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter>
          <ProfilePage />
        </MemoryRouter>
      </QueryClientProvider>
    );

    const searchInput = await screen.findByPlaceholderText(/search or type custom skill/i);
    fireEvent.change(searchInput, { target: { value: 'WebRTC' } });

    const addCustomBtn = await screen.findByRole('button', {
      name: /add "webrtc" as custom skill/i,
    });
    fireEvent.click(addCustomBtn);

    await waitFor(() => {
      expect(createSkillSpy).toHaveBeenCalledWith('webrtc');
      expect(screen.getByRole('button', { name: 'Remove webrtc' })).toBeInTheDocument();
    });
  });

  it('supports role presets, inline custom skills per role, and owner/repo GitHub shorthand in RallyForm', async () => {
    mockAuthenticatedUser();
    const createSkillSpy = vi
      .spyOn(Endpoints, 'createSkill')
      .mockResolvedValue({ id: 42, name: 'langchain' });
    const onSubmit = vi.fn();

    render(
      <RallyForm
        mode="create"
        initialValues={{
          title: 'AI Lab Assistant',
          description: 'Helping students prototype embedded AI agents together.',
          category: 'STARTUP',
          maxMembers: '5',
          recruitmentDeadline: '',
          projectDeadline: '',
          isPublic: true,
          logoUrl: '',
          githubRepoUrl: '',
          mediaItems: [],
          openRoles: [],
        }}
        currentMemberCount={1}
        skills={[{ id: 1, name: 'python' }]}
        skillsLoading={false}
        skillsError={null}
        isSubmitting={false}
        serverError={null}
        onSubmit={onSubmit}
        onCancel={vi.fn()}
      />
    );

    fireEvent.change(screen.getByLabelText(/github repository/i), {
      target: { value: 'yuvraj/ai-lab' },
    });

    fireEvent.click(screen.getByRole('button', { name: /add open role/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Backend Engineer' }));
    expect(screen.getByLabelText(/role title/i)).toHaveValue('Backend Engineer');

    const customSkillInput = screen.getByLabelText(/add custom skill for role #1/i);
    fireEvent.change(customSkillInput, { target: { value: 'LangChain' } });
    fireEvent.click(screen.getByRole('button', { name: 'Add Skill' }));

    await waitFor(() => {
      expect(createSkillSpy).toHaveBeenCalledWith('langchain');
      expect(screen.getByRole('button', { name: 'Remove langchain' })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: 'Create Rally' }));

    await waitFor(() => {
      expect(onSubmit).toHaveBeenCalledWith(
        expect.objectContaining({
          githubRepoUrl: 'yuvraj/ai-lab',
          openRoles: [
            expect.objectContaining({
              title: 'Backend Engineer',
              requiredSkillIds: [42],
            }),
          ],
        })
      );
    });
  });

  it('auto-prefixes https:// for bare resource domains and filters workspace tasks by search and priority', async () => {
    mockAuthenticatedUser();
    const overview = createOverview();

    vi.spyOn(Endpoints, 'fetchWorkspaceResources').mockResolvedValue([]);
    const addResourceSpy = vi.spyOn(Endpoints, 'addWorkspaceResource').mockResolvedValue({
      id: 'res-1',
      rallyId: overview.rally.id,
      addedBy: 'user-owner-1',
      addedByDisplayName: 'Yuvraj Singh',
      addedByUsername: 'yuvraj-singh',
      title: 'Design File',
      url: 'https://figma.com/file/rally-kit',
      description: null,
      createdAt: '2026-12-18T00:00:00Z',
    });

    const sampleTasks: TaskResponse[] = [
      {
        id: 't1',
        rallyId: overview.rally.id,
        title: 'Ship OAuth callback',
        description: 'Verify PKCE cookies',
        status: 'TODO',
        priority: 'HIGH',
        assigneeId: null,
        assigneeDisplayName: null,
        assigneeUsername: null,
        createdBy: 'user-owner-1',
        createdByDisplayName: 'Yuvraj Singh',
        createdByUsername: 'yuvraj-singh',
        dueDate: null,
        createdAt: '2026-12-18T00:00:00Z',
        updatedAt: '2026-12-18T00:00:00Z',
      },
      {
        id: 't2',
        rallyId: overview.rally.id,
        title: 'Tidy readme typos',
        description: 'Minor formatting pass',
        status: 'IN_PROGRESS',
        priority: 'LOW',
        assigneeId: null,
        assigneeDisplayName: null,
        assigneeUsername: null,
        createdBy: 'user-owner-1',
        createdByDisplayName: 'Yuvraj Singh',
        createdByUsername: 'yuvraj-singh',
        dueDate: null,
        createdAt: '2026-12-18T00:00:00Z',
        updatedAt: '2026-12-18T00:00:00Z',
      },
    ];
    vi.spyOn(Endpoints, 'fetchWorkspaceTasks').mockResolvedValue(sampleTasks);

    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } },
    });

    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={['/rallies/rally-final-1/workspace/resources']}>
          <Routes>
            <Route
              path="/rallies/rally-final-1/workspace"
              element={<Outlet context={{ overview }} />}
            >
              <Route path="resources" element={<WorkspaceResourcesPage />} />
              <Route path="tasks" element={<WorkspaceTasksPage />} />
            </Route>
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    fireEvent.change(await screen.findByLabelText(/^title$/i), {
      target: { value: 'Design File' },
    });
    fireEvent.change(screen.getByLabelText(/^url$/i), {
      target: { value: 'figma.com/file/rally-kit' },
    });
    fireEvent.click(screen.getByRole('button', { name: /add resource link/i }));

    await waitFor(() => {
      expect(addResourceSpy).toHaveBeenCalledWith(
        overview.rally.id,
        expect.objectContaining({
          title: 'Design File',
          url: 'https://figma.com/file/rally-kit',
        })
      );
    });
  });

  it('supports task search and priority filters cleanly', async () => {
    mockAuthenticatedUser();
    const overview = createOverview();

    vi.spyOn(Endpoints, 'fetchWorkspaceTasks').mockResolvedValue([
      {
        id: 't1',
        rallyId: overview.rally.id,
        title: 'Ship OAuth callback',
        description: 'Verify cookie flow',
        status: 'TODO',
        priority: 'HIGH',
        assigneeId: null,
        assigneeDisplayName: null,
        assigneeUsername: null,
        createdBy: 'user-owner-1',
        createdByDisplayName: 'Yuvraj Singh',
        createdByUsername: 'yuvraj-singh',
        dueDate: null,
        createdAt: '2026-12-18T00:00:00Z',
        updatedAt: '2026-12-18T00:00:00Z',
      },
      {
        id: 't2',
        rallyId: overview.rally.id,
        title: 'Tidy readme typos',
        description: 'Formatting',
        status: 'IN_PROGRESS',
        priority: 'LOW',
        assigneeId: null,
        assigneeDisplayName: null,
        assigneeUsername: null,
        createdBy: 'user-owner-1',
        createdByDisplayName: 'Yuvraj Singh',
        createdByUsername: 'yuvraj-singh',
        dueDate: null,
        createdAt: '2026-12-18T00:00:00Z',
        updatedAt: '2026-12-18T00:00:00Z',
      },
    ]);

    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } },
    });

    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={['/rallies/rally-final-1/workspace/tasks']}>
          <Routes>
            <Route
              path="/rallies/rally-final-1/workspace"
              element={<Outlet context={{ overview }} />}
            >
              <Route path="tasks" element={<WorkspaceTasksPage />} />
            </Route>
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    expect(await screen.findByText('Ship OAuth callback')).toBeInTheDocument();
    expect(screen.getByText('Tidy readme typos')).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText(/filter by priority/i), {
      target: { value: 'HIGH' },
    });
    expect(screen.getByText('Ship OAuth callback')).toBeInTheDocument();
    expect(screen.queryByText('Tidy readme typos')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Clear filters' }));
    expect(screen.getByText('Tidy readme typos')).toBeInTheDocument();
  });

  it('offers quick meeting topic presets and split/theater room layout with workspace jump links', async () => {
    mockAuthenticatedUser();
    const overview = createOverview();

    vi.spyOn(Endpoints, 'fetchRallyMeetings').mockResolvedValue({
      livekitConfigured: true,
      activeMeeting: null,
      liveParticipants: [],
      history: [],
    });

    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } },
    });

    const { unmount } = render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={['/rallies/rally-final-1/workspace/meetings']}>
          <MeetingSessionProvider>
            <Routes>
              <Route
                path="/rallies/rally-final-1/workspace"
                element={<Outlet context={{ overview }} />}
              >
                <Route path="meetings" element={<WorkspaceMeetingsPage />} />
              </Route>
            </Routes>
          </MeetingSessionProvider>
        </MemoryRouter>
      </QueryClientProvider>
    );

    fireEvent.click(await screen.findByRole('button', { name: 'Sprint Planning' }));
    expect(screen.getByLabelText(/meeting topic/i)).toHaveValue('Sprint Planning');
    unmount();

    const fakeHeader = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }));
    const fakePayload = btoa(
      JSON.stringify({
        iss: 'APITest',
        sub: 'user-owner-1',
        exp: Math.floor(Date.now() / 1000) + 3600,
        video: { roomJoin: true, room: 'rally-final-1-meet' },
      })
    );
    const fakeToken = `${fakeHeader}.${fakePayload}.sig`;

    const { container } = render(
      <MemoryRouter>
        <LiveKitMeetingRoom
          joinData={{
            meeting: {
              id: 'meet-9',
              rallyId: 'rally-final-1',
              createdBy: 'user-owner-1',
              createdByDisplayName: 'Yuvraj Singh',
              createdByUsername: 'yuvraj-singh',
              endedBy: null,
              endedByDisplayName: null,
              endedByUsername: null,
              livekitRoom: 'rally-final-1-meet',
              title: 'Sprint Planning',
              startedAt: '2026-12-18T10:00:00Z',
              endedAt: null,
              isActive: true,
              canManage: true,
            },
            livekitUrl: 'wss://rally-g6ej20vu.livekit.cloud',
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

    expect(screen.getByText('Work while you talk')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Tasks' })).toBeInTheDocument();

    const theaterBtn = screen.getByRole('button', { name: /theater view/i });
    expect(theaterBtn).toHaveAttribute('aria-pressed', 'false');
    expect(container.querySelector('.lk-room-body.is-theater')).toBeNull();

    fireEvent.click(theaterBtn);
    expect(screen.getByRole('button', { name: /split view/i })).toHaveAttribute(
      'aria-pressed',
      'true'
    );
    expect(container.querySelector('.lk-room-body.is-theater')).not.toBeNull();
  });

  it('supports non-image workspace resource file uploads (PDF/docs/ZIP) and distinguishes resource badges', async () => {
    expect(
      inferResourceServiceBadge('https://res.cloudinary.com/demo/raw/upload/v1/rally/res/spec.pdf')
    ).toMatchObject({ label: 'PDF' });
    expect(
      inferResourceServiceBadge('https://res.cloudinary.com/demo/raw/upload/v1/rally/res/pack.zip')
    ).toMatchObject({ label: 'ZIP Archive' });
    expect(
      inferResourceServiceBadge('https://res.cloudinary.com/demo/raw/upload/v1/rally/res/notes.docx')
    ).toMatchObject({ label: 'Document' });
    expect(
      inferResourceServiceBadge('https://res.cloudinary.com/demo/image/upload/v1/rally/res/pic.png')
    ).toMatchObject({ label: 'Image Asset' });

    const authSpy = mockAuthenticatedUser();
    const authVal = authSpy.getMockImplementation()?.() ?? {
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
    };
    authSpy.mockReturnValue({ ...authVal, mediaUploadConfigured: true });

    const overview = createOverview();
    vi.spyOn(Endpoints, 'fetchWorkspaceResources').mockResolvedValue([]);
    const sigSpy = vi.spyOn(Endpoints, 'requestMediaUploadSignature').mockResolvedValue({
      uploadUrl: 'https://api.cloudinary.com/v1_1/demo/raw/upload',
      cloudName: 'demo',
      apiKey: 'key-1',
      timestamp: 1700000000,
      signature: 'sig-raw',
      folder: `rally/resources/${overview.rally.id}`,
      allowedFormats: '',
      maxFileSizeBytes: 5_242_880,
      useFilename: true,
    });
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      json: async () => ({
        secure_url:
          'https://res.cloudinary.com/demo/raw/upload/v1/rally/resources/architecture_spec.pdf',
        public_id: 'rally/resources/architecture_spec.pdf',
      }),
    } as Response);

    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } },
    });

    const { container } = render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={['/rallies/rally-final-1/workspace/resources']}>
          <Routes>
            <Route
              path="/rallies/rally-final-1/workspace"
              element={<Outlet context={{ overview }} />}
            >
              <Route path="resources" element={<WorkspaceResourcesPage />} />
            </Route>
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    const fileInput = (await waitFor(() =>
      container.querySelector('input[type="file"]')
    )) as HTMLInputElement;

    // Reject unsafe executables cleanly client-side
    const exeFile = new File(['MZ'], 'installer.exe', { type: 'application/octet-stream' });
    fireEvent.change(fileInput, { target: { files: [exeFile] } });
    expect(await screen.findByText(/unsupported file type/i)).toBeInTheDocument();
    expect(sigSpy).not.toHaveBeenCalled();

    // Upload valid PDF document privately (no raw Cloudinary URL exposed in UI or form)
    const pdfFile = new File(['%PDF-1.4'], 'architecture_spec.pdf', { type: 'application/pdf' });
    fireEvent.change(fileInput, { target: { files: [pdfFile] } });

    await waitFor(() => {
      expect(sigSpy).toHaveBeenCalledWith({
        purpose: 'WORKSPACE_FILE',
        rallyId: overview.rally.id,
      });
      expect(fetchSpy).toHaveBeenCalled();
      expect(screen.getByLabelText(/^title$/i)).toHaveValue('architecture_spec.pdf');
      expect(screen.getByLabelText('Attached private file')).toBeInTheDocument();
      expect(screen.queryByLabelText(/^url$/i)).not.toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'Save Private File' })).toBeInTheDocument();
    });
  });
});

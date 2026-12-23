import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import * as Endpoints from '../api/endpoints';
import type { ProfileResponse } from '../api/types';
import * as AuthModule from '../auth/AuthContext';
import { AppHeader } from '../components/AppHeader';
import { RallyForm } from '../components/RallyForm';
import { PublicLayout } from '../layouts/PublicLayout';
import { BuilderProfilePage } from '../pages/BuilderProfilePage';
import { LandingPage } from '../pages/LandingPage';
import { ProfilePage } from '../pages/ProfilePage';
import { ThemeProvider } from '../theme/ThemeContext';

function makeQueryClient() {
  return new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  });
}

function makeAuthValue(overrides: Partial<ReturnType<typeof AuthModule.useAuth>> = {}) {
  return {
    user: {
      id: 'user-1',
      email: 'yuvraj@example.com',
      displayName: 'Yuvraj Singh',
      username: 'yuvraj-singh',
      avatarUrl: null,
      emailVerified: true,
      hasPassword: true,
      createdAt: '2026-12-20T00:00:00Z',
    },
    isAuthenticated: true,
    isInitializing: false,
    oauthProviders: [],
    mediaUploadConfigured: true,
    signIn: vi.fn(),
    signUp: vi.fn(),
    applyAuthSession: vi.fn(),
    signOut: vi.fn(),
    syncUserProfile: vi.fn(),
    ...overrides,
  };
}

describe('ThemePullLamp dark mode toggle, Profile depth, Hidden Cloudinary URLs, and Home showcase', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    window.localStorage.removeItem('rally_theme');
    document.documentElement.dataset.theme = 'light';
    document.documentElement.style.colorScheme = 'light';
  });

  it('toggles night dark mode and persists preference when pulling the hanging lamp', () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue(makeAuthValue({ isAuthenticated: false, user: null }));

    render(
      <QueryClientProvider client={makeQueryClient()}>
        <ThemeProvider>
          <MemoryRouter>
            <AppHeader />
          </MemoryRouter>
        </ThemeProvider>
      </QueryClientProvider>
    );

    const lampBtn = screen.getByRole('button', { name: 'Switch to night dark mode' });
    expect(lampBtn).toHaveAttribute('aria-pressed', 'false');

    fireEvent.click(lampBtn);

    expect(document.documentElement.dataset.theme).toBe('dark');
    expect(window.localStorage.getItem('rally_theme')).toBe('dark');
    const nightBtn = screen.getByRole('button', { name: 'Switch to day light mode' });
    expect(nightBtn).toHaveAttribute('aria-pressed', 'true');

    fireEvent.click(nightBtn);

    expect(document.documentElement.dataset.theme).toBe('light');
    expect(window.localStorage.getItem('rally_theme')).toBe('light');
  });

  it('keeps the hanging pull-chain lamp rendered even while auth session is initializing', () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue(
      makeAuthValue({ isAuthenticated: false, isInitializing: true, user: null })
    );

    render(
      <QueryClientProvider client={makeQueryClient()}>
        <ThemeProvider>
          <MemoryRouter>
            <AppHeader />
          </MemoryRouter>
        </ThemeProvider>
      </QueryClientProvider>
    );

    expect(screen.getByRole('button', { name: 'Switch to night dark mode' })).toBeInTheDocument();
  });

  it('hides Cloudinary URLs and submits LinkedIn URL and weekday availability from ProfilePage', async () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue(makeAuthValue());
    const cloudinaryAvatar =
      'https://res.cloudinary.com/demo-cloud/image/upload/v1/rally/avatars/u1/me.png';

    const profileFixture: ProfileResponse = {
      userId: 'user-1',
      displayName: 'Yuvraj Singh',
      username: 'yuvraj-singh',
      bio: 'Building full-stack tools',
      avatarUrl: cloudinaryAvatar,
      githubUrl: 'https://github.com/yuvraj',
      linkedinUrl: null,
      portfolioUrl: null,
      availability: 'PART_TIME',
      availableDays: ['MON', 'WED'],
      skills: [{ id: 1, name: 'typescript' }],
      updatedAt: '2026-12-23T00:00:00Z',
    };

    vi.spyOn(Endpoints, 'fetchMyProfile').mockResolvedValue(profileFixture);
    vi.spyOn(Endpoints, 'fetchSkills').mockResolvedValue([{ id: 1, name: 'typescript' }]);
    const updateSpy = vi.spyOn(Endpoints, 'updateMyProfile').mockResolvedValue({
      ...profileFixture,
      linkedinUrl: 'https://linkedin.com/in/yuvraj-singh',
      availableDays: ['MON', 'TUE', 'WED', 'THU', 'FRI'],
    });

    const { container } = render(
      <QueryClientProvider client={makeQueryClient()}>
        <MemoryRouter>
          <ProfilePage />
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => expect(screen.getByText('Custom photo active')).toBeInTheDocument());

    // Raw Cloudinary storage URL must stay hidden from DOM inputs and visible text
    expect(container.textContent).not.toContain('res.cloudinary.com');
    expect(screen.queryByDisplayValue(/res\.cloudinary\.com/i)).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Use external image link' }));
    const externalInput = screen.getByLabelText('External avatar image URL');
    expect(externalInput).toHaveValue('');

    // Toggle Weekdays preset + add LinkedIn URL
    expect(screen.getByRole('button', { name: 'Monday' })).toHaveAttribute('aria-pressed', 'true');
    fireEvent.click(screen.getByRole('button', { name: 'Weekdays' }));
    expect(screen.getByRole('button', { name: 'Friday' })).toHaveAttribute('aria-pressed', 'true');

    fireEvent.change(screen.getByLabelText(/LinkedIn URL/i), {
      target: { value: 'https://linkedin.com/in/yuvraj-singh' },
    });

    fireEvent.click(screen.getByRole('button', { name: 'Save Profile' }));

    await waitFor(() =>
      expect(updateSpy).toHaveBeenCalledWith(
        expect.objectContaining({
          linkedinUrl: 'https://linkedin.com/in/yuvraj-singh',
          availableDays: ['MON', 'TUE', 'WED', 'THU', 'FRI'],
          avatarUrl: cloudinaryAvatar,
        })
      )
    );
  });

  it('hides Cloudinary storage URLs inside RallyForm logo and showcase cards', () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue(makeAuthValue());

    const { container } = render(
      <RallyForm
        mode="edit"
        rallyId="r-1"
        initialValues={{
          title: 'CrossSense',
          description: 'Collaborative engineering workspace for ambitious builders.',
          category: 'STARTUP',
          maxMembers: '5',
          recruitmentDeadline: '',
          projectDeadline: '',
          isPublic: true,
          logoUrl: 'https://res.cloudinary.com/demo-cloud/image/upload/v1/rally/logos/logo.png',
          githubRepoUrl: '',
          mediaItems: [
            {
              clientId: 'm-1',
              imageUrl:
                'https://res.cloudinary.com/demo-cloud/image/upload/v1/rally/media/screen.png',
              caption: 'Home Feed',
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
        onSubmit={vi.fn()}
        onCancel={vi.fn()}
      />
    );

    expect(screen.getByText('Custom project logo uploaded')).toBeInTheDocument();
    expect(screen.getByText('Uploaded image')).toBeInTheDocument();
    expect(container.textContent).not.toContain('res.cloudinary.com');
    expect(screen.queryByDisplayValue(/res\.cloudinary\.com/i)).not.toBeInTheDocument();
  });

  it('renders LinkedIn pill and weekday availability strip on BuilderProfilePage', async () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue(makeAuthValue());
    vi.spyOn(Endpoints, 'fetchPublicProfileByUsername').mockResolvedValue({
      userId: 'user-2',
      displayName: 'Maya Chen',
      username: 'maya-chen',
      bio: 'Distributed systems & UI craft.',
      avatarUrl: null,
      githubUrl: 'https://github.com/mayachen',
      linkedinUrl: 'https://linkedin.com/in/maya-chen',
      portfolioUrl: 'https://maya.dev',
      availability: 'FLEXIBLE',
      availableDays: ['TUE', 'THU', 'SAT'],
      skills: [{ id: 1, name: 'rust' }],
      updatedAt: '2026-12-23T00:00:00Z',
    });

    render(
      <QueryClientProvider client={makeQueryClient()}>
        <MemoryRouter initialEntries={['/u/maya-chen']}>
          <Routes>
            <Route path="/u/:username" element={<BuilderProfilePage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() => expect(screen.getByText('Maya Chen')).toBeInTheDocument());
    expect(screen.getByRole('link', { name: /linkedin\.com\/in\/maya-chen/i })).toHaveAttribute(
      'href',
      'https://linkedin.com/in/maya-chen'
    );
    expect(screen.getByLabelText('Available weekdays')).toBeInTheDocument();
  });

  it('renders interactive HomeFeatureDeck tabs and Discord workspace tile on LandingPage', () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue(
      makeAuthValue({ isAuthenticated: false, user: null })
    );

    render(
      <MemoryRouter>
        <LandingPage />
      </MemoryRouter>
    );

    expect(
      screen.getByRole('heading', { name: /One home to rally your team and run the build/i })
    ).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { name: /Every Rally workflow, working together/i })
    ).toBeInTheDocument();

    expect(
      screen.getByRole('tab', { name: /Scheduled Calls, \.ics & Voice Rooms/i })
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: /GitHub Issues to Sprint Tasks/i }));
    expect(
      screen.getByText(/Turn real GitHub issues into Rally tasks without friction/i)
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: /Discord Webhook Broadcasts/i }));
    expect(
      screen.getByText(/Keep your existing Discord server synced automatically/i)
    ).toBeInTheDocument();

    expect(screen.getByRole('heading', { name: 'Discord' })).toBeInTheDocument();
  });

  it('renders artistic maker attribution and feedback links in PublicLayout footer without forbidden copy', () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue(
      makeAuthValue({ isAuthenticated: false, user: null })
    );

    const { container } = render(
      <QueryClientProvider client={makeQueryClient()}>
        <ThemeProvider>
          <MemoryRouter initialEntries={['/']}>
            <Routes>
              <Route element={<PublicLayout />}>
                <Route index element={<LandingPage />} />
              </Route>
            </Routes>
          </MemoryRouter>
        </ThemeProvider>
      </QueryClientProvider>
    );

    expect(screen.getByText(/Crafted with care by/i)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Yuvraj Singh' })).toHaveAttribute(
      'href',
      'https://github.com/YUVRAJRANA10'
    );
    expect(screen.getByRole('link', { name: 'GitHub' })).toHaveAttribute(
      'href',
      'https://github.com/YUVRAJRANA10'
    );
    expect(screen.getByRole('link', { name: 'Send Feedback' })).toHaveAttribute(
      'href',
      'mailto:yuvraj.r0810@gmail.com?subject=Rally%20Feedback'
    );
    expect(container.textContent).not.toMatch(/\bindependently\b/i);
  });
});

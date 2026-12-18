import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { describe, expect, it, vi } from 'vitest';
import * as AuthModule from '../auth/AuthContext';
import { AppHeader } from '../components/AppHeader';
import { BuilderAvatar } from '../components/BuilderAvatar';
import { BuilderIdentityLink, HandleBadge } from '../components/HandleBadge';

describe('HandleBadge and BuilderIdentityLink', () => {
  it('renders @username and copies it to clipboard with confirmation feedback', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', {
      configurable: true,
      value: { writeText },
    });

    render(<HandleBadge username="yuvraj-singh" />);

    expect(screen.getByText('@yuvraj-singh')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Copy @yuvraj-singh' }));

    await waitFor(() => {
      expect(writeText).toHaveBeenCalledWith('@yuvraj-singh');
    });
    expect(await screen.findByText('Copied')).toBeInTheDocument();
  });

  it('renders BuilderIdentityLink with profile URL and optional handle suffix', () => {
    render(
      <MemoryRouter>
        <div>
          <BuilderIdentityLink
            userId="user-1"
            displayName="Yuvraj Singh"
            username="yuvraj-singh"
          />
          <BuilderIdentityLink userId="user-2" displayName="Alex Rivera" username={null} />
        </div>
      </MemoryRouter>
    );

    const firstLink = screen.getByRole('link', { name: 'Yuvraj Singh' });
    expect(firstLink).toHaveAttribute('href', '/builders/user-1');
    expect(screen.getByText('@yuvraj-singh')).toBeInTheDocument();

    const secondLink = screen.getByRole('link', { name: 'Alex Rivera' });
    expect(secondLink).toHaveAttribute('href', '/builders/user-2');
  });

  it('renders BuilderAvatar photo with broken-image fallback and displays navbar avatar in AppHeader', () => {
    render(
      <div>
        <BuilderAvatar
          displayName="Yuvraj Singh"
          avatarUrl="https://res.cloudinary.com/demo/image/upload/avatar.png"
        />
        <BuilderAvatar displayName="Alex Rivera" avatarUrl={null} />
      </div>
    );

    const img = screen.getByRole('img', { name: "Yuvraj Singh's avatar" });
    expect(img).toHaveAttribute('src', 'https://res.cloudinary.com/demo/image/upload/avatar.png');

    // Broken image automatically falls back to initials
    fireEvent.error(img);
    expect(screen.queryByRole('img', { name: "Yuvraj Singh's avatar" })).not.toBeInTheDocument();
    expect(screen.getByText('YS')).toBeInTheDocument();
    expect(screen.getByText('AR')).toBeInTheDocument();

    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: {
        id: 'user-1',
        email: 'yuvraj@example.com',
        displayName: 'Yuvraj Singh',
        username: 'yuvraj-singh',
        avatarUrl: 'https://res.cloudinary.com/demo/image/upload/nav-avatar.png',
        emailVerified: true,
        hasPassword: true,
        createdAt: '2026-12-18T00:00:00Z',
      },
      isAuthenticated: true,
      isInitializing: false,
      oauthProviders: [],
      signIn: vi.fn(),
      signUp: vi.fn(),
      verifyEmail: vi.fn(),
      applyAuthSession: vi.fn(),
      signOut: vi.fn(),
      syncUserProfile: vi.fn(),
    });

    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false, gcTime: 0 } },
    });

    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter>
          <AppHeader />
        </MemoryRouter>
      </QueryClientProvider>
    );

    const navImg = screen.getByRole('img', { name: "Yuvraj Singh's avatar" });
    expect(navImg).toHaveAttribute('src', 'https://res.cloudinary.com/demo/image/upload/nav-avatar.png');
    vi.restoreAllMocks();
  });
});

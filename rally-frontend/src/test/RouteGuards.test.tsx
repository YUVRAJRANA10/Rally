import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { describe, expect, it, vi } from 'vitest';
import * as AuthModule from '../auth/AuthContext';
import { RedirectIfAuthenticated, RequireAuth } from '../components/RouteGuards';

function SignInLocationProbe() {
  const location = useLocation();
  const state = location.state as { from?: string; reason?: string } | null;
  return (
    <div>
      <span>Sign In Screen</span>
      <span data-testid="redirect-from">{state?.from ?? ''}</span>
      <span data-testid="redirect-reason">{state?.reason ?? ''}</span>
    </div>
  );
}

describe('RouteGuards', () => {
  it('redirects unauthenticated users to /signin preserving destination path', () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: null,
      isAuthenticated: false,
      isInitializing: false,
      oauthProviders: [],
      signIn: vi.fn(),
      signUp: vi.fn(),
      signOut: vi.fn(),
      syncUserProfile: vi.fn(),
    });

    render(
      <MemoryRouter
        initialEntries={[
          {
            pathname: '/rallies/rally-99/workspace',
            search: '?tab=tasks',
            state: { reason: 'Sign in required' },
          },
        ]}
      >
        <Routes>
          <Route path="/signin" element={<SignInLocationProbe />} />
          <Route element={<RequireAuth />}>
            <Route path="/rallies/:rallyId/workspace" element={<div>Protected Workspace</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    );

    expect(screen.getByText('Sign In Screen')).toBeInTheDocument();
    expect(screen.getByTestId('redirect-from')).toHaveTextContent(
      '/rallies/rally-99/workspace?tab=tasks'
    );
    expect(screen.getByTestId('redirect-reason')).toHaveTextContent('Sign in required');
  });

  it('redirects authenticated visitors away from /signin onto safe internal targets', () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: {
        id: 'user-1',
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

    render(
      <MemoryRouter
        initialEntries={[{ pathname: '/signin', state: { from: '/discover?category=STARTUP' } }]}
      >
        <Routes>
          <Route element={<RedirectIfAuthenticated />}>
            <Route path="/signin" element={<div>Sign In Screen</div>} />
          </Route>
          <Route path="/discover" element={<div>Discover Target</div>} />
        </Routes>
      </MemoryRouter>
    );

    expect(screen.getByText('Discover Target')).toBeInTheDocument();
  });
});

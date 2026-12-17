import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as AuthModule from '../auth/AuthContext';
import { OAuthCallbackPage } from '../pages/OAuthCallbackPage';
import { SignInPage } from '../pages/SignInPage';

describe('Google OAuth UI integration', () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  it('hides Google button when unconfigured and renders + starts flow when google is enabled', () => {
    const spy = vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: null,
      isAuthenticated: false,
      isInitializing: false,
      oauthProviders: [],
      signIn: vi.fn(),
      signUp: vi.fn(),
      signOut: vi.fn(),
      syncUserProfile: vi.fn(),
    });

    const { unmount } = render(
      <MemoryRouter initialEntries={['/signin']}>
        <SignInPage />
      </MemoryRouter>
    );
    expect(screen.queryByRole('button', { name: 'Continue with Google' })).not.toBeInTheDocument();
    unmount();

    const assignMock = vi.fn();
    Object.defineProperty(window, 'location', {
      configurable: true,
      value: { ...window.location, assign: assignMock },
    });

    spy.mockReturnValue({
      user: null,
      isAuthenticated: false,
      isInitializing: false,
      oauthProviders: ['google'],
      signIn: vi.fn(),
      signUp: vi.fn(),
      signOut: vi.fn(),
      syncUserProfile: vi.fn(),
    });

    render(
      <MemoryRouter
        initialEntries={[{ pathname: '/signin', state: { from: '/rallies/rally-1' } }]}
      >
        <SignInPage />
      </MemoryRouter>
    );

    const googleButton = screen.getByRole('button', { name: 'Continue with Google' });
    fireEvent.click(googleButton);

    expect(sessionStorage.getItem('rally.oauthReturnTo')).toBe('/rallies/rally-1');
    expect(assignMock).toHaveBeenCalledWith('http://localhost:8080/oauth2/authorization/google');
  });

  it('shows friendly banner for oauth_error query parameter on /signin', () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: null,
      isAuthenticated: false,
      isInitializing: false,
      oauthProviders: ['google'],
      signIn: vi.fn(),
      signUp: vi.fn(),
      signOut: vi.fn(),
      syncUserProfile: vi.fn(),
    });

    render(
      <MemoryRouter initialEntries={['/signin?oauth_error=unverified_email']}>
        <SignInPage />
      </MemoryRouter>
    );

    expect(
      screen.getByText('Your Google account must have a verified primary email address.')
    ).toBeInTheDocument();
  });

  it('consumes saved return destination cleanly in OAuthCallbackPage after cookie session loads', async () => {
    sessionStorage.setItem('rally.oauthReturnTo', '/rallies/rally-42');

    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: {
        id: 'user-google-1',
        email: 'yuvraj@example.com',
        displayName: 'Yuvraj Singh',
        username: 'yuvraj-singh',
        createdAt: '2026-12-18T00:00:00Z',
      },
      isAuthenticated: true,
      isInitializing: false,
      oauthProviders: ['google'],
      signIn: vi.fn(),
      signUp: vi.fn(),
      signOut: vi.fn(),
      syncUserProfile: vi.fn(),
    });

    render(
      <MemoryRouter initialEntries={['/oauth/callback']}>
        <Routes>
          <Route path="/oauth/callback" element={<OAuthCallbackPage />} />
          <Route path="/rallies/:rallyId" element={<div>Returned Rally Page</div>} />
        </Routes>
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByText('Returned Rally Page')).toBeInTheDocument();
    });
    expect(sessionStorage.getItem('rally.oauthReturnTo')).toBeNull();
  });
});

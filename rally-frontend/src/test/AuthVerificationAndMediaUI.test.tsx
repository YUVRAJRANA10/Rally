import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../api/client';
import * as Endpoints from '../api/endpoints';
import * as AuthModule from '../auth/AuthContext';
import { ImageUploadButton } from '../components/ImageUploadControl';
import { ForgotPasswordPage } from '../pages/ForgotPasswordPage';
import { ProfilePage } from '../pages/ProfilePage';
import { ResetPasswordPage } from '../pages/ResetPasswordPage';
import { SignInPage } from '../pages/SignInPage';
import { VerifyEmailPage } from '../pages/VerifyEmailPage';

function createClient() {
  return new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } },
  });
}

describe('Auth verification, password recovery, and Cloudinary image upload UI', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('redirects EMAIL_NOT_VERIFIED sign-ins to /verify-email and verifies OTP', async () => {
    const signIn = vi.fn().mockRejectedValue(
      new ApiError({
        status: 403,
        error: 'EMAIL_NOT_VERIFIED',
        message: 'Please verify your email address before signing in',
        path: '/api/v1/auth/login',
      })
    );
    const verifyEmail = vi.fn().mockResolvedValue({
      expiresIn: 900,
      verificationRequired: false,
      user: {
        id: 'u-1',
        email: 'verify@example.com',
        displayName: 'Verify User',
        username: 'verify-user',
        emailVerified: true,
        hasPassword: true,
        createdAt: '2026-12-18T00:00:00Z',
      },
    });
    const applyAuthSession = vi.fn();

    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: null,
      isAuthenticated: false,
      isInitializing: false,
      oauthProviders: [],
      signIn,
      signUp: vi.fn(),
      verifyEmail,
      applyAuthSession,
      signOut: vi.fn(),
      syncUserProfile: vi.fn(),
    });

    render(
      <MemoryRouter initialEntries={['/signin']}>
        <Routes>
          <Route path="/signin" element={<SignInPage />} />
          <Route path="/verify-email" element={<VerifyEmailPage />} />
          <Route path="/my-rallies" element={<div>My Rallies Home</div>} />
        </Routes>
      </MemoryRouter>
    );

    expect(screen.getByRole('link', { name: 'Forgot password?' })).toHaveAttribute(
      'href',
      '/forgot-password'
    );

    fireEvent.change(screen.getByLabelText('Email address'), {
      target: { value: 'verify@example.com' },
    });
    fireEvent.change(screen.getByLabelText('Password'), {
      target: { value: 'Password123!' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Sign In' }));

    await waitFor(() =>
      expect(screen.getByRole('heading', { name: 'Verify your email' })).toBeInTheDocument()
    );
    expect(screen.getByLabelText('Email address')).toHaveValue('verify@example.com');

    fireEvent.change(screen.getByLabelText('6-digit code'), { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: 'Verify & Continue' }));

    await waitFor(() => expect(screen.getByText('My Rallies Home')).toBeInTheDocument());
    expect(verifyEmail).toHaveBeenCalledWith({ email: 'verify@example.com', code: '123456' });
    expect(applyAuthSession).toHaveBeenCalledTimes(1);
  });

  it('completes forgot-password and reset-password forms cleanly', async () => {
    const forgotSpy = vi
      .spyOn(Endpoints, 'forgotPassword')
      .mockResolvedValue({ message: 'Reset email sent.' });
    const resetSpy = vi
      .spyOn(Endpoints, 'resetPassword')
      .mockResolvedValue({ message: 'Password updated.' });

    const { unmount } = render(
      <MemoryRouter initialEntries={['/forgot-password']}>
        <ForgotPasswordPage />
      </MemoryRouter>
    );

    fireEvent.change(screen.getByLabelText('Email address'), {
      target: { value: 'alice@example.com' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Send Reset Code' }));

    await waitFor(() => expect(screen.getByText('Reset email sent.')).toBeInTheDocument());
    expect(forgotSpy).toHaveBeenCalledWith({ email: 'alice@example.com' });
    unmount();

    render(
      <MemoryRouter initialEntries={['/reset-password?email=alice%40example.com&code=654321']}>
        <ResetPasswordPage />
      </MemoryRouter>
    );

    expect(screen.getByLabelText('Email address')).toHaveValue('alice@example.com');
    expect(screen.getByLabelText('6-digit reset code')).toHaveValue('654321');
    fireEvent.change(screen.getByLabelText('New password'), {
      target: { value: 'BrandNewPass123' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Update Password' }));

    await waitFor(() => expect(screen.getByText('Password updated.')).toBeInTheDocument());
    expect(resetSpy).toHaveBeenCalledWith({
      email: 'alice@example.com',
      code: '654321',
      newPassword: 'BrandNewPass123',
    });
  });

  it('uploads images directly to Cloudinary via backend signature when configured', async () => {
    const authSpy = vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: {
        id: 'u-1',
        email: 'a@example.com',
        displayName: 'Alice',
        username: 'alice',
        createdAt: '2026-12-18T00:00:00Z',
      },
      isAuthenticated: true,
      isInitializing: false,
      oauthProviders: [],
      mediaUploadConfigured: false,
      signIn: vi.fn(),
      signUp: vi.fn(),
      signOut: vi.fn(),
      syncUserProfile: vi.fn(),
    });

    const onUploaded = vi.fn();
    const { container, rerender } = render(
      <ImageUploadButton purpose="AVATAR" label="Upload avatar" onUploaded={onUploaded} />
    );
    expect(screen.queryByRole('button', { name: 'Upload avatar' })).not.toBeInTheDocument();

    authSpy.mockReturnValue({
      user: {
        id: 'u-1',
        email: 'a@example.com',
        displayName: 'Alice',
        username: 'alice',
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
    });

    vi.spyOn(Endpoints, 'requestMediaUploadSignature').mockResolvedValue({
      uploadUrl: 'https://api.cloudinary.com/v1_1/demo/image/upload',
      cloudName: 'demo',
      apiKey: 'key-1',
      timestamp: 1700000000,
      signature: 'sig-abc',
      folder: 'rally/avatars/u-1',
      allowedFormats: 'jpg,jpeg,png,webp,gif',
      maxFileSizeBytes: 5_242_880,
    });
    vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      json: async () => ({
        secure_url: 'https://res.cloudinary.com/demo/image/upload/v1/rally/avatars/u-1/pic.png',
        public_id: 'rally/avatars/u-1/pic',
      }),
    } as Response);

    rerender(<ImageUploadButton purpose="AVATAR" label="Upload avatar" onUploaded={onUploaded} />);
    const fileInput = container.querySelector('input[type="file"]') as HTMLInputElement;
    const pngFile = new File(['png-bytes'], 'avatar.png', { type: 'image/png' });
    fireEvent.change(fileInput, { target: { files: [pngFile] } });

    await waitFor(() =>
      expect(onUploaded).toHaveBeenCalledWith(
        'https://res.cloudinary.com/demo/image/upload/v1/rally/avatars/u-1/pic.png'
      )
    );
  });

  it('shows security status and allows passwordless OAuth users to set a backup password on ProfilePage', async () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: {
        id: 'u-oauth-1',
        email: 'oauth@example.com',
        displayName: 'OAuth Builder',
        username: 'oauth-builder',
        emailVerified: true,
        hasPassword: false,
        createdAt: '2026-12-18T00:00:00Z',
      },
      isAuthenticated: true,
      isInitializing: false,
      oauthProviders: ['google'],
      mediaUploadConfigured: true,
      signIn: vi.fn(),
      signUp: vi.fn(),
      applyAuthSession: vi.fn(),
      signOut: vi.fn(),
      syncUserProfile: vi.fn(),
    });

    vi.spyOn(Endpoints, 'fetchMyProfile').mockResolvedValue({
      userId: 'u-oauth-1',
      displayName: 'OAuth Builder',
      username: 'oauth-builder',
      bio: null,
      avatarUrl: null,
      githubUrl: null,
      portfolioUrl: null,
      availability: null,
      skills: [],
      updatedAt: '2026-12-18T00:00:00Z',
    });
    vi.spyOn(Endpoints, 'fetchSkills').mockResolvedValue([]);
    const changeSpy = vi.spyOn(Endpoints, 'changeAccountPassword').mockResolvedValue({
      expiresIn: 900,
      verificationRequired: false,
      user: {
        id: 'u-oauth-1',
        email: 'oauth@example.com',
        displayName: 'OAuth Builder',
        username: 'oauth-builder',
        emailVerified: true,
        hasPassword: true,
        createdAt: '2026-12-18T00:00:00Z',
      },
    });

    render(
      <QueryClientProvider client={createClient()}>
        <MemoryRouter initialEntries={['/profile']}>
          <ProfilePage />
        </MemoryRouter>
      </QueryClientProvider>
    );

    await waitFor(() =>
      expect(screen.getByRole('button', { name: 'Upload photo' })).toBeInTheDocument()
    );
    expect(screen.getByText('Email verified')).toBeInTheDocument();
    expect(screen.queryByLabelText('Current password')).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Set backup password'), {
      target: { value: 'BackupPass123!' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Set Password' }));

    await waitFor(() =>
      expect(screen.getByText('Password added to your account.')).toBeInTheDocument()
    );
    expect(changeSpy).toHaveBeenCalledWith({
      currentPassword: null,
      newPassword: 'BackupPass123!',
    });
  });
});

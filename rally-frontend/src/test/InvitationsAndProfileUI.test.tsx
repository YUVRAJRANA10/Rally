import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { describe, expect, it, vi } from 'vitest';
import { ApiError } from '../api/client';
import * as Endpoints from '../api/endpoints';
import type { ProfileResponse, RallyResponse } from '../api/types';
import * as AuthModule from '../auth/AuthContext';
import { ProfilePage } from '../pages/ProfilePage';
import { RallyInvitationsPage } from '../pages/RallyInvitationsPage';

function createTestQueryClient() {
  return new QueryClient({
    defaultOptions: {
      queries: { retry: false, gcTime: 0 },
      mutations: { retry: false },
    },
  });
}

const sampleUser = {
  id: 'user-owner-1',
  email: 'yuvraj@example.com',
  displayName: 'Yuvraj Singh',
  username: 'yuvraj-singh',
  createdAt: '2026-12-17T00:00:00Z',
};

const sampleProfile: ProfileResponse = {
  userId: sampleUser.id,
  displayName: 'Yuvraj Singh',
  username: 'yuvraj-singh',
  bio: 'Full-stack builder',
  avatarUrl: null,
  githubUrl: null,
  portfolioUrl: null,
  availability: 'FULL_TIME',
  skills: [{ id: 1, name: 'react' }],
  updatedAt: '2026-12-17T00:00:00Z',
};

const sampleRally: RallyResponse = {
  id: 'rally-1',
  title: 'CrossSense',
  description: 'Accessible computer vision prototype',
  owner: { id: sampleUser.id, displayName: 'Yuvraj Singh', username: 'yuvraj-singh' },
  category: 'STARTUP',
  status: 'ACTIVE',
  recruitmentStatus: 'OPEN',
  maxMembers: 5,
  currentMemberCount: 1,
  recruitmentDeadline: null,
  projectDeadline: null,
  isPublic: true,
  isMember: true,
  currentUserRole: 'OWNER',
  openRoles: [
    {
      id: 'role-1',
      title: 'Graphic Designer',
      description: null,
      slotsTotal: 1,
      slotsFilled: 0,
      slotsAvailable: 1,
      isFilled: false,
      requiredSkills: [],
    },
  ],
  members: [
    {
      userId: sampleUser.id,
      displayName: 'Yuvraj Singh',
      username: 'yuvraj-singh',
      role: 'OWNER',
      joinedAt: '2026-12-17T00:00:00Z',
    },
  ],
  createdAt: '2026-12-17T00:00:00Z',
  updatedAt: '2026-12-17T00:00:00Z',
};

describe('ProfilePage handle validation and save flow', () => {
  it('validates malformed handles locally, submits normalized handles, and surfaces 409 conflicts', async () => {
    const syncUserProfile = vi.fn();
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: sampleUser,
      isAuthenticated: true,
      isInitializing: false,
      oauthProviders: [],
      signIn: vi.fn(),
      signUp: vi.fn(),
      signOut: vi.fn(),
      syncUserProfile,
    });

    vi.spyOn(Endpoints, 'fetchMyProfile').mockResolvedValue(sampleProfile);
    vi.spyOn(Endpoints, 'fetchSkills').mockResolvedValue([{ id: 1, name: 'react' }]);
    const updateSpy = vi
      .spyOn(Endpoints, 'updateMyProfile')
      .mockResolvedValueOnce({ ...sampleProfile, username: 'yuvraj_08' })
      .mockRejectedValueOnce(
        new ApiError({
          status: 409,
          error: 'CONFLICT',
          message: 'Username @taken-handle is already taken',
        })
      );

    render(
      <QueryClientProvider client={createTestQueryClient()}>
        <MemoryRouter>
          <ProfilePage />
        </MemoryRouter>
      </QueryClientProvider>
    );

    const usernameInput = await screen.findByLabelText('Username');
    expect(usernameInput).toHaveValue('yuvraj-singh');
    expect(screen.getByText('@yuvraj-singh')).toBeInTheDocument();

    // Invalid characters fail client-side without calling API
    fireEvent.change(usernameInput, { target: { value: 'invalid handle!' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save Profile' }));
    expect(
      await screen.findByText(/Username must be 3–30 lowercase letters/i)
    ).toBeInTheDocument();
    expect(updateSpy).not.toHaveBeenCalled();

    // Valid handle strips @ and lowercases before submitting
    fireEvent.change(usernameInput, { target: { value: ' @Yuvraj_08 ' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save Profile' }));

    await waitFor(() => {
      expect(updateSpy).toHaveBeenCalledWith(
        expect.objectContaining({ username: 'yuvraj_08' })
      );
    });
    expect(syncUserProfile).toHaveBeenCalledWith('Yuvraj Singh', 'yuvraj_08', null);

    // Duplicate handle from server attaches inline field error
    fireEvent.change(usernameInput, { target: { value: 'taken-handle' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save Profile' }));
    await waitFor(() => {
      expect(usernameInput).toHaveAttribute('aria-invalid', 'true');
    });
    expect(
      (await screen.findAllByText('Username @taken-handle is already taken')).length
    ).toBeGreaterThanOrEqual(1);
  });
});

describe('RallyInvitationsPage builder search and self-search guidance', () => {
  it('explains self-search matches clearly and displays @username for other builders', async () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: sampleUser,
      isAuthenticated: true,
      isInitializing: false,
      oauthProviders: [],
      signIn: vi.fn(),
      signUp: vi.fn(),
      signOut: vi.fn(),
      syncUserProfile: vi.fn(),
    });

    vi.spyOn(Endpoints, 'fetchRallyDetail').mockResolvedValue(sampleRally);
    vi.spyOn(Endpoints, 'fetchRallyInvitations').mockResolvedValue([]);
    vi.spyOn(Endpoints, 'searchBuilders')
      .mockResolvedValueOnce([])
      .mockResolvedValueOnce([
        {
          userId: 'user-alice',
          displayName: 'Alice Builder',
          username: 'alice-builder',
          avatarUrl: null,
          availability: 'PART_TIME',
          skills: [{ id: 1, name: 'react' }],
        },
      ]);

    render(
      <QueryClientProvider client={createTestQueryClient()}>
        <MemoryRouter initialEntries={['/rallies/rally-1/invitations']}>
          <Routes>
            <Route path="/rallies/:rallyId/invitations" element={<RallyInvitationsPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    );

    const searchInput = await screen.findByLabelText('Find builder');

    // Searching own handle shows friendly explanation instead of generic empty message
    fireEvent.change(searchInput, { target: { value: '@yuvraj-singh' } });
    expect(
      await screen.findByText(/That matches your own account \(@yuvraj-singh\)/i)
    ).toBeInTheDocument();

    // Searching another builder renders display name + @username
    fireEvent.change(searchInput, { target: { value: '@alice-builder' } });
    expect(await screen.findByText('Alice Builder')).toBeInTheDocument();
    expect(screen.getByText('@alice-builder')).toBeInTheDocument();
  });
});

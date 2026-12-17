import { apiRequest, performLogoutRequest } from './client';
import type {
  ApplicationResponse,
  ApplicationStatus,
  AuthResponse,
  CreateRallyRequest,
  InvitationResponse,
  InvitationStatus,
  LoginRequest,
  MarkAllReadResponse,
  NotificationListParams,
  NotificationResponse,
  PagedResponse,
  ProfileResponse,
  RallyResponse,
  RallySearchParams,
  RallySummaryResponse,
  RegisterRequest,
  SessionStatusResponse,
  SkillResponse,
  SubmitApplicationRequest,
  UnreadCountResponse,
  UpdateProfileRequest,
  UpdateRallyRequest,
  UserIdentityResponse,
} from './types';

export function fetchSessionStatus(): Promise<SessionStatusResponse> {
  return apiRequest<SessionStatusResponse>('/api/v1/auth/session', {
    auth: 'none',
  });
}

export function registerAccount(payload: RegisterRequest): Promise<AuthResponse> {
  return apiRequest<AuthResponse>('/api/v1/auth/register', {
    method: 'POST',
    body: payload,
    auth: 'none',
  });
}

export function loginAccount(payload: LoginRequest): Promise<AuthResponse> {
  return apiRequest<AuthResponse>('/api/v1/auth/login', {
    method: 'POST',
    body: payload,
    auth: 'none',
  });
}

export function logoutAccount(): Promise<void> {
  return performLogoutRequest();
}

export function fetchCurrentUser(): Promise<UserIdentityResponse> {
  return apiRequest<UserIdentityResponse>('/api/v1/auth/me', {
    auth: 'required',
  });
}

export function fetchMyProfile(signal?: AbortSignal): Promise<ProfileResponse> {
  return apiRequest<ProfileResponse>('/api/v1/users/me/profile', {
    auth: 'required',
    signal,
  });
}

export function updateMyProfile(payload: UpdateProfileRequest): Promise<ProfileResponse> {
  return apiRequest<ProfileResponse>('/api/v1/users/me/profile', {
    method: 'PUT',
    body: payload,
    auth: 'required',
  });
}

export function fetchSkills(search?: string, signal?: AbortSignal): Promise<SkillResponse[]> {
  return apiRequest<SkillResponse[]>('/api/v1/skills', {
    query: { search },
    auth: 'none',
    signal,
  });
}

export function discoverRallies(
  params: RallySearchParams,
  signal?: AbortSignal
): Promise<PagedResponse<RallySummaryResponse>> {
  return apiRequest<PagedResponse<RallySummaryResponse>>('/api/v1/rallies', {
    query: {
      search: params.search?.trim() || undefined,
      category: params.category || undefined,
      status: params.status || undefined,
      recruitmentStatus: params.recruitmentStatus || undefined,
      skillIds: params.skillIds && params.skillIds.length > 0 ? params.skillIds : undefined,
      page: params.page ?? 0,
      size: params.size ?? 12,
      sort: params.sort ?? 'newest',
    },
    auth: 'optional',
    signal,
  });
}

export function fetchRallyDetail(rallyId: string, signal?: AbortSignal): Promise<RallyResponse> {
  return apiRequest<RallyResponse>(`/api/v1/rallies/${encodeURIComponent(rallyId)}`, {
    auth: 'optional',
    signal,
  });
}

export function fetchMyRallies(signal?: AbortSignal): Promise<RallySummaryResponse[]> {
  return apiRequest<RallySummaryResponse[]>('/api/v1/users/me/rallies', {
    auth: 'required',
    signal,
  });
}

export function createRally(payload: CreateRallyRequest): Promise<RallyResponse> {
  return apiRequest<RallyResponse>('/api/v1/rallies', {
    method: 'POST',
    body: payload,
    auth: 'required',
  });
}

export function updateRally(rallyId: string, payload: UpdateRallyRequest): Promise<RallyResponse> {
  return apiRequest<RallyResponse>(`/api/v1/rallies/${encodeURIComponent(rallyId)}`, {
    method: 'PUT',
    body: payload,
    auth: 'required',
  });
}

export function submitRallyApplication(
  rallyId: string,
  payload: SubmitApplicationRequest
): Promise<ApplicationResponse> {
  return apiRequest<ApplicationResponse>(`/api/v1/rallies/${encodeURIComponent(rallyId)}/applications`, {
    method: 'POST',
    body: payload,
    auth: 'required',
  });
}

export function fetchMyApplications(signal?: AbortSignal): Promise<ApplicationResponse[]> {
  return apiRequest<ApplicationResponse[]>('/api/v1/users/me/applications', {
    auth: 'required',
    signal,
  });
}

export function withdrawRallyApplication(rallyId: string, applicationId: string): Promise<void> {
  return apiRequest<void>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/applications/${encodeURIComponent(applicationId)}`,
    {
      method: 'DELETE',
      auth: 'required',
    }
  );
}

export function fetchRallyApplications(
  rallyId: string,
  status?: ApplicationStatus,
  signal?: AbortSignal
): Promise<ApplicationResponse[]> {
  return apiRequest<ApplicationResponse[]>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/applications`,
    {
      query: { status },
      auth: 'required',
      signal,
    }
  );
}

export function acceptRallyApplication(
  rallyId: string,
  applicationId: string
): Promise<ApplicationResponse> {
  return apiRequest<ApplicationResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/applications/${encodeURIComponent(applicationId)}/accept`,
    {
      method: 'PATCH',
      auth: 'required',
    }
  );
}

export function rejectRallyApplication(
  rallyId: string,
  applicationId: string
): Promise<ApplicationResponse> {
  return apiRequest<ApplicationResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/applications/${encodeURIComponent(applicationId)}/reject`,
    {
      method: 'PATCH',
      auth: 'required',
    }
  );
}

export function fetchMyInvitations(
  status?: InvitationStatus,
  signal?: AbortSignal
): Promise<InvitationResponse[]> {
  return apiRequest<InvitationResponse[]>('/api/v1/users/me/invitations', {
    query: { status },
    auth: 'required',
    signal,
  });
}

export function acceptInvitation(invitationId: string): Promise<InvitationResponse> {
  return apiRequest<InvitationResponse>(
    `/api/v1/invitations/${encodeURIComponent(invitationId)}/accept`,
    {
      method: 'PATCH',
      auth: 'required',
    }
  );
}

export function declineInvitation(invitationId: string): Promise<InvitationResponse> {
  return apiRequest<InvitationResponse>(
    `/api/v1/invitations/${encodeURIComponent(invitationId)}/decline`,
    {
      method: 'PATCH',
      auth: 'required',
    }
  );
}

export function fetchNotifications(
  params: NotificationListParams = {},
  signal?: AbortSignal
): Promise<PagedResponse<NotificationResponse>> {
  return apiRequest<PagedResponse<NotificationResponse>>('/api/v1/notifications', {
    query: {
      unread: params.unread ?? false,
      page: params.page ?? 0,
      size: params.size ?? 20,
    },
    auth: 'required',
    signal,
  });
}

export function fetchUnreadNotificationCount(signal?: AbortSignal): Promise<UnreadCountResponse> {
  return apiRequest<UnreadCountResponse>('/api/v1/notifications/unread-count', {
    auth: 'required',
    signal,
  });
}

export function markNotificationRead(notificationId: string): Promise<NotificationResponse> {
  return apiRequest<NotificationResponse>(
    `/api/v1/notifications/${encodeURIComponent(notificationId)}/read`,
    {
      method: 'PATCH',
      auth: 'required',
    }
  );
}

export function markAllNotificationsRead(): Promise<MarkAllReadResponse> {
  return apiRequest<MarkAllReadResponse>('/api/v1/notifications/read-all', {
    method: 'POST',
    auth: 'required',
  });
}

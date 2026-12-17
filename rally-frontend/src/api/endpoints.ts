import { apiRequest } from './client';
import type {
  ApplicationResponse,
  AuthResponse,
  CreateRallyRequest,
  LoginRequest,
  PagedResponse,
  RallyResponse,
  RallySearchParams,
  RallySummaryResponse,
  RegisterRequest,
  SkillResponse,
  SubmitApplicationRequest,
  UpdateRallyRequest,
  UserIdentityResponse,
} from './types';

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

export function logoutAccount(refreshToken: string): Promise<void> {
  return apiRequest<void>('/api/v1/auth/logout', {
    method: 'POST',
    body: { refreshToken },
    auth: 'required',
  });
}

export function fetchCurrentUser(): Promise<UserIdentityResponse> {
  return apiRequest<UserIdentityResponse>('/api/v1/auth/me', {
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

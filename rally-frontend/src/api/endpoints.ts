import { apiDownloadBlob, apiRequest, performLogoutRequest } from './client';
import type {
  ActivityEventResponse,
  ApplicationResponse,
  ApplicationStatus,
  AuthResponse,
  BuilderSummaryResponse,
  ChangePasswordRequest,
  ChatHistoryResponse,
  ChatMessageResponse,
  CreateMeetingRequest,
  CreateRallyRequest,
  CreateResourceRequest,
  CreateScheduledMeetingRequest,
  CreateTaskRequest,
  DiscordStatusResponse,
  DiscordWebhookResponse,
  EmailRequest,
  GitHubRepoOverviewResponse,
  InvitationResponse,
  InvitationStatus,
  InviteLinkPreviewResponse,
  InviteLinkResponse,
  JoinMeetingResponse,
  LoginRequest,
  MarkAllReadResponse,
  MeetingResponse,
  MemberResponse,
  MessageResponse,
  NotificationListParams,
  NotificationResponse,
  PagedResponse,
  ProfileResponse,
  RallyMeetingsResponse,
  RallyResponse,
  RallySearchParams,
  RallyStatus,
  RallySummaryResponse,
  RecruitmentStatus,
  RegisterRequest,
  ResetPasswordRequest,
  ResourceResponse,
  ScheduledMeetingResponse,
  SendInvitationRequest,
  SessionStatusResponse,
  SkillResponse,
  SubmitApplicationRequest,
  TaskResponse,
  TaskStatus,
  TransferOwnershipRequest,
  UnreadChatResponse,
  UnreadCountResponse,
  UpdateProfileRequest,
  UpdateRallyGithubRequest,
  UpdateRallyRequest,
  UpdateTaskRequest,
  UploadSignatureRequest,
  UploadSignatureResponse,
  UpsertDiscordWebhookRequest,
  UserIdentityResponse,
  VerifyEmailRequest,
  WorkspaceOverviewResponse,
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

export function verifyEmailAccount(payload: VerifyEmailRequest): Promise<AuthResponse> {
  return apiRequest<AuthResponse>('/api/v1/auth/verify-email', {
    method: 'POST',
    body: payload,
    auth: 'none',
  });
}

export function resendVerificationEmail(payload: EmailRequest): Promise<MessageResponse> {
  return apiRequest<MessageResponse>('/api/v1/auth/resend-verification', {
    method: 'POST',
    body: payload,
    auth: 'none',
  });
}

export function forgotPassword(payload: EmailRequest): Promise<MessageResponse> {
  return apiRequest<MessageResponse>('/api/v1/auth/forgot-password', {
    method: 'POST',
    body: payload,
    auth: 'none',
  });
}

export function resetPassword(payload: ResetPasswordRequest): Promise<MessageResponse> {
  return apiRequest<MessageResponse>('/api/v1/auth/reset-password', {
    method: 'POST',
    body: payload,
    auth: 'none',
  });
}

export function changeAccountPassword(payload: ChangePasswordRequest): Promise<AuthResponse> {
  return apiRequest<AuthResponse>('/api/v1/auth/change-password', {
    method: 'POST',
    body: payload,
    auth: 'required',
  });
}

export function requestMediaUploadSignature(
  payload: UploadSignatureRequest
): Promise<UploadSignatureResponse> {
  return apiRequest<UploadSignatureResponse>('/api/v1/media/upload-signature', {
    method: 'POST',
    body: payload,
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

export function fetchPublicProfile(userId: string, signal?: AbortSignal): Promise<ProfileResponse> {
  return apiRequest<ProfileResponse>(`/api/v1/users/${encodeURIComponent(userId)}/profile`, {
    auth: 'none',
    signal,
  });
}

export function fetchPublicProfileByUsername(
  username: string,
  signal?: AbortSignal
): Promise<ProfileResponse> {
  const cleaned = username.trim().replace(/^@+/, '');
  return apiRequest<ProfileResponse>(
    `/api/v1/users/by-username/${encodeURIComponent(cleaned)}/profile`,
    {
      auth: 'none',
      signal,
    }
  );
}

export function searchBuilders(
  query: string,
  limit = 10,
  signal?: AbortSignal
): Promise<BuilderSummaryResponse[]> {
  return apiRequest<BuilderSummaryResponse[]>('/api/v1/users/search', {
    query: { query, limit },
    auth: 'required',
    signal,
  });
}

export function fetchSkills(search?: string, signal?: AbortSignal): Promise<SkillResponse[]> {
  return apiRequest<SkillResponse[]>('/api/v1/skills', {
    query: { search },
    auth: 'none',
    signal,
  });
}

export function createSkill(name: string): Promise<SkillResponse> {
  return apiRequest<SkillResponse>('/api/v1/skills', {
    method: 'POST',
    body: { name },
    auth: 'required',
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

export function fetchRallyInvitations(
  rallyId: string,
  status?: InvitationStatus,
  signal?: AbortSignal
): Promise<InvitationResponse[]> {
  return apiRequest<InvitationResponse[]>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/invitations`,
    {
      query: { status },
      auth: 'required',
      signal,
    }
  );
}

export function sendRallyInvitation(
  rallyId: string,
  payload: SendInvitationRequest
): Promise<InvitationResponse> {
  return apiRequest<InvitationResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/invitations`,
    {
      method: 'POST',
      body: payload,
      auth: 'required',
    }
  );
}

export function cancelRallyInvitation(rallyId: string, invitationId: string): Promise<void> {
  return apiRequest<void>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/invitations/${encodeURIComponent(invitationId)}`,
    {
      method: 'DELETE',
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

export function updateRallyStatus(rallyId: string, status: RallyStatus): Promise<RallyResponse> {
  return apiRequest<RallyResponse>(`/api/v1/rallies/${encodeURIComponent(rallyId)}/status`, {
    method: 'PATCH',
    body: { status },
    auth: 'required',
  });
}

export function updateRecruitmentStatus(
  rallyId: string,
  recruitmentStatus: RecruitmentStatus
): Promise<RallyResponse> {
  return apiRequest<RallyResponse>(`/api/v1/rallies/${encodeURIComponent(rallyId)}/recruitment`, {
    method: 'PATCH',
    body: { recruitmentStatus },
    auth: 'required',
  });
}

export function fetchRallyMembers(rallyId: string, signal?: AbortSignal): Promise<MemberResponse[]> {
  return apiRequest<MemberResponse[]>(`/api/v1/rallies/${encodeURIComponent(rallyId)}/members`, {
    auth: 'required',
    signal,
  });
}

export function removeRallyMember(rallyId: string, userId: string): Promise<void> {
  return apiRequest<void>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/members/${encodeURIComponent(userId)}`,
    {
      method: 'DELETE',
      auth: 'required',
    }
  );
}

export function leaveRally(rallyId: string): Promise<void> {
  return apiRequest<void>(`/api/v1/rallies/${encodeURIComponent(rallyId)}/leave`, {
    method: 'POST',
    auth: 'required',
  });
}

export function fetchWorkspaceOverview(
  rallyId: string,
  signal?: AbortSignal
): Promise<WorkspaceOverviewResponse> {
  return apiRequest<WorkspaceOverviewResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/workspace`,
    {
      auth: 'required',
      signal,
    }
  );
}

export function fetchWorkspaceActivity(
  rallyId: string,
  params: { page?: number; size?: number } = {},
  signal?: AbortSignal
): Promise<PagedResponse<ActivityEventResponse>> {
  return apiRequest<PagedResponse<ActivityEventResponse>>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/activity`,
    {
      query: { page: params.page ?? 0, size: params.size ?? 20 },
      auth: 'required',
      signal,
    }
  );
}

export function fetchWorkspaceResources(
  rallyId: string,
  signal?: AbortSignal
): Promise<ResourceResponse[]> {
  return apiRequest<ResourceResponse[]>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/resources`,
    {
      auth: 'required',
      signal,
    }
  );
}

export function addWorkspaceResource(
  rallyId: string,
  payload: CreateResourceRequest
): Promise<ResourceResponse> {
  return apiRequest<ResourceResponse>(`/api/v1/rallies/${encodeURIComponent(rallyId)}/resources`, {
    method: 'POST',
    body: payload,
    auth: 'required',
  });
}

export function deleteWorkspaceResource(rallyId: string, resourceId: string): Promise<void> {
  return apiRequest<void>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/resources/${encodeURIComponent(resourceId)}`,
    {
      method: 'DELETE',
      auth: 'required',
    }
  );
}

export async function downloadWorkspaceResource(
  rallyId: string,
  resourceId: string,
  fallbackFilename?: string | null
): Promise<string> {
  const { blob, filename } = await apiDownloadBlob(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/resources/${encodeURIComponent(resourceId)}/download`,
    fallbackFilename
  );
  const objectUrl = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = objectUrl;
  anchor.download = filename;
  anchor.rel = 'noopener';
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  window.setTimeout(() => URL.revokeObjectURL(objectUrl), 1000);
  return filename;
}

export function fetchWorkspaceTasks(
  rallyId: string,
  params: { status?: TaskStatus; assigneeId?: string } = {},
  signal?: AbortSignal
): Promise<TaskResponse[]> {
  return apiRequest<TaskResponse[]>(`/api/v1/rallies/${encodeURIComponent(rallyId)}/tasks`, {
    query: {
      status: params.status || undefined,
      assigneeId: params.assigneeId || undefined,
    },
    auth: 'required',
    signal,
  });
}

export function createWorkspaceTask(
  rallyId: string,
  payload: CreateTaskRequest
): Promise<TaskResponse> {
  return apiRequest<TaskResponse>(`/api/v1/rallies/${encodeURIComponent(rallyId)}/tasks`, {
    method: 'POST',
    body: payload,
    auth: 'required',
  });
}

export function updateWorkspaceTask(
  rallyId: string,
  taskId: string,
  payload: UpdateTaskRequest
): Promise<TaskResponse> {
  return apiRequest<TaskResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/tasks/${encodeURIComponent(taskId)}`,
    {
      method: 'PUT',
      body: payload,
      auth: 'required',
    }
  );
}

export function updateWorkspaceTaskStatus(
  rallyId: string,
  taskId: string,
  status: TaskStatus
): Promise<TaskResponse> {
  return apiRequest<TaskResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/tasks/${encodeURIComponent(taskId)}/status`,
    {
      method: 'PATCH',
      body: { status },
      auth: 'required',
    }
  );
}

export function deleteWorkspaceTask(rallyId: string, taskId: string): Promise<void> {
  return apiRequest<void>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/tasks/${encodeURIComponent(taskId)}`,
    {
      method: 'DELETE',
      auth: 'required',
    }
  );
}

export function fetchChatHistory(
  rallyId: string,
  params: { before?: string; since?: string; limit?: number } = {},
  signal?: AbortSignal
): Promise<ChatHistoryResponse> {
  return apiRequest<ChatHistoryResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/messages`,
    {
      query: {
        before: params.before,
        since: params.since,
        limit: params.limit ?? 50,
      },
      auth: 'required',
      signal,
    }
  );
}

export function sendChatMessageRest(
  rallyId: string,
  content: string
): Promise<ChatMessageResponse> {
  return apiRequest<ChatMessageResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/messages`,
    {
      method: 'POST',
      body: { content },
      auth: 'required',
    }
  );
}

export function fetchChatUnreadCount(
  rallyId: string,
  signal?: AbortSignal
): Promise<UnreadChatResponse> {
  return apiRequest<UnreadChatResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/messages/unread-count`,
    {
      auth: 'required',
      signal,
    }
  );
}

export function markChatAsRead(rallyId: string): Promise<UnreadChatResponse> {
  return apiRequest<UnreadChatResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/messages/read`,
    {
      method: 'POST',
      auth: 'required',
    }
  );
}

export function deleteChatMessage(rallyId: string, messageId: string): Promise<void> {
  return apiRequest<void>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/messages/${encodeURIComponent(messageId)}`,
    {
      method: 'DELETE',
      auth: 'required',
    }
  );
}

export function fetchRallyMeetings(
  rallyId: string,
  signal?: AbortSignal
): Promise<RallyMeetingsResponse> {
  return apiRequest<RallyMeetingsResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/meetings`,
    {
      auth: 'required',
      signal,
    }
  );
}

export function startRallyMeeting(
  rallyId: string,
  payload: CreateMeetingRequest = {}
): Promise<JoinMeetingResponse> {
  return apiRequest<JoinMeetingResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/meetings`,
    {
      method: 'POST',
      body: payload,
      auth: 'required',
    }
  );
}

export function joinRallyMeeting(meetingId: string): Promise<JoinMeetingResponse> {
  return apiRequest<JoinMeetingResponse>(
    `/api/v1/meetings/${encodeURIComponent(meetingId)}/join`,
    {
      method: 'POST',
      auth: 'required',
    }
  );
}

export function endRallyMeeting(meetingId: string): Promise<MeetingResponse> {
  return apiRequest<MeetingResponse>(
    `/api/v1/meetings/${encodeURIComponent(meetingId)}/end`,
    {
      method: 'POST',
      auth: 'required',
    }
  );
}

export function syncMeetingPresence(meetingId: string): Promise<MeetingResponse> {
  return apiRequest<MeetingResponse>(
    `/api/v1/meetings/${encodeURIComponent(meetingId)}/presence-sync`,
    {
      method: 'POST',
      auth: 'required',
    }
  );
}

export function removeMeetingParticipant(meetingId: string, userId: string): Promise<void> {
  return apiRequest<void>(
    `/api/v1/meetings/${encodeURIComponent(meetingId)}/participants/${encodeURIComponent(userId)}/remove`,
    {
      method: 'POST',
      auth: 'required',
    }
  );
}

export function transferRallyOwnership(
  rallyId: string,
  payload: TransferOwnershipRequest
): Promise<RallyResponse> {
  return apiRequest<RallyResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/transfer-ownership`,
    {
      method: 'POST',
      body: payload,
      auth: 'required',
    }
  );
}

export function fetchRallyGithub(
  rallyId: string,
  refresh = false,
  signal?: AbortSignal
): Promise<GitHubRepoOverviewResponse> {
  return apiRequest<GitHubRepoOverviewResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/github`,
    {
      query: { refresh: refresh ? 'true' : undefined },
      auth: 'required',
      signal,
    }
  );
}

export function updateRallyGithub(
  rallyId: string,
  payload: UpdateRallyGithubRequest
): Promise<RallyResponse> {
  return apiRequest<RallyResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/github`,
    {
      method: 'PATCH',
      body: payload,
      auth: 'required',
    }
  );
}

export function fetchRallyInviteLink(
  rallyId: string,
  signal?: AbortSignal
): Promise<InviteLinkResponse> {
  return apiRequest<InviteLinkResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/invite-link`,
    {
      auth: 'required',
      signal,
    }
  );
}

export function createRallyInviteLink(rallyId: string): Promise<InviteLinkResponse> {
  return apiRequest<InviteLinkResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/invite-link`,
    {
      method: 'POST',
      auth: 'required',
    }
  );
}

export function revokeRallyInviteLink(rallyId: string): Promise<void> {
  return apiRequest<void>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/invite-link`,
    {
      method: 'DELETE',
      auth: 'required',
    }
  );
}

export function fetchInviteLinkPreview(
  token: string,
  signal?: AbortSignal
): Promise<InviteLinkPreviewResponse> {
  return apiRequest<InviteLinkPreviewResponse>(
    `/api/v1/invite-links/${encodeURIComponent(token)}`,
    {
      auth: 'optional',
      signal,
    }
  );
}

export function applyViaInviteLink(
  token: string,
  payload: SubmitApplicationRequest
): Promise<ApplicationResponse> {
  return apiRequest<ApplicationResponse>(
    `/api/v1/invite-links/${encodeURIComponent(token)}/apply`,
    {
      method: 'POST',
      body: payload,
      auth: 'required',
    }
  );
}

export function fetchDiscordWebhook(
  rallyId: string,
  signal?: AbortSignal
): Promise<DiscordWebhookResponse> {
  return apiRequest<DiscordWebhookResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/integrations/discord`,
    {
      auth: 'required',
      signal,
    }
  );
}

export function fetchDiscordStatus(
  rallyId: string,
  signal?: AbortSignal
): Promise<DiscordStatusResponse> {
  return apiRequest<DiscordStatusResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/integrations/discord/status`,
    {
      auth: 'required',
      signal,
    }
  );
}

export function saveDiscordWebhook(
  rallyId: string,
  payload: UpsertDiscordWebhookRequest
): Promise<DiscordWebhookResponse> {
  return apiRequest<DiscordWebhookResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/integrations/discord`,
    {
      method: 'PUT',
      body: payload,
      auth: 'required',
    }
  );
}

export function testDiscordWebhook(rallyId: string): Promise<MessageResponse> {
  return apiRequest<MessageResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/integrations/discord/test`,
    {
      method: 'POST',
      auth: 'required',
    }
  );
}

export function deleteDiscordWebhook(rallyId: string): Promise<void> {
  return apiRequest<void>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/integrations/discord`,
    {
      method: 'DELETE',
      auth: 'required',
    }
  );
}

export function fetchScheduledMeetings(
  rallyId: string,
  signal?: AbortSignal
): Promise<ScheduledMeetingResponse[]> {
  return apiRequest<ScheduledMeetingResponse[]>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/scheduled-meetings`,
    {
      auth: 'required',
      signal,
    }
  );
}

export function createScheduledMeeting(
  rallyId: string,
  payload: CreateScheduledMeetingRequest
): Promise<ScheduledMeetingResponse> {
  return apiRequest<ScheduledMeetingResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/scheduled-meetings`,
    {
      method: 'POST',
      body: payload,
      auth: 'required',
    }
  );
}

export function startScheduledMeetingNow(
  rallyId: string,
  scheduledId: string
): Promise<JoinMeetingResponse> {
  return apiRequest<JoinMeetingResponse>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/scheduled-meetings/${encodeURIComponent(scheduledId)}/start`,
    {
      method: 'POST',
      auth: 'required',
    }
  );
}

export function cancelScheduledMeeting(
  rallyId: string,
  scheduledId: string
): Promise<void> {
  return apiRequest<void>(
    `/api/v1/rallies/${encodeURIComponent(rallyId)}/scheduled-meetings/${encodeURIComponent(scheduledId)}`,
    {
      method: 'DELETE',
      auth: 'required',
    }
  );
}

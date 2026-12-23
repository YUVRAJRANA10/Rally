export type RallyCategory = 'HACKATHON' | 'ACADEMIC' | 'STARTUP' | 'OPEN_SOURCE';

export type RallyStatus = 'ACTIVE' | 'COMPLETED' | 'CANCELLED' | 'ARCHIVED';

export type RecruitmentStatus = 'OPEN' | 'CLOSED';

export type RallyMemberRole = 'OWNER' | 'MEMBER';

export type ApplicationStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'WITHDRAWN';

export type InvitationStatus = 'PENDING' | 'ACCEPTED' | 'DECLINED' | 'EXPIRED' | 'CANCELLED';

export type NotificationType =
  | 'APPLICATION_RECEIVED'
  | 'APPLICATION_ACCEPTED'
  | 'APPLICATION_REJECTED'
  | 'INVITATION_RECEIVED'
  | 'INVITATION_ACCEPTED'
  | 'INVITATION_DECLINED'
  | 'MEMBER_JOINED'
  | 'MEMBER_LEFT'
  | 'MEMBER_REMOVED'
  | 'TASK_ASSIGNED'
  | 'MEETING_STARTED'
  | 'MEETING_SCHEDULED'
  | 'OWNERSHIP_TRANSFERRED';

export type Availability = 'FULL_TIME' | 'PART_TIME' | 'WEEKENDS' | 'FLEXIBLE';

export type TaskStatus = 'TODO' | 'IN_PROGRESS' | 'DONE';

export type TaskPriority = 'LOW' | 'MEDIUM' | 'HIGH';

export interface ProfileResponse {
  userId: string;
  displayName: string;
  username: string;
  bio: string | null;
  avatarUrl: string | null;
  githubUrl: string | null;
  portfolioUrl: string | null;
  linkedinUrl?: string | null;
  availability: Availability | null;
  availableDays?: string[];
  skills: SkillResponse[];
  updatedAt: string;
}

export interface UpdateProfileRequest {
  displayName: string;
  bio: string | null;
  avatarUrl: string | null;
  githubUrl: string | null;
  portfolioUrl: string | null;
  linkedinUrl?: string | null;
  availability: Availability | null;
  availableDays?: string[];
  skillIds: number[];
  username?: string | null;
}

export interface BuilderSummaryResponse {
  userId: string;
  displayName: string;
  username: string;
  avatarUrl: string | null;
  availability: Availability | null;
  skills: SkillResponse[];
}

export interface SendInvitationRequest {
  inviteeId: string;
  openRoleId: string | null;
  message: string | null;
  expiresAt: string | null;
}

export interface UserIdentityResponse {
  id: string;
  email: string;
  displayName: string;
  username: string;
  avatarUrl?: string | null;
  emailVerified?: boolean;
  hasPassword?: boolean;
  createdAt: string;
}

export interface AuthResponse {
  expiresIn: number;
  user: UserIdentityResponse;
  verificationRequired?: boolean;
}

export interface CsrfTokenResponse {
  headerName: string;
  parameterName: string;
  token: string;
}

export interface SessionStatusResponse {
  authenticated: boolean;
  canRefresh: boolean;
  user: UserIdentityResponse | null;
  csrfToken: string;
  oauthProviders?: string[];
  emailDeliveryConfigured?: boolean;
  emailVerificationRequired?: boolean;
  mediaUploadConfigured?: boolean;
}

export interface RegisterRequest {
  email: string;
  password: string;
  displayName: string;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface VerifyEmailRequest {
  email: string;
  code: string;
}

export interface EmailRequest {
  email: string;
}

export interface ResetPasswordRequest {
  email: string;
  code: string;
  newPassword: string;
}

export interface ChangePasswordRequest {
  currentPassword: string | null;
  newPassword: string;
}

export interface MessageResponse {
  message: string;
}

export type MediaPurpose =
  | 'AVATAR'
  | 'RALLY_LOGO'
  | 'RALLY_MEDIA'
  | 'WORKSPACE_RESOURCE'
  | 'WORKSPACE_FILE';

export interface UploadSignatureRequest {
  purpose: MediaPurpose;
  rallyId?: string | null;
}

export interface UploadSignatureResponse {
  uploadUrl: string;
  cloudName: string;
  apiKey: string;
  timestamp: number;
  signature: string;
  folder: string;
  allowedFormats: string;
  maxFileSizeBytes: number;
  useFilename?: boolean;
  deliveryType?: string | null;
}

export interface FieldViolation {
  field: string;
  message: string;
}

export interface ErrorResponse {
  status: number;
  error: string;
  message: string;
  path: string;
  timestamp: string;
  violations?: FieldViolation[] | null;
}

export interface SkillResponse {
  id: number;
  name: string;
}

export interface OwnerSummary {
  id: string;
  displayName: string;
  username: string | null;
  avatarUrl?: string | null;
}

export interface OpenRoleResponse {
  id: string;
  title: string;
  description: string | null;
  slotsTotal: number;
  slotsFilled: number;
  slotsAvailable: number;
  isFilled: boolean;
  requiredSkills: SkillResponse[];
}

export interface MemberResponse {
  userId: string;
  displayName: string;
  username: string | null;
  avatarUrl?: string | null;
  role: RallyMemberRole;
  joinedAt: string;
}

export interface RallyMediaResponse {
  id: string;
  imageUrl: string;
  caption: string | null;
  displayOrder: number;
}

export interface RallyMediaRequest {
  imageUrl: string;
  caption?: string | null;
}

export interface RallySummaryResponse {
  id: string;
  title: string;
  owner: OwnerSummary;
  category: RallyCategory;
  status: RallyStatus;
  recruitmentStatus: RecruitmentStatus;
  maxMembers: number;
  currentMemberCount: number;
  recruitmentDeadline: string | null;
  projectDeadline: string | null;
  openRoles: OpenRoleResponse[];
  createdAt: string;
  logoUrl?: string | null;
  githubRepoUrl?: string | null;
}

export interface RallyResponse {
  id: string;
  title: string;
  description: string;
  owner: OwnerSummary;
  category: RallyCategory;
  status: RallyStatus;
  recruitmentStatus: RecruitmentStatus;
  maxMembers: number;
  currentMemberCount: number;
  recruitmentDeadline: string | null;
  projectDeadline: string | null;
  isPublic: boolean;
  isMember: boolean;
  currentUserRole: RallyMemberRole | null;
  openRoles: OpenRoleResponse[];
  members: MemberResponse[] | null;
  createdAt: string;
  updatedAt: string;
  logoUrl?: string | null;
  githubRepoUrl?: string | null;
  mediaItems?: RallyMediaResponse[];
}

export interface PagedResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export interface ApplicationResponse {
  id: string;
  rallyId: string;
  rallyTitle: string;
  applicantId: string;
  applicantDisplayName: string;
  applicantUsername: string | null;
  applicantAvatarUrl?: string | null;
  openRoleId: string | null;
  openRoleTitle: string | null;
  message: string | null;
  status: ApplicationStatus;
  reviewedBy: string | null;
  reviewedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface SubmitApplicationRequest {
  openRoleId?: string | null;
  message?: string | null;
}

export interface InvitationResponse {
  id: string;
  rallyId: string;
  rallyTitle: string;
  inviteeId: string;
  inviteeDisplayName: string;
  inviteeUsername: string | null;
  inviteeAvatarUrl?: string | null;
  invitedBy: string;
  invitedByDisplayName: string;
  invitedByUsername: string | null;
  invitedByAvatarUrl?: string | null;
  openRoleId: string | null;
  openRoleTitle: string | null;
  message: string | null;
  status: InvitationStatus;
  expiresAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface NotificationResponse {
  id: string;
  rallyId: string | null;
  type: NotificationType;
  title: string;
  body: string;
  isRead: boolean;
  createdAt: string;
  readAt: string | null;
  metadata: Record<string, unknown> | null;
}

export interface UnreadCountResponse {
  unreadCount: number;
}

export interface MarkAllReadResponse {
  markedRead: number;
}

export interface NotificationListParams {
  unread?: boolean;
  page?: number;
  size?: number;
}

export interface TaskStatusCounts {
  todo: number;
  inProgress: number;
  done: number;
}

export interface TaskResponse {
  id: string;
  rallyId: string;
  title: string;
  description: string | null;
  status: TaskStatus;
  priority: TaskPriority;
  assigneeId: string | null;
  assigneeDisplayName: string | null;
  assigneeUsername: string | null;
  assigneeAvatarUrl?: string | null;
  createdBy: string;
  createdByDisplayName: string;
  createdByUsername: string | null;
  createdByAvatarUrl?: string | null;
  dueDate: string | null;
  githubRepo?: string | null;
  githubIssueNumber?: number | null;
  githubPrNumber?: number | null;
  githubUrl?: string | null;
  githubState?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface CreateTaskRequest {
  title: string;
  description: string | null;
  priority: TaskPriority;
  assigneeId: string | null;
  dueDate: string | null;
  githubRepo?: string | null;
  githubIssueNumber?: number | null;
  githubPrNumber?: number | null;
  githubUrl?: string | null;
  githubState?: string | null;
}

export type UpdateTaskRequest = CreateTaskRequest;

export interface ResourceResponse {
  id: string;
  rallyId: string;
  addedBy: string;
  addedByDisplayName: string;
  addedByUsername: string | null;
  addedByAvatarUrl?: string | null;
  title: string;
  url: string | null;
  description: string | null;
  createdAt: string;
  isFile?: boolean;
  fileName?: string | null;
  fileSizeBytes?: number | null;
  downloadPath?: string | null;
}

export interface CreateResourceRequest {
  title: string;
  url?: string | null;
  description: string | null;
  filePublicId?: string | null;
  fileResourceType?: string | null;
  fileFormat?: string | null;
  originalFilename?: string | null;
  fileSizeBytes?: number | null;
}

export interface ActivityEventResponse {
  id: string;
  rallyId: string;
  actorId: string | null;
  actorDisplayName: string | null;
  eventType: string;
  summary: string;
  metadata: Record<string, unknown> | null;
  createdAt: string;
}

export interface WorkspaceOverviewResponse {
  rally: RallyResponse;
  members: MemberResponse[];
  taskCounts: TaskStatusCounts;
  resources: ResourceResponse[];
  recentActivity: ActivityEventResponse[];
}

export interface ChatMessageResponse {
  id: string;
  rallyId: string;
  senderId: string | null;
  senderDisplayName: string;
  senderUsername: string | null;
  senderAvatarUrl?: string | null;
  content: string;
  isDeleted: boolean;
  createdAt: string;
  editedAt: string | null;
}

export interface ChatHistoryResponse {
  messages: ChatMessageResponse[];
  hasMore: boolean;
  nextCursor: string | null;
}

export interface UnreadChatResponse {
  unreadCount: number;
  lastReadAt: string | null;
}

export interface TypingIndicatorEvent {
  rallyId: string;
  userId: string;
  displayName: string;
  typing: boolean;
}

export interface OpenRoleRequest {
  title: string;
  description: string | null;
  slotsTotal: number;
  requiredSkillIds: number[];
}

export interface StarterTaskRequest {
  title: string;
  description?: string | null;
  priority: TaskPriority;
}

export interface CreateRallyRequest {
  title: string;
  description: string;
  category: RallyCategory;
  maxMembers: number;
  recruitmentDeadline: string | null;
  projectDeadline: string | null;
  isPublic: boolean;
  openRoles: OpenRoleRequest[];
  logoUrl?: string | null;
  githubRepoUrl?: string | null;
  mediaItems?: RallyMediaRequest[] | null;
  starterTasks?: StarterTaskRequest[] | null;
}

export type UpdateRallyRequest = CreateRallyRequest;

export interface TransferOwnershipRequest {
  newOwnerUserId: string;
}

export interface UpdateRallyGithubRequest {
  githubRepoUrl: string | null;
}

export interface GitHubCommitItem {
  sha: string;
  shortSha: string;
  message: string;
  authorName: string;
  authorAvatarUrl: string | null;
  committedAt: string | null;
  htmlUrl: string;
}

export interface GitHubPullRequestItem {
  number: number;
  title: string;
  state: string;
  draft: boolean;
  authorLogin: string;
  authorAvatarUrl: string | null;
  createdAt: string | null;
  htmlUrl: string;
}

export interface GitHubIssueItem {
  number: number;
  title: string;
  state: string;
  labels: string[];
  authorLogin: string;
  createdAt: string | null;
  htmlUrl: string;
}

export interface GitHubRepoOverviewResponse {
  linked: boolean;
  repoSlug: string | null;
  repoUrl: string | null;
  tokenConfigured: boolean;
  accessible: boolean;
  errorMessage: string | null;
  fullName: string | null;
  description: string | null;
  htmlUrl: string | null;
  defaultBranch: string | null;
  stars: number;
  forks: number;
  openIssuesCount: number;
  isPrivate: boolean;
  primaryLanguage: string | null;
  languages: Record<string, number>;
  pushedAt: string | null;
  recentCommits: GitHubCommitItem[];
  openPullRequests: GitHubPullRequestItem[];
  openIssues: GitHubIssueItem[];
}

export interface RallySearchParams {
  search?: string;
  category?: RallyCategory | '';
  status?: RallyStatus | '';
  recruitmentStatus?: RecruitmentStatus | '';
  skillIds?: number[];
  page?: number;
  size?: number;
  sort?: 'newest' | 'deadline';
}

export interface MeetingResponse {
  id: string;
  rallyId: string;
  createdBy: string;
  createdByDisplayName: string;
  createdByUsername: string | null;
  createdByAvatarUrl?: string | null;
  endedBy: string | null;
  endedByDisplayName: string | null;
  endedByUsername: string | null;
  endedByAvatarUrl?: string | null;
  livekitRoom: string;
  title: string | null;
  startedAt: string;
  endedAt: string | null;
  isActive: boolean;
  canManage: boolean;
  emptySince?: string | null;
  autoCloseAt?: string | null;
}

export interface MeetingParticipantResponse {
  identity: string;
  name: string;
  state: string;
  audioMuted: boolean;
  videoEnabled: boolean;
  joinedAt: string | null;
}

export interface RallyMeetingsResponse {
  livekitConfigured: boolean;
  activeMeeting: MeetingResponse | null;
  liveParticipants: MeetingParticipantResponse[];
  history: MeetingResponse[];
}

export interface CreateMeetingRequest {
  title?: string | null;
}

export type ScheduledMeetingStatus = 'SCHEDULED' | 'STARTED' | 'CANCELLED';

export interface ScheduledMeetingResponse {
  id: string;
  rallyId: string;
  createdBy: string;
  createdByDisplayName: string;
  createdByUsername: string | null;
  createdByAvatarUrl?: string | null;
  title: string;
  notes: string | null;
  scheduledAt: string;
  durationMinutes: number;
  status: ScheduledMeetingStatus;
  startedMeetingId: string | null;
  canManage: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateScheduledMeetingRequest {
  title: string;
  notes?: string | null;
  scheduledAt: string;
  durationMinutes: number;
  notifyByEmail?: boolean;
}

export interface JoinMeetingResponse {
  meeting: MeetingResponse;
  livekitUrl: string;
  livekitToken: string;
  expiresAt: string;
  canManage: boolean;
}

export interface MeetingStatusEvent {
  eventType: 'STARTED' | 'UPDATED' | 'ENDED';
  rallyId: string;
  meeting: MeetingResponse;
}

export interface InviteLinkResponse {
  active: boolean;
  id: string | null;
  rallyId: string;
  token: string | null;
  createdAt: string | null;
}

export interface InviteLinkPreviewResponse {
  token: string;
  rallyId: string;
  title: string;
  description: string;
  category: RallyCategory;
  status: RallyStatus;
  recruitmentStatus: RecruitmentStatus;
  maxMembers: number;
  currentMemberCount: number;
  isPublic: boolean;
  logoUrl: string | null;
  owner: OwnerSummary;
  openRoles: OpenRoleResponse[];
  isMember: boolean;
  hasPendingApplication: boolean;
  canApply: boolean;
  cannotApplyReason: string | null;
}

export interface DiscordWebhookResponse {
  configured: boolean;
  maskedUrl: string | null;
  enabled: boolean;
  notifyApplications: boolean;
  notifyMembers: boolean;
  notifyTasks: boolean;
  notifyMeetings: boolean;
  updatedAt: string | null;
}

export interface DiscordStatusResponse {
  configured: boolean;
  enabled: boolean;
  notifyApplications: boolean;
  notifyMembers: boolean;
  notifyTasks: boolean;
  notifyMeetings: boolean;
}

export interface UpsertDiscordWebhookRequest {
  webhookUrl?: string | null;
  enabled?: boolean;
  notifyApplications?: boolean;
  notifyMembers?: boolean;
  notifyTasks?: boolean;
  notifyMeetings?: boolean;
}

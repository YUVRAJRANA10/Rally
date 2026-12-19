# Rally — Development Progress

**Last updated:** 2026-12-18
**Current phase:** Phase 8 + Pre-Deployment Polish (Slices A & B Complete, `V1`–`V19`)
**Overall status:** Feature-Complete for Production Launch; Ready for Phase 6 (CI/CD & Production Deployment)

---

## Current Task

Backend Phases 0–5, Phase 8 (Rally Meet), Auth Verification/Recovery, Cloudinary Direct Media Store, and Slice B (Rally Branding/Showcase, Lifecycle & Deadline Guards, Ownership Transfer, and Tier-1 GitHub Workspace) (`V1`–`V19`) are implemented and verified. Ready for Phase 6 (CI/CD & Production Deployment).

---

## Completed Phases

### Phase 0 — Foundation ✅
**Completed:** 2026-11-23 (verified end-to-end 2026-12-07)
**Verified:**
- Spring Boot `3.4.2` / Java `17` backend scaffold in `rally-backend/`
- Stateless `SecurityConfig`, `WebConfig` CORS, `GlobalExceptionHandler` (`ErrorResponse`), `JwtService` (`HS256`, Base64 secret, `prod` fail-fast on missing `JWT_SECRET`)
- `GET /actuator/health` → `200 {"status":"UP"}` against local PostgreSQL 18.4

### Phase 1 — Auth and Profiles ✅
**Completed:** 2026-12-07
**Verified:**
- Flyway migrations `V1` (`users`), `V2` (`user_profiles`), `V3` (`refresh_tokens`), `V4` (`skills` + `profile_skills` + 30 seeded skills) applied on local PostgreSQL 18.4 with Hibernate `ddl-auto: validate`
- `POST /api/v1/auth/register` (transactional `users` + `user_profiles`, BCrypt cost 12, `409` duplicate email), `/login`, `/refresh` (rotation + reuse detection), `/logout`, `GET /api/v1/auth/me`
- `GET/PUT /api/v1/users/me/profile`, public `GET /api/v1/users/{id}/profile`, public `GET /api/v1/skills`
- OpenAPI (`/v3/api-docs`, disabled in `prod`) and Bucket4j in-memory rate limiting on auth endpoints (`429`)
- Automated suite (`.\mvnw.cmd test`): **38/38 passed** (0 failures, 0 errors, 0 skipped)

### Phase 2 — Rally Management and Discovery ✅
**Completed:** 2026-12-07
**Verified:**
- Flyway migrations `V5` (`rallies`, `open_roles`, `role_skills` + GIN FTS index) and `V6` (`memberships` with partial unique index `WHERE left_at IS NULL`) applied on local PostgreSQL 18.4 with Hibernate `ddl-auto: validate`
- `membership` core (`Membership`, `MemberRole`, `MembershipRepository`, `MembershipService`, `RallyAuthorizationService`) creating owner membership atomically on rally creation
- `rally` CRUD, independent project vs. recruitment lifecycle transitions (`ACTIVE` → `COMPLETED`/`CANCELLED` → `ARCHIVED`, `OPEN`/`CLOSED`), public vs. member visibility (`GET /api/v1/rallies/{id}`), `GET /api/v1/users/me/rallies`, and paginated discovery (`GET /api/v1/rallies`) with category, keyword, and skill filters
- Automated suite (`.\mvnw.cmd test`): **44/44 passed** (0 failures, 0 errors, 0 skipped)

### Phase 3 — Slice 3A: Applications & Capacity Enforcement ✅ (`85a228a`)
**Completed:** 2026-12-08
**Verified:**
- Flyway migration `V7__create_applications.sql` (`applications` table + partial unique index `uq_one_pending_application_per_user WHERE status = 'PENDING'`) applied on local PostgreSQL 18.4 (`now at version v7`), validated by Hibernate `ddl-auto: validate`, and `GET /actuator/health` returned `{"status":"UP"}`
- `recruitment` module (`Application`, `ApplicationStatus`, `ApplicationRepository`, `ApplicationService`, `ApplicationController`) with endpoints: `POST/GET /api/v1/rallies/{rallyId}/applications`, `GET /api/v1/rallies/{rallyId}/applications/{applicationId}`, `PATCH .../accept`, `PATCH .../reject`, `DELETE ...` (withdraw), and `GET /api/v1/users/me/applications`
- History-preserving reapplication after `REJECTED` or `WITHDRAWN` (D3), one-active-membership guard (D4), global pessimistic lock order `Rally -> Application -> OpenRole` (`SELECT ... FOR UPDATE` across `accept`, `reject`, `withdraw`, `updateRally`, `updateStatus`, and `updateRecruitmentStatus`) preventing rally/role capacity races and stale overwrites, and V1 private-rally invite-only enforcement
- Automated suite (`.\mvnw.cmd test`): **55/55 passed** (0 failures, 0 errors, 0 skipped), including `ApplicationServiceTest`, `ApplicationIntegrationTest`, and multi-threaded `ApplicationConcurrencyTest` (H2)
- PostgreSQL 18.4 concurrency & partial-index suite (`pgtest` profile on isolated `rally_test` DB with Flyway `V1`–`V7` + Hibernate `validate`, `ApplicationPostgresConcurrencyIT`): **6/6 passed** (0 failures, 0 errors, 0 skipped), verifying concurrent rally/role capacity, closing/reopening races, status/visibility races, `maxMembers` shrink & `openRoles` replacement races, `uq_one_pending_application_per_user` (`V7`), `uq_one_active_membership_per_user` (`V6`), history preservation, and targeted cleanup preserving all 30 seeded skills

### Phase 3 — Slice 3B: Invitations & Member Departure ✅
**Completed:** 2026-12-09
**Verified:**
- Flyway migration `V8__create_invitations.sql` (`invitations` table + partial unique index `uq_one_pending_invitation_per_user WHERE status = 'PENDING'`) applied on local PostgreSQL 18.4 (`rally_test` and `rally` `dev` DB, `now at version v8`), validated by Hibernate `ddl-auto: validate`, and `GET /actuator/health` returned `{"status":"UP"}`
- `recruitment` invitations (`Invitation`, `InvitationStatus`, `InvitationRepository`, `InvitationService`, `InvitationController`): `POST/GET/DELETE /api/v1/rallies/{rallyId}/invitations`, `PATCH /api/v1/invitations/{invitationId}/accept|decline`, `GET /api/v1/users/me/invitations` — supporting private invite-only rallies, expiration guards, re-invitation after decline/expiry/cancel, and global lock order `Rally -> Invitation -> OpenRole`
- `membership` & `rally` member management: `GET /api/v1/rallies/{rallyId}/members`, `POST /api/v1/rallies/{rallyId}/leave`, `DELETE /api/v1/rallies/{rallyId}/members/{userId}` with `SELECT ... FOR UPDATE` on `Rally -> Membership -> OpenRole`, `left_at` + `departure_reason` (`LEFT` / `REMOVED`) history preservation (D4), open-role `slots_filled` release, and manual-only recruitment reopen (D5)
- Automated H2 suite (`.\mvnw.cmd test`): **59/59 passed** (0 failures, 0 errors, 0 skipped), including `InvitationServiceTest` and `InvitationAndMembershipIntegrationTest`
- PostgreSQL 18.4 concurrency & partial-index suites (`pgtest` on `rally_test`, `*PostgresConcurrencyIT`): **9/9 passed** (`6` in `ApplicationPostgresConcurrencyIT` + `3` in `InvitationAndMembershipPostgresConcurrencyIT`) verifying concurrent invite acceptances, cross application/invitation races, concurrent leave/remove, `V8` partial unique index, D4 rejoin history, D5 manual reopen, and targeted cleanup preserving all 30 seeded skills

### Phase 3 — Slice 3C: Persistent Notifications ✅ (`3d13ef0`)
**Completed:** 2026-12-16
**Verified:**
- Flyway migration `V9__create_notifications.sql` (`notifications` table with `JSONB` metadata + unread-first index `idx_notifications_recipient`) applied on local PostgreSQL 18.4 (`rally_test` and `rally` `dev` DB, `now at version v9`), validated by Hibernate `ddl-auto: validate`, and `GET /actuator/health` returned `{"status":"UP"}`
- Terminal `notification` module (`notification -> shared` only: `Notification`, `NotificationType`, `NotificationRepository`, `NotificationService`, `NotificationController`) with `GET /api/v1/notifications` (unread first + `?unread=true`), `GET /api/v1/notifications/unread-count`, `PATCH /api/v1/notifications/{id}/read`, and `POST /api/v1/notifications/read-all`
- Persisted notifications wired into `ApplicationService` (`APPLICATION_RECEIVED`, `APPLICATION_ACCEPTED`, `APPLICATION_REJECTED`), `InvitationService` (`INVITATION_RECEIVED`, `INVITATION_ACCEPTED`, `INVITATION_DECLINED`), and `RallyService` (`MEMBER_LEFT`, `MEMBER_REMOVED`)
- Automated H2 suite (`.\mvnw.cmd test`): **60/60 passed** (0 failures, 0 errors, 0 skipped), including `NotificationIntegrationTest`
- PostgreSQL 18.4 concurrency & partial-index suites (`pgtest` on `rally_test`, `*PostgresConcurrencyIT`): **9/9 passed** with targeted notification cleanup preserving all 30 seeded skills

### Phase 4 — Workspace, Tasks, and Resources ✅ (`0317c3c`)
**Completed:** 2026-12-16
**Verified:**
- Flyway migrations `V10__create_tasks.sql`, `V11__create_resources.sql`, and `V12__create_activity_events.sql` applied on local PostgreSQL 18.4 (`rally_test` and `rally` `dev` DB, `now at version v12`), validated by Hibernate `ddl-auto: validate`, and `GET /actuator/health` returned `{"status":"UP"}`
- `workspace` module (`Resource`, `ActivityEvent`, `ResourceService`, `ActivityService`, `WorkspaceController`): member-only `GET /api/v1/rallies/{id}/workspace` overview, `GET /api/v1/rallies/{id}/activity` feed, and `GET/POST/DELETE /api/v1/rallies/{id}/resources` (validating `http`/`https` URLs and creator/owner deletion)
- `task` module (`Task`, `TaskStatus`, `TaskPriority`, `TaskRepository`, `TaskService`, `TaskController`): member-only `GET/POST/PUT/PATCH status/DELETE /api/v1/rallies/{id}/tasks`, active-member assignee validation, `TASK_ASSIGNED` notifications, and automatic `MEMBER_JOINED`, `MEMBER_LEFT`, `MEMBER_REMOVED`, `TASK_CREATED`, `TASK_COMPLETED`, and `RESOURCE_ADDED` activity events
- Automated H2 suite (`.\mvnw.cmd test`): **61/61 passed** (0 failures, 0 errors, 0 skipped), including `WorkspaceAndTaskIntegrationTest`
- PostgreSQL 18.4 concurrency & partial-index suites (`pgtest` on `rally_test`, `*PostgresConcurrencyIT`): **9/9 passed** with targeted cleanup preserving all 30 seeded skills

### Phase 5 — Chat, Realtime, and WebSocket Notification Delivery ✅
**Completed:** 2026-12-16
**Verified:**
- Added `spring-boot-starter-websocket` and `V13__create_messages.sql` (`messages` table + `idx_messages_rally_time`), applied on local PostgreSQL 18.4 (`rally_test` and `rally` `dev` DB, `now at version v13`), validated by Hibernate `ddl-auto: validate`, and `GET /actuator/health` returned `{"status":"UP"}`
- `WebSocketConfig` + `StompAuthChannelInterceptor`: STOMP `/ws` (with SockJS), JWT authentication on `CONNECT`, live database active-membership verification on `SUBSCRIBE` (`/topic/rally.{rallyId}.*`) and `SEND` (`/app/rally.{rallyId}.*`), and per-user `/user/queue/notifications` authorization
- `RealtimePublisher` wired into `NotificationService` via post-commit `TransactionSynchronization` so WebSocket notification pushes fire only after database commit
- `chat` module (`Message`, `MessageRepository`, `MessageService`, `ChatRestController`, `ChatWebSocketController`): STOMP real-time messaging (`/app/rally.{rallyId}.chat` -> `/topic/rally.{rallyId}.chat`), ephemeral typing indicators (`/app/rally.{rallyId}.typing`), cursor (`?before=`) & reconnect (`?since=`) REST history (`GET /api/v1/rallies/{id}/messages`), soft-delete (`DELETE`), and `memberships.last_read_at` unread tracking (`GET .../unread-count`, `POST .../read`)
- Automated H2 suite (`.\mvnw.cmd test`): **62/62 passed** (0 failures, 0 errors, 0 skipped), including `ChatWebSocketIntegrationTest`
- PostgreSQL 18.4 concurrency & partial-index suites (`pgtest` on `rally_test`, `*PostgresConcurrencyIT`): **9/9 passed** with targeted cleanup preserving all 30 seeded skills

### Unique Builder Handles (`V14`) & Frontend Workspace Integration ✅
**Completed:** 2026-12-17
**Verified:**
- Flyway migration `V14__add_username_to_profiles.sql` adds `username VARCHAR(30) NOT NULL` with case-insensitive unique index `uq_user_profiles_username_lower` and collision-safe backfill for existing profiles; verified on local PostgreSQL 18.4 (`rally_test` `pgtest` profile, Hibernate `ddl-auto: validate`)
- Auto-generated unique `@username` at registration (`ProfileService.createInitialProfile`), editable unique `@username` with `409 Conflict` enforcement on `PUT /api/v1/users/me/profile`, public handle lookup (`GET /api/v1/users/by-username/{username}/profile`), `@username` returned across `UserIdentityResponse`, `ProfileResponse`, `BuilderSummaryResponse`, `OwnerSummary`, `MemberResponse`, `ApplicationResponse`, `InvitationResponse`, `TaskResponse`, `ResourceResponse`, and `ChatMessageResponse`, plus `@handle` search in `GET /api/v1/users/search`
- React frontend updated with `@username` display across profiles, Rally Detail, Applications, Invitations, Workspace Overview/Tasks/Resources/Chat, `/u/:username` public profile links, route `React.lazy` code-splitting, animated orbital hero, and `scrollbar-gutter: stable`; `tsc -b` and `vite build` succeeded cleanly
- Automated suites: Backend H2 **66/66 passed**, PostgreSQL 18.4 concurrency suite (`pgtest` on `rally_test`) **9/9 passed**, Frontend Vitest (`npm test`) **4 files / 11 tests passed**

### Google OAuth 2.0 Sign-In / Sign-Up & Account Linking (`V15`) ✅
**Completed:** 2026-12-18
**Verified:**
- Flyway migration `V15__add_oauth_support.sql` makes `users.password_hash` nullable and creates `user_oauth_accounts` (`UNIQUE (provider, provider_user_id)` and `UNIQUE (user_id, provider)`); applied cleanly on local PostgreSQL 18.4 (`rally_test` `pgtest` profile, `now at version v15`) and validated by Hibernate `ddl-auto: validate`
- `OAuth2ClientConfig` activates Google OAuth (`ClientRegistrationRepository`) conditionally when `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` are non-blank, keeping local boots and tests working cleanly with no credentials configured; `GET /api/v1/auth/session` exposes active providers via `oauthProviders`
- `CookieOAuth2AuthorizationRequestRepository` preserves strict `SessionCreationPolicy.STATELESS` with an HMAC-SHA256 signed HttpOnly JSON cookie (`rally_oauth2_auth_request`), `OAuth2AuthService` links existing active accounts by verified Google email (or creates a passwordless user + `@username` + optional avatar URL), and `/api/**` stays `401` JSON rather than redirecting to Google
- Frontend adds `/oauth/callback` (`OAuthCallbackPage`), conditional `GoogleAuthButton` on `/signin` and `/signup`, `?oauth_error` messaging on `/signin`, and `sessionStorage` return-URL restoration (`saveOAuthReturnTo` / `consumeOAuthReturnTo`)
- Automated H2 suite (`.\mvnw.cmd test`): **71/71 passed** (0 failures, 0 errors, 0 skipped), including `OAuth2AuthServiceTest`, `CookieOAuth2AuthorizationRequestRepositoryTest`, `OAuth2SecurityIntegrationTest`, `AuthServiceTest`, and `GlobalExceptionHandlerTest`
- PostgreSQL 18.4 concurrency & schema suite (`pgtest` on `rally_test`, `*PostgresConcurrencyIT`): **9/9 passed** (`6` in `ApplicationPostgresConcurrencyIT` + `3` in `InvitationAndMembershipPostgresConcurrencyIT`)
- Frontend Vitest (`npm test`): **5/5 files, 14/14 tests passed** (including `OAuthUI.test.tsx`); `tsc -b --noEmit` and `npm run build` passed

### Phase 8 — Rally Meet (LiveKit WebRTC) (`V16`) ✅
**Completed:** 2026-12-18
**Verified:**
- Architecture documented in [docs/architecture/meeting.md](../architecture/meeting.md) (Decision D9 approved: LiveKit Cloud via `LIVEKIT_URL`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET` env vars with graceful fallback when unset)
- Flyway migration `V16__create_meetings.sql` creates `meetings` (`id`, `rally_id`, `created_by`, `ended_by`, `livekit_room`, `title`, `started_at`, `ended_at`, `is_active`) with partial unique index `uq_one_active_meeting_per_rally WHERE is_active = TRUE`; applied on local PostgreSQL 18.4 (`rally_test` `pgtest` profile, `now at version v16`) and validated by Hibernate `ddl-auto: validate`
- `meeting` module (`Meeting`, `MeetingRepository`, `LiveKitConfigProperties`, `LiveKitTokenService`, `LiveKitRoomClient`, `HttpLiveKitRoomClient`, `MeetingRealtimePublisher`, `MeetingService`, `MeetingController`): member-only `GET/POST /api/v1/rallies/{rallyId}/meetings`, `POST /api/v1/meetings/{meetingId}/join`, `POST /api/v1/meetings/{meetingId}/end` (creator or owner), and `POST /api/v1/meetings/{meetingId}/participants/{userId}/remove`; short-lived HS256 LiveKit JWTs (<= 1 hour), Twirp `RoomService` calls, `MEETING_STARTED` / `MEETING_ENDED` activity events, `MEETING_STARTED` persistent + WebSocket notifications, and `/topic/rally.{rallyId}.meetings` live topic authorized in `StompAuthChannelInterceptor`
- `SecurityConfig` updated with `ObjectProvider` wrapping for optional OAuth beans so `@WebMvcTest` slices (`GlobalExceptionHandlerTest`) pass alongside full integration tests
- Frontend adds `@livekit/components-react`, `livekit-client`, `@livekit/components-styles`, [WorkspaceMeetingsPage.tsx](../../rally-frontend/src/pages/WorkspaceMeetingsPage.tsx), [LiveKitMeetingRoom.tsx](../../rally-frontend/src/components/LiveKitMeetingRoom.tsx), app-wide persistent [MeetingSessionContext.tsx](../../rally-frontend/src/meeting/MeetingSessionContext.tsx) + lazy [PersistentCallHost.tsx](../../rally-frontend/src/components/PersistentCallHost.tsx) (`MiniCallDock` when collaborating across `Tasks`/`Chat`/`Resources`/other Rally screens, portal to full stage on `Meetings`, switch-call confirmation, and disconnect on Leave/End/Sign-Out/Rally departure), Workspace `Meetings` tab (`Live` badge), audio-only / camera / mic / screen-share controls, host/owner participant management, and meeting history
- Automated H2 suite (`.\mvnw.cmd clean test`): **78/78 passed** (0 failures, 0 errors, 0 skipped), including `LiveKitTokenServiceTest`, `MeetingServiceTest`, `MeetingIntegrationTest`, `MeetingUnconfiguredIntegrationTest`, and `GlobalExceptionHandlerTest`
- PostgreSQL 18.4 concurrency & schema suite (`pgtest` on `rally_test`): **10/10 passed** (`1` in `MeetingPostgresConcurrencyIT` + `6` in `ApplicationPostgresConcurrencyIT` + `3` in `InvitationAndMembershipPostgresConcurrencyIT`)
- Frontend Vitest (`npm test`): **7/7 files, 18/18 tests passed** (including `LiveKitMeetingRoom.test.tsx` and `MeetingsUI.test.tsx`); `tsc -b --noEmit` and `npm run build` passed

### Pre-Deployment Polish Slice A — Auth Verification, Recovery & Cloudinary Media Store (`V18`) ✅ (`aa5ec5b`)
**Completed:** 2026-12-18
**Verified:**
- Flyway migration `V18__add_email_verification_and_auth_tokens.sql` adds `users.email_verified` (backfilling existing accounts `TRUE`) and `auth_action_tokens` for single-use SHA-256 OTP/recovery tokens
- `AuthActionTokenService`, `HttpResendEmailSender` (`RESEND_API_KEY`, `DEBUG` code preview log when unconfigured), 6-digit email verification (`/verify-email`), forgot/reset password (`/forgot-password`, `/reset-password`), backup password creation for OAuth users, Google OAuth pre-hijack credential cleanup, and Tomcat `remoteip` proxy header config in `prod`
- Cloudinary direct browser upload store (`com.rally.media`: `POST /api/v1/media/upload-signature`, SHA-1 signed params via `CLOUDINARY_CLOUD_NAME`/`CLOUDINARY_API_KEY`/`CLOUDINARY_API_SECRET`) wired into `ImageUploadControl.tsx` and `ProfilePage` avatar upload + Account & Security section
- Frontend Vitest (`npm test`): **8/8 files, 23/23 tests passed** (including `AuthVerificationAndMediaUI.test.tsx`); `tsc -b` and `vite build` passed

### Pre-Deployment Polish Slice B — Rally Media, GitHub Workspace, Ownership Transfer & Lifecycle Guards (`V19`) ✅
**Completed:** 2026-12-18
**Verified:**
- Flyway migration `V19__add_rally_media_and_github.sql` adds `rallies.logo_url`, `rallies.github_repo`, and `rally_media` (`rally_media_rally_id_idx`, `ON DELETE CASCADE`); validated on local PostgreSQL 18.4 (`rally_test` `pgtest` profile, `Current version of schema "public": 19`, Hibernate `ddl-auto: validate`)
- Rally branding & showcase gallery: up to 5 showcase images + captions (`RallyForm.tsx`, `RallyDetailPage.tsx`, `RallyShowcaseGallery.tsx`, `RallyLogo.tsx`) with Cloudinary uploads (`RALLY_LOGO`, `RALLY_MEDIA`, and `WORKSPACE_RESOURCE` in `WorkspaceResourcesPage.tsx`) plus smart link service badges (`resourceLinks.ts`)
- Lifecycle & deadline enforcement: read-only `ARCHIVED`/`CANCELLED` workspaces (`RallyQueryService.assertWorkspaceWritable` enforced across Tasks, Resources, Chat REST/WebSocket, and Workspace UI), blocked late applications/reopening past `recruitmentDeadline`, and `RallyDeadlineScheduler`
- Explicit Ownership Transfer (`D7`): `POST /api/v1/rallies/{rallyId}/transfer-ownership`, `OWNERSHIP_TRANSFERRED` activity & notification routing, and "Make Owner" confirmation in `WorkspaceOverviewPage.tsx`
- Tier-1 GitHub workspace linkage (`com.rally.github`): `GET/PATCH /api/v1/rallies/{rallyId}/github` (cached 3-min overview with commits, open PRs, and open issues, optional `GITHUB_API_TOKEN`) + `WorkspaceGitHubPage.tsx` / `WorkspaceGitHubPanel.tsx` with 1-click **"Create Task"** from open GitHub issues
- End-to-end Profile & Avatar Propagation: `ProfileService.IdentityProfileSummary` and auth/summary/workspace DTOs (`UserIdentityResponse`, `OwnerSummary`, `MemberResponse`, `ApplicationResponse`, `InvitationResponse`, `TaskResponse`, `ResourceResponse`, `ChatMessageResponse`, `MeetingResponse`) carry live `avatarUrl` alongside `displayName` and `@username`; shared `BuilderAvatar.tsx` + `ProfilePage` query invalidation & `syncUserProfile` immediately refresh top navbar, Discover, My Rallies, Rally Detail, Applications, Invitations, Chat, Resources, and Meeting rosters on save
- Automated H2 suite (`.\mvnw.cmd test`): **88/88 passed** (0 failures, 0 errors, 0 skipped), including `GitHubWorkspaceIntegrationTest` and `RallyLifecycleMediaAndTransferIntegrationTest`
- PostgreSQL 18.4 concurrency & schema suite (`pgtest` on `rally_test`, `*PostgresConcurrencyIT`): **10/10 passed** (`1` in `MeetingPostgresConcurrencyIT` + `6` in `ApplicationPostgresConcurrencyIT` + `3` in `InvitationAndMembershipPostgresConcurrencyIT`)
- Frontend Vitest (`npm test`): **9/9 files, 28/28 tests passed** (including `SliceBFeaturesUI.test.tsx` and `HandleBadge.test.tsx`); `tsc -b --noEmit` and `vite build` passed

### Production UX, Motion & Home Showcase Polish ✅
**Completed:** 2026-12-18
**Verified:**
- Removed internal/developer setup copy (`Live connected`, `HTTP send ready`, `LIVEKIT_*`, `GITHUB_API_TOKEN`, `CLOUDINARY_*`, and local dev server hints in production) across chat, meetings, GitHub panel, profile, and API client
- Added smooth route scroll restoration & `#hash` navigation plus a floating Back-to-Top pill (`RouteUXHelper.tsx`), GPU-composited scroll reveals (`Reveal.tsx`) with `prefers-reduced-motion` support, tactile card/button hover physics, thin warm scrollbars, and emerald live activity pulse indicators (`.live-pulse-dot` / `.status-inline-live`)
- Upgraded `LandingPage.tsx` around Rally's unified value proposition for both existing squads and recruiting teams: added `"Why teams switch to Rally"`, an interactive 3-tab `"Inside a Rally workspace"` explorer (`Live Calls Across Tabs`, `Tasks, Links & GitHub`, `Full Team Continuity`) with 3 Build Club editorial scenes (`/images/story-live-meeting.jpg`, `/images/story-github-tasks.jpg`, `/images/story-showcase-launch.jpg`), and a 6-card `"Everything inside one Rally room"` module breakdown (`Overview`, `Tasks`, `Resources`, `GitHub`, `Chat`, `Meetings`)
- Frontend Vitest (`npm test`): **10/10 files, 32/32 tests passed** (including `LandingAndUX.test.tsx`); `tsc -b && vite build` passed (0 errors)

### Final Touches — Custom Skills, Flexible Presets & Meeting Stage Arrangement ✅
**Completed:** 2026-12-18
**Verified:**
- **Custom Skill Catalog (`POST /api/v1/skills`):** Added idempotent normalized skill creation (`CreateSkillRequest`, `SkillRepository.findByNameIgnoreCase`, `ProfileService.createOrFindSkill`, `SkillController.createSkill`) protected by auth + CSRF, plus inline `+ Add custom skill` controls in `ProfilePage.tsx` and per-role skill pickers in `RallyForm.tsx`
- **Presets & Flexible Inputs:** Added quick-pick role title chips alongside custom titles and `owner/repo` text input flexibility in `RallyForm.tsx`, quick meeting topic presets in `WorkspaceMeetingsPage.tsx`, keyword search + priority filters in `WorkspaceTasksPage.tsx`, and bare-domain `https://` normalization (`normalizeFlexibleHttpUrl`) in `WorkspaceResourcesPage.tsx`
- **Upgraded Meeting Room Arrangement (`LiveKitMeetingRoom.tsx`, `WorkspaceMeetingsPage.tsx`, `global.css`):** Responsive 2-column desktop split (`stage + controls` alongside `In Call` roster and workspace tab shortcuts), one-click `Theater View` / `Split View` toggle, centered `.is-solo` webcam framing, live participant avatars in lobby cards, and pulsing `Live` badge on `MiniCallDock`
- Backend H2 suite (`.\mvnw.cmd test`): **89/89 passed** (0 failures, 0 errors, 0 skipped), including `ProfileIntegrationTest` custom skill tests
- Frontend Vitest (`npm test`): **11/11 files, 38/38 tests passed** (including `FinalTouchesUX.test.tsx`); `tsc -b && vite build` passed (0 errors)

### Workspace Resource File Uploads (`WORKSPACE_FILE`) ✅
**Completed:** 2026-12-19
**Verified:**
- **Cloudinary Raw Resource Uploads (`MediaPurpose.WORKSPACE_FILE`, `UploadSignatureResponse.useFilename`, `MediaService`, `MediaController`):** Signed member-only uploads to `/raw/upload` (`use_filename=true`, `rally/resources/{rallyId}`) for safe project files (`pdf`, `txt`, `md`/`markdown`, `csv`, `json`, `doc`/`docx`, `ppt`/`pptx`, `xls`/`xlsx`, `zip`) while keeping `AVATAR`, `RALLY_LOGO`, and `RALLY_MEDIA` image-only
- **Workspace Resources UI (`ResourceFileUploadButton`, `WorkspaceResourcesPage.tsx`, `mediaUpload.ts`, `resourceLinks.ts`):** Added `Upload File or Image` uploader with client-side executable rejection, automatic Resource Title population from filename, and extension-aware service badges (`PDF`, `ZIP Archive`, `Document`, `Image Asset`)
- Backend H2 suite (`.\mvnw.cmd test`): **94/94 passed** (0 failures, 0 errors, 0 skipped, including `MediaServiceTest`)
- Frontend Vitest (`npm test`): **11/11 files, 39/39 tests passed** (including `FinalTouchesUX.test.tsx`); `npx tsc -b --noEmit; npm run build` passed (0 errors)

### Production Deployment Config & CI/CD Workflows (`joinrally.dev`) ✅
**Completed:** 2026-12-19
**Verified:**
- **Frontend SPA Routing (`rally-frontend/public/staticwebapp.config.json`):** Added Azure Static Web Apps fallback rewrite to `/index.html` (excluding `/assets/*`, `/brand/*`, `/images/*`) and response security headers
- **Backend Prod Config (`rally-backend/src/main/resources/application-prod.yml`):** Tuned HikariCP defaults (`maximum-pool-size: 10`, `minimum-idle: 2`) for PostgreSQL `B1ms`, enabled graceful shutdown (`server.shutdown: graceful`, `server.port: ${PORT:8080}`), and aligned default CORS, `AUTH_COOKIE_DOMAIN`, and `OAUTH2_FRONTEND_BASE_URL` for `joinrally.dev`
- **GitHub Actions & Guide (`.github/workflows/frontend-ci-cd.yml`, `.github/workflows/backend-ci-cd.yml`, `docs/DEPLOYMENT.md`):** Added gated CI/CD build/test/deploy workflows for Azure Static Web Apps (Node 24) and Azure App Service (Java 17) alongside full Azure + DNS setup instructions
- **CI Test Isolation (`application-test.yml`, `AuthRateLimitIntegrationTest`):** Switched shared H2 test DDL from `create-drop` to `create` and isolated `AuthRateLimitIntegrationTest` to `rally_ratelimit_test` so closing `@DirtiesContext` on Linux CI order never drops tables shared by cached contexts
- Backend H2 suite (`.\mvnw.cmd -B test`): **94/94 passed** (0 failures, 0 errors, 0 skipped), plus targeted order check (`AuthIntegrationTest,AuthRateLimitIntegrationTest,MeetingUnconfiguredIntegrationTest`: **9/9 passed**)
- Frontend Vitest (`npm test`): **11/11 files, 39/39 tests passed**; `npx tsc -b --noEmit; npm run build` passed (0 errors)

---

## Known Issues & Test Constraints

| Issue | Severity | Notes |
|---|---|---|
| Docker / Testcontainers unavailable locally | MED | `application-test.yml` uses H2 (`MODE=PostgreSQL`, `ddl-auto: create`, `flyway.enabled: false`) because Docker is not installed. Flyway SQL is verified directly against local PostgreSQL 18.4 (`dev` profile). |
| Flyway PostgreSQL 18.4 compatibility warning | LOW | Spring Boot 3.4.2 bundles Flyway 10.20.1 (tested up to PG 17); logs a non-blocking `WARN` on PG 18.4 and applies migrations cleanly. |
| IDE shows `Java: Ready (no project)` | LOW | Root workspace folder contains `rally-backend/pom.xml` nested one level down; Maven CLI (`mvnw.cmd`) builds and tests normally. |

---

## Approved & Pending Decisions

| # | Decision | Status / Needed for | Notes |
|---|---|---|---|
| D2 | JWT signing algorithm | **Approved** (Phase 1) | `HS256` (`4817a74`) |
| D3 | Reapplication after rejection/withdrawal | **Approved** (Phase 3) | Allow reapplication via a new `PENDING` row while preserving previous application history (partial unique index `WHERE status = 'PENDING'`). |
| D4 | Rejoining after leaving/removal | **Approved** (Phase 3) | Allow former members to rejoin only through the normal application or invitation flow; preserve membership history and enforce one active membership per user per rally (`WHERE left_at IS NULL`). |
| D5 | Auto-reopen recruitment on departure | **Approved for V1** (Phase 3) | **Do not** automatically reopen recruitment when a member leaves. The owner may reopen it manually while the rally is `ACTIVE` and below capacity. |
| Private rallies (`isPublic = false`) | **Approved for V1** (Phase 3) | Invite-only: block non-member application submissions with `403` before role/capacity/title checks; allow previously submitted applications to remain reviewable/withdrawable if toggled private. |
| D9 | LiveKit Cloud vs. self-hosted | **Approved (Phase 8)** | LiveKit Cloud configured via env vars (`LIVEKIT_URL`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET`) with graceful unconfigured fallback; compatible with self-hosted LiveKit using the same variables. |
| D7 | Rally ownership transfer | **Approved** (Pre-deploy Slice B) | Owner may explicitly transfer ownership to an active member while the rally is `ACTIVE`, updating roles and sending `OWNERSHIP_TRANSFERRED` notification/activity. |
| D1 | Redis timing | Deferred (Phase 7) | Revisit if multi-instance deployment requires a STOMP broker relay or distributed rate limits. |

---

## Next Step

Proceed with Phase 6 (CI/CD & Production Deployment), configuring `GOOGLE_CLIENT_ID`/`GOOGLE_CLIENT_SECRET`, `RESEND_API_KEY`, `CLOUDINARY_*`, `GITHUB_API_TOKEN`, `LIVEKIT_*`, and production cookie/CORS secrets in the deployment environment.

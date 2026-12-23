import { lazy, Suspense, type ComponentType } from 'react';
import { Route, Routes } from 'react-router';
import { RedirectIfAuthenticated, RequireAuth } from './components/RouteGuards';
import { AppLayout } from './layouts/AppLayout';
import { AuthLayout } from './layouts/AuthLayout';
import { PublicLayout } from './layouts/PublicLayout';
import { WorkspaceLayout } from './layouts/WorkspaceLayout';
import { LandingPage } from './pages/LandingPage';

function lazyPage<TModule extends Record<string, unknown>, TKey extends keyof TModule>(
  loader: () => Promise<TModule>,
  exportName: TKey
) {
  return lazy(async () => {
    const mod = await loader();
    return { default: mod[exportName] as ComponentType };
  });
}

const DiscoverPage = lazyPage(() => import('./pages/DiscoverPage'), 'DiscoverPage');
const RallyDetailPage = lazyPage(() => import('./pages/RallyDetailPage'), 'RallyDetailPage');
const InviteJoinPage = lazyPage(() => import('./pages/InviteJoinPage'), 'InviteJoinPage');
const BuilderProfilePage = lazyPage(
  () => import('./pages/BuilderProfilePage'),
  'BuilderProfilePage'
);
const SignInPage = lazyPage(() => import('./pages/SignInPage'), 'SignInPage');
const SignUpPage = lazyPage(() => import('./pages/SignUpPage'), 'SignUpPage');
const VerifyEmailPage = lazyPage(() => import('./pages/VerifyEmailPage'), 'VerifyEmailPage');
const ForgotPasswordPage = lazyPage(
  () => import('./pages/ForgotPasswordPage'),
  'ForgotPasswordPage'
);
const ResetPasswordPage = lazyPage(
  () => import('./pages/ResetPasswordPage'),
  'ResetPasswordPage'
);
const OAuthCallbackPage = lazyPage(
  () => import('./pages/OAuthCallbackPage'),
  'OAuthCallbackPage'
);
const MyRalliesPage = lazyPage(() => import('./pages/MyRalliesPage'), 'MyRalliesPage');
const MyApplicationsPage = lazyPage(
  () => import('./pages/MyApplicationsPage'),
  'MyApplicationsPage'
);
const InvitationsPage = lazyPage(() => import('./pages/InvitationsPage'), 'InvitationsPage');
const NotificationsPage = lazyPage(
  () => import('./pages/NotificationsPage'),
  'NotificationsPage'
);
const ProfilePage = lazyPage(() => import('./pages/ProfilePage'), 'ProfilePage');
const CreateRallyPage = lazyPage(() => import('./pages/CreateRallyPage'), 'CreateRallyPage');
const EditRallyPage = lazyPage(() => import('./pages/EditRallyPage'), 'EditRallyPage');
const ReviewApplicationsPage = lazyPage(
  () => import('./pages/ReviewApplicationsPage'),
  'ReviewApplicationsPage'
);
const RallyInvitationsPage = lazyPage(
  () => import('./pages/RallyInvitationsPage'),
  'RallyInvitationsPage'
);
const WorkspaceOverviewPage = lazyPage(
  () => import('./pages/WorkspaceOverviewPage'),
  'WorkspaceOverviewPage'
);
const WorkspaceTasksPage = lazyPage(
  () => import('./pages/WorkspaceTasksPage'),
  'WorkspaceTasksPage'
);
const WorkspaceResourcesPage = lazyPage(
  () => import('./pages/WorkspaceResourcesPage'),
  'WorkspaceResourcesPage'
);
const WorkspaceGitHubPage = lazyPage(
  () => import('./pages/WorkspaceGitHubPage'),
  'WorkspaceGitHubPage'
);
const WorkspaceDiscordPage = lazyPage(
  () => import('./pages/WorkspaceDiscordPage'),
  'WorkspaceDiscordPage'
);
const WorkspaceChatPage = lazyPage(
  () => import('./pages/WorkspaceChatPage'),
  'WorkspaceChatPage'
);
const WorkspaceMeetingsPage = lazyPage(
  () => import('./pages/WorkspaceMeetingsPage'),
  'WorkspaceMeetingsPage'
);
const NotFoundPage = lazyPage(() => import('./pages/NotFoundPage'), 'NotFoundPage');

function RouteFallback() {
  return (
    <div className="container" style={{ paddingTop: 32, paddingBottom: 56 }} aria-label="Loading page">
      <div className="card">
        <div className="skeleton" style={{ width: '35%', height: 28 }} />
        <div className="skeleton" style={{ width: '65%', height: 16 }} />
        <div className="skeleton" style={{ width: '100%', height: 110 }} />
      </div>
    </div>
  );
}

export function AppRoutes() {
  return (
    <Suspense fallback={<RouteFallback />}>
      <Routes>
        {/* Public & hybrid browse routes */}
        <Route element={<PublicLayout />}>
          <Route index element={<LandingPage />} />
          <Route path="discover" element={<DiscoverPage />} />
          <Route path="rallies/:rallyId" element={<RallyDetailPage />} />
          <Route path="join/:token" element={<InviteJoinPage />} />
          <Route path="builders/:userId" element={<BuilderProfilePage />} />
          <Route path="u/:username" element={<BuilderProfilePage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>

        {/* Focused authentication routes */}
        <Route element={<AuthLayout />}>
          <Route path="oauth/callback" element={<OAuthCallbackPage />} />
          <Route path="verify-email" element={<VerifyEmailPage />} />
          <Route path="forgot-password" element={<ForgotPasswordPage />} />
          <Route path="reset-password" element={<ResetPasswordPage />} />
        </Route>

        <Route element={<RedirectIfAuthenticated />}>
          <Route element={<AuthLayout />}>
            <Route path="signin" element={<SignInPage />} />
            <Route path="signup" element={<SignUpPage />} />
          </Route>
        </Route>

        {/* Signed-in product, management, and workspace routes */}
        <Route element={<RequireAuth />}>
          <Route element={<AppLayout />}>
            <Route path="my-rallies" element={<MyRalliesPage />} />
            <Route path="applications" element={<MyApplicationsPage />} />
            <Route path="invitations" element={<InvitationsPage />} />
            <Route path="notifications" element={<NotificationsPage />} />
            <Route path="profile" element={<ProfilePage />} />

            <Route path="rallies/new" element={<CreateRallyPage />} />
            <Route path="rallies/:rallyId/edit" element={<EditRallyPage />} />
            <Route path="rallies/:rallyId/applications" element={<ReviewApplicationsPage />} />
            <Route path="rallies/:rallyId/invitations" element={<RallyInvitationsPage />} />

            <Route path="rallies/:rallyId/workspace" element={<WorkspaceLayout />}>
              <Route index element={<WorkspaceOverviewPage />} />
              <Route path="tasks" element={<WorkspaceTasksPage />} />
              <Route path="resources" element={<WorkspaceResourcesPage />} />
              <Route path="github" element={<WorkspaceGitHubPage />} />
              <Route path="discord" element={<WorkspaceDiscordPage />} />
              <Route path="chat" element={<WorkspaceChatPage />} />
              <Route path="meetings" element={<WorkspaceMeetingsPage />} />
            </Route>
          </Route>
        </Route>
      </Routes>
    </Suspense>
  );
}

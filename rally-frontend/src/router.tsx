import { Route, Routes } from 'react-router';
import { RedirectIfAuthenticated, RequireAuth } from './components/RouteGuards';
import { AppLayout } from './layouts/AppLayout';
import { AuthLayout } from './layouts/AuthLayout';
import { PublicLayout } from './layouts/PublicLayout';
import { WorkspaceLayout } from './layouts/WorkspaceLayout';
import { BuilderProfilePage } from './pages/BuilderProfilePage';
import { CreateRallyPage } from './pages/CreateRallyPage';
import { DiscoverPage } from './pages/DiscoverPage';
import { EditRallyPage } from './pages/EditRallyPage';
import { InvitationsPage } from './pages/InvitationsPage';
import { LandingPage } from './pages/LandingPage';
import { MyApplicationsPage } from './pages/MyApplicationsPage';
import { MyRalliesPage } from './pages/MyRalliesPage';
import { NotFoundPage } from './pages/NotFoundPage';
import { NotificationsPage } from './pages/NotificationsPage';
import { ProfilePage } from './pages/ProfilePage';
import { RallyDetailPage } from './pages/RallyDetailPage';
import { RallyInvitationsPage } from './pages/RallyInvitationsPage';
import { ReviewApplicationsPage } from './pages/ReviewApplicationsPage';
import { SignInPage } from './pages/SignInPage';
import { SignUpPage } from './pages/SignUpPage';
import { WorkspaceChatPage } from './pages/WorkspaceChatPage';
import { WorkspaceOverviewPage } from './pages/WorkspaceOverviewPage';
import { WorkspaceResourcesPage } from './pages/WorkspaceResourcesPage';
import { WorkspaceTasksPage } from './pages/WorkspaceTasksPage';

export function AppRoutes() {
  return (
    <Routes>
      {/* Public & hybrid browse routes */}
      <Route element={<PublicLayout />}>
        <Route index element={<LandingPage />} />
        <Route path="discover" element={<DiscoverPage />} />
        <Route path="rallies/:rallyId" element={<RallyDetailPage />} />
        <Route path="builders/:userId" element={<BuilderProfilePage />} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>

      {/* Focused authentication routes */}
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
            <Route path="chat" element={<WorkspaceChatPage />} />
          </Route>
        </Route>
      </Route>
    </Routes>
  );
}

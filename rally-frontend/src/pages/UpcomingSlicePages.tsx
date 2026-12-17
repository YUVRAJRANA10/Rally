import { ArrowLeft } from 'lucide-react';
import { Link, useParams } from 'react-router';

interface ScaffoldCardProps {
  title: string;
  subtitle: string;
  description: string;
  apiDependencyNote?: string;
  backTo?: { label: string; to: string };
}

function SliceScaffoldPage({
  title,
  subtitle,
  description,
  apiDependencyNote,
  backTo,
}: ScaffoldCardProps) {
  return (
    <div className="container" style={{ paddingBottom: 56 }}>
      <div className="page-head">
        <div>
          {backTo && (
            <Link to={backTo.to} className="back-link" style={{ marginBottom: 8 }}>
              <ArrowLeft size={15} aria-hidden="true" />
              {backTo.label}
            </Link>
          )}
          <h1 className="page-title">{title}</h1>
          <p className="page-sub">{subtitle}</p>
        </div>
        <span className="chip chip-neutral">Next Milestone</span>
      </div>

      <div className="card" style={{ maxWidth: 720 }}>
        <h2 className="section-h2">Scheduled for the Next Frontend Slice</h2>
        <p style={{ color: 'var(--ink-muted)' }}>{description}</p>

        {apiDependencyNote && (
          <div className="callout-inset">
            <strong>API &amp; Product Dependency</strong>
            <p style={{ color: 'var(--ink-muted)' }}>{apiDependencyNote}</p>
          </div>
        )}

        <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', paddingTop: 4 }}>
          <Link to="/discover" className="btn btn-primary btn-sm">
            Discover Rallies
          </Link>
          <Link to="/applications" className="btn btn-secondary btn-sm">
            My Applications
          </Link>
        </div>
      </div>
    </div>
  );
}

export function InvitationsPage() {
  return (
    <SliceScaffoldPage
      title="My Invitations"
      subtitle="Review direct Rally invitations and accept or decline to join."
      description="This view will show incoming team invitations with one-click accept and decline actions that take newly joined members directly into the Rally Workspace."
      apiDependencyNote="Sending new invitations currently requires the recipient user identifier directly, because a teammate lookup or invite-by-email backend endpoint is not yet available."
    />
  );
}

export function NotificationsPage() {
  return (
    <SliceScaffoldPage
      title="Notifications"
      subtitle="Stay updated on your applications, invitations, and team activity."
      description="This inbox will display unread updates, mark-as-read controls, and links grounded in each notification's real destination."
    />
  );
}

export function ProfilePage() {
  return (
    <SliceScaffoldPage
      title="My Profile"
      subtitle="Manage your bio, headline, links, and builder skills."
      description="This view will let signed-in builders inspect and edit their public profile details and select verified skills."
    />
  );
}

export function ReviewApplicationsPage() {
  const { rallyId = '' } = useParams<{ rallyId: string }>();
  return (
    <SliceScaffoldPage
      title="Review Applications"
      subtitle="Accept or decline candidate builders for open slots."
      description="Owners will be able to review incoming candidate notes, accept applicants safely into open role slots, or decline requests."
      backTo={{ label: 'Back to Rally Detail', to: `/rallies/${rallyId}` }}
    />
  );
}

export function WorkspaceOverviewPage() {
  return (
    <SliceScaffoldPage
      title="Workspace Overview"
      subtitle="Shared progress, recent team activity, and active members."
      description="This workspace tab will display team task progress, pinned resources, recent team events, and active Rally members."
    />
  );
}

export function WorkspaceTasksPage() {
  return (
    <SliceScaffoldPage
      title="Workspace Tasks"
      subtitle="Track team tasks across To Do, In Progress, and Done."
      description="Active Rally members will be able to create, claim, update, and complete shared team tasks here."
    />
  );
}

export function WorkspaceResourcesPage() {
  return (
    <SliceScaffoldPage
      title="Shared Resources"
      subtitle="Pin documentation, repositories, and reference links for the team."
      description="Active members will be able to share and manage important project links inside this Rally workspace."
    />
  );
}

export function WorkspaceChatPage() {
  return (
    <SliceScaffoldPage
      title="Team Chat"
      subtitle="Real-time team messaging and message history."
      description="This tab will pair message history loading with real-time team chat over the backend WebSocket connection."
    />
  );
}

export function NotFoundPage() {
  return (
    <div className="container" style={{ padding: '56px 32px' }}>
      <div className="card card-lg" style={{ maxWidth: 580 }}>
        <h1 className="page-title" style={{ fontSize: 32 }}>
          Page not found
        </h1>
        <p style={{ color: 'var(--ink-muted)' }}>
          The page you tried to open does not exist or may have moved.
        </p>
        <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap' }}>
          <Link to="/" className="btn btn-primary btn-sm">
            Go Home
          </Link>
          <Link to="/discover" className="btn btn-secondary btn-sm">
            Discover Rallies
          </Link>
        </div>
      </div>
    </div>
  );
}

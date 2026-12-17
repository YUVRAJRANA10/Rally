import { ArrowLeft } from 'lucide-react';
import { Link } from 'react-router';

interface ScaffoldCardProps {
  title: string;
  subtitle: string;
  description: string;
  backTo?: { label: string; to: string };
}

function SliceScaffoldPage({
  title,
  subtitle,
  description,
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

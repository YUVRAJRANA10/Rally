import { useState } from 'react';
import { ArrowLeft, Menu } from 'lucide-react';
import { Link, NavLink, Outlet, useParams } from 'react-router';
import { MobileDrawer, type NavItem } from '../components/MobileDrawer';

export function WorkspaceLayout() {
  const { rallyId } = useParams<{ rallyId: string }>();
  const [drawerOpen, setDrawerOpen] = useState(false);

  const safeId = rallyId || '';
  const workspaceTabs: NavItem[] = [
    { to: `/rallies/${safeId}/workspace`, label: 'Overview', end: true },
    { to: `/rallies/${safeId}/workspace/tasks`, label: 'Tasks' },
    { to: `/rallies/${safeId}/workspace/resources`, label: 'Resources' },
    { to: `/rallies/${safeId}/workspace/chat`, label: 'Chat' },
  ];

  return (
    <div className="container">
      <div
        style={{
          padding: '24px 0 12px',
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          gap: 12,
          flexWrap: 'wrap',
        }}
      >
        <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
          <Link to={`/rallies/${safeId}`} className="back-link">
            <ArrowLeft size={15} aria-hidden="true" />
            Back to Rally Detail
          </Link>
          <h1 className="page-title" style={{ fontSize: 32 }}>
            Team Workspace
          </h1>
        </div>

        <button
          type="button"
          className="mobile-menu-btn"
          onClick={() => setDrawerOpen(true)}
          aria-label="Open workspace sections"
        >
          <Menu size={20} aria-hidden="true" />
        </button>
      </div>

      <nav className="ws-tabs nav-links" aria-label="Workspace sections">
        {workspaceTabs.map((tab) => (
          <NavLink
            key={tab.to}
            to={tab.to}
            end={tab.end}
            className={({ isActive }) => (isActive ? 'ws-tab active' : 'ws-tab')}
          >
            {tab.label}
          </NavLink>
        ))}
      </nav>

      <MobileDrawer
        open={drawerOpen}
        onClose={() => setDrawerOpen(false)}
        title="Workspace sections"
        items={workspaceTabs}
        footerActions={
          <Link
            to={`/rallies/${safeId}`}
            onClick={() => setDrawerOpen(false)}
            className="btn btn-secondary btn-block"
          >
            Back to Rally Detail
          </Link>
        }
      />

      <Outlet />
    </div>
  );
}

import { WorkspaceGitHubPanel } from '../components/WorkspaceGitHubPanel';
import { useWorkspaceOverview } from '../layouts/WorkspaceLayout';

export function WorkspaceGitHubPage() {
  const { overview } = useWorkspaceOverview();
  const { rally } = overview;
  const isOwner = rally.currentUserRole === 'OWNER';
  const isReadOnly = rally.status === 'ARCHIVED' || rally.status === 'CANCELLED';

  return <WorkspaceGitHubPanel rally={rally} isOwner={isOwner} isReadOnly={isReadOnly} />;
}

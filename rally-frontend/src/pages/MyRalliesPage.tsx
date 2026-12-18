import { useQuery } from '@tanstack/react-query';
import { ArrowRight, FolderGit2, Plus } from 'lucide-react';
import { Link } from 'react-router';
import { fetchMyRallies } from '../api/endpoints';
import type { RallySummaryResponse } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import {
  CategoryChip,
  RallyStatusChip,
  RecruitmentChip,
} from '../components/Chips';
import { CardSkeletonList, EmptyState, ErrorBanner } from '../components/Feedback';
import { BuilderAvatar } from '../components/BuilderAvatar';
import { BuilderIdentityLink } from '../components/HandleBadge';
import { RallyLogo } from '../components/RallyLogo';
import { formatDateShort } from '../utils/formatters';

function RallySummaryCard({
  rally,
  isOwner,
}: {
  rally: RallySummaryResponse;
  isOwner: boolean;
}) {
  const openSlots = rally.openRoles.reduce((acc, role) => acc + role.slotsAvailable, 0);

  return (
    <article className="rally-card">
      <div
        style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          gap: 8,
          flexWrap: 'wrap',
        }}
      >
        <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
          <CategoryChip category={rally.category} />
          <RallyStatusChip status={rally.status} />
        </div>
        <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
          {isOwner && <span className="chip chip-evergreen">Owner</span>}
          <RecruitmentChip status={rally.recruitmentStatus} />
        </div>
      </div>

      <div>
        <div className="rally-title-with-logo">
          <RallyLogo title={rally.title} logoUrl={rally.logoUrl} size="sm" />
          <h3 className="rally-card-title">
            <Link to={`/rallies/${rally.id}`}>{rally.title}</Link>
          </h3>
        </div>
        {rally.githubRepoUrl && (
          <div className="rally-repo-line">
            <FolderGit2 size={13} aria-hidden="true" />
            <span>{rally.githubRepoUrl.replace(/^https?:\/\/github\.com\//i, '')}</span>
          </div>
        )}
        {!isOwner && (
          <div
            style={{
              display: 'flex',
              alignItems: 'center',
              gap: 8,
              marginTop: 8,
              fontSize: 13.5,
              color: 'var(--ink-muted)',
            }}
          >
            <BuilderAvatar
              displayName={rally.owner.displayName}
              avatarUrl={rally.owner.avatarUrl}
              size="sm"
            />
            <span>
              Organized by{' '}
              <BuilderIdentityLink
                userId={rally.owner.id}
                displayName={rally.owner.displayName}
                username={rally.owner.username}
              />
            </span>
          </div>
        )}
      </div>

      <div className="meta-strip">
        <span>
          <strong>
            {rally.currentMemberCount} / {rally.maxMembers}
          </strong>{' '}
          members
        </span>
        <span>
          <strong>{rally.openRoles.length}</strong>{' '}
          {rally.openRoles.length === 1 ? 'role' : 'roles'} ({openSlots} open{' '}
          {openSlots === 1 ? 'slot' : 'slots'})
        </span>
        {rally.recruitmentDeadline && (
          <span>
            Recruit until <strong>{formatDateShort(rally.recruitmentDeadline)}</strong>
          </span>
        )}
      </div>

      <div
        style={{
          marginTop: 'auto',
          paddingTop: 12,
          borderTop: '1px solid var(--border-subtle)',
          display: 'flex',
          justifyContent: 'flex-end',
          gap: 8,
          flexWrap: 'wrap',
        }}
      >
        {isOwner ? (
          <>
            <Link to={`/rallies/${rally.id}/workspace`} className="btn btn-secondary btn-sm">
              Open Workspace
            </Link>
            <Link to={`/rallies/${rally.id}/applications`} className="btn btn-secondary btn-sm">
              Review Applications
            </Link>
            <Link to={`/rallies/${rally.id}/invitations`} className="btn btn-secondary btn-sm">
              Invite Builders
            </Link>
            <Link to={`/rallies/${rally.id}/edit`} className="btn btn-primary btn-sm">
              Edit Rally
            </Link>
          </>
        ) : (
          <>
            <Link to={`/rallies/${rally.id}`} className="btn btn-secondary btn-sm">
              View Rally
            </Link>
            <Link to={`/rallies/${rally.id}/workspace`} className="btn btn-primary btn-sm">
              <span>Open Workspace</span>
              <ArrowRight size={14} aria-hidden="true" />
            </Link>
          </>
        )}
      </div>
    </article>
  );
}

export function MyRalliesPage() {
  const { user } = useAuth();

  const ralliesQuery = useQuery({
    queryKey: ['my-rallies'],
    queryFn: ({ signal }) => fetchMyRallies(signal),
  });

  const rallies = ralliesQuery.data ?? [];
  const ownedRallies = rallies.filter((rally) => Boolean(user && rally.owner.id === user.id));
  const joinedRallies = rallies.filter((rally) => !user || rally.owner.id !== user.id);

  return (
    <div className="container" style={{ paddingBottom: 56 }}>
      <div className="page-head">
        <div>
          <h1 className="page-title">My Rallies</h1>
          <p className="page-sub">
            Manage Rallies you created and jump back into active teams you joined.
          </p>
        </div>
        <Link to="/rallies/new" className="btn btn-primary">
          <Plus size={16} aria-hidden="true" />
          <span>Start a Rally</span>
        </Link>
      </div>

      {ralliesQuery.isPending && <CardSkeletonList count={4} />}

      {ralliesQuery.isError && (
        <ErrorBanner
          title="Could not load your Rallies"
          message={ralliesQuery.error.message}
          onRetry={() => ralliesQuery.refetch()}
        />
      )}

      {ralliesQuery.data && ralliesQuery.data.length === 0 && (
        <EmptyState
          title="You are not part of any Rallies yet"
          description="Start your own Rally to recruit teammates around an idea, or browse Discover to apply for an existing project."
          action={
            <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
              <Link to="/rallies/new" className="btn btn-primary">
                <Plus size={16} aria-hidden="true" />
                <span>Start a Rally</span>
              </Link>
              <Link to="/discover" className="btn btn-secondary">
                Discover Rallies
              </Link>
            </div>
          }
        />
      )}

      {ralliesQuery.data && ralliesQuery.data.length > 0 && (
        <>
          <section className="group-section" aria-label="Owned Rallies">
            <div className="group-head">
              <h2 className="section-h2">Owned Rallies</h2>
              <span className="mono-meta">
                {ownedRallies.length} {ownedRallies.length === 1 ? 'RALLY' : 'RALLIES'}
              </span>
            </div>

            {ownedRallies.length === 0 ? (
              <EmptyState
                title="No owned Rallies yet"
                description="Create a Rally to define your project, team capacity, deadlines, and open roles."
                action={
                  <Link to="/rallies/new" className="btn btn-primary btn-sm">
                    <Plus size={15} aria-hidden="true" />
                    <span>Start a Rally</span>
                  </Link>
                }
              />
            ) : (
              <div className="rallies-grid">
                {ownedRallies.map((rally) => (
                  <RallySummaryCard key={rally.id} rally={rally} isOwner />
                ))}
              </div>
            )}
          </section>

          <section className="group-section" aria-label="Joined Rallies">
            <div className="group-head">
              <h2 className="section-h2">Joined Rallies</h2>
              <span className="mono-meta">
                {joinedRallies.length} {joinedRallies.length === 1 ? 'RALLY' : 'RALLIES'}
              </span>
            </div>

            {joinedRallies.length === 0 ? (
              <EmptyState
                title="No joined Rallies yet"
                description="Explore open roles in Discover or check your invitations to join another builder's team."
                action={
                  <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
                    <Link to="/discover" className="btn btn-secondary btn-sm">
                      Discover Rallies
                    </Link>
                    <Link to="/applications" className="btn btn-secondary btn-sm">
                      View My Applications
                    </Link>
                  </div>
                }
              />
            ) : (
              <div className="rallies-grid">
                {joinedRallies.map((rally) => (
                  <RallySummaryCard key={rally.id} rally={rally} isOwner={false} />
                ))}
              </div>
            )}
          </section>
        </>
      )}
    </div>
  );
}

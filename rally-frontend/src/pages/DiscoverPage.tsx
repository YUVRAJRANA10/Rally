import { useEffect, useMemo, useState, type FormEvent } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { ArrowRight, FolderGit2, Search } from 'lucide-react';
import { Link, useSearchParams } from 'react-router';
import { discoverRallies, fetchSkills } from '../api/endpoints';
import type { RallyCategory, RallyStatus, RecruitmentStatus } from '../api/types';
import {
  CategoryChip,
  RallyStatusChip,
  RecruitmentChip,
  SkillChip,
} from '../components/Chips';
import { CardSkeletonList, EmptyState, ErrorBanner } from '../components/Feedback';
import { BuilderAvatar } from '../components/BuilderAvatar';
import { BuilderIdentityLink } from '../components/HandleBadge';
import { RallyLogo } from '../components/RallyLogo';
import {
  CATEGORY_OPTIONS,
  formatDateShort,
  normalizeCategoryParam,
} from '../utils/formatters';

function parseStatusParam(raw: string | null): RallyStatus | '' {
  const up = raw?.trim().toUpperCase();
  if (up === 'ACTIVE' || up === 'COMPLETED' || up === 'CANCELLED' || up === 'ARCHIVED') {
    return up;
  }
  return '';
}

function parseRecruitmentParam(raw: string | null): RecruitmentStatus | '' {
  const up = raw?.trim().toUpperCase();
  if (up === 'OPEN' || up === 'CLOSED') {
    return up;
  }
  return '';
}

function parseSortParam(raw: string | null): 'newest' | 'deadline' {
  return raw?.trim().toLowerCase() === 'deadline' ? 'deadline' : 'newest';
}

function parsePageParam(raw: string | null): number {
  const num = Number(raw);
  return Number.isInteger(num) && num >= 0 ? num : 0;
}

function parseSkillIdParam(raw: string | null): number | null {
  const num = Number(raw);
  return Number.isInteger(num) && num > 0 ? num : null;
}

export function DiscoverPage() {
  const [searchParams, setSearchParams] = useSearchParams();

  const searchQuery = searchParams.get('search') ?? '';
  const category = normalizeCategoryParam(searchParams.get('category'));
  const status = parseStatusParam(searchParams.get('status'));
  const recruitmentStatus = parseRecruitmentParam(searchParams.get('recruitmentStatus'));
  const skillId = parseSkillIdParam(searchParams.get('skillId'));
  const sort = parseSortParam(searchParams.get('sort'));
  const page = parsePageParam(searchParams.get('page'));

  const [searchDraft, setSearchDraft] = useState(searchQuery);

  useEffect(() => {
    setSearchDraft(searchQuery);
  }, [searchQuery]);

  const skillsQuery = useQuery({
    queryKey: ['skills'],
    queryFn: ({ signal }) => fetchSkills(undefined, signal),
    staleTime: 5 * 60_000,
  });

  const ralliesQuery = useQuery({
    queryKey: [
      'rallies',
      'discover',
      { search: searchQuery, category, status, recruitmentStatus, skillId, sort, page },
    ],
    queryFn: ({ signal }) =>
      discoverRallies(
        {
          search: searchQuery,
          category,
          status,
          recruitmentStatus,
          skillIds: skillId ? [skillId] : undefined,
          sort,
          page,
          size: 12,
        },
        signal
      ),
    placeholderData: keepPreviousData,
  });

  const updateFilters = (updates: Record<string, string | null>, resetPage = true) => {
    const next = new URLSearchParams(searchParams);
    for (const [key, val] of Object.entries(updates)) {
      if (!val) {
        next.delete(key);
      } else {
        next.set(key, val);
      }
    }
    if (resetPage) {
      next.delete('page');
    }
    setSearchParams(next);
  };

  const handleSearchSubmit = (e: FormEvent) => {
    e.preventDefault();
    updateFilters({ search: searchDraft.trim() || null });
  };

  const clearAllFilters = () => {
    setSearchDraft('');
    setSearchParams(new URLSearchParams());
  };

  const hasFilters = Boolean(
    searchQuery || category || status || recruitmentStatus || skillId || sort !== 'newest'
  );

  const sortedSkills = useMemo(() => {
    if (!skillsQuery.data) return [];
    return [...skillsQuery.data].sort((a, b) => a.name.localeCompare(b.name));
  }, [skillsQuery.data]);

  const data = ralliesQuery.data;

  return (
    <div className="container" style={{ paddingBottom: 56 }}>
      <div className="page-head">
        <div>
          <h1 className="page-title">Discover Rallies</h1>
          <p className="page-sub">
            Browse public projects currently recruiting builders or organized by category.
          </p>
        </div>
        {data && (
          <span className="mono-meta">
            {data.totalElements} {data.totalElements === 1 ? 'RALLY' : 'RALLIES'} FOUND
          </span>
        )}
      </div>

      <form className="filter-panel" onSubmit={handleSearchSubmit} aria-label="Filter Rallies">
        <div className="field">
          <label className="field-label" htmlFor="discover-search">
            Keyword search
          </label>
          <div style={{ display: 'flex', gap: 8 }}>
            <input
              id="discover-search"
              type="search"
              className="control"
              placeholder="Search title or description..."
              value={searchDraft}
              onChange={(e) => setSearchDraft(e.target.value)}
            />
            <button type="submit" className="btn btn-primary btn-sm" aria-label="Apply search">
              <Search size={15} aria-hidden="true" />
              <span>Search</span>
            </button>
          </div>
        </div>

        <div className="field">
          <label className="field-label" htmlFor="discover-category">
            Category
          </label>
          <select
            id="discover-category"
            className="control"
            value={category}
            onChange={(e) => updateFilters({ category: (e.target.value as RallyCategory) || null })}
          >
            <option value="">All Categories</option>
            {CATEGORY_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
        </div>

        <div className="field">
          <label className="field-label" htmlFor="discover-recruitment">
            Recruitment
          </label>
          <select
            id="discover-recruitment"
            className="control"
            value={recruitmentStatus}
            onChange={(e) => updateFilters({ recruitmentStatus: e.target.value || null })}
          >
            <option value="">Any Recruitment</option>
            <option value="OPEN">Recruiting Open</option>
            <option value="CLOSED">Recruiting Closed</option>
          </select>
        </div>

        <div className="field">
          <label className="field-label" htmlFor="discover-skill">
            Skill
          </label>
          <select
            id="discover-skill"
            className="control"
            value={skillId ? String(skillId) : ''}
            onChange={(e) => updateFilters({ skillId: e.target.value || null })}
          >
            <option value="">Any Skill</option>
            {sortedSkills.map((skill) => (
              <option key={skill.id} value={skill.id}>
                {skill.name}
              </option>
            ))}
          </select>
        </div>

        <div className="field">
          <label className="field-label" htmlFor="discover-status">
            Rally Status
          </label>
          <select
            id="discover-status"
            className="control"
            value={status}
            onChange={(e) => updateFilters({ status: e.target.value || null })}
          >
            <option value="">All Statuses</option>
            <option value="ACTIVE">Active</option>
            <option value="COMPLETED">Completed</option>
            <option value="CANCELLED">Cancelled</option>
            <option value="ARCHIVED">Archived</option>
          </select>
        </div>

        <div className="field">
          <label className="field-label" htmlFor="discover-sort">
            Sort by
          </label>
          <select
            id="discover-sort"
            className="control"
            value={sort}
            onChange={(e) => updateFilters({ sort: e.target.value === 'deadline' ? 'deadline' : null })}
          >
            <option value="newest">Newest First</option>
            <option value="deadline">Application Deadline</option>
          </select>
        </div>
      </form>

      {hasFilters && (
        <div
          style={{
            display: 'flex',
            justifyContent: 'flex-end',
            marginTop: -12,
            marginBottom: 18,
          }}
        >
          <button type="button" className="btn-text" onClick={clearAllFilters}>
            Reset all filters
          </button>
        </div>
      )}

      {ralliesQuery.isPending && <CardSkeletonList count={4} />}

      {ralliesQuery.isError && (
        <ErrorBanner
          title="Could not load Rallies"
          message={ralliesQuery.error.message}
          onRetry={() => ralliesQuery.refetch()}
        />
      )}

      {data && data.content.length === 0 && (
        <EmptyState
          title="No matching public Rallies"
          description={
            hasFilters
              ? 'Try widening your keyword search, switching category, or clearing the active filters.'
              : 'There are no public Rallies posted yet. Start the first Rally and define your open roles.'
          }
          action={
            hasFilters ? (
              <button type="button" className="btn btn-secondary" onClick={clearAllFilters}>
                Clear Filters
              </button>
            ) : (
              <Link to="/rallies/new" className="btn btn-primary">
                Start a Rally
              </Link>
            )
          }
        />
      )}

      {data && data.content.length > 0 && (
        <>
          <div className="rallies-grid">
            {data.content.map((rally) => {
              const allSkillsMap = new Map<number, string>();
              for (const role of rally.openRoles) {
                for (const skill of role.requiredSkills) {
                  allSkillsMap.set(skill.id, skill.name);
                }
              }
              const uniqueSkills = Array.from(allSkillsMap.entries()).slice(0, 5);
              const visibleRoles = rally.openRoles.slice(0, 2);

              return (
                <article key={rally.id} className="rally-card">
                  <div
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'flex-start',
                      gap: 10,
                      flexWrap: 'wrap',
                    }}
                  >
                    <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                      <CategoryChip category={rally.category} />
                      <RallyStatusChip status={rally.status} />
                      <RecruitmentChip status={rally.recruitmentStatus} />
                    </div>
                  </div>

                  <div>
                    <div className="rally-title-with-logo">
                      <RallyLogo title={rally.title} logoUrl={rally.logoUrl} size="sm" />
                      <h2 className="rally-card-title">
                        <Link to={`/rallies/${rally.id}`}>{rally.title}</Link>
                      </h2>
                    </div>
                    {rally.githubRepoUrl && (
                      <div className="rally-repo-line">
                        <FolderGit2 size={13} aria-hidden="true" />
                        <span>{rally.githubRepoUrl.replace(/^https?:\/\/github\.com\//i, '')}</span>
                      </div>
                    )}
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
                  </div>

                  <div className="meta-strip">
                    <span>
                      <strong>
                        {rally.currentMemberCount} / {rally.maxMembers}
                      </strong>{' '}
                      members
                    </span>
                    {rally.recruitmentDeadline && (
                      <span>
                        Apply by <strong>{formatDateShort(rally.recruitmentDeadline)}</strong>
                      </span>
                    )}
                    {rally.projectDeadline && (
                      <span>
                        Milestone <strong>{formatDateShort(rally.projectDeadline)}</strong>
                      </span>
                    )}
                  </div>

                  {visibleRoles.length > 0 && (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                      {visibleRoles.map((role) => (
                        <div key={role.id} className="role-line">
                          <span style={{ fontWeight: 700 }}>{role.title}</span>
                          <span className="mono-meta">
                            {role.isFilled
                              ? 'FILLED'
                              : `${role.slotsAvailable} ${
                                  role.slotsAvailable === 1 ? 'SLOT' : 'SLOTS'
                                } OPEN`}
                          </span>
                        </div>
                      ))}
                      {rally.openRoles.length > 2 && (
                        <span style={{ fontSize: 12.5, color: 'var(--ink-subtle)' }}>
                          +{rally.openRoles.length - 2} more role
                          {rally.openRoles.length - 2 === 1 ? '' : 's'}
                        </span>
                      )}
                    </div>
                  )}

                  {uniqueSkills.length > 0 && (
                    <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
                      {uniqueSkills.map(([id, name]) => (
                        <SkillChip key={id} name={name} />
                      ))}
                    </div>
                  )}

                  <div
                    style={{
                      marginTop: 'auto',
                      paddingTop: 12,
                      borderTop: '1px solid var(--border-subtle)',
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      gap: 10,
                    }}
                  >
                    <span className="mono-meta">CREATED {formatDateShort(rally.createdAt)}</span>
                    <Link to={`/rallies/${rally.id}`} className="btn btn-secondary btn-sm">
                      <span>View Rally</span>
                      <ArrowRight size={14} aria-hidden="true" />
                    </Link>
                  </div>
                </article>
              );
            })}
          </div>

          {data.totalPages > 1 && (
            <nav
              aria-label="Pagination"
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                gap: 16,
                marginTop: 28,
                paddingTop: 20,
                borderTop: '1px solid var(--border-subtle)',
              }}
            >
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                disabled={data.page <= 0}
                onClick={() => updateFilters({ page: String(Math.max(0, data.page - 1)) }, false)}
              >
                Previous
              </button>
              <span className="mono-meta">
                PAGE {data.page + 1} OF {data.totalPages}
              </span>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                disabled={data.last}
                onClick={() => updateFilters({ page: String(data.page + 1) }, false)}
              >
                Next
              </button>
            </nav>
          )}
        </>
      )}
    </div>
  );
}

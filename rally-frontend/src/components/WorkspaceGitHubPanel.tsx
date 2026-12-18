import { useEffect, useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  CircleDot,
  ExternalLink,
  FolderGit2,
  GitBranch,
  GitCommitHorizontal,
  GitFork,
  GitPullRequest,
  Plus,
  RefreshCw,
  Star,
} from 'lucide-react';
import { Link } from 'react-router';
import { ApiError } from '../api/client';
import { createWorkspaceTask, fetchRallyGithub, updateRallyGithub } from '../api/endpoints';
import type { GitHubIssueItem, RallyResponse } from '../api/types';
import { EmptyState, ErrorBanner } from './Feedback';
import { formatDateTimeShort, isValidHttpUrl } from '../utils/formatters';

interface WorkspaceGitHubPanelProps {
  rally: RallyResponse;
  isOwner: boolean;
  isReadOnly: boolean;
}

const GITHUB_INPUT_RE =
  /^(?:https?:\/\/(?:www\.)?github\.com\/)?[A-Za-z0-9._-]+\/[A-Za-z0-9._-]+(?:\.git)?\/?$/i;

export function WorkspaceGitHubPanel({
  rally,
  isOwner,
  isReadOnly,
}: WorkspaceGitHubPanelProps) {
  const queryClient = useQueryClient();

  const [repoInput, setRepoInput] = useState(rally.githubRepoUrl ?? '');
  const [showLinkEditor, setShowLinkEditor] = useState(false);
  const [linkError, setLinkError] = useState<string | null>(null);
  const [actionBanner, setActionBanner] = useState<string | null>(null);
  const [createdIssueNumbers, setCreatedIssueNumbers] = useState<number[]>([]);
  const [creatingIssueNumber, setCreatingIssueNumber] = useState<number | null>(null);

  useEffect(() => {
    setRepoInput(rally.githubRepoUrl ?? '');
  }, [rally.githubRepoUrl]);

  const githubQuery = useQuery({
    queryKey: ['workspace-github', rally.id],
    queryFn: ({ signal }) => fetchRallyGithub(rally.id, false, signal),
    staleTime: 60_000,
    retry: (failureCount, err) => {
      if (err instanceof ApiError && (err.status === 401 || err.status === 403 || err.status === 404)) {
        return false;
      }
      return failureCount < 1;
    },
  });

  const refreshMutation = useMutation({
    mutationFn: () => fetchRallyGithub(rally.id, true),
    onSuccess: (fresh) => {
      queryClient.setQueryData(['workspace-github', rally.id], fresh);
      setActionBanner('GitHub repository feed refreshed.');
    },
  });

  const linkMutation = useMutation({
    mutationFn: (githubRepoUrl: string | null) => updateRallyGithub(rally.id, { githubRepoUrl }),
    onMutate: () => {
      setActionBanner(null);
      setLinkError(null);
    },
    onSuccess: (updated) => {
      setShowLinkEditor(false);
      queryClient.invalidateQueries({ queryKey: ['workspace-github', rally.id] });
      queryClient.invalidateQueries({ queryKey: ['workspace-overview', rally.id] });
      queryClient.invalidateQueries({ queryKey: ['rally', rally.id] });
      queryClient.invalidateQueries({ queryKey: ['my-rallies'] });
      queryClient.invalidateQueries({ queryKey: ['rallies'] });
      setActionBanner(
        updated.githubRepoUrl
          ? `Linked GitHub repository ${updated.githubRepoUrl}.`
          : 'Unlinked GitHub repository from this Rally.'
      );
    },
    onError: (err) => {
      setLinkError(err instanceof Error ? err.message : 'Could not update GitHub repository.');
    },
  });

  const importIssueMutation = useMutation({
    mutationFn: async (issue: GitHubIssueItem) => {
      setCreatingIssueNumber(issue.number);
      const rawTitle = `#${issue.number}: ${issue.title}`.trim();
      const title = rawTitle.length > 200 ? `${rawTitle.slice(0, 197)}...` : rawTitle;
      const labelsLine = issue.labels.length > 0 ? `Labels: ${issue.labels.join(', ')}\n` : '';
      const description = `Imported from GitHub issue #${issue.number} by @${issue.authorLogin}\n${labelsLine}${issue.htmlUrl}`;
      return createWorkspaceTask(rally.id, {
        title,
        description,
        priority: 'MEDIUM',
        assigneeId: null,
        dueDate: null,
      });
    },
    onMutate: () => {
      setActionBanner(null);
    },
    onSuccess: (_, issue) => {
      setCreatedIssueNumbers((prev) => (prev.includes(issue.number) ? prev : [...prev, issue.number]));
      setActionBanner(`Created Rally task from GitHub issue #${issue.number}.`);
      queryClient.invalidateQueries({ queryKey: ['workspace-tasks', rally.id] });
      queryClient.invalidateQueries({ queryKey: ['workspace-overview', rally.id] });
    },
    onSettled: () => {
      setCreatingIssueNumber(null);
    },
  });

  const handleLinkSubmit = (e: FormEvent) => {
    e.preventDefault();
    const trimmed = repoInput.trim();
    if (!trimmed) {
      setLinkError('Enter a GitHub URL like https://github.com/owner/repo.');
      return;
    }
    if (!GITHUB_INPUT_RE.test(trimmed)) {
      setLinkError('Repository must look like https://github.com/owner/repo or owner/repo.');
      return;
    }
    linkMutation.mutate(trimmed);
  };

  if (githubQuery.isPending) {
    return (
      <div className="card" aria-label="Loading GitHub repository overview">
        <div className="skeleton" style={{ width: '40%', height: 24 }} />
        <div className="skeleton" style={{ width: '75%', height: 16 }} />
        <div className="skeleton" style={{ width: '100%', height: 120 }} />
      </div>
    );
  }

  if (githubQuery.isError) {
    return (
      <ErrorBanner
        title="Could not load GitHub repository integration"
        message={githubQuery.error.message}
        onRetry={() => githubQuery.refetch()}
      />
    );
  }

  const data = githubQuery.data;
  const languageEntries = Object.entries(data.languages ?? {});
  const totalLangBytes = languageEntries.reduce((sum, [, bytes]) => sum + bytes, 0);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      {actionBanner && (
        <div className="alert alert-success" role="status">
          <div style={{ display: 'flex', alignItems: 'center', gap: 12, flexWrap: 'wrap' }}>
            <span>{actionBanner}</span>
            {createdIssueNumbers.length > 0 && (
              <Link to={`/rallies/${rally.id}/workspace/tasks`} className="btn btn-secondary btn-sm">
                Open Tasks Board
              </Link>
            )}
          </div>
          <button
            type="button"
            className="btn-text"
            onClick={() => setActionBanner(null)}
            aria-label="Dismiss notice"
            style={{ color: 'var(--success-ink)' }}
          >
            Dismiss
          </button>
        </div>
      )}

      {(importIssueMutation.error || refreshMutation.error) && (
        <ErrorBanner
          title="GitHub workspace action failed"
          message={(importIssueMutation.error || refreshMutation.error)?.message ?? 'Request failed.'}
        />
      )}

      {!data.linked ? (
        <section className="card" aria-label="Link GitHub repository">
          <EmptyState
            title="No GitHub repository linked yet"
            description={
              isOwner && !isReadOnly
                ? 'Connect your Rally’s GitHub repository to surface recent commits, open pull requests, and convert GitHub issues directly into Rally tasks.'
                : 'The Rally owner has not linked a GitHub repository to this workspace yet.'
            }
          />

          {isOwner && !isReadOnly && (
            <form onSubmit={handleLinkSubmit} noValidate className="gh-link-form">
              <div className="field" style={{ flex: 1 }}>
                <label className="field-label" htmlFor="ws-github-repo-input">
                  GitHub Repository URL
                </label>
                <input
                  id="ws-github-repo-input"
                  type="url"
                  className={`control${linkError ? ' is-error' : ''}`}
                  placeholder="https://github.com/owner/repo"
                  value={repoInput}
                  onChange={(e) => {
                    setRepoInput(e.target.value);
                    setLinkError(null);
                  }}
                />
                {linkError && <span className="field-error">{linkError}</span>}
              </div>
              <button
                type="submit"
                className="btn btn-primary"
                disabled={linkMutation.isPending}
                style={{ alignSelf: 'flex-end' }}
              >
                <FolderGit2 size={15} aria-hidden="true" />
                <span>{linkMutation.isPending ? 'Linking...' : 'Link Repository'}</span>
              </button>
            </form>
          )}
        </section>
      ) : (
        <>
          <section className="card" aria-label="Linked GitHub repository summary">
            <div className="gh-hero-head">
              <div style={{ minWidth: 0 }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                  <FolderGit2 size={18} aria-hidden="true" style={{ color: 'var(--brand-evergreen)' }} />
                  <h2 className="section-h2" style={{ overflowWrap: 'anywhere' }}>
                    {data.fullName ?? data.repoSlug}
                  </h2>
                  {data.accessible && (
                    <span className={`chip ${data.isPrivate ? 'chip-marigold' : 'chip-neutral'}`}>
                      {data.isPrivate ? 'Private' : 'Public'}
                    </span>
                  )}
                  {data.defaultBranch && (
                    <span className="chip chip-neutral">
                      <GitBranch size={12} aria-hidden="true" />
                      <span>{data.defaultBranch}</span>
                    </span>
                  )}
                </div>
                {data.description && (
                  <p style={{ marginTop: 6, color: 'var(--ink-muted)', fontSize: 14.5 }}>
                    {data.description}
                  </p>
                )}
              </div>

              <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                {data.repoUrl && isValidHttpUrl(data.repoUrl) && (
                  <a
                    href={data.repoUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="btn btn-secondary btn-sm"
                  >
                    <span>Open on GitHub</span>
                    <ExternalLink size={13} aria-hidden="true" />
                  </a>
                )}
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={refreshMutation.isPending}
                  onClick={() => refreshMutation.mutate()}
                >
                  <RefreshCw size={13} aria-hidden="true" />
                  <span>{refreshMutation.isPending ? 'Refreshing...' : 'Refresh'}</span>
                </button>
                {isOwner && !isReadOnly && (
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={() => setShowLinkEditor((prev) => !prev)}
                  >
                    {showLinkEditor ? 'Close Settings' : 'Change Repo'}
                  </button>
                )}
              </div>
            </div>

            {data.accessible && (
              <div className="meta-strip">
                <span style={{ display: 'inline-flex', alignItems: 'center', gap: 5 }}>
                  <Star size={14} aria-hidden="true" />
                  <strong>{data.stars}</strong> stars
                </span>
                <span style={{ display: 'inline-flex', alignItems: 'center', gap: 5 }}>
                  <GitFork size={14} aria-hidden="true" />
                  <strong>{data.forks}</strong> forks
                </span>
                <span>
                  <strong>{data.openIssuesCount}</strong> open issues &amp; PRs
                </span>
                {data.pushedAt && (
                  <span>Last push {formatDateTimeShort(data.pushedAt)}</span>
                )}
              </div>
            )}

            {data.accessible && languageEntries.length > 0 && totalLangBytes > 0 && (
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
                {languageEntries.slice(0, 6).map(([lang, bytes]) => {
                  const pct = Math.max(1, Math.round((bytes / totalLangBytes) * 100));
                  return (
                    <span key={lang} className="chip chip-neutral">
                      {lang} · {pct}%
                    </span>
                  );
                })}
              </div>
            )}

            {!data.accessible && (
              <div className="alert alert-error" role="alert">
                <div>
                  <strong>Could not fetch repository activity from GitHub</strong>
                  <p style={{ marginTop: 4 }}>
                    {data.errorMessage || 'GitHub did not return details for this repository.'}
                  </p>
                  {!data.tokenConfigured && (
                    <p style={{ marginTop: 4, fontSize: 13 }}>
                      Public GitHub repositories work without a token, subject to anonymous API
                      rate limits. Configure <code>GITHUB_API_TOKEN</code> on the backend for private
                      repositories and higher limits.
                    </p>
                  )}
                </div>
              </div>
            )}

            {showLinkEditor && isOwner && !isReadOnly && (
              <form
                onSubmit={handleLinkSubmit}
                noValidate
                className="callout-inset"
                style={{ marginTop: 4, display: 'flex', flexDirection: 'column', gap: 10 }}
              >
                <div className="field">
                  <label className="field-label" htmlFor="ws-github-repo-edit">
                    Update Linked GitHub Repository
                  </label>
                  <input
                    id="ws-github-repo-edit"
                    type="url"
                    className={`control${linkError ? ' is-error' : ''}`}
                    placeholder="https://github.com/owner/repo"
                    value={repoInput}
                    onChange={(e) => {
                      setRepoInput(e.target.value);
                      setLinkError(null);
                    }}
                  />
                  {linkError && <span className="field-error">{linkError}</span>}
                </div>
                <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                  <button
                    type="submit"
                    className="btn btn-primary btn-sm"
                    disabled={linkMutation.isPending}
                  >
                    {linkMutation.isPending ? 'Saving...' : 'Save Repository'}
                  </button>
                  <button
                    type="button"
                    className="btn btn-destructive-outline btn-sm"
                    disabled={linkMutation.isPending}
                    onClick={() => linkMutation.mutate(null)}
                  >
                    Unlink Repository
                  </button>
                </div>
              </form>
            )}
          </section>

          {data.accessible && (
            <div className="ws-grid">
              <div className="col-stack">
                <section className="card" aria-label="Open GitHub issues">
                  <div className="card-head">
                    <h3 className="section-h2" style={{ display: 'inline-flex', alignItems: 'center', gap: 7 }}>
                      <CircleDot size={17} aria-hidden="true" />
                      <span>Open Issues</span>
                    </h3>
                    <span className="mono-meta">{data.openIssues.length} SHOWN</span>
                  </div>

                  {data.openIssues.length === 0 ? (
                    <p className="field-hint">No open issues found in this repository.</p>
                  ) : (
                    <div className="gh-list">
                      {data.openIssues.map((issue) => {
                        const imported = createdIssueNumbers.includes(issue.number);
                        const creatingThis =
                          importIssueMutation.isPending && creatingIssueNumber === issue.number;
                        return (
                          <article key={issue.number} className="gh-item-row">
                            <div style={{ minWidth: 0, flex: 1 }}>
                              <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                                <span className="mono-meta">#{issue.number}</span>
                                <a
                                  href={issue.htmlUrl}
                                  target="_blank"
                                  rel="noopener noreferrer"
                                  className="gh-item-title"
                                >
                                  {issue.title}
                                </a>
                              </div>
                              <div className="mono-meta" style={{ marginTop: 4 }}>
                                by @{issue.authorLogin}
                                {issue.createdAt ? ` · ${formatDateTimeShort(issue.createdAt)}` : ''}
                              </div>
                              {issue.labels.length > 0 && (
                                <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', marginTop: 6 }}>
                                  {issue.labels.map((label) => (
                                    <span key={label} className="chip chip-neutral" style={{ fontSize: 11 }}>
                                      {label}
                                    </span>
                                  ))}
                                </div>
                              )}
                            </div>

                            {!isReadOnly && (
                              <button
                                type="button"
                                className="btn btn-secondary btn-sm"
                                disabled={creatingThis || imported}
                                onClick={() => importIssueMutation.mutate(issue)}
                                style={{ flexShrink: 0 }}
                              >
                                <Plus size={13} aria-hidden="true" />
                                <span>
                                  {imported
                                    ? 'Task Created'
                                    : creatingThis
                                      ? 'Creating...'
                                      : 'Create Task'}
                                </span>
                              </button>
                            )}
                          </article>
                        );
                      })}
                    </div>
                  )}
                </section>

                <section className="card" aria-label="Open GitHub pull requests">
                  <div className="card-head">
                    <h3 className="section-h2" style={{ display: 'inline-flex', alignItems: 'center', gap: 7 }}>
                      <GitPullRequest size={17} aria-hidden="true" />
                      <span>Open Pull Requests</span>
                    </h3>
                    <span className="mono-meta">{data.openPullRequests.length} SHOWN</span>
                  </div>

                  {data.openPullRequests.length === 0 ? (
                    <p className="field-hint">No open pull requests right now.</p>
                  ) : (
                    <div className="gh-list">
                      {data.openPullRequests.map((pr) => (
                        <article key={pr.number} className="gh-item-row">
                          <div style={{ minWidth: 0, flex: 1 }}>
                            <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                              <span className="mono-meta">#{pr.number}</span>
                              <a
                                href={pr.htmlUrl}
                                target="_blank"
                                rel="noopener noreferrer"
                                className="gh-item-title"
                              >
                                {pr.title}
                              </a>
                              {pr.draft && (
                                <span className="chip chip-marigold" style={{ fontSize: 11 }}>
                                  Draft
                                </span>
                              )}
                            </div>
                            <div className="mono-meta" style={{ marginTop: 4 }}>
                              by @{pr.authorLogin}
                              {pr.createdAt ? ` · ${formatDateTimeShort(pr.createdAt)}` : ''}
                            </div>
                          </div>
                          <a
                            href={pr.htmlUrl}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="btn-text"
                            style={{ flexShrink: 0 }}
                          >
                            Review <ExternalLink size={12} aria-hidden="true" />
                          </a>
                        </article>
                      ))}
                    </div>
                  )}
                </section>
              </div>

              <div className="col-stack">
                <section className="card" aria-label="Recent GitHub commits">
                  <div className="card-head">
                    <h3 className="section-h2" style={{ display: 'inline-flex', alignItems: 'center', gap: 7 }}>
                      <GitCommitHorizontal size={17} aria-hidden="true" />
                      <span>Recent Commits</span>
                    </h3>
                    <span className="mono-meta">{data.recentCommits.length} SHOWN</span>
                  </div>

                  {data.recentCommits.length === 0 ? (
                    <p className="field-hint">No recent commits returned for this branch.</p>
                  ) : (
                    <div className="gh-list">
                      {data.recentCommits.map((commit) => (
                        <article key={commit.sha} className="gh-item-row">
                          <div style={{ minWidth: 0, flex: 1 }}>
                            <a
                              href={commit.htmlUrl}
                              target="_blank"
                              rel="noopener noreferrer"
                              className="gh-item-title"
                            >
                              {commit.message}
                            </a>
                            <div className="mono-meta" style={{ marginTop: 4 }}>
                              {commit.shortSha} · {commit.authorName}
                              {commit.committedAt ? ` · ${formatDateTimeShort(commit.committedAt)}` : ''}
                            </div>
                          </div>
                        </article>
                      ))}
                    </div>
                  )}
                </section>
              </div>
            </div>
          )}
        </>
      )}
    </div>
  );
}

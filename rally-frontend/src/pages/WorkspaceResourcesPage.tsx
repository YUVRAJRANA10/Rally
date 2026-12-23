import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Download, ExternalLink, Lock, Paperclip } from 'lucide-react';
import { ApiError } from '../api/client';
import {
  addWorkspaceResource,
  deleteWorkspaceResource,
  downloadWorkspaceResource,
  fetchWorkspaceResources,
} from '../api/endpoints';
import type { ResourceResponse } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { FigmaIcon, GitHubIcon, NotionIcon } from '../components/BrandIcons';
import { EmptyState, ErrorBanner } from '../components/Feedback';
import { BuilderAvatar } from '../components/BuilderAvatar';
import { BuilderIdentityLink } from '../components/HandleBadge';
import { ResourceFileUploadButton } from '../components/ImageUploadControl';
import { useWorkspaceOverview } from '../layouts/WorkspaceLayout';
import {
  formatDateShort,
  isValidHttpUrl,
  normalizeFlexibleHttpUrl,
} from '../utils/formatters';
import type { UploadedResourceResult } from '../utils/mediaUpload';
import { inferResourceServiceBadge } from '../utils/resourceLinks';

const TITLE_MAX = 200;
const URL_MAX = 2048;
const DESCRIPTION_MAX = 2000;

function formatFileSize(bytes: number | null | undefined): string | null {
  if (typeof bytes !== 'number' || !Number.isFinite(bytes) || bytes < 0) return null;
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

interface ResourceFormErrors {
  title?: string;
  url?: string;
  description?: string;
}

export function WorkspaceResourcesPage() {
  const { overview } = useWorkspaceOverview();
  const { user, mediaUploadConfigured } = useAuth();
  const queryClient = useQueryClient();

  const { rally } = overview;
  const isOwner = rally.currentUserRole === 'OWNER';
  const isReadOnly = rally.status === 'ARCHIVED' || rally.status === 'CANCELLED';

  const [title, setTitle] = useState('');
  const [url, setUrl] = useState('');
  const [description, setDescription] = useState('');
  const [formErrors, setFormErrors] = useState<ResourceFormErrors>({});
  const [uploadError, setUploadError] = useState<string | null>(null);
  const [uploadedFileNote, setUploadedFileNote] = useState<string | null>(null);
  const [pendingFile, setPendingFile] = useState<UploadedResourceResult | null>(null);
  const [downloadingId, setDownloadingId] = useState<string | null>(null);
  const [downloadError, setDownloadError] = useState<string | null>(null);
  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);
  const [actionBanner, setActionBanner] = useState<string | null>(null);

  const resourcesQuery = useQuery({
    queryKey: ['workspace-resources', rally.id],
    queryFn: ({ signal }) => fetchWorkspaceResources(rally.id, signal),
  });

  const invalidateResourceQueries = () => {
    queryClient.invalidateQueries({ queryKey: ['workspace-resources', rally.id] });
    queryClient.invalidateQueries({ queryKey: ['workspace-overview', rally.id] });
  };

  const addMutation = useMutation({
    mutationFn: () =>
      pendingFile
        ? addWorkspaceResource(rally.id, {
            title: title.trim(),
            url: null,
            description: description.trim() || null,
            filePublicId: pendingFile.publicId,
            fileResourceType:
              pendingFile.resourceType ?? (pendingFile.isImage ? 'image' : 'raw'),
            fileFormat: pendingFile.format ?? null,
            originalFilename: pendingFile.fileName,
            fileSizeBytes: pendingFile.bytes ?? null,
          })
        : addWorkspaceResource(rally.id, {
            title: title.trim(),
            url: normalizeFlexibleHttpUrl(url),
            description: description.trim() || null,
          }),
    onMutate: () => {
      setActionBanner(null);
    },
    onSuccess: (created) => {
      setTitle('');
      setUrl('');
      setDescription('');
      setFormErrors({});
      setPendingFile(null);
      setUploadedFileNote(null);
      setActionBanner(
        created.isFile
          ? `Added private file "${created.title}". Team members can download it directly from this workspace.`
          : `Added resource "${created.title}".`
      );
      invalidateResourceQueries();
    },
    onError: (err) => {
      if (err instanceof ApiError && err.violations.length > 0) {
        const mapped: ResourceFormErrors = {};
        for (const v of err.violations) {
          if (v.field === 'title' || v.field === 'url' || v.field === 'description') {
            mapped[v.field] = v.message;
          }
        }
        setFormErrors(mapped);
      }
    },
  });

  const deleteMutation = useMutation({
    mutationFn: (resourceId: string) => deleteWorkspaceResource(rally.id, resourceId),
    onMutate: () => {
      setActionBanner(null);
    },
    onSuccess: () => {
      setConfirmDeleteId(null);
      setActionBanner('Resource removed.');
      invalidateResourceQueries();
    },
  });

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (isReadOnly) return;
    const errors: ResourceFormErrors = {};

    const trimmedTitle = title.trim();
    const trimmedUrl = url.trim();
    const trimmedDesc = description.trim();

    if (!trimmedTitle) {
      errors.title = 'Resource title is required.';
    } else if (trimmedTitle.length > TITLE_MAX) {
      errors.title = `Title must be at most ${TITLE_MAX} characters.`;
    }

    if (!pendingFile) {
      if (!trimmedUrl) {
        errors.url = 'Resource URL is required.';
      } else {
        const normalized = normalizeFlexibleHttpUrl(trimmedUrl);
        if (normalized.length > URL_MAX) {
          errors.url = `URL must be at most ${URL_MAX} characters.`;
        } else if (!isValidHttpUrl(normalized)) {
          errors.url =
            'Enter a valid web link (e.g. https://figma.com/file/... or github.com/org/repo).';
        }
      }
    }

    if (trimmedDesc.length > DESCRIPTION_MAX) {
      errors.description = `Description must be at most ${DESCRIPTION_MAX} characters.`;
    }

    if (Object.keys(errors).length > 0) {
      setFormErrors(errors);
      return;
    }

    addMutation.mutate();
  };

  const handleDownload = async (res: ResourceResponse) => {
    setDownloadError(null);
    setDownloadingId(res.id);
    try {
      await downloadWorkspaceResource(rally.id, res.id, res.fileName ?? res.title);
    } catch (err) {
      setDownloadError(
        err instanceof Error ? err.message : 'Unable to download this file right now.'
      );
    } finally {
      setDownloadingId((curr) => (curr === res.id ? null : curr));
    }
  };

  const resources = resourcesQuery.data ?? [];
  const mutationError = addMutation.error || deleteMutation.error;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      {actionBanner && (
        <div className="alert alert-success" role="status">
          <span>{actionBanner}</span>
          <button
            type="button"
            className="btn-text"
            onClick={() => setActionBanner(null)}
            aria-label="Dismiss message"
            style={{ color: 'var(--success-ink)' }}
          >
            Dismiss
          </button>
        </div>
      )}

      {mutationError && (
        <ErrorBanner title="Could not update resources" message={mutationError.message} />
      )}

      {downloadError && (
        <div className="alert alert-error" role="alert">
          <span>{downloadError}</span>
          <button
            type="button"
            className="btn-text"
            onClick={() => setDownloadError(null)}
            aria-label="Dismiss download error"
          >
            Dismiss
          </button>
        </div>
      )}

      <div className="resources-layout">
        <section className="resource-list" aria-label="Shared resources">
          {resourcesQuery.isPending && (
            <>
              {[1, 2].map((n) => (
                <div key={n} className="card">
                  <div className="skeleton" style={{ width: '65%', height: 22 }} />
                  <div className="skeleton" style={{ width: '85%', height: 14 }} />
                  <div className="skeleton" style={{ width: '100%', height: 40 }} />
                </div>
              ))}
            </>
          )}

          {resourcesQuery.isError && (
            <ErrorBanner
              title="Could not load resources"
              message={resourcesQuery.error.message}
              onRetry={() => resourcesQuery.refetch()}
            />
          )}

          {resourcesQuery.data && resources.length === 0 && (
            <EmptyState
              title="No shared resources yet"
              description="Add a link to your team's repository, design files, or project notes so everyone can find it in one place."
            />
          )}

          {resourcesQuery.data &&
            resources.map((res) => {
              const canDelete = !isReadOnly && (isOwner || res.addedBy === user?.id);
              const isConfirming = confirmDeleteId === res.id;
              const isPrivateFile = Boolean(res.isFile);
              const validHref = !isPrivateFile && Boolean(res.url) && isValidHttpUrl(res.url!);
              const serviceBadge = inferResourceServiceBadge(res.url, res.fileName, isPrivateFile);
              const sizeLabel = formatFileSize(res.fileSizeBytes);
              const isDownloadingThis = downloadingId === res.id;

              return (
                <article key={res.id} className="card">
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 12 }}>
                    <div style={{ minWidth: 0 }}>
                      <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                        <span className={`chip ${serviceBadge.chipClass}`} style={{ fontSize: 11 }}>
                          {serviceBadge.label === 'GitHub' ? (
                            <GitHubIcon size={12} />
                          ) : serviceBadge.label === 'Figma' ? (
                            <FigmaIcon size={12} />
                          ) : serviceBadge.label === 'Notion' ? (
                            <NotionIcon size={12} />
                          ) : isPrivateFile ? (
                            <Paperclip size={11} aria-hidden="true" />
                          ) : null}
                          <span>{serviceBadge.label}</span>
                        </span>
                        <h2 className="section-h2" style={{ fontSize: 20, overflowWrap: 'anywhere' }}>
                          {res.title}
                        </h2>
                      </div>
                      {isPrivateFile ? (
                        <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap', marginTop: 8 }}>
                          <span className="mono-meta" style={{ display: 'inline-flex', alignItems: 'center', gap: 5 }}>
                            <Lock size={12} aria-hidden="true" />
                            <span>
                              {res.fileName || 'Workspace file'}
                              {sizeLabel ? ` · ${sizeLabel}` : ''} · Shared team file
                            </span>
                          </span>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            disabled={isDownloadingThis}
                            onClick={() => void handleDownload(res)}
                          >
                            <Download size={14} aria-hidden="true" />
                            <span>{isDownloadingThis ? 'Downloading...' : 'Download File'}</span>
                          </button>
                        </div>
                      ) : validHref && res.url ? (
                        <a
                          href={res.url}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="resource-url"
                          style={{ display: 'inline-flex', alignItems: 'center', gap: 5, marginTop: 4 }}
                        >
                          <span>{res.url}</span>
                          <ExternalLink size={12} aria-hidden="true" style={{ flexShrink: 0 }} />
                        </a>
                      ) : (
                        <span className="mono-meta">{res.url}</span>
                      )}
                    </div>

                    {canDelete && !isConfirming && (
                      <button
                        type="button"
                        className="btn-text"
                        style={{ color: 'var(--destructive)', flexShrink: 0 }}
                        onClick={() => setConfirmDeleteId(res.id)}
                      >
                        Delete
                      </button>
                    )}
                  </div>

                  {res.description && (
                    <p style={{ fontSize: 14, color: 'var(--ink-muted)', whiteSpace: 'pre-wrap' }}>
                      {res.description}
                    </p>
                  )}

                  {isConfirming && (
                    <div className="confirm-box" role="alert">
                      <span className="confirm-text">
                        Remove this resource link? Team members will no longer see it here.
                      </span>
                      <div style={{ display: 'flex', gap: 8 }}>
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          disabled={deleteMutation.isPending}
                          onClick={() => setConfirmDeleteId(null)}
                        >
                          Cancel
                        </button>
                        <button
                          type="button"
                          className="btn btn-destructive-outline btn-sm"
                          disabled={deleteMutation.isPending}
                          onClick={() => deleteMutation.mutate(res.id)}
                        >
                          {deleteMutation.isPending ? 'Removing...' : 'Confirm Remove'}
                        </button>
                      </div>
                    </div>
                  )}

                  <div
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      gap: 12,
                      flexWrap: 'wrap',
                      paddingTop: 10,
                      borderTop: '1px solid var(--border-subtle)',
                    }}
                  >
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: 12.5, color: 'var(--ink-muted)' }}>
                      <BuilderAvatar
                        displayName={res.addedByDisplayName}
                        avatarUrl={res.addedByAvatarUrl}
                        size="sm"
                      />
                      <span>
                        Added by{' '}
                        <BuilderIdentityLink
                          userId={res.addedBy}
                          displayName={res.addedByDisplayName}
                          username={res.addedByUsername}
                        />
                      </span>
                    </div>
                    <span className="mono-meta">{formatDateShort(res.createdAt)}</span>
                  </div>
                </article>
              );
            })}
        </section>

        <aside className="card" aria-label="Add a resource">
          <div>
            <h2 className="section-h2">Add Resource</h2>
            <p className="field-hint" style={{ marginTop: 4 }}>
              {isReadOnly
                ? `This Rally is ${rally.status.toLowerCase()}. New resources cannot be added.`
                : 'Share a project web link or upload a private workspace file for download by team members.'}
            </p>
          </div>

          {uploadError && (
            <div className="alert alert-error" role="alert">
              <span>{uploadError}</span>
              <button
                type="button"
                className="btn-text"
                onClick={() => setUploadError(null)}
                aria-label="Dismiss upload error"
              >
                Dismiss
              </button>
            </div>
          )}

          {!isReadOnly && mediaUploadConfigured && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8, flexWrap: 'wrap' }}>
                <span className="field-hint">Upload private file:</span>
                <ResourceFileUploadButton
                  rallyId={rally.id}
                  label="Upload File or Image"
                  onFileUploaded={(uploaded) => {
                    setPendingFile(uploaded);
                    setUrl('');
                    if (!title.trim()) {
                      setTitle(uploaded.fileName.slice(0, TITLE_MAX));
                    }
                    setUploadError(null);
                    setUploadedFileNote(
                      `Uploaded "${uploaded.fileName}" privately. Click Save Private File below to share it cleanly for member download only.`
                    );
                    setFormErrors((prev) => ({ ...prev, url: undefined }));
                  }}
                  onError={(msg) => {
                    setUploadedFileNote(null);
                    setUploadError(msg);
                  }}
                />
              </div>
              <span className="field-hint" style={{ fontSize: 12 }}>
                PDF, Word, Slides, Excel, TXT/MD/CSV/JSON, ZIP, or images (max 5 MB, members-only download).
              </span>
            </div>
          )}

          {uploadedFileNote && (
            <div className="alert alert-success" role="status">
              <span>{uploadedFileNote}</span>
              <button
                type="button"
                className="btn-text"
                onClick={() => setUploadedFileNote(null)}
                aria-label="Dismiss upload notice"
                style={{ color: 'var(--success-ink)' }}
              >
                Dismiss
              </button>
            </div>
          )}

          <form onSubmit={handleSubmit} noValidate style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            <div className="field">
              <div className="label-row">
                <label htmlFor="res-title" className="field-label">
                  Title
                </label>
                <span className="mono-meta">
                  {title.trim().length}/{TITLE_MAX}
                </span>
              </div>
              <input
                id="res-title"
                type="text"
                maxLength={TITLE_MAX + 20}
                disabled={isReadOnly}
                className={`control${formErrors.title ? ' is-error' : ''}`}
                value={title}
                onChange={(e) => {
                  setTitle(e.target.value);
                  setFormErrors((prev) => ({ ...prev, title: undefined }));
                }}
                placeholder="e.g., Repository & API Docs"
                aria-invalid={Boolean(formErrors.title)}
                required
              />
              {formErrors.title && <span className="field-error">{formErrors.title}</span>}
            </div>

            {pendingFile ? (
              <div className="callout-inset" aria-label="Attached private file">
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: 8, minWidth: 0 }}>
                    <Paperclip size={15} aria-hidden="true" style={{ color: 'var(--brand-evergreen)', flexShrink: 0 }} />
                    <div style={{ minWidth: 0 }}>
                      <strong style={{ fontSize: 13.5, overflowWrap: 'anywhere' }}>
                        {pendingFile.fileName}
                      </strong>
                      <div className="field-hint" style={{ fontSize: 12 }}>
                        {formatFileSize(pendingFile.bytes) ?? 'Ready'} · Private download-only (raw URL hidden)
                      </div>
                    </div>
                  </div>
                  <button
                    type="button"
                    className="btn-text"
                    onClick={() => {
                      setPendingFile(null);
                      setUploadedFileNote(null);
                    }}
                  >
                    Clear
                  </button>
                </div>
              </div>
            ) : (
              <div className="field">
                <div className="label-row">
                  <label htmlFor="res-url" className="field-label">
                    URL
                  </label>
                  <span className="mono-meta">max {URL_MAX}</span>
                </div>
                <input
                  id="res-url"
                  type="text"
                  disabled={isReadOnly}
                  className={`control${formErrors.url ? ' is-error' : ''}`}
                  value={url}
                  onChange={(e) => {
                    setUrl(e.target.value);
                    setFormErrors((prev) => ({ ...prev, url: undefined }));
                  }}
                  placeholder="https://figma.com/... or figma.com/..."
                  aria-invalid={Boolean(formErrors.url)}
                  required
                />
                {formErrors.url && <span className="field-error">{formErrors.url}</span>}
              </div>
            )}

            <div className="field">
              <div className="label-row">
                <label htmlFor="res-description" className="field-label">
                  Description (optional)
                </label>
                <span className="mono-meta">
                  {description.trim().length}/{DESCRIPTION_MAX}
                </span>
              </div>
              <textarea
                id="res-description"
                rows={3}
                disabled={isReadOnly}
                className={`control${formErrors.description ? ' is-error' : ''}`}
                value={description}
                onChange={(e) => {
                  setDescription(e.target.value);
                  setFormErrors((prev) => ({ ...prev, description: undefined }));
                }}
                placeholder="What should teammates look for in this link?"
                aria-invalid={Boolean(formErrors.description)}
              />
              {formErrors.description && (
                <span className="field-error">{formErrors.description}</span>
              )}
            </div>

            <button
              type="submit"
              className="btn btn-primary btn-block"
              disabled={isReadOnly || addMutation.isPending}
            >
              {isReadOnly
                ? 'Workspace Read-Only'
                : addMutation.isPending
                  ? pendingFile
                    ? 'Saving File...'
                    : 'Adding Resource...'
                  : pendingFile
                    ? 'Save Private File'
                    : 'Add Resource Link'}
            </button>
          </form>
        </aside>
      </div>
    </div>
  );
}

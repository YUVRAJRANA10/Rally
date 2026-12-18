import { useMemo, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, CheckCircle2 } from 'lucide-react';
import { Link, useNavigate, useParams } from 'react-router';
import { ApiError } from '../api/client';
import { fetchRallyDetail, fetchSkills, updateRally } from '../api/endpoints';
import type { UpdateRallyRequest } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { CategoryChip, RallyStatusChip, RecruitmentChip } from '../components/Chips';
import { ErrorBanner } from '../components/Feedback';
import { RallyForm, type RallyFormValues } from '../components/RallyForm';
import { isoToLocalDateTimeInput } from '../utils/formatters';

export function EditRallyPage() {
  const { rallyId = '' } = useParams<{ rallyId: string }>();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { isAuthenticated, isInitializing } = useAuth();

  const [isDirty, setIsDirty] = useState(false);
  const [savedNotice, setSavedNotice] = useState<string | null>(null);

  const rallyQuery = useQuery({
    queryKey: ['rally', rallyId, isAuthenticated],
    queryFn: ({ signal }) => fetchRallyDetail(rallyId, signal),
    enabled: Boolean(rallyId) && !isInitializing,
    retry: (failureCount, err) => {
      if (err instanceof ApiError && (err.status === 401 || err.status === 403 || err.status === 404)) {
        return false;
      }
      return failureCount < 1;
    },
  });

  const skillsQuery = useQuery({
    queryKey: ['skills'],
    queryFn: ({ signal }) => fetchSkills(undefined, signal),
    staleTime: 5 * 60_000,
  });

  const initialValues: RallyFormValues | null = useMemo(() => {
    const rally = rallyQuery.data;
    if (!rally) return null;
    return {
      title: rally.title,
      description: rally.description,
      category: rally.category,
      maxMembers: String(rally.maxMembers),
      recruitmentDeadline: isoToLocalDateTimeInput(rally.recruitmentDeadline),
      projectDeadline: isoToLocalDateTimeInput(rally.projectDeadline),
      isPublic: rally.isPublic,
      logoUrl: rally.logoUrl ?? '',
      githubRepoUrl: rally.githubRepoUrl ?? '',
      mediaItems: (rally.mediaItems ?? []).map((item) => ({
        clientId: item.id,
        imageUrl: item.imageUrl,
        caption: item.caption ?? '',
      })),
      openRoles: rally.openRoles.map((role) => ({
        clientId: role.id,
        title: role.title,
        description: role.description ?? '',
        slotsTotal: String(role.slotsTotal),
        slotsFilled: role.slotsFilled,
        requiredSkillIds: role.requiredSkills.map((s) => s.id),
      })),
    };
  }, [rallyQuery.data]);

  const updateMutation = useMutation({
    mutationFn: (payload: UpdateRallyRequest) => updateRally(rallyId, payload),
    onMutate: () => {
      setSavedNotice(null);
    },
    onSuccess: (updated) => {
      queryClient.setQueryData(['rally', rallyId, true], updated);
      queryClient.invalidateQueries({ queryKey: ['my-rallies'] });
      queryClient.invalidateQueries({ queryKey: ['rallies'] });
      setIsDirty(false);
      setSavedNotice('Your Rally changes have been saved.');
      window.scrollTo({ top: 0, behavior: 'smooth' });
    },
  });

  if (isInitializing || rallyQuery.isPending) {
    return (
      <div className="container" style={{ maxWidth: 960, paddingTop: 28, paddingBottom: 56 }}>
        <div className="skeleton" style={{ width: 150, height: 18, marginBottom: 16 }} />
        <div className="skeleton" style={{ width: 280, height: 34, marginBottom: 24 }} />
        <div className="card">
          <div className="skeleton" style={{ width: '40%', height: 22 }} />
          <div className="skeleton" style={{ width: '100%', height: 42 }} />
          <div className="skeleton" style={{ width: '100%', height: 110 }} />
        </div>
      </div>
    );
  }

  if (rallyQuery.isError) {
    const err = rallyQuery.error;
    const apiErr = err instanceof ApiError ? err : null;

    return (
      <div className="container" style={{ maxWidth: 960, paddingTop: 32, paddingBottom: 56 }}>
        <Link to="/my-rallies" className="back-link" style={{ marginBottom: 16 }}>
          <ArrowLeft size={15} aria-hidden="true" />
          Back to My Rallies
        </Link>
        <ErrorBanner
          title={apiErr?.status === 404 ? 'Rally not found' : 'Could not load Rally for editing'}
          message={err.message}
          onRetry={
            apiErr && (apiErr.status === 401 || apiErr.status === 403 || apiErr.status === 404)
              ? undefined
              : () => rallyQuery.refetch()
          }
        />
      </div>
    );
  }

  const rally = rallyQuery.data;
  if (!rally || !initialValues) return null;

  if (rally.currentUserRole !== 'OWNER') {
    return (
      <div className="container" style={{ maxWidth: 960, paddingTop: 32, paddingBottom: 56 }}>
        <Link to={`/rallies/${rally.id}`} className="back-link" style={{ marginBottom: 16 }}>
          <ArrowLeft size={15} aria-hidden="true" />
          Back to Rally Detail
        </Link>
        <div className="card" style={{ maxWidth: 620 }}>
          <h1 className="page-title" style={{ fontSize: 30 }}>
            Owner access required
          </h1>
          <p style={{ color: 'var(--ink-muted)' }}>
            Only the organizer who created this Rally can edit its details, deadlines, or open
            roles.
          </p>
          <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
            <Link to={`/rallies/${rally.id}`} className="btn btn-primary btn-sm">
              View Rally Detail
            </Link>
            <Link to="/my-rallies" className="btn btn-secondary btn-sm">
              Back to My Rallies
            </Link>
          </div>
        </div>
      </div>
    );
  }

  const isArchived = rally.status === 'ARCHIVED';

  return (
    <div className="container" style={{ maxWidth: 960 }}>
      <div className="page-head">
        <div>
          <Link to="/my-rallies" className="back-link" style={{ marginBottom: 8 }}>
            <ArrowLeft size={15} aria-hidden="true" />
            Back to My Rallies
          </Link>
          <h1 className="page-title">Edit Rally</h1>
          <p className="page-sub">
            Update details, capacity, deadlines, visibility, or open roles for{' '}
            <strong>{rally.title}</strong>.
          </p>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
          <CategoryChip category={rally.category} />
          <RallyStatusChip status={rally.status} />
          <RecruitmentChip status={rally.recruitmentStatus} />
          {isDirty && <span className="chip chip-marigold">Unsaved changes</span>}
        </div>
      </div>

      {savedNotice && (
        <div className="alert alert-success" role="status" style={{ marginBottom: 20 }}>
          <div>
            <strong style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
              <CheckCircle2 size={16} aria-hidden="true" />
              {savedNotice}
            </strong>
            <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', marginTop: 10 }}>
              <Link to={`/rallies/${rally.id}`} className="btn btn-primary btn-sm">
                View Rally Detail
              </Link>
              <Link to="/my-rallies" className="btn btn-secondary btn-sm">
                Back to My Rallies
              </Link>
            </div>
          </div>
          <button
            type="button"
            className="btn-text"
            onClick={() => setSavedNotice(null)}
            aria-label="Dismiss saved message"
          >
            Dismiss
          </button>
        </div>
      )}

      {isArchived && (
        <div className="alert alert-info" role="status" style={{ marginBottom: 20 }}>
          <span>
            This Rally is archived. Archived Rallies cannot be modified.
          </span>
        </div>
      )}

      <RallyForm
        mode="edit"
        rallyId={rally.id}
        initialValues={initialValues}
        currentMemberCount={rally.currentMemberCount}
        isArchived={isArchived}
        skills={skillsQuery.data ?? []}
        skillsLoading={skillsQuery.isPending}
        skillsError={skillsQuery.isError ? skillsQuery.error.message : null}
        onSkillCreated={() => queryClient.invalidateQueries({ queryKey: ['skills'] })}
        isSubmitting={updateMutation.isPending}
        serverError={updateMutation.error}
        onDirtyChange={setIsDirty}
        onSubmit={(payload) => updateMutation.mutate(payload)}
        onCancel={() => navigate(`/rallies/${rally.id}`)}
        cancelLabel="Back to Rally"
      />
    </div>
  );
}

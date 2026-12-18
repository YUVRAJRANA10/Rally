import { useMemo } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft } from 'lucide-react';
import { Link, useNavigate } from 'react-router';
import { createRally, fetchSkills } from '../api/endpoints';
import type { CreateRallyRequest } from '../api/types';
import { RallyForm, type RallyFormValues } from '../components/RallyForm';

const INITIAL_CREATE_VALUES: RallyFormValues = {
  title: '',
  description: '',
  category: 'OPEN_SOURCE',
  maxMembers: '5',
  recruitmentDeadline: '',
  projectDeadline: '',
  isPublic: true,
  logoUrl: '',
  githubRepoUrl: '',
  mediaItems: [],
  openRoles: [],
};

export function CreateRallyPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const skillsQuery = useQuery({
    queryKey: ['skills'],
    queryFn: ({ signal }) => fetchSkills(undefined, signal),
    staleTime: 5 * 60_000,
  });

  const initialValues = useMemo(() => INITIAL_CREATE_VALUES, []);

  const createMutation = useMutation({
    mutationFn: (payload: CreateRallyRequest) => createRally(payload),
    onSuccess: (created) => {
      queryClient.setQueryData(['rally', created.id, true], created);
      queryClient.invalidateQueries({ queryKey: ['my-rallies'] });
      queryClient.invalidateQueries({ queryKey: ['rallies'] });
      navigate(`/rallies/${created.id}`, {
        replace: true,
        state: {
          notice: 'Rally created! Your new Rally is now listed in My Rallies.',
        },
      });
    },
  });

  return (
    <div className="container" style={{ maxWidth: 960 }}>
      <div className="page-head">
        <div>
          <Link to="/my-rallies" className="back-link" style={{ marginBottom: 8 }}>
            <ArrowLeft size={15} aria-hidden="true" />
            Back to My Rallies
          </Link>
          <h1 className="page-title">Start a Rally</h1>
          <p className="page-sub">
            Describe your project, set team capacity and deadlines, and add open roles for
            collaborators.
          </p>
        </div>
      </div>

      <RallyForm
        mode="create"
        initialValues={initialValues}
        currentMemberCount={1}
        skills={skillsQuery.data ?? []}
        skillsLoading={skillsQuery.isPending}
        skillsError={skillsQuery.isError ? skillsQuery.error.message : null}
        onSkillCreated={() => queryClient.invalidateQueries({ queryKey: ['skills'] })}
        isSubmitting={createMutation.isPending}
        serverError={createMutation.error}
        onSubmit={(payload) => createMutation.mutate(payload)}
        onCancel={() => navigate('/my-rallies')}
        cancelLabel="Cancel"
      />
    </div>
  );
}

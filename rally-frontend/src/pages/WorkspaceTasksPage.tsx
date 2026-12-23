import { useRef, useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ExternalLink, GitBranch, Plus } from 'lucide-react';
import { ApiError } from '../api/client';
import {
  createWorkspaceTask,
  deleteWorkspaceTask,
  fetchWorkspaceTasks,
  updateWorkspaceTask,
  updateWorkspaceTaskStatus,
} from '../api/endpoints';
import type { TaskPriority, TaskResponse, TaskStatus } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { TaskPriorityChip } from '../components/Chips';
import { EmptyState, ErrorBanner } from '../components/Feedback';
import { useWorkspaceOverview } from '../layouts/WorkspaceLayout';
import {
  TASK_PRIORITY_OPTIONS,
  TASK_STATUS_OPTIONS,
  formatDateShort,
  isoToLocalDateTimeInput,
  isValidHttpUrl,
  localDateTimeInputToIso,
} from '../utils/formatters';

const TITLE_MAX = 200;
const DESCRIPTION_MAX = 5000;

interface TaskFormErrors {
  title?: string;
  description?: string;
  dueDate?: string;
  assigneeId?: string;
}

export function WorkspaceTasksPage() {
  const { overview } = useWorkspaceOverview();
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const { rally, members } = overview;
  const isOwner = rally.currentUserRole === 'OWNER';
  const isReadOnly = rally.status === 'ARCHIVED' || rally.status === 'CANCELLED';

  const [assigneeFilter, setAssigneeFilter] = useState('');
  const [priorityFilter, setPriorityFilter] = useState<TaskPriority | ''>('');
  const [taskSearch, setTaskSearch] = useState('');
  const [editingTask, setEditingTask] = useState<TaskResponse | null>(null);
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [priority, setPriority] = useState<TaskPriority>('MEDIUM');
  const [assigneeId, setAssigneeId] = useState('');
  const [dueDate, setDueDate] = useState('');
  const [formErrors, setFormErrors] = useState<TaskFormErrors>({});
  const [actionBanner, setActionBanner] = useState<string | null>(null);
  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);

  const formSectionRef = useRef<HTMLElement | null>(null);
  const titleInputRef = useRef<HTMLInputElement | null>(null);

  const tasksQuery = useQuery({
    queryKey: ['workspace-tasks', rally.id, assigneeFilter],
    queryFn: ({ signal }) =>
      fetchWorkspaceTasks(rally.id, { assigneeId: assigneeFilter || undefined }, signal),
  });

  const invalidateTaskQueries = () => {
    queryClient.invalidateQueries({ queryKey: ['workspace-tasks', rally.id] });
    queryClient.invalidateQueries({ queryKey: ['workspace-overview', rally.id] });
  };

  const resetForm = () => {
    setEditingTask(null);
    setTitle('');
    setDescription('');
    setPriority('MEDIUM');
    setAssigneeId('');
    setDueDate('');
    setFormErrors({});
  };

  const applyApiViolations = (err: Error) => {
    if (err instanceof ApiError && err.violations.length > 0) {
      const next: TaskFormErrors = {};
      for (const v of err.violations) {
        if (v.field === 'title' || v.field === 'description' || v.field === 'dueDate' || v.field === 'assigneeId') {
          next[v.field] = v.message;
        }
      }
      setFormErrors(next);
    }
  };

  const saveTaskMutation = useMutation({
    mutationFn: async () => {
      const dueIso = localDateTimeInputToIso(dueDate);
      const payload = {
        title: title.trim(),
        description: description.trim() || null,
        priority,
        assigneeId: assigneeId || null,
        dueDate: dueIso,
      };
      if (editingTask) {
        return updateWorkspaceTask(rally.id, editingTask.id, payload);
      }
      return createWorkspaceTask(rally.id, payload);
    },
    onMutate: () => {
      setActionBanner(null);
    },
    onSuccess: (saved) => {
      const wasEditing = Boolean(editingTask);
      resetForm();
      invalidateTaskQueries();
      setActionBanner(
        wasEditing ? `Updated task "${saved.title}".` : `Created task "${saved.title}".`
      );
    },
    onError: (err) => {
      applyApiViolations(err);
    },
  });

  const statusMutation = useMutation({
    mutationFn: ({ taskId, status }: { taskId: string; status: TaskStatus }) =>
      updateWorkspaceTaskStatus(rally.id, taskId, status),
    onMutate: () => {
      setActionBanner(null);
    },
    onSuccess: () => {
      invalidateTaskQueries();
    },
  });

  const deleteMutation = useMutation({
    mutationFn: (taskId: string) => deleteWorkspaceTask(rally.id, taskId),
    onMutate: () => {
      setActionBanner(null);
    },
    onSuccess: (_void, deletedTaskId) => {
      if (editingTask?.id === deletedTaskId) {
        resetForm();
      }
      setConfirmDeleteId(null);
      setActionBanner('Task deleted.');
      invalidateTaskQueries();
    },
  });

  const startEditingTask = (task: TaskResponse) => {
    setEditingTask(task);
    setTitle(task.title);
    setDescription(task.description ?? '');
    setPriority(task.priority);
    setAssigneeId(task.assigneeId ?? '');
    setDueDate(isoToLocalDateTimeInput(task.dueDate));
    setFormErrors({});
    saveTaskMutation.reset();
    formSectionRef.current?.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    titleInputRef.current?.focus();
  };

  const jumpToCreate = () => {
    resetForm();
    saveTaskMutation.reset();
    formSectionRef.current?.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    titleInputRef.current?.focus();
  };

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (isReadOnly) return;
    const errors: TaskFormErrors = {};
    const trimmedTitle = title.trim();
    const trimmedDesc = description.trim();

    if (!trimmedTitle) {
      errors.title = 'Task title is required.';
    } else if (trimmedTitle.length > TITLE_MAX) {
      errors.title = `Title must be at most ${TITLE_MAX} characters.`;
    }

    if (trimmedDesc.length > DESCRIPTION_MAX) {
      errors.description = `Description must be at most ${DESCRIPTION_MAX} characters.`;
    }

    if (dueDate.trim() && !localDateTimeInputToIso(dueDate)) {
      errors.dueDate = 'Enter a valid due date and time.';
    }

    if (Object.keys(errors).length > 0) {
      setFormErrors(errors);
      return;
    }

    saveTaskMutation.mutate();
  };

  const rawTasks = tasksQuery.data ?? [];
  const normalizedSearch = taskSearch.trim().toLowerCase();
  const tasks = rawTasks.filter((t) => {
    if (priorityFilter && t.priority !== priorityFilter) {
      return false;
    }
    if (
      normalizedSearch &&
      !t.title.toLowerCase().includes(normalizedSearch) &&
      !(t.description ?? '').toLowerCase().includes(normalizedSearch)
    ) {
      return false;
    }
    return true;
  });
  const hasAnyTaskFilter = Boolean(assigneeFilter || priorityFilter || normalizedSearch);
  const mutationError = saveTaskMutation.error || statusMutation.error || deleteMutation.error;

  const grouped: Record<TaskStatus, TaskResponse[]> = {
    TODO: tasks.filter((t) => t.status === 'TODO'),
    IN_PROGRESS: tasks.filter((t) => t.status === 'IN_PROGRESS'),
    DONE: tasks.filter((t) => t.status === 'DONE'),
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18, paddingBottom: 48 }}>
      <div className="tasks-toolbar">
        <div className="tasks-filter-group">
          <input
            type="search"
            className="control"
            style={{ width: 200 }}
            aria-label="Search tasks"
            placeholder="Search tasks..."
            value={taskSearch}
            onChange={(e) => setTaskSearch(e.target.value)}
          />
          <select
            id="tasks-assignee-filter"
            aria-label="Filter by assignee"
            className="status-select"
            value={assigneeFilter}
            onChange={(e) => setAssigneeFilter(e.target.value)}
          >
            <option value="">All members</option>
            {members.map((m) => (
              <option key={m.userId} value={m.userId}>
                {m.displayName}
              </option>
            ))}
          </select>
          <select
            id="tasks-priority-filter"
            aria-label="Filter by priority"
            className="status-select"
            value={priorityFilter}
            onChange={(e) => setPriorityFilter(e.target.value as TaskPriority | '')}
          >
            <option value="">All priorities</option>
            {TASK_PRIORITY_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
          {hasAnyTaskFilter && (
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => {
                setAssigneeFilter('');
                setPriorityFilter('');
                setTaskSearch('');
              }}
            >
              Clear filters
            </button>
          )}
        </div>

        {!isReadOnly && (
          <button type="button" className="btn btn-primary btn-sm" onClick={jumpToCreate}>
            <Plus size={15} aria-hidden="true" />
            <span>Create Task</span>
          </button>
        )}
      </div>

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
        <ErrorBanner title="Could not update tasks" message={mutationError.message} />
      )}

      {tasksQuery.isPending && (
        <div className="tasks-board" aria-label="Loading tasks">
          {[1, 2, 3].map((col) => (
            <div key={col} className="status-col">
              <div className="skeleton" style={{ width: '50%', height: 22 }} />
              <div className="task-card">
                <div className="skeleton" style={{ width: '75%', height: 18 }} />
                <div className="skeleton" style={{ width: '100%', height: 34 }} />
              </div>
            </div>
          ))}
        </div>
      )}

      {tasksQuery.isError && (
        <ErrorBanner
          title="Could not load workspace tasks"
          message={tasksQuery.error.message}
          onRetry={() => tasksQuery.refetch()}
        />
      )}

      {tasksQuery.data && tasks.length === 0 && (
        <EmptyState
          title={hasAnyTaskFilter ? 'No tasks match these filters' : 'No workspace tasks yet'}
          description={
            hasAnyTaskFilter
              ? 'Clear or adjust your search, assignee, or priority filters to view all tasks.'
              : 'Create your first task below to break down the work with your teammates.'
          }
          action={
            hasAnyTaskFilter ? (
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => {
                  setAssigneeFilter('');
                  setPriorityFilter('');
                  setTaskSearch('');
                }}
              >
                Show All Tasks
              </button>
            ) : undefined
          }
        />
      )}

      {tasksQuery.data && tasks.length > 0 && (
        <section className="tasks-board" aria-label="Workspace tasks board">
          {TASK_STATUS_OPTIONS.map((col) => {
            const colTasks = grouped[col.value];
            return (
              <div key={col.value} className="status-col">
                <div className="col-head">
                  <h2 className="col-title">{col.label}</h2>
                  <span className="chip chip-neutral">{colTasks.length}</span>
                </div>

                {colTasks.length === 0 ? (
                  <p className="field-hint" style={{ padding: '8px 4px' }}>
                    No tasks in {col.label}.
                  </p>
                ) : (
                  colTasks.map((task) => {
                    const canDelete = !isReadOnly && (isOwner || task.createdBy === user?.id);
                    const isConfirmingDelete = confirmDeleteId === task.id;
                    const isUpdatingStatus =
                      statusMutation.isPending && statusMutation.variables?.taskId === task.id;

                    return (
                      <article key={task.id} className="task-card">
                        <div className="task-top">
                          <h3 className="task-title">{task.title}</h3>
                          <TaskPriorityChip priority={task.priority} />
                        </div>

                        {(task.githubIssueNumber != null || task.githubPrNumber != null || task.githubUrl) && (
                          <div className="task-github-strip">
                            <span
                              className={`chip ${
                                task.githubState === 'closed' || task.githubState === 'merged'
                                  ? 'chip-evergreen'
                                  : 'chip-amber'
                              }`}
                              style={{ fontSize: 11 }}
                            >
                              <GitBranch size={11} aria-hidden="true" />
                              <span>
                                {task.githubPrNumber != null
                                  ? `GitHub PR #${task.githubPrNumber}`
                                  : task.githubIssueNumber != null
                                    ? `GitHub #${task.githubIssueNumber}`
                                    : 'GitHub'}
                                {task.githubState
                                  ? ` · ${task.githubState.charAt(0).toUpperCase()}${task.githubState.slice(1)}`
                                  : ''}
                              </span>
                            </span>
                            {task.githubUrl && isValidHttpUrl(task.githubUrl) && (
                              <a
                                href={task.githubUrl}
                                target="_blank"
                                rel="noopener noreferrer"
                                className="resource-url"
                                style={{ display: 'inline-flex', alignItems: 'center', gap: 4, fontSize: 12 }}
                              >
                                <span>Open on GitHub</span>
                                <ExternalLink size={11} aria-hidden="true" />
                              </a>
                            )}
                          </div>
                        )}

                        {task.description && <p className="task-desc">{task.description}</p>}

                        <div className="task-meta">
                          <span>
                            Assignee:{' '}
                            <strong>
                              {task.assigneeDisplayName
                                ? `${task.assigneeDisplayName}${task.assigneeUsername ? ` (@${task.assigneeUsername})` : ''}`
                                : 'Unassigned'}
                            </strong>
                          </span>
                          {task.dueDate && <span>Due {formatDateShort(task.dueDate)}</span>}
                          <span>
                            Created by {task.createdByDisplayName}
                            {task.createdByUsername ? ` (@${task.createdByUsername})` : ''}
                          </span>
                        </div>

                        <div className="task-controls">
                          <select
                            className="status-select"
                            aria-label={`Status for ${task.title}`}
                            value={task.status}
                            disabled={isReadOnly || isUpdatingStatus}
                            onChange={(e) =>
                              statusMutation.mutate({
                                taskId: task.id,
                                status: e.target.value as TaskStatus,
                              })
                            }
                          >
                            {TASK_STATUS_OPTIONS.map((opt) => (
                              <option key={opt.value} value={opt.value}>
                                {opt.label}
                              </option>
                            ))}
                          </select>

                          {!isReadOnly && (
                            <div style={{ display: 'flex', gap: 6 }}>
                              <button
                                type="button"
                                className="btn-text"
                                onClick={() => startEditingTask(task)}
                              >
                                Edit
                              </button>
                              {canDelete && !isConfirmingDelete && (
                                <button
                                  type="button"
                                  className="btn-text"
                                  style={{ color: 'var(--destructive)' }}
                                  onClick={() => setConfirmDeleteId(task.id)}
                                >
                                  Delete
                                </button>
                              )}
                            </div>
                          )}
                        </div>

                        {isConfirmingDelete && (
                          <div className="confirm-box" role="alert">
                            <span className="confirm-text">Delete this task?</span>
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
                                onClick={() => deleteMutation.mutate(task.id)}
                              >
                                {deleteMutation.isPending ? 'Deleting...' : 'Confirm'}
                              </button>
                            </div>
                          </div>
                        )}
                      </article>
                    );
                  })
                )}
              </div>
            );
          })}
        </section>
      )}

      {!isReadOnly && (
      <section ref={formSectionRef} id="task-form" className="card" aria-label={editingTask ? 'Edit task' : 'Create task'}>
        <div className="card-head">
          <h2 className="section-h2">{editingTask ? `Edit Task: ${editingTask.title}` : 'Create Task'}</h2>
          {editingTask && (
            <button type="button" className="btn btn-secondary btn-sm" onClick={resetForm}>
              Cancel Edit
            </button>
          )}
        </div>

        <form onSubmit={handleSubmit} noValidate style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="field">
            <div className="label-row">
              <label htmlFor="task-title" className="field-label">
                Title
              </label>
              <span className="mono-meta">
                {title.trim().length}/{TITLE_MAX}
              </span>
            </div>
            <input
              ref={titleInputRef}
              id="task-title"
              type="text"
              maxLength={TITLE_MAX + 20}
              className={`control${formErrors.title ? ' is-error' : ''}`}
              value={title}
              onChange={(e) => {
                setTitle(e.target.value);
                setFormErrors((prev) => ({ ...prev, title: undefined }));
              }}
              placeholder="e.g., Wire up sensor calibration check"
              aria-invalid={Boolean(formErrors.title)}
              required
            />
            {formErrors.title && <span className="field-error">{formErrors.title}</span>}
          </div>

          <div className="field">
            <div className="label-row">
              <label htmlFor="task-description" className="field-label">
                Description (optional)
              </label>
              <span className="mono-meta">
                {description.trim().length}/{DESCRIPTION_MAX}
              </span>
            </div>
            <textarea
              id="task-description"
              rows={3}
              className={`control${formErrors.description ? ' is-error' : ''}`}
              value={description}
              onChange={(e) => {
                setDescription(e.target.value);
                setFormErrors((prev) => ({ ...prev, description: undefined }));
              }}
              placeholder="Add acceptance notes or details for teammates..."
              aria-invalid={Boolean(formErrors.description)}
            />
            {formErrors.description && <span className="field-error">{formErrors.description}</span>}
          </div>

          <div className="grid-3">
            <div className="field">
              <label htmlFor="task-priority" className="field-label">
                Priority
              </label>
              <select
                id="task-priority"
                className="control"
                value={priority}
                onChange={(e) => setPriority(e.target.value as TaskPriority)}
              >
                {TASK_PRIORITY_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div className="field">
              <label htmlFor="task-assignee" className="field-label">
                Assignee (optional)
              </label>
              <select
                id="task-assignee"
                className={`control${formErrors.assigneeId ? ' is-error' : ''}`}
                value={assigneeId}
                onChange={(e) => {
                  setAssigneeId(e.target.value);
                  setFormErrors((prev) => ({ ...prev, assigneeId: undefined }));
                }}
              >
                <option value="">Unassigned</option>
                {members.map((m) => (
                  <option key={m.userId} value={m.userId}>
                    {m.displayName}
                    {m.username ? ` (@${m.username})` : ''}
                  </option>
                ))}
              </select>
              {formErrors.assigneeId && <span className="field-error">{formErrors.assigneeId}</span>}
            </div>

            <div className="field">
              <label htmlFor="task-due-date" className="field-label">
                Due date (optional)
              </label>
              <input
                id="task-due-date"
                type="datetime-local"
                className={`control${formErrors.dueDate ? ' is-error' : ''}`}
                value={dueDate}
                onChange={(e) => {
                  setDueDate(e.target.value);
                  setFormErrors((prev) => ({ ...prev, dueDate: undefined }));
                }}
                aria-invalid={Boolean(formErrors.dueDate)}
              />
              {formErrors.dueDate && <span className="field-error">{formErrors.dueDate}</span>}
            </div>
          </div>

          <div className="form-actions">
            {editingTask && (
              <button type="button" className="btn btn-secondary" onClick={resetForm}>
                Cancel
              </button>
            )}
            <button
              type="submit"
              className="btn btn-primary"
              disabled={saveTaskMutation.isPending}
            >
              {saveTaskMutation.isPending
                ? editingTask
                  ? 'Saving Changes...'
                  : 'Creating Task...'
                : editingTask
                  ? 'Save Task Changes'
                  : 'Create Task'}
            </button>
          </div>
        </form>
      </section>
      )}
    </div>
  );
}

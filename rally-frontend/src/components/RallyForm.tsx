import { useEffect, useMemo, useState, type FormEvent } from 'react';
import { Plus, Trash2, X } from 'lucide-react';
import { ApiError } from '../api/client';
import type { CreateRallyRequest, RallyCategory, SkillResponse } from '../api/types';
import { ErrorBanner } from './Feedback';
import { CATEGORY_OPTIONS, localDateTimeInputToIso } from '../utils/formatters';

export interface EditableOpenRole {
  clientId: string;
  title: string;
  description: string;
  slotsTotal: string;
  slotsFilled: number;
  requiredSkillIds: number[];
}

export interface RallyFormValues {
  title: string;
  description: string;
  category: RallyCategory;
  maxMembers: string;
  recruitmentDeadline: string;
  projectDeadline: string;
  isPublic: boolean;
  openRoles: EditableOpenRole[];
}

interface RallyFormProps {
  mode: 'create' | 'edit';
  initialValues: RallyFormValues;
  currentMemberCount: number;
  isArchived?: boolean;
  skills: SkillResponse[];
  skillsLoading: boolean;
  skillsError: string | null;
  isSubmitting: boolean;
  serverError: Error | null;
  onDirtyChange?: (dirty: boolean) => void;
  onSubmit: (payload: CreateRallyRequest) => void;
  onCancel: () => void;
  cancelLabel?: string;
}

const MAX_ROLES = 15;

function makeClientRoleId(): string {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return crypto.randomUUID();
  }
  return `role-${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

export function RallyForm({
  mode,
  initialValues,
  currentMemberCount,
  isArchived = false,
  skills,
  skillsLoading,
  skillsError,
  isSubmitting,
  serverError,
  onDirtyChange,
  onSubmit,
  onCancel,
  cancelLabel = 'Cancel',
}: RallyFormProps) {
  const [title, setTitle] = useState(initialValues.title);
  const [description, setDescription] = useState(initialValues.description);
  const [category, setCategory] = useState<RallyCategory>(initialValues.category);
  const [maxMembers, setMaxMembers] = useState(initialValues.maxMembers);
  const [recruitmentDeadline, setRecruitmentDeadline] = useState(initialValues.recruitmentDeadline);
  const [projectDeadline, setProjectDeadline] = useState(initialValues.projectDeadline);
  const [isPublic, setIsPublic] = useState(initialValues.isPublic);
  const [openRoles, setOpenRoles] = useState<EditableOpenRole[]>(initialValues.openRoles);

  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  // Sync state if initialValues changes (e.g. after successful Edit save)
  useEffect(() => {
    setTitle(initialValues.title);
    setDescription(initialValues.description);
    setCategory(initialValues.category);
    setMaxMembers(initialValues.maxMembers);
    setRecruitmentDeadline(initialValues.recruitmentDeadline);
    setProjectDeadline(initialValues.projectDeadline);
    setIsPublic(initialValues.isPublic);
    setOpenRoles(initialValues.openRoles);
    setFieldErrors({});
  }, [initialValues]);

  // Compute dirty state for Edit header indicator
  useEffect(() => {
    if (!onDirtyChange) return;
    const isDirty =
      title !== initialValues.title ||
      description !== initialValues.description ||
      category !== initialValues.category ||
      maxMembers !== initialValues.maxMembers ||
      recruitmentDeadline !== initialValues.recruitmentDeadline ||
      projectDeadline !== initialValues.projectDeadline ||
      isPublic !== initialValues.isPublic ||
      JSON.stringify(
        openRoles.map(({ title: t, description: d, slotsTotal: s, requiredSkillIds: r }) => ({
          t,
          d,
          s,
          r,
        }))
      ) !==
        JSON.stringify(
          initialValues.openRoles.map(
            ({ title: t, description: d, slotsTotal: s, requiredSkillIds: r }) => ({
              t,
              d,
              s,
              r,
            })
          )
        );
    onDirtyChange(isDirty);
  }, [
    title,
    description,
    category,
    maxMembers,
    recruitmentDeadline,
    projectDeadline,
    isPublic,
    openRoles,
    initialValues,
    onDirtyChange,
  ]);

  // Map backend ErrorResponse.violations onto matching form inputs
  useEffect(() => {
    if (!(serverError instanceof ApiError) || serverError.violations.length === 0) {
      return;
    }
    const mapped: Record<string, string> = {};
    for (const v of serverError.violations) {
      mapped[v.field] = v.message;
    }
    setFieldErrors(mapped);
  }, [serverError]);

  const skillsById = useMemo(() => {
    const map = new Map<number, SkillResponse>();
    for (const s of skills) {
      map.set(s.id, s);
    }
    return map;
  }, [skills]);

  const sortedSkills = useMemo(() => {
    return [...skills].sort((a, b) => a.name.localeCompare(b.name));
  }, [skills]);

  const minCapacity = Math.max(2, currentMemberCount);

  const validate = (): boolean => {
    const errors: Record<string, string> = {};
    const trimmedTitle = title.trim();
    const trimmedDescription = description.trim();

    if (!trimmedTitle) {
      errors.title = 'Title is required.';
    } else if (trimmedTitle.length < 3 || trimmedTitle.length > 120) {
      errors.title = 'Title must be between 3 and 120 characters.';
    }

    if (!trimmedDescription) {
      errors.description = 'Description is required.';
    } else if (trimmedDescription.length < 10 || trimmedDescription.length > 5000) {
      errors.description = 'Description must be between 10 and 5000 characters.';
    }

    const parsedCapacity = Number(maxMembers);
    if (!Number.isInteger(parsedCapacity)) {
      errors.maxMembers = 'Team capacity must be a whole number.';
    } else if (parsedCapacity < 2 || parsedCapacity > 50) {
      errors.maxMembers = 'Team capacity must be between 2 and 50 members.';
    } else if (parsedCapacity < currentMemberCount) {
      errors.maxMembers = `Team capacity cannot be less than current member count (${currentMemberCount}).`;
    }

    const recruitIso = localDateTimeInputToIso(recruitmentDeadline);
    const projectIso = localDateTimeInputToIso(projectDeadline);
    if (recruitmentDeadline.trim() && !recruitIso) {
      errors.recruitmentDeadline = 'Enter a valid recruitment deadline date and time.';
    }
    if (projectDeadline.trim() && !projectIso) {
      errors.projectDeadline = 'Enter a valid project deadline date and time.';
    }
    if (recruitIso && projectIso && new Date(recruitIso) > new Date(projectIso)) {
      errors.recruitmentDeadline = 'Recruitment deadline cannot be after project deadline.';
    }

    if (openRoles.length > MAX_ROLES) {
      errors.openRoles = `Cannot define more than ${MAX_ROLES} open roles.`;
    }

    openRoles.forEach((role, index) => {
      const rTitle = role.title.trim();
      const rDesc = role.description.trim();
      const parsedSlots = Number(role.slotsTotal);

      if (!rTitle) {
        errors[`openRoles[${index}].title`] = 'Role title is required.';
      } else if (rTitle.length < 2 || rTitle.length > 80) {
        errors[`openRoles[${index}].title`] = 'Role title must be between 2 and 80 characters.';
      }

      if (rDesc.length > 1000) {
        errors[`openRoles[${index}].description`] = 'Role description must not exceed 1000 characters.';
      }

      if (!Number.isInteger(parsedSlots) || parsedSlots < 1 || parsedSlots > 50) {
        errors[`openRoles[${index}].slotsTotal`] = 'Role slots must be between 1 and 50.';
      }
    });

    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (isArchived || !validate()) return;

    onSubmit({
      title: title.trim(),
      description: description.trim(),
      category,
      maxMembers: Number(maxMembers),
      recruitmentDeadline: localDateTimeInputToIso(recruitmentDeadline),
      projectDeadline: localDateTimeInputToIso(projectDeadline),
      isPublic,
      openRoles: openRoles.map((role) => ({
        title: role.title.trim(),
        description: role.description.trim() || null,
        slotsTotal: Number(role.slotsTotal),
        requiredSkillIds: role.requiredSkillIds,
      })),
    });
  };

  const addRole = () => {
    if (isArchived || openRoles.length >= MAX_ROLES) return;
    setOpenRoles((prev) => [
      ...prev,
      {
        clientId: makeClientRoleId(),
        title: '',
        description: '',
        slotsTotal: '1',
        slotsFilled: 0,
        requiredSkillIds: [],
      },
    ]);
  };

  const removeRole = (clientId: string) => {
    if (isArchived) return;
    setOpenRoles((prev) => prev.filter((r) => r.clientId !== clientId));
  };

  const updateRole = (clientId: string, patch: Partial<EditableOpenRole>) => {
    setOpenRoles((prev) => prev.map((r) => (r.clientId === clientId ? { ...r, ...patch } : r)));
  };

  const addSkillToRole = (clientId: string, skillIdRaw: string) => {
    const id = Number(skillIdRaw);
    if (!Number.isInteger(id) || id <= 0) return;
    setOpenRoles((prev) =>
      prev.map((role) => {
        if (role.clientId !== clientId || role.requiredSkillIds.includes(id)) {
          return role;
        }
        return { ...role, requiredSkillIds: [...role.requiredSkillIds, id] };
      })
    );
  };

  const removeSkillFromRole = (clientId: string, skillId: number) => {
    if (isArchived) return;
    setOpenRoles((prev) =>
      prev.map((role) => {
        if (role.clientId !== clientId) return role;
        return {
          ...role,
          requiredSkillIds: role.requiredSkillIds.filter((id) => id !== skillId),
        };
      })
    );
  };

  return (
    <form className="form-stack" onSubmit={handleSubmit} noValidate>
      {serverError && (
        <ErrorBanner
          title={mode === 'create' ? 'Could not create Rally' : 'Could not save Rally changes'}
          message={serverError.message}
        />
      )}

      {/* 1. Basics */}
      <section className="card" aria-label="Project basics">
        <h2 className="section-h2">1. Project Basics</h2>

        <div className="field">
          <div className="label-row">
            <label className="field-label" htmlFor="rally-title">
              Rally Title
            </label>
            <span className="mono-meta">{title.trim().length} / 120 CHARACTERS (MIN 3)</span>
          </div>
          <input
            id="rally-title"
            type="text"
            maxLength={120}
            disabled={isArchived}
            className={`control${fieldErrors.title ? ' is-error' : ''}`}
            placeholder="e.g., Solar Weather Station"
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            required
          />
          {fieldErrors.title && <span className="field-error">{fieldErrors.title}</span>}
        </div>

        <div className="field">
          <div className="label-row">
            <label className="field-label" htmlFor="rally-description">
              Description
            </label>
            <span className="mono-meta">{description.trim().length} / 5000 CHARACTERS (MIN 10)</span>
          </div>
          <textarea
            id="rally-description"
            rows={5}
            maxLength={5000}
            disabled={isArchived}
            className={`control${fieldErrors.description ? ' is-error' : ''}`}
            placeholder="Explain what you are building, current progress, and how teammates will work together..."
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            required
          />
          {fieldErrors.description && <span className="field-error">{fieldErrors.description}</span>}
        </div>

        <div className="field">
          <span className="field-label">Category</span>
          <div className="choice-grid-4">
            {CATEGORY_OPTIONS.map((opt) => (
              <button
                key={opt.value}
                type="button"
                disabled={isArchived}
                aria-pressed={category === opt.value}
                onClick={() => setCategory(opt.value)}
                className={`choice-card${category === opt.value ? ' selected' : ''}`}
              >
                <span className="choice-title">{opt.label}</span>
                <span className="choice-desc">{opt.blurb}</span>
              </button>
            ))}
          </div>
          {fieldErrors.category && <span className="field-error">{fieldErrors.category}</span>}
        </div>
      </section>

      {/* 2. Team Capacity, Deadlines & Visibility */}
      <section className="card" aria-label="Team capacity, deadlines, and visibility">
        <h2 className="section-h2">2. Team Capacity, Deadlines &amp; Visibility</h2>

        <div className="grid-3">
          <div className="field">
            <label className="field-label" htmlFor="rally-max-members">
              Maximum Team Size
            </label>
            <input
              id="rally-max-members"
              type="number"
              min={minCapacity}
              max={50}
              step={1}
              disabled={isArchived}
              className={`control${fieldErrors.maxMembers ? ' is-error' : ''}`}
              value={maxMembers}
              onChange={(e) => setMaxMembers(e.target.value)}
              required
            />
            {fieldErrors.maxMembers ? (
              <span className="field-error">{fieldErrors.maxMembers}</span>
            ) : (
              <span className="field-hint">
                {minCapacity}–50 members total (includes you as owner; currently {currentMemberCount}{' '}
                active).
              </span>
            )}
          </div>

          <div className="field">
            <div className="label-row">
              <label className="field-label" htmlFor="rally-recruit-deadline">
                Recruitment Deadline
              </label>
              {recruitmentDeadline && !isArchived && (
                <button
                  type="button"
                  className="btn-text"
                  style={{ fontSize: 12, padding: 0 }}
                  onClick={() => setRecruitmentDeadline('')}
                >
                  Clear
                </button>
              )}
            </div>
            <input
              id="rally-recruit-deadline"
              type="datetime-local"
              disabled={isArchived}
              className={`control${fieldErrors.recruitmentDeadline ? ' is-error' : ''}`}
              value={recruitmentDeadline}
              onChange={(e) => setRecruitmentDeadline(e.target.value)}
            />
            {fieldErrors.recruitmentDeadline ? (
              <span className="field-error">{fieldErrors.recruitmentDeadline}</span>
            ) : (
              <span className="field-hint">Optional. Must not be after project deadline.</span>
            )}
          </div>

          <div className="field">
            <div className="label-row">
              <label className="field-label" htmlFor="rally-project-deadline">
                Project Deadline
              </label>
              {projectDeadline && !isArchived && (
                <button
                  type="button"
                  className="btn-text"
                  style={{ fontSize: 12, padding: 0 }}
                  onClick={() => setProjectDeadline('')}
                >
                  Clear
                </button>
              )}
            </div>
            <input
              id="rally-project-deadline"
              type="datetime-local"
              disabled={isArchived}
              className={`control${fieldErrors.projectDeadline ? ' is-error' : ''}`}
              value={projectDeadline}
              onChange={(e) => setProjectDeadline(e.target.value)}
            />
            {fieldErrors.projectDeadline ? (
              <span className="field-error">{fieldErrors.projectDeadline}</span>
            ) : (
              <span className="field-hint">Optional target completion milestone.</span>
            )}
          </div>
        </div>

        <div className="field">
          <span className="field-label">Visibility</span>
          <div className="choice-grid-2">
            <button
              type="button"
              disabled={isArchived}
              aria-pressed={isPublic}
              onClick={() => setIsPublic(true)}
              className={`choice-card${isPublic ? ' selected' : ''}`}
            >
              <span className="choice-title">Public</span>
              <span className="choice-desc">
                Listed in Discover so builders can browse details and apply to join.
              </span>
            </button>
            <button
              type="button"
              disabled={isArchived}
              aria-pressed={!isPublic}
              onClick={() => setIsPublic(false)}
              className={`choice-card${!isPublic ? ' selected' : ''}`}
            >
              <span className="choice-title">Private (Invite-Only)</span>
              <span className="choice-desc">
                Hidden from Discover; non-members cannot view details or submit new applications.
              </span>
            </button>
          </div>
        </div>
      </section>

      {/* 3. Open Roles (up to 15) */}
      <section className="card" aria-label="Open roles">
        <div
          style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            gap: 12,
            flexWrap: 'wrap',
          }}
        >
          <div>
            <h2 className="section-h2">3. Open Roles</h2>
            <p className="field-hint">
              {mode === 'edit'
                ? 'All open roles below are submitted together on save and replace the existing role list.'
                : 'Optional: define up to 15 open roles with slot counts and required skills.'}
            </p>
          </div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <span className="mono-meta">
              {openRoles.length} / {MAX_ROLES} ROLES
            </span>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              disabled={isArchived || openRoles.length >= MAX_ROLES}
              onClick={addRole}
            >
              <Plus size={15} aria-hidden="true" />
              <span>Add Open Role</span>
            </button>
          </div>
        </div>

        {fieldErrors.openRoles && <span className="field-error">{fieldErrors.openRoles}</span>}
        {skillsError && (
          <div className="alert alert-info" role="status">
            <span>Skills list could not be loaded ({skillsError}). You can still save roles without skill tags.</span>
          </div>
        )}

        {openRoles.length === 0 ? (
          <div className="callout-inset">
            <strong>No open roles defined</strong>
            <p style={{ color: 'var(--ink-muted)' }}>
              Builders will apply via General Team Application unless you add specific roles.
            </p>
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            {openRoles.map((role, index) => {
              const titleErr = fieldErrors[`openRoles[${index}].title`];
              const descErr = fieldErrors[`openRoles[${index}].description`];
              const slotsErr = fieldErrors[`openRoles[${index}].slotsTotal`];
              const availableSkills = sortedSkills.filter(
                (s) => !role.requiredSkillIds.includes(s.id)
              );

              return (
                <article key={role.clientId} className="role-item">
                  <div className="role-item-head">
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                      <strong style={{ fontFamily: 'var(--font-display)', fontSize: 18 }}>
                        Role #{index + 1}
                      </strong>
                      {mode === 'edit' && role.slotsFilled > 0 && (
                        <span className="chip chip-marigold">
                          {role.slotsFilled} already filled prior to save
                        </span>
                      )}
                    </div>
                    {!isArchived && (
                      <button
                        type="button"
                        className="btn-text"
                        style={{ color: 'var(--destructive-ink)' }}
                        onClick={() => removeRole(role.clientId)}
                      >
                        <Trash2 size={14} aria-hidden="true" />
                        <span>Remove Role</span>
                      </button>
                    )}
                  </div>

                  <div className="grid-2">
                    <div className="field">
                      <div className="label-row">
                        <label className="field-label" htmlFor={`role-title-${role.clientId}`}>
                          Role Title
                        </label>
                        <span className="mono-meta">{role.title.trim().length} / 80 (MIN 2)</span>
                      </div>
                      <input
                        id={`role-title-${role.clientId}`}
                        type="text"
                        maxLength={80}
                        disabled={isArchived}
                        className={`control${titleErr ? ' is-error' : ''}`}
                        placeholder="e.g., Frontend Engineer"
                        value={role.title}
                        onChange={(e) => updateRole(role.clientId, { title: e.target.value })}
                        required
                      />
                      {titleErr && <span className="field-error">{titleErr}</span>}
                    </div>

                    <div className="field">
                      <label className="field-label" htmlFor={`role-slots-${role.clientId}`}>
                        Slots Total (1–50)
                      </label>
                      <input
                        id={`role-slots-${role.clientId}`}
                        type="number"
                        min={1}
                        max={50}
                        step={1}
                        disabled={isArchived}
                        className={`control${slotsErr ? ' is-error' : ''}`}
                        value={role.slotsTotal}
                        onChange={(e) => updateRole(role.clientId, { slotsTotal: e.target.value })}
                        required
                      />
                      {slotsErr && <span className="field-error">{slotsErr}</span>}
                    </div>
                  </div>

                  <div className="field">
                    <div className="label-row">
                      <label className="field-label" htmlFor={`role-desc-${role.clientId}`}>
                        Role Description (optional)
                      </label>
                      <span className="mono-meta">{role.description.trim().length} / 1000</span>
                    </div>
                    <textarea
                      id={`role-desc-${role.clientId}`}
                      rows={2}
                      maxLength={1000}
                      disabled={isArchived}
                      className={`control${descErr ? ' is-error' : ''}`}
                      placeholder="Key responsibilities or context for this role..."
                      value={role.description}
                      onChange={(e) => updateRole(role.clientId, { description: e.target.value })}
                    />
                    {descErr && <span className="field-error">{descErr}</span>}
                  </div>

                  <div className="field">
                    <label className="field-label" htmlFor={`role-skill-select-${role.clientId}`}>
                      Required Skills (optional)
                    </label>
                    <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6, marginBottom: 6 }}>
                      {role.requiredSkillIds.length === 0 ? (
                        <span className="field-hint">No specific skills selected yet.</span>
                      ) : (
                        role.requiredSkillIds.map((skillId) => {
                          const skillName = skillsById.get(skillId)?.name ?? `Skill #${skillId}`;
                          return (
                            <button
                              key={skillId}
                              type="button"
                              disabled={isArchived}
                              className="skill-chip-btn"
                              onClick={() => removeSkillFromRole(role.clientId, skillId)}
                              aria-label={`Remove ${skillName}`}
                            >
                              <span>{skillName}</span>
                              {!isArchived && <X size={13} aria-hidden="true" />}
                            </button>
                          );
                        })
                      )}
                    </div>

                    {!isArchived && (
                      <select
                        id={`role-skill-select-${role.clientId}`}
                        className="control"
                        style={{ maxWidth: 320 }}
                        value=""
                        disabled={skillsLoading || availableSkills.length === 0}
                        onChange={(e) => addSkillToRole(role.clientId, e.target.value)}
                      >
                        <option value="">
                          {skillsLoading
                            ? 'Loading skills...'
                            : availableSkills.length === 0
                              ? 'All available skills selected'
                              : '+ Add required skill...'}
                        </option>
                        {availableSkills.map((skill) => (
                          <option key={skill.id} value={skill.id}>
                            {skill.name}
                          </option>
                        ))}
                      </select>
                    )}
                  </div>
                </article>
              );
            })}
          </div>
        )}
      </section>

      <div className="form-actions">
        <button type="button" className="btn btn-secondary" onClick={onCancel}>
          {cancelLabel}
        </button>
        {!isArchived && (
          <button type="submit" className="btn btn-primary" disabled={isSubmitting}>
            {isSubmitting
              ? mode === 'create'
                ? 'Creating Rally...'
                : 'Saving Changes...'
              : mode === 'create'
                ? 'Create Rally'
                : 'Save Rally Changes'}
          </button>
        )}
      </div>
    </form>
  );
}

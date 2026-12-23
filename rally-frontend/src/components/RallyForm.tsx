import { useEffect, useMemo, useState, type FormEvent } from 'react';
import {
  CheckSquare,
  FolderGit2,
  GitPullRequest,
  GraduationCap,
  Image as ImageIcon,
  Plus,
  Rocket,
  Sparkles,
  Trash2,
  X,
  Zap,
} from 'lucide-react';
import { ApiError } from '../api/client';
import { createSkill } from '../api/endpoints';
import type {
  CreateRallyRequest,
  RallyCategory,
  SkillResponse,
  TaskPriority,
} from '../api/types';
import { ErrorBanner } from './Feedback';
import { ImageUploadButton } from './ImageUploadControl';
import {
  CATEGORY_OPTIONS,
  ROLE_TITLE_PRESETS,
  isCloudinaryUrl,
  isValidHttpUrl,
  isValidSkillKeyword,
  localDateTimeInputToIso,
  normalizeSkillKeyword,
} from '../utils/formatters';
import { KICKOFF_TEMPLATES, type KickoffTemplate } from '../utils/kickoffTemplates';

export interface EditableOpenRole {
  clientId: string;
  title: string;
  description: string;
  slotsTotal: string;
  slotsFilled: number;
  requiredSkillIds: number[];
}

export interface EditableRallyMedia {
  clientId: string;
  imageUrl: string;
  caption: string;
}

export interface EditableStarterTask {
  clientId: string;
  title: string;
  description: string;
  priority: TaskPriority;
}

export interface RallyFormValues {
  title: string;
  description: string;
  category: RallyCategory;
  maxMembers: string;
  recruitmentDeadline: string;
  projectDeadline: string;
  isPublic: boolean;
  logoUrl: string;
  githubRepoUrl: string;
  mediaItems: EditableRallyMedia[];
  openRoles: EditableOpenRole[];
}

interface RallyFormProps {
  mode: 'create' | 'edit';
  rallyId?: string;
  initialValues: RallyFormValues;
  currentMemberCount: number;
  isArchived?: boolean;
  skills: SkillResponse[];
  skillsLoading: boolean;
  skillsError: string | null;
  onSkillCreated?: (skill: SkillResponse) => void;
  isSubmitting: boolean;
  serverError: Error | null;
  onDirtyChange?: (dirty: boolean) => void;
  onSubmit: (payload: CreateRallyRequest) => void;
  onCancel: () => void;
  cancelLabel?: string;
}

const MAX_ROLES = 15;
const MAX_MEDIA_ITEMS = 5;
const MAX_STARTER_TASKS = 10;
const GITHUB_URL_OR_SLUG_RE =
  /^(?:https?:\/\/(?:www\.)?github\.com\/)?[A-Za-z0-9._-]+\/[A-Za-z0-9._-]+(?:\.git)?\/?$/i;

function makeClientRoleId(): string {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return crypto.randomUUID();
  }
  return `role-${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

export function RallyForm({
  mode,
  rallyId,
  initialValues,
  currentMemberCount,
  isArchived = false,
  skills,
  skillsLoading,
  skillsError,
  onSkillCreated,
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
  const [logoUrl, setLogoUrl] = useState(initialValues.logoUrl);
  const [githubRepoUrl, setGithubRepoUrl] = useState(initialValues.githubRepoUrl);
  const [mediaItems, setMediaItems] = useState<EditableRallyMedia[]>(initialValues.mediaItems);
  const [openRoles, setOpenRoles] = useState<EditableOpenRole[]>(initialValues.openRoles);
  const [selectedTemplateId, setSelectedTemplateId] = useState<KickoffTemplate['id']>('custom');
  const [starterTasks, setStarterTasks] = useState<EditableStarterTask[]>([]);
  const [templateNotice, setTemplateNotice] = useState<string | null>(null);
  const [uploadError, setUploadError] = useState<string | null>(null);
  const [logoPreviewError, setLogoPreviewError] = useState(false);
  const [showExternalLogoUrl, setShowExternalLogoUrl] = useState(() =>
    Boolean(initialValues.logoUrl.trim() && !isCloudinaryUrl(initialValues.logoUrl))
  );
  const [expandedMediaUrlIds, setExpandedMediaUrlIds] = useState<Record<string, boolean>>({});
  const [localCreatedSkills, setLocalCreatedSkills] = useState<SkillResponse[]>([]);
  const [roleCustomSkillDrafts, setRoleCustomSkillDrafts] = useState<Record<string, string>>({});
  const [roleCustomSkillErrors, setRoleCustomSkillErrors] = useState<Record<string, string>>({});
  const [creatingRoleClientId, setCreatingRoleClientId] = useState<string | null>(null);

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
    setLogoUrl(initialValues.logoUrl);
    setGithubRepoUrl(initialValues.githubRepoUrl);
    setMediaItems(initialValues.mediaItems);
    setOpenRoles(initialValues.openRoles);
    setSelectedTemplateId('custom');
    setStarterTasks([]);
    setTemplateNotice(null);
    setFieldErrors({});
    setUploadError(null);
    setLogoPreviewError(false);
    setShowExternalLogoUrl(
      Boolean(initialValues.logoUrl.trim() && !isCloudinaryUrl(initialValues.logoUrl))
    );
    setExpandedMediaUrlIds({});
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
      logoUrl !== initialValues.logoUrl ||
      githubRepoUrl !== initialValues.githubRepoUrl ||
      JSON.stringify(
        mediaItems.map(({ imageUrl, caption }) => ({ imageUrl, caption }))
      ) !==
        JSON.stringify(
          initialValues.mediaItems.map(({ imageUrl, caption }) => ({ imageUrl, caption }))
        ) ||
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
    logoUrl,
    githubRepoUrl,
    mediaItems,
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

  const allSkills = useMemo(() => {
    const map = new Map<number, SkillResponse>();
    for (const s of skills) {
      map.set(s.id, s);
    }
    for (const s of localCreatedSkills) {
      map.set(s.id, s);
    }
    return Array.from(map.values());
  }, [skills, localCreatedSkills]);

  const skillsById = useMemo(() => {
    const map = new Map<number, SkillResponse>();
    for (const s of allSkills) {
      map.set(s.id, s);
    }
    return map;
  }, [allSkills]);

  const sortedSkills = useMemo(() => {
    return [...allSkills].sort((a, b) => a.name.localeCompare(b.name));
  }, [allSkills]);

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

    const trimmedLogo = logoUrl.trim();
    if (trimmedLogo) {
      if (trimmedLogo.length > 2048) {
        errors.logoUrl = 'Logo URL must not exceed 2048 characters.';
      } else if (!isValidHttpUrl(trimmedLogo)) {
        errors.logoUrl = 'Logo URL must start with http:// or https://.';
      }
    }

    const trimmedRepo = githubRepoUrl.trim();
    if (trimmedRepo) {
      if (trimmedRepo.length > 255) {
        errors.githubRepoUrl = 'GitHub repository URL must not exceed 255 characters.';
      } else if (!GITHUB_URL_OR_SLUG_RE.test(trimmedRepo)) {
        errors.githubRepoUrl = 'Enter a GitHub repository like https://github.com/owner/repo.';
      }
    }

    if (mediaItems.length > MAX_MEDIA_ITEMS) {
      errors.mediaItems = `Cannot attach more than ${MAX_MEDIA_ITEMS} showcase images.`;
    }

    mediaItems.forEach((media, index) => {
      const mUrl = media.imageUrl.trim();
      const mCaption = media.caption.trim();
      if (!mUrl) {
        errors[`mediaItems[${index}].imageUrl`] = 'Image URL is required.';
      } else if (mUrl.length > 2048) {
        errors[`mediaItems[${index}].imageUrl`] = 'Image URL must not exceed 2048 characters.';
      } else if (!isValidHttpUrl(mUrl)) {
        errors[`mediaItems[${index}].imageUrl`] = 'Image URL must start with http:// or https://.';
      }
      if (mCaption.length > 160) {
        errors[`mediaItems[${index}].caption`] = 'Caption must not exceed 160 characters.';
      }
    });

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

    if (mode === 'create' && starterTasks.length > MAX_STARTER_TASKS) {
      errors.starterTasks = `Cannot seed more than ${MAX_STARTER_TASKS} starter tasks.`;
    }

    if (mode === 'create') {
      starterTasks.forEach((task, index) => {
        const tTitle = task.title.trim();
        const tDesc = task.description.trim();
        if (!tTitle) {
          errors[`starterTasks[${index}].title`] = 'Starter task title is required.';
        } else if (tTitle.length < 2 || tTitle.length > 200) {
          errors[`starterTasks[${index}].title`] = 'Starter task title must be 2–200 characters.';
        }
        if (tDesc.length > 5000) {
          errors[`starterTasks[${index}].description`] =
            'Starter task notes must not exceed 5000 characters.';
        }
      });
    }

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
      logoUrl: logoUrl.trim() || null,
      githubRepoUrl: githubRepoUrl.trim() || null,
      mediaItems: mediaItems.map((m) => ({
        imageUrl: m.imageUrl.trim(),
        caption: m.caption.trim() || null,
      })),
      openRoles: openRoles.map((role) => ({
        title: role.title.trim(),
        description: role.description.trim() || null,
        slotsTotal: Number(role.slotsTotal),
        requiredSkillIds: role.requiredSkillIds,
      })),
      ...(mode === 'create'
        ? {
            starterTasks: starterTasks
              .filter((t) => t.title.trim().length > 0)
              .map((t) => ({
                title: t.title.trim(),
                description: t.description.trim() || null,
                priority: t.priority,
              })),
          }
        : {}),
    });
  };

  const applyKickoffTemplate = (template: KickoffTemplate) => {
    if (mode !== 'create') return;
    setSelectedTemplateId(template.id);
    setCategory(template.category);
    setMaxMembers(template.maxMembers);

    const skillIdByLowerName = new Map<string, number>();
    [...skills, ...localCreatedSkills].forEach((skill) => {
      skillIdByLowerName.set(skill.name.toLowerCase(), skill.id);
    });

    const isDefaultOrEmptyDesc =
      !description.trim() ||
      KICKOFF_TEMPLATES.some((t) => t.descriptionTemplate.trim() === description.trim());
    let preservedCustomDesc = false;
    if (isDefaultOrEmptyDesc) {
      setDescription(template.descriptionTemplate);
    } else if (template.id !== 'custom') {
      preservedCustomDesc = true;
    }

    setOpenRoles(
      template.openRoles.map((role) => ({
        clientId: makeClientRoleId(),
        title: role.title,
        description: role.description,
        slotsTotal: role.slotsTotal,
        slotsFilled: 0,
        requiredSkillIds: role.suggestedSkills
          .map((name) => skillIdByLowerName.get(name.toLowerCase()))
          .filter((id): id is number => id !== undefined),
      }))
    );

    setStarterTasks(
      template.starterTasks.map((task) => ({
        clientId: makeClientRoleId(),
        title: task.title,
        description: task.description,
        priority: task.priority,
      }))
    );

    setFieldErrors({});
    if (template.id === 'custom') {
      setTemplateNotice('Blank canvas selected — configure roles and starter tasks manually below.');
    } else if (preservedCustomDesc) {
      setTemplateNotice(
        `Applied ${template.name} roles & ${template.starterTasks.length} starter tasks while keeping your custom description.`
      );
    } else {
      setTemplateNotice(
        `Applied ${template.name} kickoff template (${template.openRoles.length} roles, ${template.starterTasks.length} starter tasks). Edit anything below.`
      );
    }
  };

  const addStarterTask = () => {
    if (mode !== 'create' || starterTasks.length >= MAX_STARTER_TASKS) return;
    setStarterTasks((prev) => [
      ...prev,
      {
        clientId: makeClientRoleId(),
        title: '',
        description: '',
        priority: 'MEDIUM',
      },
    ]);
  };

  const removeStarterTask = (clientId: string) => {
    setStarterTasks((prev) => prev.filter((t) => t.clientId !== clientId));
  };

  const updateStarterTask = (clientId: string, patch: Partial<EditableStarterTask>) => {
    setStarterTasks((prev) =>
      prev.map((t) => (t.clientId === clientId ? { ...t, ...patch } : t))
    );
  };

  const addMediaUrlField = (presetUrl = '') => {
    if (isArchived || mediaItems.length >= MAX_MEDIA_ITEMS) return;
    setMediaItems((prev) => [
      ...prev,
      {
        clientId: makeClientRoleId(),
        imageUrl: presetUrl,
        caption: '',
      },
    ]);
  };

  const removeMediaItem = (clientId: string) => {
    if (isArchived) return;
    setMediaItems((prev) => prev.filter((m) => m.clientId !== clientId));
  };

  const updateMediaItem = (clientId: string, patch: Partial<EditableRallyMedia>) => {
    setMediaItems((prev) => prev.map((m) => (m.clientId === clientId ? { ...m, ...patch } : m)));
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

  const handleAddCustomSkillToRole = async (clientId: string) => {
    if (isArchived || creatingRoleClientId) return;
    const raw = roleCustomSkillDrafts[clientId] ?? '';
    const normalized = normalizeSkillKeyword(raw);
    if (!normalized) {
      setRoleCustomSkillErrors((prev) => ({
        ...prev,
        [clientId]: 'Enter a skill name (e.g., webrtc, rust, figma).',
      }));
      return;
    }
    if (!isValidSkillKeyword(normalized)) {
      setRoleCustomSkillErrors((prev) => ({
        ...prev,
        [clientId]:
          'Use letters, numbers, -, ., /, +, or # starting with a letter or number.',
      }));
      return;
    }

    const existing = allSkills.find((s) => s.name.toLowerCase() === normalized);
    if (existing) {
      addSkillToRole(clientId, String(existing.id));
      setRoleCustomSkillDrafts((prev) => ({ ...prev, [clientId]: '' }));
      setRoleCustomSkillErrors((prev) => {
        const next = { ...prev };
        delete next[clientId];
        return next;
      });
      return;
    }

    setCreatingRoleClientId(clientId);
    setRoleCustomSkillErrors((prev) => {
      const next = { ...prev };
      delete next[clientId];
      return next;
    });
    try {
      const created = await createSkill(normalized);
      setLocalCreatedSkills((prev) =>
        prev.some((s) => s.id === created.id) ? prev : [...prev, created]
      );
      onSkillCreated?.(created);
      addSkillToRole(clientId, String(created.id));
      setRoleCustomSkillDrafts((prev) => ({ ...prev, [clientId]: '' }));
    } catch (err) {
      setRoleCustomSkillErrors((prev) => ({
        ...prev,
        [clientId]: err instanceof Error ? err.message : 'Could not add custom skill.',
      }));
    } finally {
      setCreatingRoleClientId(null);
    }
  };

  return (
    <form className="form-stack" onSubmit={handleSubmit} noValidate>
      {serverError && (
        <ErrorBanner
          title={mode === 'create' ? 'Could not create Rally' : 'Could not save Rally changes'}
          message={serverError.message}
        />
      )}

      {mode === 'create' && (
        <section className="card kickoff-template-card" aria-label="Kickoff template">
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
              <h2 className="section-h2">Kickoff Template (optional)</h2>
              <p className="field-hint">
                Pick a starting playbook to prefill your description outline, open roles, and workspace starter tasks.
              </p>
            </div>
            <span className="mono-meta">EDIT EVERYTHING BELOW</span>
          </div>

          <div className="kickoff-template-grid" role="group" aria-label="Kickoff templates">
            {KICKOFF_TEMPLATES.map((tpl) => {
              const selected = selectedTemplateId === tpl.id;
              const Icon =
                tpl.id === 'hackathon'
                  ? Zap
                  : tpl.id === 'startup'
                    ? Rocket
                    : tpl.id === 'academic'
                      ? GraduationCap
                      : tpl.id === 'open_source'
                        ? GitPullRequest
                        : Sparkles;
              return (
                <button
                  key={tpl.id}
                  type="button"
                  aria-pressed={selected}
                  className={`kickoff-template-btn${selected ? ' is-selected' : ''}`}
                  onClick={() => applyKickoffTemplate(tpl)}
                >
                  <div className="kickoff-template-top">
                    <span className="kickoff-template-icon">
                      <Icon size={15} aria-hidden="true" />
                    </span>
                    <span className="kickoff-template-badge">{tpl.badge}</span>
                  </div>
                  <span className="kickoff-template-name">{tpl.name}</span>
                  <span className="kickoff-template-blurb">{tpl.blurb}</span>
                  <span className="kickoff-template-meta">
                    {tpl.id === 'custom'
                      ? 'Manual setup'
                      : `${tpl.openRoles.length} roles · ${tpl.starterTasks.length} starter tasks`}
                  </span>
                </button>
              );
            })}
          </div>

          {templateNotice && (
            <div className="callout-inset" role="status">
              <strong style={{ fontSize: 13 }}>{templateNotice}</strong>
            </div>
          )}
        </section>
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

      {/* 3. Branding, Showcase & GitHub */}
      <section className="card" aria-label="Branding, showcase gallery, and GitHub link">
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
            <h2 className="section-h2">3. Branding, Showcase &amp; GitHub (optional)</h2>
            <p className="field-hint">
              Add a Rally logo, up to 5 project mockups or screenshots, and link a GitHub repository.
            </p>
          </div>
          <span className="mono-meta">{mediaItems.length} / {MAX_MEDIA_ITEMS} IMAGES</span>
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

        <div className="grid-2">
          <div className="field">
            <div className="label-row">
              <label className="field-label" htmlFor="rally-logo-url">
                Project Logo
              </label>
              {!isArchived && (
                <div style={{ display: 'flex', alignItems: 'center', gap: 6, flexWrap: 'wrap' }}>
                  <ImageUploadButton
                    purpose="RALLY_LOGO"
                    rallyId={rallyId}
                    label={logoUrl.trim() ? 'Change Logo' : 'Upload Logo'}
                    onUploaded={(secureUrl) => {
                      setLogoUrl(secureUrl);
                      setLogoPreviewError(false);
                      setShowExternalLogoUrl(false);
                      setUploadError(null);
                    }}
                    onError={(msg) => setUploadError(msg)}
                  />
                  {logoUrl.trim() && (
                    <button
                      type="button"
                      className="btn-text"
                      style={{ color: 'var(--destructive-ink)', fontSize: 12.5 }}
                      onClick={() => {
                        setLogoUrl('');
                        setLogoPreviewError(false);
                      }}
                    >
                      Remove
                    </button>
                  )}
                </div>
              )}
            </div>
            <div className="photo-upload-surface">
              <div className="photo-upload-main">
                <div className="photo-upload-identity">
                  {logoUrl.trim() && isValidHttpUrl(logoUrl.trim()) && !logoPreviewError ? (
                    <img
                      src={logoUrl.trim()}
                      alt="Rally logo preview"
                      className="rally-logo-thumb rally-logo-thumb-lg"
                      onError={() => setLogoPreviewError(true)}
                    />
                  ) : (
                    <span className="rally-logo-fallback rally-logo-thumb-lg" aria-hidden="true">
                      <ImageIcon size={18} />
                    </span>
                  )}
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 2 }}>
                    <strong style={{ fontSize: 13.5 }}>
                      {logoUrl.trim()
                        ? isCloudinaryUrl(logoUrl)
                          ? 'Custom project logo uploaded'
                          : 'External logo linked'
                        : 'No logo uploaded yet'}
                    </strong>
                    <span className="field-hint">
                      Shown on Discover cards, Rally Detail, and the Workspace header.
                    </span>
                  </div>
                </div>
                {!isArchived && (
                  <button
                    type="button"
                    className="btn-text"
                    style={{ fontSize: 12.5 }}
                    aria-expanded={showExternalLogoUrl}
                    onClick={() => setShowExternalLogoUrl((open) => !open)}
                  >
                    {showExternalLogoUrl ? 'Hide external URL' : 'Use external link'}
                  </button>
                )}
              </div>
              {(showExternalLogoUrl || Boolean(fieldErrors.logoUrl)) && (
                <input
                  id="rally-logo-url"
                  type="url"
                  maxLength={2048}
                  disabled={isArchived}
                  className={`control${fieldErrors.logoUrl ? ' is-error' : ''}`}
                  placeholder="https://... external logo URL"
                  value={isCloudinaryUrl(logoUrl) && !showExternalLogoUrl ? '' : logoUrl}
                  onChange={(e) => {
                    setLogoUrl(e.target.value);
                    setLogoPreviewError(false);
                  }}
                />
              )}
            </div>
            {fieldErrors.logoUrl && <span className="field-error">{fieldErrors.logoUrl}</span>}
          </div>

          <div className="field">
            <label className="field-label" htmlFor="rally-github-url">
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                <FolderGit2 size={15} aria-hidden="true" />
                <span>GitHub Repository</span>
              </span>
            </label>
            <input
              id="rally-github-url"
              type="text"
              maxLength={255}
              disabled={isArchived}
              className={`control${fieldErrors.githubRepoUrl ? ' is-error' : ''}`}
              placeholder="https://github.com/owner/repo or owner/repo"
              value={githubRepoUrl}
              onChange={(e) => setGithubRepoUrl(e.target.value)}
            />
            {fieldErrors.githubRepoUrl ? (
              <span className="field-error">{fieldErrors.githubRepoUrl}</span>
            ) : (
              <span className="field-hint">
                Members can browse recent commits, open PRs, and convert issues into tasks inside
                the Workspace.
              </span>
            )}
          </div>
        </div>

        <div className="field">
          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              gap: 10,
              flexWrap: 'wrap',
            }}
          >
            <span className="field-label">UI Mockups &amp; Project Screenshots</span>
            {!isArchived && (
              <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                <ImageUploadButton
                  purpose="RALLY_MEDIA"
                  rallyId={rallyId}
                  label="Upload Screenshot"
                  disabled={mediaItems.length >= MAX_MEDIA_ITEMS}
                  onUploaded={(secureUrl) => {
                    setUploadError(null);
                    addMediaUrlField(secureUrl);
                  }}
                  onError={(msg) => setUploadError(msg)}
                />
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={mediaItems.length >= MAX_MEDIA_ITEMS}
                  onClick={() => addMediaUrlField('')}
                >
                  <Plus size={14} aria-hidden="true" />
                  <span>Add Image URL</span>
                </button>
              </div>
            )}
          </div>

          {fieldErrors.mediaItems && <span className="field-error">{fieldErrors.mediaItems}</span>}

          {mediaItems.length === 0 ? (
            <div className="callout-inset">
              <strong>No showcase screenshots attached</strong>
              <p style={{ color: 'var(--ink-muted)' }}>
                Upload product mockups or screenshots so prospective teammates can see what you are
                building.
              </p>
            </div>
          ) : (
            <div className="media-editor-grid">
              {mediaItems.map((item, idx) => {
                const imgErr = fieldErrors[`mediaItems[${idx}].imageUrl`];
                const capErr = fieldErrors[`mediaItems[${idx}].caption`];
                const validPreview = item.imageUrl.trim() && isValidHttpUrl(item.imageUrl.trim());
                return (
                  <article key={item.clientId} className="media-editor-card">
                    <div className="media-editor-thumb-wrap">
                      {validPreview ? (
                        <img
                          src={item.imageUrl.trim()}
                          alt={item.caption.trim() || `Showcase screenshot ${idx + 1}`}
                          className="media-editor-thumb"
                        />
                      ) : (
                        <span className="media-editor-placeholder">
                          <ImageIcon size={20} aria-hidden="true" />
                        </span>
                      )}
                    </div>
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 8, flex: 1, minWidth: 0 }}>
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                          <span className="mono-meta">IMAGE #{idx + 1}</span>
                          {isCloudinaryUrl(item.imageUrl) && (
                            <span className="chip chip-success">Uploaded image</span>
                          )}
                        </div>
                        <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                          {isCloudinaryUrl(item.imageUrl) && !isArchived && (
                            <button
                              type="button"
                              className="btn-text"
                              style={{ fontSize: 12 }}
                              onClick={() =>
                                setExpandedMediaUrlIds((prev) => ({
                                  ...prev,
                                  [item.clientId]: !prev[item.clientId],
                                }))
                              }
                            >
                              {expandedMediaUrlIds[item.clientId] ? 'Hide link' : 'Use external link'}
                            </button>
                          )}
                          {!isArchived && (
                            <button
                              type="button"
                              className="btn-text"
                              style={{ color: 'var(--destructive-ink)' }}
                              onClick={() => removeMediaItem(item.clientId)}
                            >
                              <Trash2 size={13} aria-hidden="true" />
                              <span>Remove</span>
                            </button>
                          )}
                        </div>
                      </div>
                      {(!isCloudinaryUrl(item.imageUrl) ||
                        Boolean(expandedMediaUrlIds[item.clientId]) ||
                        Boolean(imgErr)) && (
                        <input
                          type="url"
                          maxLength={2048}
                          disabled={isArchived}
                          className={`control${imgErr ? ' is-error' : ''}`}
                          placeholder="https://... image URL"
                          aria-label={`Showcase image ${idx + 1} URL`}
                          value={item.imageUrl}
                          onChange={(e) =>
                            updateMediaItem(item.clientId, { imageUrl: e.target.value })
                          }
                        />
                      )}
                      {imgErr && <span className="field-error">{imgErr}</span>}
                      <input
                        type="text"
                        maxLength={160}
                        disabled={isArchived}
                        className={`control${capErr ? ' is-error' : ''}`}
                        placeholder="Optional caption (e.g., Onboarding prototype, hardware PCB)"
                        aria-label={`Showcase image ${idx + 1} caption`}
                        value={item.caption}
                        onChange={(e) =>
                          updateMediaItem(item.clientId, { caption: e.target.value })
                        }
                      />
                      {capErr && <span className="field-error">{capErr}</span>}
                    </div>
                  </article>
                );
              })}
            </div>
          )}
        </div>
      </section>

      {/* 4. Open Roles (up to 15) */}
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
            <h2 className="section-h2">4. Open Roles</h2>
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
                      {!isArchived && (
                        <div className="preset-chips-row" aria-label="Suggested role names">
                          {ROLE_TITLE_PRESETS.map((preset) => (
                            <button
                              key={preset}
                              type="button"
                              className={`preset-chip-btn${role.title.trim() === preset ? ' is-selected' : ''}`}
                              onClick={() => updateRole(role.clientId, { title: preset })}
                            >
                              {preset}
                            </button>
                          ))}
                        </div>
                      )}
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
                      <div className="skill-custom-add-row">
                        <select
                          id={`role-skill-select-${role.clientId}`}
                          className="control"
                          style={{ maxWidth: 280 }}
                          value=""
                          disabled={skillsLoading || availableSkills.length === 0}
                          onChange={(e) => addSkillToRole(role.clientId, e.target.value)}
                        >
                          <option value="">
                            {skillsLoading
                              ? 'Loading skills...'
                              : availableSkills.length === 0
                                ? 'All catalog skills selected'
                                : '+ Pick from skill catalog...'}
                          </option>
                          {availableSkills.map((skill) => (
                            <option key={skill.id} value={skill.id}>
                              {skill.name}
                            </option>
                          ))}
                        </select>

                        <div style={{ display: 'flex', alignItems: 'center', gap: 6, flex: 1, minWidth: 210 }}>
                          <input
                            type="text"
                            maxLength={60}
                            className="control"
                            aria-label={`Add custom skill for Role #${index + 1}`}
                            placeholder="Not listed? Type custom skill (e.g. webrtc)"
                            value={roleCustomSkillDrafts[role.clientId] ?? ''}
                            onChange={(e) => {
                              setRoleCustomSkillDrafts((prev) => ({
                                ...prev,
                                [role.clientId]: e.target.value,
                              }));
                              if (roleCustomSkillErrors[role.clientId]) {
                                setRoleCustomSkillErrors((prev) => {
                                  const next = { ...prev };
                                  delete next[role.clientId];
                                  return next;
                                });
                              }
                            }}
                            onKeyDown={(e) => {
                              if (e.key === 'Enter') {
                                e.preventDefault();
                                void handleAddCustomSkillToRole(role.clientId);
                              }
                            }}
                          />
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            disabled={creatingRoleClientId === role.clientId}
                            onClick={() => void handleAddCustomSkillToRole(role.clientId)}
                          >
                            <Plus size={14} aria-hidden="true" />
                            <span>
                              {creatingRoleClientId === role.clientId ? 'Adding...' : 'Add Skill'}
                            </span>
                          </button>
                        </div>
                      </div>
                    )}
                    {roleCustomSkillErrors[role.clientId] && (
                      <span className="field-error">{roleCustomSkillErrors[role.clientId]}</span>
                    )}
                  </div>
                </article>
              );
            })}
          </div>
        )}
      </section>

      {mode === 'create' && (
        <section className="card" aria-label="Workspace starter tasks">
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
              <h2 className="section-h2">5. Workspace Starter Tasks (optional)</h2>
              <p className="field-hint">
                Pre-populate your Workspace Tasks board so your team sees immediate Day-1 milestones.
              </p>
            </div>
            <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
              <span className="mono-meta">
                {starterTasks.length} / {MAX_STARTER_TASKS} TASKS
              </span>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                disabled={starterTasks.length >= MAX_STARTER_TASKS}
                onClick={addStarterTask}
              >
                <Plus size={15} aria-hidden="true" />
                <span>Add Starter Task</span>
              </button>
            </div>
          </div>

          {fieldErrors.starterTasks && (
            <span className="field-error">{fieldErrors.starterTasks}</span>
          )}

          {starterTasks.length === 0 ? (
            <div className="callout-inset">
              <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <CheckSquare size={15} aria-hidden="true" style={{ color: 'var(--brand-evergreen)' }} />
                <strong>No starter tasks queued yet</strong>
              </div>
              <p style={{ color: 'var(--ink-muted)' }}>
                Pick a Kickoff Template above or click Add Starter Task to seed tasks into your new workspace.
              </p>
            </div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
              {starterTasks.map((task, idx) => {
                const tTitleErr = fieldErrors[`starterTasks[${idx}].title`];
                const tDescErr = fieldErrors[`starterTasks[${idx}].description`];
                return (
                  <div key={task.clientId} className="starter-task-row">
                    <div className="starter-task-top">
                      <input
                        type="text"
                        maxLength={200}
                        className={`control${tTitleErr ? ' is-error' : ''}`}
                        aria-label={`Starter task ${idx + 1} title`}
                        placeholder={`Starter task #${idx + 1} title`}
                        value={task.title}
                        onChange={(e) => updateStarterTask(task.clientId, { title: e.target.value })}
                      />
                      <select
                        className="control"
                        aria-label={`Starter task ${idx + 1} priority`}
                        value={task.priority}
                        onChange={(e) =>
                          updateStarterTask(task.clientId, {
                            priority: e.target.value as TaskPriority,
                          })
                        }
                      >
                        <option value="HIGH">High priority</option>
                        <option value="MEDIUM">Medium priority</option>
                        <option value="LOW">Low priority</option>
                      </select>
                      <button
                        type="button"
                        className="btn-text"
                        style={{ color: 'var(--destructive-ink)' }}
                        onClick={() => removeStarterTask(task.clientId)}
                        aria-label={`Remove starter task ${idx + 1}`}
                      >
                        <Trash2 size={14} aria-hidden="true" />
                        <span>Remove</span>
                      </button>
                    </div>
                    {tTitleErr && <span className="field-error">{tTitleErr}</span>}
                    <input
                      type="text"
                      maxLength={5000}
                      className={`control${tDescErr ? ' is-error' : ''}`}
                      aria-label={`Starter task ${idx + 1} notes`}
                      placeholder="Optional context or definition of done..."
                      value={task.description}
                      onChange={(e) =>
                        updateStarterTask(task.clientId, { description: e.target.value })
                      }
                    />
                    {tDescErr && <span className="field-error">{tDescErr}</span>}
                  </div>
                );
              })}
            </div>
          )}
        </section>
      )}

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

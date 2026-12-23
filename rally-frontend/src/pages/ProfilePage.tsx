import { useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Check, CheckCircle2, ExternalLink, Plus, RotateCcw, Search, ShieldCheck, X } from 'lucide-react';
import { Link } from 'react-router';
import { ApiError } from '../api/client';
import {
  changeAccountPassword,
  createSkill,
  fetchMyProfile,
  fetchSkills,
  resendVerificationEmail,
  updateMyProfile,
} from '../api/endpoints';
import type {
  Availability,
  ProfileResponse,
  SkillResponse,
  UpdateProfileRequest,
} from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { GitHubIcon, LinkedInIcon } from '../components/BrandIcons';
import { SkillChip } from '../components/Chips';
import { ErrorBanner } from '../components/Feedback';
import { HandleBadge } from '../components/HandleBadge';
import { ImageUploadButton } from '../components/ImageUploadControl';
import {
  AVAILABILITY_OPTIONS,
  WEEKDAY_OPTIONS,
  WEEKDAY_PRESETS,
  formatAvailability,
  formatDateShort,
  formatWeekdaySummary,
  getInitials,
  isCloudinaryUrl,
  isValidHttpUrl,
  isValidSkillKeyword,
  normalizeHttpUrl,
  normalizeSkillKeyword,
  sortWeekdays,
} from '../utils/formatters';

const DISPLAY_NAME_MIN = 2;
const DISPLAY_NAME_MAX = 80;
const USERNAME_MIN = 3;
const USERNAME_MAX = 30;
const USERNAME_REGEX = /^[a-z0-9][a-z0-9_-]{1,28}[a-z0-9]$/;
const BIO_MAX = 2000;
const URL_MAX = 2048;
const MAX_SKILLS = 20;

interface ProfileFormState {
  displayName: string;
  username: string;
  availability: Availability | '';
  availableDays: string[];
  bio: string;
  avatarUrl: string;
  githubUrl: string;
  linkedinUrl: string;
  portfolioUrl: string;
  selectedSkills: SkillResponse[];
}

type ProfileFieldKey =
  | 'displayName'
  | 'username'
  | 'availability'
  | 'availableDays'
  | 'bio'
  | 'avatarUrl'
  | 'githubUrl'
  | 'linkedinUrl'
  | 'portfolioUrl'
  | 'skillIds';

type FieldErrors = Partial<Record<ProfileFieldKey, string>>;

function sortSkillsByName(skills: SkillResponse[]): SkillResponse[] {
  return [...skills].sort((a, b) => a.name.localeCompare(b.name));
}

function normalizeUsernameInput(value: string): string {
  const trimmed = value.trim().toLowerCase();
  return trimmed.startsWith('@') ? trimmed.slice(1) : trimmed;
}

function profileToFormState(profile: ProfileResponse): ProfileFormState {
  return {
    displayName: profile.displayName ?? '',
    username: profile.username ?? '',
    availability: profile.availability ?? '',
    availableDays: sortWeekdays(profile.availableDays),
    bio: profile.bio ?? '',
    avatarUrl: profile.avatarUrl ?? '',
    githubUrl: profile.githubUrl ?? '',
    linkedinUrl: profile.linkedinUrl ?? '',
    portfolioUrl: profile.portfolioUrl ?? '',
    selectedSkills: sortSkillsByName(profile.skills ?? []),
  };
}

function validateProfileForm(form: ProfileFormState): FieldErrors {
  const errors: FieldErrors = {};

  const trimmedName = form.displayName.trim();
  if (!trimmedName) {
    errors.displayName = 'Display name is required.';
  } else if (trimmedName.length < DISPLAY_NAME_MIN || trimmedName.length > DISPLAY_NAME_MAX) {
    errors.displayName = `Display name must be between ${DISPLAY_NAME_MIN} and ${DISPLAY_NAME_MAX} characters.`;
  }

  const normalizedUsername = normalizeUsernameInput(form.username);
  if (!normalizedUsername) {
    errors.username = 'Username is required.';
  } else if (
    normalizedUsername.length < USERNAME_MIN ||
    normalizedUsername.length > USERNAME_MAX ||
    !USERNAME_REGEX.test(normalizedUsername)
  ) {
    errors.username =
      'Username must be 3–30 lowercase letters, numbers, hyphens, or underscores, and start/end with a letter or number.';
  }

  const trimmedBio = form.bio.trim();
  if (trimmedBio.length > BIO_MAX) {
    errors.bio = `Bio must not exceed ${BIO_MAX} characters.`;
  }

  const urlChecks: Array<{
    key: 'avatarUrl' | 'githubUrl' | 'linkedinUrl' | 'portfolioUrl';
    label: string;
    value: string;
  }> = [
    { key: 'avatarUrl', label: 'Avatar URL', value: form.avatarUrl },
    { key: 'githubUrl', label: 'GitHub URL', value: form.githubUrl },
    { key: 'linkedinUrl', label: 'LinkedIn URL', value: form.linkedinUrl },
    { key: 'portfolioUrl', label: 'Portfolio URL', value: form.portfolioUrl },
  ];

  for (const check of urlChecks) {
    const trimmed = check.value.trim();
    if (!trimmed) continue;
    const normalized = normalizeHttpUrl(trimmed);
    if (normalized.length > URL_MAX) {
      errors[check.key] = `${check.label} must not exceed ${URL_MAX} characters.`;
    } else if (!isValidHttpUrl(normalized)) {
      errors[check.key] = `Enter a valid ${check.label} starting with http:// or https://.`;
    }
  }

  if (form.selectedSkills.length > MAX_SKILLS) {
    errors.skillIds = `You can select at most ${MAX_SKILLS} skills.`;
  }

  return errors;
}

function serializeSkillIds(skills: SkillResponse[]): string {
  return skills
    .map((skill) => skill.id)
    .sort((a, b) => a - b)
    .join(',');
}

function formatLinkText(url: string): string {
  try {
    const parsed = new URL(url);
    const cleanedPath = parsed.pathname === '/' ? '' : parsed.pathname;
    return `${parsed.host}${cleanedPath}`;
  } catch {
    return url;
  }
}

export function ProfilePage() {
  const {
    user,
    isAuthenticated,
    isInitializing,
    mediaUploadConfigured,
    applyAuthSession,
    syncUserProfile,
  } = useAuth();
  const queryClient = useQueryClient();
  const profileQueryKey = ['my-profile', user?.id ?? 'anon'] as const;

  const [baselineProfile, setBaselineProfile] = useState<ProfileResponse | null>(null);
  const [form, setForm] = useState<ProfileFormState | null>(null);
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
  const [savedNotice, setSavedNotice] = useState<string | null>(null);
  const [avatarLoadError, setAvatarLoadError] = useState(false);

  const [skillSearch, setSkillSearch] = useState('');
  const [debouncedSkillSearch, setDebouncedSkillSearch] = useState('');
  const [skillActionError, setSkillActionError] = useState<string | null>(null);
  const [avatarUploadError, setAvatarUploadError] = useState<string | null>(null);
  const [showAvatarUrlInput, setShowAvatarUrlInput] = useState(false);

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [passwordError, setPasswordError] = useState<string | null>(null);
  const [passwordNotice, setPasswordNotice] = useState<string | null>(null);
  const [verificationSendNotice, setVerificationSendNotice] = useState<string | null>(null);

  const displayNameRef = useRef<HTMLInputElement | null>(null);
  const usernameRef = useRef<HTMLInputElement | null>(null);
  const bioRef = useRef<HTMLTextAreaElement | null>(null);
  const avatarUrlRef = useRef<HTMLInputElement | null>(null);
  const githubUrlRef = useRef<HTMLInputElement | null>(null);
  const linkedinUrlRef = useRef<HTMLInputElement | null>(null);
  const portfolioUrlRef = useRef<HTMLInputElement | null>(null);

  const profileQuery = useQuery({
    queryKey: profileQueryKey,
    queryFn: ({ signal }) => fetchMyProfile(signal),
    enabled: !isInitializing && isAuthenticated,
    refetchOnWindowFocus: false,
    retry: (failureCount, err) => {
      if (err instanceof ApiError && (err.status === 401 || err.status === 403 || err.status === 404)) {
        return false;
      }
      return failureCount < 1;
    },
  });

  // Hydrate draft form when profile loads initially or when switching accounts.
  useEffect(() => {
    const fetched = profileQuery.data;
    if (!fetched) return;
    if (!baselineProfile || baselineProfile.userId !== fetched.userId) {
      setBaselineProfile(fetched);
      setForm(profileToFormState(fetched));
      setFieldErrors({});
      setAvatarLoadError(false);
    }
    if (
      user &&
      (user.displayName !== fetched.displayName ||
        user.username !== fetched.username ||
        (user.avatarUrl ?? null) !== (fetched.avatarUrl ?? null))
    ) {
      syncUserProfile(fetched.displayName, fetched.username, fetched.avatarUrl);
    }
  }, [profileQuery.data, baselineProfile, user, syncUserProfile]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedSkillSearch(skillSearch);
    }, 180);
    return () => window.clearTimeout(timer);
  }, [skillSearch]);

  const trimmedSkillSearch = debouncedSkillSearch.trim();

  const skillsQuery = useQuery({
    queryKey: ['skills', trimmedSkillSearch],
    queryFn: ({ signal }) => fetchSkills(trimmedSkillSearch || undefined, signal),
    enabled: !isInitializing && isAuthenticated,
    staleTime: 60_000,
    placeholderData: keepPreviousData,
  });

  const createSkillMutation = useMutation({
    mutationFn: (rawName: string) => createSkill(rawName),
    onMutate: () => {
      setSkillActionError(null);
    },
    onSuccess: (created) => {
      queryClient.invalidateQueries({ queryKey: ['skills'] });
      if (form && !selectedSkillIds.has(created.id)) {
        if (form.selectedSkills.length >= MAX_SKILLS) {
          setFieldErrors((prev) => ({
            ...prev,
            skillIds: `You can select at most ${MAX_SKILLS} skills.`,
          }));
        } else {
          updateField('selectedSkills', sortSkillsByName([...form.selectedSkills, created]));
        }
      }
      setSkillSearch('');
      setDebouncedSkillSearch('');
    },
    onError: (err) => {
      setSkillActionError(
        err instanceof Error ? err.message : 'Unable to add this custom skill right now.'
      );
    },
  });

  // Clear preview load-error flag whenever the avatar URL input changes.
  const currentAvatarInput = form?.avatarUrl ?? '';
  useEffect(() => {
    setAvatarLoadError(false);
  }, [currentAvatarInput]);

  const updateMutation = useMutation({
    mutationFn: (payload: UpdateProfileRequest) => updateMyProfile(payload),
    onMutate: () => {
      setSavedNotice(null);
    },
    onSuccess: (updated) => {
      queryClient.setQueryData(profileQueryKey, updated);
      syncUserProfile(updated.displayName, updated.username, updated.avatarUrl);
      queryClient.invalidateQueries({ queryKey: ['rallies'] });
      queryClient.invalidateQueries({ queryKey: ['rally'] });
      queryClient.invalidateQueries({ queryKey: ['my-rallies'] });
      queryClient.invalidateQueries({ queryKey: ['workspace-overview'] });
      queryClient.invalidateQueries({ queryKey: ['workspace-tasks'] });
      queryClient.invalidateQueries({ queryKey: ['workspace-resources'] });
      queryClient.invalidateQueries({ queryKey: ['workspace-meetings'] });
      queryClient.invalidateQueries({ queryKey: ['rally-applications'] });
      queryClient.invalidateQueries({ queryKey: ['my-applications'] });
      queryClient.invalidateQueries({ queryKey: ['rally-invitations'] });
      queryClient.invalidateQueries({ queryKey: ['my-invitations'] });
      queryClient.invalidateQueries({ queryKey: ['builder-profile'] });
      queryClient.invalidateQueries({ queryKey: ['builder-search'] });
      setBaselineProfile(updated);
      setForm(profileToFormState(updated));
      setFieldErrors({});
      setSavedNotice('Profile saved.');
    },
    onError: (err) => {
      if (err instanceof ApiError && err.violations.length > 0) {
        const mapped: FieldErrors = {};
        for (const violation of err.violations) {
          const key = violation.field as ProfileFieldKey;
          if (!mapped[key]) {
            mapped[key] = violation.message;
          }
        }
        setFieldErrors(mapped);
      } else if (err instanceof ApiError && err.status === 409) {
        setFieldErrors((prev) => ({
          ...prev,
          username: err.message,
        }));
      }
    },
  });

  const passwordMutation = useMutation({
    mutationFn: () =>
      changeAccountPassword({
        currentPassword: user?.hasPassword === false ? null : currentPassword,
        newPassword,
      }),
    onMutate: () => {
      setPasswordError(null);
      setPasswordNotice(null);
    },
    onSuccess: (auth) => {
      applyAuthSession?.(auth);
      setCurrentPassword('');
      setNewPassword('');
      setPasswordNotice(
        user?.hasPassword === false
          ? 'Password added to your account.'
          : 'Password updated successfully.'
      );
    },
    onError: (err) => {
      setPasswordError(err instanceof Error ? err.message : 'Unable to update password.');
    },
  });

  const resendVerifyMutation = useMutation({
    mutationFn: () => resendVerificationEmail({ email: user?.email ?? '' }),
    onSuccess: (res) => {
      setVerificationSendNotice(res.message);
    },
    onError: (err) => {
      setVerificationSendNotice(err instanceof Error ? err.message : 'Could not send code.');
    },
  });

  const handlePasswordSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setPasswordError(null);
    setPasswordNotice(null);
    if (user?.hasPassword !== false && !currentPassword) {
      setPasswordError('Current password is required.');
      return;
    }
    if (newPassword.length < 8 || newPassword.length > 72) {
      setPasswordError('New password must be between 8 and 72 characters.');
      return;
    }
    passwordMutation.mutate();
  };

  const baselineForm = useMemo(
    () => (baselineProfile ? profileToFormState(baselineProfile) : null),
    [baselineProfile]
  );

  const isDirty = useMemo(() => {
    if (!form || !baselineForm) return false;
    return (
      form.displayName !== baselineForm.displayName ||
      normalizeUsernameInput(form.username) !== baselineForm.username ||
      form.availability !== baselineForm.availability ||
      sortWeekdays(form.availableDays).join(',') !== sortWeekdays(baselineForm.availableDays).join(',') ||
      form.bio !== baselineForm.bio ||
      form.avatarUrl !== baselineForm.avatarUrl ||
      form.githubUrl !== baselineForm.githubUrl ||
      form.linkedinUrl !== baselineForm.linkedinUrl ||
      form.portfolioUrl !== baselineForm.portfolioUrl ||
      serializeSkillIds(form.selectedSkills) !== serializeSkillIds(baselineForm.selectedSkills)
    );
  }, [form, baselineForm]);

  const selectedSkillIds = useMemo(() => {
    return new Set((form?.selectedSkills ?? []).map((skill) => skill.id));
  }, [form?.selectedSkills]);

  const updateField = <K extends keyof ProfileFormState>(field: K, value: ProfileFormState[K]) => {
    setForm((prev) => (prev ? { ...prev, [field]: value } : prev));
    if (savedNotice) {
      setSavedNotice(null);
    }
    if (updateMutation.isError) {
      updateMutation.reset();
    }
    const errorKey: ProfileFieldKey = field === 'selectedSkills' ? 'skillIds' : field;
    setFieldErrors((prev) => {
      if (!prev[errorKey]) return prev;
      const next = { ...prev };
      delete next[errorKey];
      return next;
    });
  };

  const toggleSkill = (skill: SkillResponse) => {
    if (!form) return;
    const exists = selectedSkillIds.has(skill.id);
    if (exists) {
      updateField(
        'selectedSkills',
        form.selectedSkills.filter((item) => item.id !== skill.id)
      );
      return;
    }
    if (form.selectedSkills.length >= MAX_SKILLS) {
      setFieldErrors((prev) => ({
        ...prev,
        skillIds: `You can select at most ${MAX_SKILLS} skills.`,
      }));
      return;
    }
    updateField('selectedSkills', sortSkillsByName([...form.selectedSkills, skill]));
  };

  const handleReset = () => {
    if (!baselineProfile) return;
    setForm(profileToFormState(baselineProfile));
    setFieldErrors({});
    setSavedNotice(null);
    updateMutation.reset();
  };

  const focusFirstError = (errors: FieldErrors) => {
    if (errors.displayName) {
      displayNameRef.current?.focus();
    } else if (errors.username) {
      usernameRef.current?.focus();
    } else if (errors.bio) {
      bioRef.current?.focus();
    } else if (errors.avatarUrl) {
      avatarUrlRef.current?.focus();
    } else if (errors.githubUrl) {
      githubUrlRef.current?.focus();
    } else if (errors.linkedinUrl) {
      linkedinUrlRef.current?.focus();
    } else if (errors.portfolioUrl) {
      portfolioUrlRef.current?.focus();
    }
  };

  const toggleAvailableDay = (dayCode: string) => {
    if (!form) return;
    const exists = form.availableDays.includes(dayCode);
    const next = exists
      ? form.availableDays.filter((item) => item !== dayCode)
      : sortWeekdays([...form.availableDays, dayCode]);
    updateField('availableDays', next);
  };

  const submitProfile = () => {
    if (!form || updateMutation.isPending) return;

    const validationErrors = validateProfileForm(form);
    if (Object.keys(validationErrors).length > 0) {
      setFieldErrors(validationErrors);
      setSavedNotice(null);
      focusFirstError(validationErrors);
      return;
    }

    const trimmedAvatar = form.avatarUrl.trim();
    const trimmedGithub = form.githubUrl.trim();
    const trimmedLinkedin = form.linkedinUrl.trim();
    const trimmedPortfolio = form.portfolioUrl.trim();

    const payload: UpdateProfileRequest = {
      displayName: form.displayName.trim(),
      username: normalizeUsernameInput(form.username),
      bio: form.bio.trim() || null,
      avatarUrl: trimmedAvatar ? normalizeHttpUrl(trimmedAvatar) : null,
      githubUrl: trimmedGithub ? normalizeHttpUrl(trimmedGithub) : null,
      linkedinUrl: trimmedLinkedin ? normalizeHttpUrl(trimmedLinkedin) : null,
      portfolioUrl: trimmedPortfolio ? normalizeHttpUrl(trimmedPortfolio) : null,
      availability: form.availability || null,
      availableDays: sortWeekdays(form.availableDays),
      skillIds: form.selectedSkills.map((skill) => skill.id),
    };

    updateMutation.mutate(payload);
  };

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    submitProfile();
  };

  if (isInitializing || profileQuery.isPending) {
    return (
      <div className="container" style={{ paddingBottom: 56 }}>
        <div className="page-head">
          <div style={{ width: '100%' }}>
            <div className="skeleton" style={{ width: 200, height: 38 }} />
            <div className="skeleton" style={{ width: 340, height: 18, marginTop: 10 }} />
          </div>
        </div>
        <div className="profile-layout" aria-label="Loading profile">
          <div className="card">
            <div style={{ display: 'flex', justifyContent: 'space-between', gap: 12 }}>
              <div className="skeleton" style={{ width: 110, height: 22 }} />
              <div className="skeleton" style={{ width: 84, height: 22 }} />
            </div>
            <div style={{ display: 'flex', alignItems: 'center', gap: 14 }}>
              <div className="skeleton" style={{ width: 56, height: 56, borderRadius: 999 }} />
              <div style={{ flex: 1, display: 'flex', flexDirection: 'column', gap: 8 }}>
                <div className="skeleton" style={{ width: '65%', height: 22 }} />
                <div className="skeleton" style={{ width: '48%', height: 14 }} />
              </div>
            </div>
            <div className="skeleton" style={{ width: '100%', height: 54 }} />
            <div style={{ display: 'flex', gap: 8 }}>
              <div className="skeleton" style={{ width: 76, height: 24 }} />
              <div className="skeleton" style={{ width: 92, height: 24 }} />
            </div>
          </div>

          <div className="card">
            <div className="skeleton" style={{ width: 160, height: 26 }} />
            <div className="grid-2">
              <div className="skeleton" style={{ width: '100%', height: 42 }} />
              <div className="skeleton" style={{ width: '100%', height: 42 }} />
            </div>
            <div className="skeleton" style={{ width: '100%', height: 96 }} />
            <div className="skeleton" style={{ width: '100%', height: 42 }} />
            <div className="grid-2">
              <div className="skeleton" style={{ width: '100%', height: 42 }} />
              <div className="skeleton" style={{ width: '100%', height: 42 }} />
            </div>
            <div className="skeleton" style={{ width: '100%', height: 120 }} />
          </div>
        </div>
      </div>
    );
  }

  if (profileQuery.isError) {
    return (
      <div className="container" style={{ paddingTop: 32, paddingBottom: 56 }}>
        <div className="page-head" style={{ paddingTop: 0 }}>
          <div>
            <h1 className="page-title">My Profile</h1>
            <p className="page-sub">Manage how teammates and Rally owners see you across Rally.</p>
          </div>
        </div>
        <ErrorBanner
          title="Could not load your profile"
          message={profileQuery.error.message}
          onRetry={() => profileQuery.refetch()}
        />
      </div>
    );
  }

  if (!form || !baselineProfile) {
    return null;
  }

  const previewName = form.displayName.trim() || baselineProfile.displayName || 'Builder';
  const normalizedDraftHandle = normalizeUsernameInput(form.username);
  const previewUsername = normalizedDraftHandle || baselineProfile.username || 'builder';
  const trimmedAvatarUrl = form.avatarUrl.trim();
  const normalizedPreviewAvatar = trimmedAvatarUrl ? normalizeHttpUrl(trimmedAvatarUrl) : '';
  const showAvatarImage = isValidHttpUrl(normalizedPreviewAvatar) && !avatarLoadError;

  const trimmedGithubUrl = form.githubUrl.trim();
  const normalizedPreviewGithub = trimmedGithubUrl ? normalizeHttpUrl(trimmedGithubUrl) : '';
  const hasValidGithub = isValidHttpUrl(normalizedPreviewGithub);

  const trimmedLinkedinUrl = form.linkedinUrl.trim();
  const normalizedPreviewLinkedin = trimmedLinkedinUrl ? normalizeHttpUrl(trimmedLinkedinUrl) : '';
  const hasValidLinkedin = isValidHttpUrl(normalizedPreviewLinkedin);

  const trimmedPortfolioUrl = form.portfolioUrl.trim();
  const normalizedPreviewPortfolio = trimmedPortfolioUrl
    ? normalizeHttpUrl(trimmedPortfolioUrl)
    : '';
  const hasValidPortfolio = isValidHttpUrl(normalizedPreviewPortfolio);

  const selectedDays = sortWeekdays(form.availableDays);
  const avatarIsCloudinary = isCloudinaryUrl(trimmedAvatarUrl);
  const shouldShowAvatarUrlInput =
    showAvatarUrlInput || Boolean(fieldErrors.avatarUrl) || !mediaUploadConfigured;

  const trimmedBio = form.bio.trim();
  const catalogSkills = skillsQuery.data ?? [];
  const remainingChars = BIO_MAX - trimmedBio.length;
  const atSkillLimit = form.selectedSkills.length >= MAX_SKILLS;
  const typedSkillNormalized = normalizeSkillKeyword(skillSearch);
  const hasExactCatalogOrSelectedMatch =
    Boolean(typedSkillNormalized) &&
    (catalogSkills.some((s) => s.name.toLowerCase() === typedSkillNormalized) ||
      form.selectedSkills.some((s) => s.name.toLowerCase() === typedSkillNormalized));
  const canCreateCustomSkill =
    Boolean(typedSkillNormalized) &&
    !hasExactCatalogOrSelectedMatch &&
    !atSkillLimit &&
    isValidSkillKeyword(typedSkillNormalized);

  const handleAddCustomSkill = () => {
    if (!typedSkillNormalized) return;
    if (atSkillLimit) {
      setSkillActionError(`Remove one skill below before adding "${typedSkillNormalized}".`);
      return;
    }
    if (!isValidSkillKeyword(typedSkillNormalized)) {
      setSkillActionError(
        'Skill must start with a letter or number and use letters, numbers, -, ., /, +, or #.'
      );
      return;
    }
    createSkillMutation.mutate(typedSkillNormalized);
  };

  return (
    <div className="container">
      <div className="page-head">
        <div>
          <h1 className="page-title">My Profile</h1>
          <p className="page-sub">
            Manage how teammates and Rally owners see you across the platform.
          </p>
        </div>
        {isDirty && <span className="chip chip-marigold">Unsaved changes</span>}
      </div>

      <div className="profile-layout">
        <aside className="card" aria-label="Profile preview">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
            <span className="chip chip-evergreen">Builder preview</span>
            {form.availability ? (
              <span className="chip chip-marigold">{formatAvailability(form.availability)}</span>
            ) : (
              <span className="chip chip-neutral">Availability not set</span>
            )}
          </div>

          <div className="profile-preview-head">
            {showAvatarImage ? (
              <img
                src={normalizedPreviewAvatar}
                alt={`${previewName}'s avatar`}
                className="avatar-lg-img"
                onError={() => setAvatarLoadError(true)}
              />
            ) : (
              <span className="avatar-lg" aria-hidden="true">
                {getInitials(previewName)}
              </span>
            )}
            <div style={{ minWidth: 0 }}>
              <h2 className="section-h2" style={{ overflowWrap: 'anywhere' }}>
                {previewName}
              </h2>
              {previewUsername && <HandleBadge username={previewUsername} />}
              <p style={{ fontSize: 13, color: 'var(--ink-muted)', marginTop: 6 }}>
                Availability: {formatAvailability(form.availability || null)}
                {selectedDays.length > 0 && ` · ${formatWeekdaySummary(selectedDays)}`}
              </p>
            </div>
          </div>

          {selectedDays.length > 0 && (
            <div className="profile-days-strip" aria-label="Preview available weekdays">
              {WEEKDAY_OPTIONS.map((day) => (
                <span
                  key={day.value}
                  className={`profile-day-dot${selectedDays.includes(day.value) ? ' is-active' : ''}`}
                >
                  {day.shortLabel}
                </span>
              ))}
            </div>
          )}

          {trimmedBio ? (
            <p style={{ fontSize: 14.5, color: 'var(--ink-primary)', whiteSpace: 'pre-wrap' }}>
              {trimmedBio}
            </p>
          ) : (
            <p style={{ fontSize: 14, color: 'var(--ink-subtle)' }}>
              Add a short bio so Rally owners understand your background and what you want to build.
            </p>
          )}

          <div className="profile-links">
            <div className="profile-link-chips">
              {hasValidGithub && (
                <a
                  href={normalizedPreviewGithub}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="profile-link-pill"
                >
                  <GitHubIcon size={14} />
                  <span>{formatLinkText(normalizedPreviewGithub)}</span>
                  <ExternalLink size={12} aria-hidden="true" />
                </a>
              )}
              {hasValidLinkedin && (
                <a
                  href={normalizedPreviewLinkedin}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="profile-link-pill is-linkedin"
                >
                  <LinkedInIcon size={14} />
                  <span>{formatLinkText(normalizedPreviewLinkedin)}</span>
                  <ExternalLink size={12} aria-hidden="true" />
                </a>
              )}
              {hasValidPortfolio && (
                <a
                  href={normalizedPreviewPortfolio}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="profile-link-pill"
                >
                  <span>{formatLinkText(normalizedPreviewPortfolio)}</span>
                  <ExternalLink size={12} aria-hidden="true" />
                </a>
              )}
              {!hasValidGithub && !hasValidLinkedin && !hasValidPortfolio && (
                <span style={{ color: 'var(--ink-subtle)', fontSize: 13.5 }}>
                  Add your GitHub, LinkedIn, or portfolio link below.
                </span>
              )}
            </div>
          </div>

          <div
            style={{
              display: 'flex',
              flexDirection: 'column',
              gap: 8,
              paddingTop: 12,
              borderTop: '1px solid var(--border-subtle)',
            }}
          >
            <span style={{ fontSize: 12.5, fontWeight: 700, color: 'var(--ink-muted)' }}>
              Skills ({form.selectedSkills.length} of {MAX_SKILLS})
            </span>
            {form.selectedSkills.length > 0 ? (
              <div className="skills-wrap">
                {form.selectedSkills.map((skill) => (
                  <SkillChip key={skill.id} name={skill.name} />
                ))}
              </div>
            ) : (
              <p className="field-hint">No skills selected yet.</p>
            )}
          </div>

          <div
            className="mono-meta"
            style={{ paddingTop: 10, borderTop: '1px solid var(--border-subtle)' }}
          >
            Last updated {formatDateShort(baselineProfile.updatedAt)}
          </div>
        </aside>

        <section className="card" aria-label="Edit profile">
          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              gap: 12,
              flexWrap: 'wrap',
            }}
          >
            <h2 className="section-h2">Edit Profile</h2>
            <span className="mono-meta">Profile changes sync across Rally</span>
          </div>

          {savedNotice && (
            <div className="alert alert-success" role="status">
              <strong style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                <CheckCircle2 size={16} aria-hidden="true" />
                {savedNotice}
              </strong>
              <button
                type="button"
                className="btn-text"
                onClick={() => setSavedNotice(null)}
                aria-label="Dismiss saved message"
                style={{ color: 'var(--success-ink)' }}
              >
                Dismiss
              </button>
            </div>
          )}

          {updateMutation.isError && (
            <ErrorBanner
              title="Could not save profile"
              message={updateMutation.error.message}
              onRetry={submitProfile}
            />
          )}

          <form onSubmit={handleSubmit} noValidate style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
            <div className="grid-2">
              <div className="field">
                <div className="label-row">
                  <label htmlFor="profile-display-name" className="field-label">
                    Display name
                  </label>
                  <span className="mono-meta">
                    {form.displayName.trim().length}/{DISPLAY_NAME_MAX}
                  </span>
                </div>
                <input
                  ref={displayNameRef}
                  id="profile-display-name"
                  type="text"
                  maxLength={DISPLAY_NAME_MAX + 20}
                  className={`control${fieldErrors.displayName ? ' is-error' : ''}`}
                  value={form.displayName}
                  onChange={(e) => updateField('displayName', e.target.value)}
                  aria-invalid={Boolean(fieldErrors.displayName)}
                  aria-describedby={
                    fieldErrors.displayName ? 'profile-display-name-error' : 'profile-display-name-hint'
                  }
                  required
                />
                {fieldErrors.displayName ? (
                  <span id="profile-display-name-error" className="field-error">
                    {fieldErrors.displayName}
                  </span>
                ) : (
                  <span id="profile-display-name-hint" className="field-hint">
                    2–80 characters shown on Rallies, applications, and chat.
                  </span>
                )}
              </div>

              <div className="field">
                <div className="label-row">
                  <label htmlFor="profile-username" className="field-label">
                    Username
                  </label>
                  <span className="mono-meta">
                    {normalizedDraftHandle.length}/{USERNAME_MAX}
                  </span>
                </div>
                <div className="control-prefix-wrap">
                  <span className="control-prefix" aria-hidden="true">
                    @
                  </span>
                  <input
                    ref={usernameRef}
                    id="profile-username"
                    type="text"
                    maxLength={USERNAME_MAX + 5}
                    className={`control${fieldErrors.username ? ' is-error' : ''}`}
                    value={form.username}
                    onChange={(e) => updateField('username', e.target.value)}
                    aria-invalid={Boolean(fieldErrors.username)}
                    aria-describedby={
                      fieldErrors.username ? 'profile-username-error' : 'profile-username-hint'
                    }
                    autoCapitalize="none"
                    autoCorrect="off"
                    spellCheck={false}
                    required
                  />
                </div>
                {fieldErrors.username ? (
                  <span id="profile-username-error" className="field-error">
                    {fieldErrors.username}
                  </span>
                ) : (
                  <span id="profile-username-hint" className="field-hint">
                    Unique 3–30 character handle (a–z, 0–9, -, _). Share @{previewUsername} so Rally owners can invite you.
                  </span>
                )}
              </div>
            </div>

            <div className="field">
              <label htmlFor="profile-availability" className="field-label">
                Commitment level
              </label>
              <select
                id="profile-availability"
                className={`control${fieldErrors.availability ? ' is-error' : ''}`}
                value={form.availability}
                onChange={(e) => updateField('availability', e.target.value as Availability | '')}
                aria-invalid={Boolean(fieldErrors.availability)}
              >
                <option value="">Not specified</option>
                {AVAILABILITY_OPTIONS.map((option) => (
                  <option key={option.value} value={option.value}>
                    {option.label}
                  </option>
                ))}
              </select>
              {fieldErrors.availability && (
                <span className="field-error">{fieldErrors.availability}</span>
              )}
            </div>

            <div className="field">
              <div className="weekday-matrix-header">
                <span className="field-label">Available weekdays</span>
                <div className="weekday-presets" role="group" aria-label="Availability presets">
                  {WEEKDAY_PRESETS.map((preset) => (
                    <button
                      key={preset.label}
                      type="button"
                      className="weekday-preset-btn"
                      onClick={() => updateField('availableDays', preset.days)}
                    >
                      {preset.label}
                    </button>
                  ))}
                </div>
              </div>
              <div className="weekday-pills-grid" role="group" aria-label="Select available days">
                {WEEKDAY_OPTIONS.map((day) => {
                  const selected = selectedDays.includes(day.value);
                  return (
                    <button
                      key={day.value}
                      type="button"
                      aria-pressed={selected}
                      aria-label={day.label}
                      className={`weekday-pill${selected ? ' is-selected' : ''}`}
                      onClick={() => toggleAvailableDay(day.value)}
                    >
                      {day.shortLabel}
                    </button>
                  );
                })}
              </div>
              <span className="field-hint">
                {selectedDays.length > 0
                  ? `${formatWeekdaySummary(selectedDays)} — shown on your builder card so teammates know when you sprint.`
                  : 'Pick the weekdays you are usually free for build sessions and calls.'}
              </span>
            </div>

            <div className="field">
              <div className="label-row">
                <label htmlFor="profile-bio" className="field-label">
                  Bio
                </label>
                <span className="mono-meta">
                  {trimmedBio.length}/{BIO_MAX}
                </span>
              </div>
              <textarea
                ref={bioRef}
                id="profile-bio"
                rows={4}
                className={`control${fieldErrors.bio ? ' is-error' : ''}`}
                value={form.bio}
                onChange={(e) => updateField('bio', e.target.value)}
                placeholder="Share what you build, tools you enjoy, and how you like to collaborate."
                aria-invalid={Boolean(fieldErrors.bio)}
                aria-describedby={fieldErrors.bio ? 'profile-bio-error' : 'profile-bio-hint'}
              />
              {fieldErrors.bio ? (
                <span id="profile-bio-error" className="field-error">
                  {fieldErrors.bio}
                </span>
              ) : (
                <span id="profile-bio-hint" className="field-hint">
                  {remainingChars >= 0
                    ? `${remainingChars} characters remaining.`
                    : `${Math.abs(remainingChars)} characters over limit.`}
                </span>
              )}
            </div>

            <div className="field">
              <div className="label-row">
                <label htmlFor="profile-avatar-url" className="field-label">
                  Profile photo
                </label>
                {mediaUploadConfigured && (
                  <button
                    type="button"
                    className="btn-text"
                    style={{ fontSize: 12.5 }}
                    aria-expanded={showAvatarUrlInput}
                    onClick={() => setShowAvatarUrlInput((open) => !open)}
                  >
                    {showAvatarUrlInput ? 'Hide link option' : 'Use external image link'}
                  </button>
                )}
              </div>

              <div className="photo-upload-surface">
                <div className="photo-upload-main">
                  <div className="photo-upload-identity">
                    {showAvatarImage ? (
                      <img
                        src={normalizedPreviewAvatar}
                        alt=""
                        className="avatar-sm-img"
                        style={{ width: 42, height: 42, borderRadius: '50%', objectFit: 'cover' }}
                      />
                    ) : (
                      <span className="avatar-sm" aria-hidden="true">
                        {getInitials(previewName)}
                      </span>
                    )}
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 2 }}>
                      <strong style={{ fontSize: 13.5 }}>
                        {trimmedAvatarUrl
                          ? avatarIsCloudinary
                            ? 'Custom photo active'
                            : 'External photo linked'
                          : 'Using monogram initials'}
                      </strong>
                      <span className="field-hint">
                        {avatarIsCloudinary
                          ? 'Hosted securely — storage link stays hidden.'
                          : 'JPG, PNG, WebP, or GIF shown across cards & workspaces.'}
                      </span>
                    </div>
                  </div>
                  <div className="photo-upload-actions">
                    <ImageUploadButton
                      purpose="AVATAR"
                      label={trimmedAvatarUrl ? 'Change Photo' : 'Upload photo'}
                      onUploaded={(url) => {
                        setAvatarUploadError(null);
                        setShowAvatarUrlInput(false);
                        updateField('avatarUrl', url);
                      }}
                      onError={(msg) => setAvatarUploadError(msg)}
                    />
                    {trimmedAvatarUrl && (
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        onClick={() => {
                          setAvatarUploadError(null);
                          updateField('avatarUrl', '');
                        }}
                      >
                        Remove
                      </button>
                    )}
                  </div>
                </div>

                {shouldShowAvatarUrlInput && (
                  <input
                    ref={avatarUrlRef}
                    id="profile-avatar-url"
                    type="url"
                    className={`control${fieldErrors.avatarUrl || avatarUploadError ? ' is-error' : ''}`}
                    value={avatarIsCloudinary ? '' : form.avatarUrl}
                    onChange={(e) => {
                      setAvatarUploadError(null);
                      updateField('avatarUrl', e.target.value);
                    }}
                    placeholder="https://example.org/avatar.png"
                    aria-label="External avatar image URL"
                    aria-invalid={Boolean(fieldErrors.avatarUrl || avatarUploadError)}
                    aria-describedby={
                      fieldErrors.avatarUrl ? 'profile-avatar-url-error' : 'profile-avatar-url-hint'
                    }
                  />
                )}
              </div>

              {fieldErrors.avatarUrl || avatarUploadError ? (
                <span id="profile-avatar-url-error" className="field-error">
                  {fieldErrors.avatarUrl || avatarUploadError}
                </span>
              ) : isValidHttpUrl(normalizedPreviewAvatar) && avatarLoadError ? (
                <span id="profile-avatar-url-hint" className="field-hint">
                  Preview image could not load; initials will be shown if saved as-is.
                </span>
              ) : (
                <span id="profile-avatar-url-hint" className="field-hint">
                  {mediaUploadConfigured
                    ? 'Upload a photo above or expand "Use external image link", then click Save Profile.'
                    : 'Optional image link (JPG, PNG, WebP, or GIF).'}
                </span>
              )}
            </div>

            <div className="grid-2">
              <div className="field">
                <div className="label-row">
                  <label htmlFor="profile-github-url" className="field-label">
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                      <GitHubIcon size={14} />
                      <span>GitHub URL</span>
                    </span>
                  </label>
                  <span className="mono-meta">max {URL_MAX}</span>
                </div>
                <input
                  ref={githubUrlRef}
                  id="profile-github-url"
                  type="url"
                  className={`control${fieldErrors.githubUrl ? ' is-error' : ''}`}
                  value={form.githubUrl}
                  onChange={(e) => updateField('githubUrl', e.target.value)}
                  placeholder="https://github.com/username"
                  aria-invalid={Boolean(fieldErrors.githubUrl)}
                  aria-describedby={fieldErrors.githubUrl ? 'profile-github-url-error' : undefined}
                />
                {fieldErrors.githubUrl && (
                  <span id="profile-github-url-error" className="field-error">
                    {fieldErrors.githubUrl}
                  </span>
                )}
              </div>

              <div className="field">
                <div className="label-row">
                  <label htmlFor="profile-linkedin-url" className="field-label">
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                      <LinkedInIcon size={14} />
                      <span>LinkedIn URL</span>
                    </span>
                  </label>
                  <span className="mono-meta">max {URL_MAX}</span>
                </div>
                <input
                  ref={linkedinUrlRef}
                  id="profile-linkedin-url"
                  type="url"
                  className={`control${fieldErrors.linkedinUrl ? ' is-error' : ''}`}
                  value={form.linkedinUrl}
                  onChange={(e) => updateField('linkedinUrl', e.target.value)}
                  placeholder="https://linkedin.com/in/your-handle"
                  aria-invalid={Boolean(fieldErrors.linkedinUrl)}
                  aria-describedby={
                    fieldErrors.linkedinUrl ? 'profile-linkedin-url-error' : undefined
                  }
                />
                {fieldErrors.linkedinUrl && (
                  <span id="profile-linkedin-url-error" className="field-error">
                    {fieldErrors.linkedinUrl}
                  </span>
                )}
              </div>
            </div>

            <div className="field">
              <div className="label-row">
                <label htmlFor="profile-portfolio-url" className="field-label">
                  Portfolio URL
                </label>
                <span className="mono-meta">max {URL_MAX}</span>
              </div>
              <input
                ref={portfolioUrlRef}
                id="profile-portfolio-url"
                type="url"
                className={`control${fieldErrors.portfolioUrl ? ' is-error' : ''}`}
                value={form.portfolioUrl}
                onChange={(e) => updateField('portfolioUrl', e.target.value)}
                placeholder="https://your-site.example.org"
                aria-invalid={Boolean(fieldErrors.portfolioUrl)}
                aria-describedby={
                  fieldErrors.portfolioUrl ? 'profile-portfolio-url-error' : undefined
                }
              />
              {fieldErrors.portfolioUrl && (
                <span id="profile-portfolio-url-error" className="field-error">
                  {fieldErrors.portfolioUrl}
                </span>
              )}
            </div>

            <div className="field">
              <div className="label-row">
                <label htmlFor="profile-skill-search" className="field-label">
                  Skills from Rally catalog
                </label>
                <span className="mono-meta">
                  {form.selectedSkills.length} / {MAX_SKILLS} selected
                </span>
              </div>

              <div className="skill-search-controls">
                <div style={{ position: 'relative', flex: 1, minWidth: 0 }}>
                  <Search
                    size={15}
                    aria-hidden="true"
                    style={{
                      position: 'absolute',
                      left: 11,
                      top: '50%',
                      transform: 'translateY(-50%)',
                      color: 'var(--ink-subtle)',
                      pointerEvents: 'none',
                    }}
                  />
                  <input
                    id="profile-skill-search"
                    type="search"
                    className="control"
                    style={{ paddingLeft: 34 }}
                    value={skillSearch}
                    onChange={(e) => {
                      setSkillSearch(e.target.value);
                      if (skillActionError) setSkillActionError(null);
                    }}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter') {
                        e.preventDefault();
                        if (canCreateCustomSkill && !createSkillMutation.isPending) {
                          handleAddCustomSkill();
                        }
                      }
                    }}
                    placeholder="Search or type custom skill (e.g. React, Rust, WebRTC)"
                    aria-describedby="profile-skill-search-status"
                  />
                </div>
                {skillSearch && (
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={() => {
                      setSkillSearch('');
                      setDebouncedSkillSearch('');
                    }}
                  >
                    Clear
                  </button>
                )}
              </div>

              {fieldErrors.skillIds && <span className="field-error">{fieldErrors.skillIds}</span>}
              {skillActionError && <span className="field-error">{skillActionError}</span>}

              {skillsQuery.isError ? (
                <ErrorBanner
                  title="Could not load skills catalog"
                  message={skillsQuery.error.message}
                  onRetry={() => skillsQuery.refetch()}
                />
              ) : (
                <div
                  className="skill-catalog-box"
                  role="group"
                  aria-label="Rally skills catalog results"
                >
                  {skillsQuery.isPending ? (
                    <>
                      <div className="skeleton" style={{ width: 84, height: 28, borderRadius: 999 }} />
                      <div className="skeleton" style={{ width: 108, height: 28, borderRadius: 999 }} />
                      <div className="skeleton" style={{ width: 72, height: 28, borderRadius: 999 }} />
                      <div className="skeleton" style={{ width: 96, height: 28, borderRadius: 999 }} />
                    </>
                  ) : (
                    <>
                      {catalogSkills.length === 0 && !canCreateCustomSkill && (
                        <span className="field-hint">
                          {trimmedSkillSearch
                            ? `No catalog skills matched "${trimmedSkillSearch}".`
                            : 'No catalog skills available right now.'}
                        </span>
                      )}
                      {catalogSkills.map((skill) => {
                        const isSelected = selectedSkillIds.has(skill.id);
                        const isDisabled = !isSelected && atSkillLimit;
                        return (
                          <button
                            key={skill.id}
                            type="button"
                            className={`skill-option-btn${isSelected ? ' selected' : ''}`}
                            aria-pressed={isSelected}
                            disabled={isDisabled}
                            onClick={() => toggleSkill(skill)}
                          >
                            {isSelected ? (
                              <Check size={13} aria-hidden="true" />
                            ) : (
                              <Plus size={13} aria-hidden="true" />
                            )}
                            {skill.name}
                          </button>
                        );
                      })}
                      {canCreateCustomSkill && (
                        <button
                          type="button"
                          className="skill-option-btn custom-skill-catalog-btn"
                          disabled={createSkillMutation.isPending}
                          onClick={handleAddCustomSkill}
                        >
                          <Plus size={13} aria-hidden="true" />
                          <span>
                            {createSkillMutation.isPending
                              ? `Adding "${typedSkillNormalized}"...`
                              : `Add "${typedSkillNormalized}" as custom skill`}
                          </span>
                        </button>
                      )}
                    </>
                  )}
                </div>
              )}

              <span id="profile-skill-search-status" className="field-hint" aria-live="polite">
                {skillsQuery.isFetching && trimmedSkillSearch
                  ? 'Searching skills catalog...'
                  : atSkillLimit
                    ? `Maximum of ${MAX_SKILLS} skills reached. Remove one below to add another.`
                    : trimmedSkillSearch
                      ? `Showing ${catalogSkills.length} matching skill${catalogSkills.length === 1 ? '' : 's'} for "${trimmedSkillSearch}".`
                      : `Showing ${catalogSkills.length} catalog skill${catalogSkills.length === 1 ? '' : 's'}. Click a skill to add or remove it.`}
              </span>

              {form.selectedSkills.length > 0 ? (
                <div className="skills-wrap" aria-label="Selected profile skills" style={{ marginTop: 4 }}>
                  {form.selectedSkills.map((skill) => (
                    <button
                      key={skill.id}
                      type="button"
                      className="skill-chip-btn"
                      onClick={() => toggleSkill(skill)}
                      aria-label={`Remove ${skill.name}`}
                    >
                      {skill.name}
                      <X size={13} aria-hidden="true" />
                    </button>
                  ))}
                </div>
              ) : (
                <span className="field-hint">
                  No skills selected yet. Search above to select up to {MAX_SKILLS} skills.
                </span>
              )}
            </div>

            <div className="form-actions">
              <button
                type="button"
                className="btn btn-secondary"
                onClick={handleReset}
                disabled={!isDirty || updateMutation.isPending}
              >
                <RotateCcw size={15} aria-hidden="true" />
                Reset changes
              </button>
              <button
                type="submit"
                className="btn btn-primary"
                disabled={updateMutation.isPending}
              >
                {updateMutation.isPending ? 'Saving Profile...' : 'Save Profile'}
              </button>
            </div>
          </form>

          <hr style={{ border: 0, borderTop: '1px solid var(--border-subtle)', margin: '8px 0' }} />

          <div aria-label="Account and password settings" style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
              <h3 className="section-h3" style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                <ShieldCheck size={16} aria-hidden="true" />
                Account & Security
              </h3>
              {user?.emailVerified === false ? (
                <span className="chip chip-marigold">Email not verified</span>
              ) : (
                <span className="chip chip-success">Email verified</span>
              )}
            </div>

            {user?.email && (
              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 10, flexWrap: 'wrap' }}>
                <span className="field-hint">
                  Signed in as <strong>{user.email}</strong>
                </span>
                {user.emailVerified === false && (
                  <div style={{ display: 'inline-flex', gap: 8, flexWrap: 'wrap' }}>
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      disabled={resendVerifyMutation.isPending}
                      onClick={() => resendVerifyMutation.mutate()}
                    >
                      {resendVerifyMutation.isPending ? 'Sending...' : 'Send verification code'}
                    </button>
                    <Link
                      to={`/verify-email?email=${encodeURIComponent(user.email)}`}
                      className="btn btn-primary btn-sm"
                    >
                      Enter Code
                    </Link>
                  </div>
                )}
              </div>
            )}

            {verificationSendNotice && (
              <div className="alert alert-info" role="status">
                <span>{verificationSendNotice}</span>
              </div>
            )}

            {passwordNotice && (
              <div className="alert alert-success" role="status">
                <span>{passwordNotice}</span>
              </div>
            )}
            {passwordError && <ErrorBanner title="Password update failed" message={passwordError} />}

            <form onSubmit={handlePasswordSubmit} noValidate style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
              <div className={user?.hasPassword === false ? '' : 'grid-2'}>
                {user?.hasPassword !== false && (
                  <div className="field">
                    <label htmlFor="profile-current-password" className="field-label">
                      Current password
                    </label>
                    <input
                      id="profile-current-password"
                      type="password"
                      autoComplete="current-password"
                      className="control"
                      value={currentPassword}
                      onChange={(e) => setCurrentPassword(e.target.value)}
                    />
                  </div>
                )}
                <div className="field">
                  <label htmlFor="profile-new-password" className="field-label">
                    {user?.hasPassword === false ? 'Set backup password' : 'New password'}
                  </label>
                  <input
                    id="profile-new-password"
                    type="password"
                    autoComplete="new-password"
                    className="control"
                    placeholder="8–72 characters"
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                  />
                </div>
              </div>
              <div>
                <button
                  type="submit"
                  className="btn btn-secondary btn-sm"
                  disabled={passwordMutation.isPending}
                >
                  {passwordMutation.isPending
                    ? 'Updating...'
                    : user?.hasPassword === false
                      ? 'Set Password'
                      : 'Update Password'}
                </button>
              </div>
            </form>
          </div>
        </section>
      </div>
    </div>
  );
}

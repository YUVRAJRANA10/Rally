import type {
  ApplicationStatus,
  Availability,
  InvitationStatus,
  RallyCategory,
  RallyStatus,
  RecruitmentStatus,
  TaskPriority,
  TaskStatus,
} from '../api/types';

export const CATEGORY_OPTIONS: Array<{ value: RallyCategory; label: string; blurb: string }> = [
  {
    value: 'HACKATHON',
    label: 'Hackathon',
    blurb: '48-hour builds and weekend sprints with fast, clear handoffs.',
  },
  {
    value: 'ACADEMIC',
    label: 'Academic',
    blurb: 'Research prototypes, capstones, and course build groups.',
  },
  {
    value: 'STARTUP',
    label: 'Startup',
    blurb: 'Early product teams validating an idea toward first users.',
  },
  {
    value: 'OPEN_SOURCE',
    label: 'Open Source',
    blurb: 'Shared developer tools, libraries, and community software.',
  },
];

const CATEGORY_LABELS: Record<RallyCategory, string> = {
  HACKATHON: 'Hackathon',
  ACADEMIC: 'Academic',
  STARTUP: 'Startup',
  OPEN_SOURCE: 'Open Source',
};

const RALLY_STATUS_LABELS: Record<RallyStatus, string> = {
  ACTIVE: 'Active',
  COMPLETED: 'Completed',
  CANCELLED: 'Cancelled',
  ARCHIVED: 'Archived',
};

const RECRUITMENT_LABELS: Record<RecruitmentStatus, string> = {
  OPEN: 'Recruiting Open',
  CLOSED: 'Recruiting Closed',
};

const APPLICATION_STATUS_LABELS: Record<ApplicationStatus, string> = {
  PENDING: 'Pending Review',
  ACCEPTED: 'Accepted',
  REJECTED: 'Not Selected',
  WITHDRAWN: 'Withdrawn',
};

const INVITATION_STATUS_LABELS: Record<InvitationStatus, string> = {
  PENDING: 'Pending',
  ACCEPTED: 'Accepted',
  DECLINED: 'Declined',
  EXPIRED: 'Expired',
  CANCELLED: 'Cancelled',
};

export const TASK_STATUS_OPTIONS: Array<{ value: TaskStatus; label: string }> = [
  { value: 'TODO', label: 'To do' },
  { value: 'IN_PROGRESS', label: 'In progress' },
  { value: 'DONE', label: 'Done' },
];

export const TASK_PRIORITY_OPTIONS: Array<{ value: TaskPriority; label: string }> = [
  { value: 'LOW', label: 'Low' },
  { value: 'MEDIUM', label: 'Medium' },
  { value: 'HIGH', label: 'High' },
];

const TASK_STATUS_LABELS: Record<TaskStatus, string> = {
  TODO: 'To do',
  IN_PROGRESS: 'In progress',
  DONE: 'Done',
};

const TASK_PRIORITY_LABELS: Record<TaskPriority, string> = {
  LOW: 'Low',
  MEDIUM: 'Medium',
  HIGH: 'High',
};

export const ROLE_TITLE_PRESETS: string[] = [
  'Backend Engineer',
  'Frontend Engineer',
  'Full-Stack Engineer',
  'UI/UX Designer',
  'ML / AI Engineer',
  'Mobile Developer',
  'Product & Ops',
];

export const MEETING_TOPIC_PRESETS: string[] = [
  'Team Sync',
  'Sprint Planning',
  'Design Review',
  'Debug Session',
  'Demo Prep',
];

export const AVAILABILITY_OPTIONS: Array<{ value: Availability; label: string }> = [
  { value: 'FULL_TIME', label: 'Full-time' },
  { value: 'PART_TIME', label: 'Part-time' },
  { value: 'WEEKENDS', label: 'Weekends' },
  { value: 'FLEXIBLE', label: 'Flexible' },
];

const AVAILABILITY_LABELS: Record<Availability, string> = {
  FULL_TIME: 'Full-time',
  PART_TIME: 'Part-time',
  WEEKENDS: 'Weekends',
  FLEXIBLE: 'Flexible',
};

export function formatCategory(category: RallyCategory): string {
  return CATEGORY_LABELS[category] ?? category;
}

/**
 * Normalizes friendly URL category params (for example `?category=Hackathon` or `open-source`)
 * into valid backend enum values (`HACKATHON`, `OPEN_SOURCE`, etc.).
 */
export function normalizeCategoryParam(raw: string | null): RallyCategory | '' {
  if (!raw) return '';
  const normalized = raw.trim().toUpperCase().replace(/[\s-]+/g, '_');
  if (
    normalized === 'HACKATHON' ||
    normalized === 'ACADEMIC' ||
    normalized === 'STARTUP' ||
    normalized === 'OPEN_SOURCE'
  ) {
    return normalized;
  }
  return '';
}

export function formatRallyStatus(status: RallyStatus): string {
  return RALLY_STATUS_LABELS[status] ?? status;
}

export function formatRecruitmentStatus(status: RecruitmentStatus): string {
  return RECRUITMENT_LABELS[status] ?? status;
}

export function formatApplicationStatus(status: ApplicationStatus): string {
  return APPLICATION_STATUS_LABELS[status] ?? status;
}

export function formatInvitationStatus(status: InvitationStatus): string {
  return INVITATION_STATUS_LABELS[status] ?? status;
}

export function formatTaskStatus(status: TaskStatus): string {
  return TASK_STATUS_LABELS[status] ?? status;
}

export function formatTaskPriority(priority: TaskPriority): string {
  return TASK_PRIORITY_LABELS[priority] ?? priority;
}

export function formatAvailability(availability: Availability | null | undefined): string {
  if (!availability) return 'Not specified';
  return AVAILABILITY_LABELS[availability] ?? availability;
}

/**
 * Validates that a non-empty string parses as an HTTP(S) URL with a hostname.
 */
export function isValidHttpUrl(raw: string): boolean {
  const trimmed = raw.trim();
  if (!trimmed) return false;
  try {
    const parsed = new URL(trimmed);
    return (parsed.protocol === 'http:' || parsed.protocol === 'https:') && Boolean(parsed.hostname);
  } catch {
    return false;
  }
}

/**
 * Normalizes the URL scheme to lowercase http:// or https:// so valid URLs
 * consistently match the backend case-sensitive validation pattern.
 */
export function normalizeHttpUrl(raw: string): string {
  return raw.trim().replace(/^https?:\/\//i, (prefix) => prefix.toLowerCase());
}

/**
 * Normalizes flexible link inputs, assuming `https://` when a teammate enters
 * a bare hostname/path like `figma.com/file/abc` without a scheme.
 */
export function normalizeFlexibleHttpUrl(raw: string): string {
  const trimmed = raw.trim();
  if (!trimmed) return '';
  if (/^https?:\/\//i.test(trimmed)) {
    return normalizeHttpUrl(trimmed);
  }
  if (/^[a-zA-Z][a-zA-Z0-9+.-]*:/.test(trimmed)) {
    return trimmed;
  }
  if (/^[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)+([/:?#]|$)/.test(trimmed)) {
    return `https://${trimmed}`;
  }
  return trimmed;
}

const SKILL_NAME_RE = /^[a-z0-9][a-z0-9+#./-]{0,59}$/;

/**
 * Matches backend `ProfileService.normalizeSkillName`: trims whitespace,
 * lowercases, and joins multiple words with hyphens.
 */
export function normalizeSkillKeyword(raw: string): string {
  return raw.trim().toLowerCase().replace(/\s+/g, '-');
}

export function isValidSkillKeyword(raw: string): boolean {
  const normalized = normalizeSkillKeyword(raw);
  return normalized.length >= 1 && normalized.length <= 60 && SKILL_NAME_RE.test(normalized);
}

export function formatDateShort(isoString: string | null | undefined): string {
  if (!isoString) return 'None set';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return 'Unknown date';
  return new Intl.DateTimeFormat('en-US', {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
  }).format(date);
}

export function formatDateTimeShort(isoString: string | null | undefined): string {
  if (!isoString) return 'Unknown time';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return 'Unknown time';
  return new Intl.DateTimeFormat('en-US', {
    month: 'short',
    day: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  }).format(date);
}

export function getInitials(displayName: string | null | undefined): string {
  if (!displayName) return '?';
  const parts = displayName.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return '?';
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
}

/**
 * Converts an ISO-8601 timestamp string from the API into a `YYYY-MM-DDTHH:mm`
 * local string for `<input type="datetime-local">`.
 */
export function isoToLocalDateTimeInput(isoString: string | null | undefined): string {
  if (!isoString) return '';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return '';
  const pad = (n: number) => String(n).padStart(2, '0');
  const year = date.getFullYear();
  const month = pad(date.getMonth() + 1);
  const day = pad(date.getDate());
  const hours = pad(date.getHours());
  const minutes = pad(date.getMinutes());
  return `${year}-${month}-${day}T${hours}:${minutes}`;
}

/**
 * Converts a local `<input type="datetime-local">` value back into an ISO-8601 UTC string
 * expected by Spring `java.time.Instant`, or `null` if blank.
 */
export function localDateTimeInputToIso(localValue: string): string | null {
  const trimmed = localValue.trim();
  if (!trimmed) return null;
  const parsed = new Date(trimmed);
  if (Number.isNaN(parsed.getTime())) return null;
  return parsed.toISOString();
}

export type WeekdayCode = 'MON' | 'TUE' | 'WED' | 'THU' | 'FRI' | 'SAT' | 'SUN';

export const WEEKDAY_OPTIONS: Array<{ value: WeekdayCode; shortLabel: string; label: string }> = [
  { value: 'MON', shortLabel: 'Mon', label: 'Monday' },
  { value: 'TUE', shortLabel: 'Tue', label: 'Tuesday' },
  { value: 'WED', shortLabel: 'Wed', label: 'Wednesday' },
  { value: 'THU', shortLabel: 'Thu', label: 'Thursday' },
  { value: 'FRI', shortLabel: 'Fri', label: 'Friday' },
  { value: 'SAT', shortLabel: 'Sat', label: 'Saturday' },
  { value: 'SUN', shortLabel: 'Sun', label: 'Sunday' },
];

export const WEEKDAY_PRESETS: Array<{ label: string; days: WeekdayCode[] }> = [
  { label: 'Weekdays', days: ['MON', 'TUE', 'WED', 'THU', 'FRI'] },
  { label: 'Weekends', days: ['SAT', 'SUN'] },
  { label: 'Every day', days: ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN'] },
  { label: 'Clear', days: [] },
];

export function sortWeekdays(days: string[] | null | undefined): WeekdayCode[] {
  if (!days || days.length === 0) return [];
  const normalized = new Set(days.map((d) => d.trim().toUpperCase()));
  return WEEKDAY_OPTIONS.map((w) => w.value).filter((code) => normalized.has(code));
}

export function formatWeekdaySummary(days: string[] | null | undefined): string {
  const sorted = sortWeekdays(days);
  if (sorted.length === 0) return 'No specific days set';
  if (sorted.length === 7) return 'Available every day';
  if (
    sorted.length === 5 &&
    sorted.every((d, i) => d === WEEKDAY_OPTIONS[i].value)
  ) {
    return 'Mon – Fri (Weekdays)';
  }
  if (sorted.length === 2 && sorted[0] === 'SAT' && sorted[1] === 'SUN') {
    return 'Sat & Sun (Weekends)';
  }
  return sorted
    .map((code) => WEEKDAY_OPTIONS.find((w) => w.value === code)?.shortLabel ?? code)
    .join(', ');
}

/**
 * Identifies Rally's managed Cloudinary upload URLs so the UI never prints raw
 * storage paths or bucket credentials in visible text fields.
 */
export function isCloudinaryUrl(raw: string | null | undefined): boolean {
  if (!raw) return false;
  return /^https?:\/\/res\.cloudinary\.com\//i.test(raw.trim());
}

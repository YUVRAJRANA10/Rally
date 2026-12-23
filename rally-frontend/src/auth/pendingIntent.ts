const PENDING_INTENT_KEY = 'rally.pendingIntent';
const OAUTH_RETURN_KEY = 'rally.oauthReturnTo';

export interface ApplyPendingIntent {
  type: 'apply';
  rallyId: string;
  rallyTitle: string;
  openRoleId: string;
  openRoleTitle?: string | null;
  message: string;
}

export type PendingIntent = ApplyPendingIntent;

export interface AuthRedirectState {
  from?: string;
  reason?: string;
  pendingIntent?: PendingIntent;
}

export function savePendingIntent(intent: PendingIntent): void {
  try {
    sessionStorage.setItem(PENDING_INTENT_KEY, JSON.stringify(intent));
  } catch {
    // Ignore storage failures in restricted browsing contexts
  }
}

export function readPendingIntentForRally(rallyId: string): ApplyPendingIntent | null {
  try {
    const raw = sessionStorage.getItem(PENDING_INTENT_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as PendingIntent;
    if (parsed.type === 'apply' && parsed.rallyId === rallyId) {
      return parsed;
    }
    return null;
  } catch {
    return null;
  }
}

export function clearPendingIntent(): void {
  try {
    sessionStorage.removeItem(PENDING_INTENT_KEY);
  } catch {
    // Ignore storage failures
  }
}

/**
 * Ensures post-auth navigation targets stay inside this app and avoid
 * bouncing back onto /signin or /signup.
 */
export function getSafeAuthRedirectTarget(from?: string): string {
  if (!from || !from.startsWith('/') || from.startsWith('//')) {
    return '/my-rallies';
  }
  const pathname = from.split(/[?#]/)[0];
  if (pathname === '/signin' || pathname === '/signup') {
    return '/my-rallies';
  }
  return from;
}

/**
 * Returns true only for public Rally detail URLs (`/rallies/<id>`), excluding
 * protected routes such as `/rallies/new`, `/edit`, `/applications`, or `/workspace`.
 */
export function isPublicRallyDetailPath(from?: string): boolean {
  if (!from) return false;
  const pathname = from.split(/[?#]/)[0];
  return /^\/rallies\/(?!new$)[^/]+$/.test(pathname);
}

export function saveOAuthReturnTo(from?: string): void {
  try {
    sessionStorage.setItem(OAUTH_RETURN_KEY, getSafeAuthRedirectTarget(from));
  } catch {
    // Ignore storage failures in restricted browsing contexts
  }
}

export function consumeOAuthReturnTo(): string {
  try {
    const raw = sessionStorage.getItem(OAUTH_RETURN_KEY);
    sessionStorage.removeItem(OAUTH_RETURN_KEY);
    return getSafeAuthRedirectTarget(raw ?? undefined);
  } catch {
    return '/my-rallies';
  }
}

const PENDING_INVITE_JOIN_KEY = 'rally.pendingInviteJoin';

export interface PendingInviteJoinDraft {
  token: string;
  openRoleId: string;
  message: string;
}

export function savePendingInviteJoin(draft: PendingInviteJoinDraft): void {
  try {
    sessionStorage.setItem(PENDING_INVITE_JOIN_KEY, JSON.stringify(draft));
  } catch {
    // Ignore storage failures in restricted browsing contexts
  }
}

export function readPendingInviteJoin(token: string): PendingInviteJoinDraft | null {
  try {
    const raw = sessionStorage.getItem(PENDING_INVITE_JOIN_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<PendingInviteJoinDraft>;
    if (parsed.token === token) {
      return {
        token,
        openRoleId: typeof parsed.openRoleId === 'string' ? parsed.openRoleId : '',
        message: typeof parsed.message === 'string' ? parsed.message : '',
      };
    }
    return null;
  } catch {
    return null;
  }
}

export function clearPendingInviteJoin(): void {
  try {
    sessionStorage.removeItem(PENDING_INVITE_JOIN_KEY);
  } catch {
    // Ignore storage failures
  }
}

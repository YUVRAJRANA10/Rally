const PENDING_INTENT_KEY = 'rally.pendingIntent';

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

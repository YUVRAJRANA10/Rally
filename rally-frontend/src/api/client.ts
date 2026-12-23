import type { AuthResponse, CsrfTokenResponse, ErrorResponse, UserIdentityResponse } from './types';

export const API_BASE_URL = (
  (import.meta.env.VITE_API_BASE_URL as string | undefined) || 'http://localhost:8080'
).replace(/\/+$/, '');

const AUTH_CHANNEL_NAME = 'rally.auth.sync';
const DEFAULT_CSRF_HEADER = 'X-XSRF-TOKEN';
const CSRF_COOKIE_NAME = 'XSRF-TOKEN';

// Clean up any pre-migration token from older builds without reading it.
try {
  localStorage.removeItem('rally.refreshToken');
} catch {
  // Ignore storage restrictions
}

export class ApiError extends Error {
  status: number;
  error: string;
  path?: string;
  violations: Array<{ field: string; message: string }>;

  constructor(params: {
    status: number;
    error: string;
    message: string;
    path?: string;
    violations?: Array<{ field: string; message: string }> | null;
  }) {
    super(params.message);
    this.name = 'ApiError';
    this.status = params.status;
    this.error = params.error;
    this.path = params.path;
    this.violations = params.violations ?? [];
  }
}

let hasActiveSessionHint = false;
let inMemoryCsrfToken: string | null = null;
let csrfHeaderName = DEFAULT_CSRF_HEADER;
let inFlightCsrfPromise: Promise<string | null> | null = null;
let inFlightRefreshPromise: Promise<AuthResponse | null> | null = null;
let lastRemoteRefreshAt = 0;

let authInvalidatedListeners: Array<() => void> = [];
let sessionUpdatedListeners: Array<(user: UserIdentityResponse | null) => void> = [];

type AuthBroadcastMessage =
  | { type: 'SESSION_UPDATED'; at: number }
  | { type: 'SIGNED_OUT' };

const authChannel =
  typeof BroadcastChannel !== 'undefined' ? new BroadcastChannel(AUTH_CHANNEL_NAME) : null;

if (authChannel) {
  authChannel.onmessage = (event: MessageEvent<AuthBroadcastMessage>) => {
    const msg = event.data;
    if (msg.type === 'SESSION_UPDATED') {
      hasActiveSessionHint = true;
      lastRemoteRefreshAt = Math.max(lastRemoteRefreshAt, msg.at);
      inMemoryCsrfToken = null;
      sessionUpdatedListeners.forEach((fn) => fn(null));
    } else if (msg.type === 'SIGNED_OUT') {
      hasActiveSessionHint = false;
      inMemoryCsrfToken = null;
      authInvalidatedListeners.forEach((fn) => fn());
    }
  };
}

export function onAuthInvalidated(listener: () => void): () => void {
  authInvalidatedListeners.push(listener);
  return () => {
    authInvalidatedListeners = authInvalidatedListeners.filter((fn) => fn !== listener);
  };
}

export function onSessionSynced(listener: (user: UserIdentityResponse | null) => void): () => void {
  sessionUpdatedListeners.push(listener);
  return () => {
    sessionUpdatedListeners = sessionUpdatedListeners.filter((fn) => fn !== listener);
  };
}

export function setSessionActiveHint(active: boolean): void {
  hasActiveSessionHint = active;
}

export function broadcastSessionUpdated(user: UserIdentityResponse): void {
  hasActiveSessionHint = true;
  inMemoryCsrfToken = null;
  const at = Date.now();
  lastRemoteRefreshAt = at;
  authChannel?.postMessage({ type: 'SESSION_UPDATED', at } satisfies AuthBroadcastMessage);
  sessionUpdatedListeners.forEach((fn) => fn(user));
}

export function broadcastSignedOut(): void {
  hasActiveSessionHint = false;
  inMemoryCsrfToken = null;
  authChannel?.postMessage({ type: 'SIGNED_OUT' } satisfies AuthBroadcastMessage);
  authInvalidatedListeners.forEach((fn) => fn());
}

export function setCsrfToken(token: string | null, headerName?: string): void {
  if (headerName) {
    csrfHeaderName = headerName;
  }
  inMemoryCsrfToken = token;
}

function readCookie(name: string): string | null {
  if (typeof document === 'undefined' || !document.cookie) {
    return null;
  }
  const prefix = `${name}=`;
  const parts = document.cookie.split(';');
  for (const part of parts) {
    const trimmed = part.trim();
    if (trimmed.startsWith(prefix)) {
      const raw = trimmed.slice(prefix.length);
      if (!raw) return null;
      try {
        return decodeURIComponent(raw);
      } catch {
        return raw;
      }
    }
  }
  return null;
}

function getCurrentCsrfToken(): string | null {
  return readCookie(CSRF_COOKIE_NAME) || inMemoryCsrfToken;
}

async function ensureCsrfToken(forceRefresh = false): Promise<string | null> {
  if (!forceRefresh) {
    const existing = getCurrentCsrfToken();
    if (existing) {
      return existing;
    }
  } else {
    inMemoryCsrfToken = null;
  }

  if (inFlightCsrfPromise && !forceRefresh) {
    return inFlightCsrfPromise;
  }

  inFlightCsrfPromise = fetch(`${API_BASE_URL}/api/v1/auth/csrf`, {
    method: 'GET',
    credentials: 'include',
    headers: {
      Accept: 'application/json',
    },
  })
    .then(async (res) => {
      if (!res.ok) {
        return null;
      }
      const data = (await res.json()) as CsrfTokenResponse;
      csrfHeaderName = data.headerName || DEFAULT_CSRF_HEADER;
      inMemoryCsrfToken = data.token;
      return data.token;
    })
    .catch(() => null)
    .finally(() => {
      inFlightCsrfPromise = null;
    });

  return inFlightCsrfPromise;
}

async function parseErrorResponse(response: Response): Promise<ApiError> {
  try {
    const data = (await response.json()) as Partial<ErrorResponse>;
    return new ApiError({
      status: data.status ?? response.status,
      error: data.error ?? response.statusText ?? 'Request Error',
      message: data.message ?? 'Something went wrong while contacting Rally.',
      path: data.path,
      violations: data.violations ?? [],
    });
  } catch {
    return new ApiError({
      status: response.status,
      error: response.statusText || 'Request Error',
      message: `Request failed with status ${response.status}.`,
      violations: [],
    });
  }
}

async function runWithCrossTabLock<T>(work: () => Promise<T>): Promise<T> {
  if (typeof navigator !== 'undefined' && navigator.locks?.request) {
    return navigator.locks.request('rally-refresh-token-lock', work);
  }
  return work();
}

export type RefreshOutcome =
  | { status: 'refreshed'; auth: AuthResponse | null }
  | { status: 'failed' };

export async function refreshSessionCookies(): Promise<RefreshOutcome> {
  if (inFlightRefreshPromise) {
    const auth = await inFlightRefreshPromise;
    return auth || hasActiveSessionHint ? { status: 'refreshed', auth } : { status: 'failed' };
  }

  const startedAt = Date.now();

  let succeededViaSiblingTab = false;
  inFlightRefreshPromise = runWithCrossTabLock(async () => {
    // If a sibling tab completed a refresh after we started waiting, browser cookies
    // are already updated; retry the request directly without re-rotating.
    if (lastRemoteRefreshAt > startedAt && hasActiveSessionHint) {
      succeededViaSiblingTab = true;
      return null;
    }

    const sendRefresh = async (forceCsrf: boolean): Promise<Response> => {
      const csrfToken = await ensureCsrfToken(forceCsrf);
      const headers: Record<string, string> = {
        Accept: 'application/json',
      };
      if (csrfToken) {
        headers[csrfHeaderName] = csrfToken;
      }
      return fetch(`${API_BASE_URL}/api/v1/auth/refresh`, {
        method: 'POST',
        credentials: 'include',
        headers,
      });
    };

    let response = await sendRefresh(false);
    if (response.status === 403) {
      response = await sendRefresh(true);
    }

    if (!response.ok) {
      if (response.status === 401) {
        broadcastSignedOut();
      }
      return null;
    }

    const auth = (await response.json()) as AuthResponse;
    broadcastSessionUpdated(auth.user);
    return auth;
  }).finally(() => {
    inFlightRefreshPromise = null;
  });

  const auth = await inFlightRefreshPromise;
  if (auth || succeededViaSiblingTab) {
    return { status: 'refreshed', auth };
  }
  return { status: 'failed' };
}

export async function performLogoutRequest(): Promise<void> {
  await runWithCrossTabLock(async () => {
    // Wait for any in-flight refresh to complete before logging out so a
    // concurrent refresh cannot re-write cookies after /logout clears them.
    if (inFlightRefreshPromise) {
      await inFlightRefreshPromise.catch(() => null);
    }

    const sendLogout = async (forceCsrf: boolean): Promise<Response> => {
      const csrfToken = await ensureCsrfToken(forceCsrf);
      const headers: Record<string, string> = {
        Accept: 'application/json',
      };
      if (csrfToken) {
        headers[csrfHeaderName] = csrfToken;
      }
      return fetch(`${API_BASE_URL}/api/v1/auth/logout`, {
        method: 'POST',
        credentials: 'include',
        headers,
      });
    };

    let response: Response;
    try {
      response = await sendLogout(false);
      // Recover once if CsrfFilter rejected a stale CSRF token before AuthController.logout could clear cookies.
      if (response.status === 403) {
        response = await sendLogout(true);
      }
    } catch {
      throw new ApiError({
        status: 0,
        error: 'NetworkError',
        message: 'Could not reach the Rally server to clear session cookies.',
      });
    }

    if (!response.ok && response.status !== 204) {
      const apiError = await parseErrorResponse(response);
      // AuthController.logout still sends cookie-clearing headers on its own 401/403
      // (for example, a foreign refresh cookie); CsrfFilter 403 and 5xx do not.
      const clearedByController =
        (apiError.status === 401 || apiError.status === 403) &&
        !apiError.message.includes('CSRF');
      if (!clearedByController) {
        throw apiError;
      }
      throw Object.assign(apiError, { cookiesCleared: true as const });
    }
  });
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  query?: Record<string, string | number | boolean | Array<string | number> | undefined | null>;
  auth?: 'optional' | 'required' | 'none';
  signal?: AbortSignal;
}

function buildUrl(path: string, query?: RequestOptions['query']): string {
  const url = new URL(`${API_BASE_URL}${path}`);
  if (query) {
    for (const [key, value] of Object.entries(query)) {
      if (value === undefined || value === null || value === '') {
        continue;
      }
      if (Array.isArray(value)) {
        if (value.length > 0) {
          url.searchParams.set(key, value.join(','));
        }
      } else {
        url.searchParams.set(key, String(value));
      }
    }
  }
  return url.toString();
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, query, auth = 'optional', signal } = options;
  const isMutation = method !== 'GET';

  const execute = async (): Promise<Response> => {
    const headers: Record<string, string> = {
      Accept: 'application/json',
    };
    if (body !== undefined) {
      headers['Content-Type'] = 'application/json';
    }
    if (isMutation) {
      const csrfToken = await ensureCsrfToken();
      if (csrfToken) {
        headers[csrfHeaderName] = csrfToken;
      }
    }

    return fetch(buildUrl(path, query), {
      method,
      credentials: 'include',
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal,
    });
  };

  let response: Response;
  try {
    response = await execute();
  } catch (err) {
    if (err instanceof DOMException && err.name === 'AbortError') {
      throw err;
    }
    throw new ApiError({
      status: 0,
      error: 'NetworkError',
      message: import.meta.env.DEV
        ? 'Could not reach the Rally server. Make sure the backend is running on ' + API_BASE_URL + '.'
        : 'Unable to reach Rally right now. Please check your connection and try again.',
    });
  }

  // Only attempt silent refresh when the caller needs auth or had an active session hint,
  // avoiding unnecessary /refresh traffic for anonymous visitors browsing public routes.
  if (
    response.status === 401 &&
    auth !== 'none' &&
    !path.startsWith('/api/v1/auth/') &&
    (auth === 'required' || hasActiveSessionHint)
  ) {
    const refreshOutcome = await refreshSessionCookies();
    if (refreshOutcome.status === 'refreshed') {
      response = await execute();
    }
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const contentType = response.headers.get('content-type') || '';
  if (!contentType.includes('application/json')) {
    return undefined as T;
  }

  return (await response.json()) as T;
}

function parseFilenameFromContentDisposition(header: string | null): string | null {
  if (!header) return null;
  const starMatch = header.match(/filename\*\s*=\s*UTF-8''([^;]+)/i);
  if (starMatch?.[1]) {
    try {
      return decodeURIComponent(starMatch[1].trim().replace(/^"|"$/g, ''));
    } catch {
      return starMatch[1].trim();
    }
  }
  const plainMatch = header.match(/filename\s*=\s*"?([^";]+)"?/i);
  return plainMatch?.[1]?.trim() || null;
}

export async function apiDownloadBlob(
  path: string,
  fallbackFilename?: string | null
): Promise<{ blob: Blob; filename: string }> {
  const execute = () =>
    fetch(buildUrl(path), {
      method: 'GET',
      credentials: 'include',
    });

  let response: Response;
  try {
    response = await execute();
  } catch {
    throw new ApiError({
      status: 0,
      error: 'NetworkError',
      message: import.meta.env.DEV
        ? 'Could not reach the Rally server to download this file.'
        : 'Unable to download the file right now. Please check your connection and try again.',
    });
  }

  if (response.status === 401) {
    const refreshOutcome = await refreshSessionCookies();
    if (refreshOutcome.status === 'refreshed') {
      response = await execute();
    }
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  const blob = await response.blob();
  const headerName = parseFilenameFromContentDisposition(
    response.headers.get('content-disposition')
  );
  return {
    blob,
    filename: headerName || fallbackFilename?.trim() || 'rally-file',
  };
}

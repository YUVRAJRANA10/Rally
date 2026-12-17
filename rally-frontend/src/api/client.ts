import type { AuthResponse, ErrorResponse } from './types';

export const API_BASE_URL = (
  (import.meta.env.VITE_API_BASE_URL as string | undefined) || 'http://localhost:8080'
).replace(/\/+$/, '');

const REFRESH_TOKEN_STORAGE_KEY = 'rally.refreshToken';
const AUTH_CHANNEL_NAME = 'rally.auth.sync';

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

let inMemoryAccessToken: string | null = null;
let inFlightRefreshPromise: Promise<AuthResponse | null> | null = null;
let authInvalidatedListeners: Array<() => void> = [];
let sessionUpdatedListeners: Array<(auth: AuthResponse) => void> = [];

type AuthBroadcastMessage =
  | { type: 'TOKEN_REFRESHED'; payload: AuthResponse }
  | { type: 'SIGNED_OUT' };

const authChannel =
  typeof BroadcastChannel !== 'undefined' ? new BroadcastChannel(AUTH_CHANNEL_NAME) : null;

if (authChannel) {
  authChannel.onmessage = (event: MessageEvent<AuthBroadcastMessage>) => {
    const msg = event.data;
    if (msg.type === 'TOKEN_REFRESHED') {
      inMemoryAccessToken = msg.payload.accessToken;
      sessionUpdatedListeners.forEach((fn) => fn(msg.payload));
    } else if (msg.type === 'SIGNED_OUT') {
      inMemoryAccessToken = null;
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

export function onSessionRefreshed(listener: (auth: AuthResponse) => void): () => void {
  sessionUpdatedListeners.push(listener);
  return () => {
    sessionUpdatedListeners = sessionUpdatedListeners.filter((fn) => fn !== listener);
  };
}

export function getAccessToken(): string | null {
  return inMemoryAccessToken;
}

export function getStoredRefreshToken(): string | null {
  try {
    return localStorage.getItem(REFRESH_TOKEN_STORAGE_KEY);
  } catch {
    return null;
  }
}

export function storeAuthTokens(auth: AuthResponse): void {
  inMemoryAccessToken = auth.accessToken;
  try {
    localStorage.setItem(REFRESH_TOKEN_STORAGE_KEY, auth.refreshToken);
  } catch {
    // Ignore storage quota errors in restricted browsing modes
  }
  authChannel?.postMessage({ type: 'TOKEN_REFRESHED', payload: auth } satisfies AuthBroadcastMessage);
}

export function clearAuthTokens(): void {
  inMemoryAccessToken = null;
  try {
    localStorage.removeItem(REFRESH_TOKEN_STORAGE_KEY);
  } catch {
    // Ignore storage access errors
  }
  authChannel?.postMessage({ type: 'SIGNED_OUT' } satisfies AuthBroadcastMessage);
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

export async function refreshSessionTokens(): Promise<AuthResponse | null> {
  if (inFlightRefreshPromise) {
    return inFlightRefreshPromise;
  }

  const tokenAtStart = getStoredRefreshToken();
  if (!tokenAtStart) {
    return null;
  }

  inFlightRefreshPromise = runWithCrossTabLock(async () => {
    const tokenInsideLock = getStoredRefreshToken();
    if (!tokenInsideLock) {
      return null;
    }

    // If another browser tab rotated the refresh token while we waited for the lock
    // and broadcast the new access token, do not call /refresh again with the old value.
    if (tokenInsideLock !== tokenAtStart && inMemoryAccessToken) {
      return null;
    }

    const response = await fetch(`${API_BASE_URL}/api/v1/auth/refresh`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json',
      },
      body: JSON.stringify({ refreshToken: tokenInsideLock }),
    });

    if (!response.ok) {
      clearAuthTokens();
      authInvalidatedListeners.forEach((fn) => fn());
      return null;
    }

    const auth = (await response.json()) as AuthResponse;
    storeAuthTokens(auth);
    sessionUpdatedListeners.forEach((fn) => fn(auth));
    return auth;
  }).finally(() => {
    inFlightRefreshPromise = null;
  });

  return inFlightRefreshPromise;
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  query?: Record<string, string | number | boolean | Array<string | number> | undefined | null>;
  auth?: 'optional' | 'required' | 'none';
  signal?: AbortSignal;
}

function buildUrl(
  path: string,
  query?: RequestOptions['query']
): string {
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

  const execute = async (bearerToken: string | null): Promise<Response> => {
    const headers: Record<string, string> = {
      Accept: 'application/json',
    };
    if (body !== undefined) {
      headers['Content-Type'] = 'application/json';
    }
    if (auth !== 'none' && bearerToken) {
      headers.Authorization = `Bearer ${bearerToken}`;
    }

    return fetch(buildUrl(path, query), {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal,
    });
  };

  let response: Response;
  try {
    response = await execute(auth === 'none' ? null : getAccessToken());
  } catch (err) {
    if (err instanceof DOMException && err.name === 'AbortError') {
      throw err;
    }
    throw new ApiError({
      status: 0,
      error: 'NetworkError',
      message:
        'Could not reach the Rally server. Make sure the backend is running on ' + API_BASE_URL + '.',
    });
  }

  // Attempt one single-flight refresh if we got 401 and have a refresh token.
  // Never try refreshing for /auth/* endpoints themselves to avoid loops.
  if (
    response.status === 401 &&
    auth !== 'none' &&
    !path.startsWith('/api/v1/auth/') &&
    getStoredRefreshToken()
  ) {
    const refreshed = await refreshSessionTokens();
    if (refreshed) {
      response = await execute(refreshed.accessToken);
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

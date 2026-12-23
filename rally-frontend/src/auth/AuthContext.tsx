import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import {
  broadcastSessionUpdated,
  broadcastSignedOut,
  onAuthInvalidated,
  onSessionSynced,
  refreshSessionCookies,
  setCsrfToken,
  setSessionActiveHint,
} from '../api/client';
import {
  fetchCurrentUser,
  fetchSessionStatus,
  loginAccount,
  logoutAccount,
  registerAccount,
  verifyEmailAccount,
} from '../api/endpoints';
import type {
  AuthResponse,
  LoginRequest,
  RegisterRequest,
  UserIdentityResponse,
  VerifyEmailRequest,
} from '../api/types';

interface AuthContextValue {
  user: UserIdentityResponse | null;
  isAuthenticated: boolean;
  isInitializing: boolean;
  oauthProviders: string[];
  emailDeliveryConfigured?: boolean;
  emailVerificationRequired?: boolean;
  mediaUploadConfigured?: boolean;
  signIn: (payload: LoginRequest) => Promise<AuthResponse>;
  signUp: (payload: RegisterRequest) => Promise<AuthResponse>;
  verifyEmail?: (payload: VerifyEmailRequest) => Promise<AuthResponse>;
  applyAuthSession?: (auth: AuthResponse) => void;
  signOut: () => Promise<void>;
  syncUserProfile: (
    displayName: string,
    username?: string,
    avatarUrl?: string | null
  ) => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserIdentityResponse | null>(null);
  const [isInitializing, setIsInitializing] = useState<boolean>(true);
  const [oauthProviders, setOauthProviders] = useState<string[]>([]);
  const [emailDeliveryConfigured, setEmailDeliveryConfigured] = useState<boolean>(false);
  const [emailVerificationRequired, setEmailVerificationRequired] = useState<boolean>(false);
  const [mediaUploadConfigured, setMediaUploadConfigured] = useState<boolean>(false);

  useEffect(() => {
    const unsubInvalidate = onAuthInvalidated(() => {
      setUser(null);
    });
    const unsubSync = onSessionSynced((syncedUser) => {
      if (syncedUser) {
        setUser(syncedUser);
        return;
      }
      // Sibling tab updated session cookies; fetch user identity without transmitting tokens.
      fetchCurrentUser()
        .then((me) => setUser(me))
        .catch(() => setUser(null));
    });
    return () => {
      unsubInvalidate();
      unsubSync();
    };
  }, []);

  useEffect(() => {
    let active = true;

    (async () => {
      try {
        const session = await fetchSessionStatus();
        if (!active) return;

        setCsrfToken(session.csrfToken);
        setOauthProviders(session.oauthProviders ?? []);
        setEmailDeliveryConfigured(Boolean(session.emailDeliveryConfigured));
        setEmailVerificationRequired(Boolean(session.emailVerificationRequired));
        setMediaUploadConfigured(Boolean(session.mediaUploadConfigured));

        if (session.authenticated && session.user) {
          setSessionActiveHint(true);
          setUser(session.user);
          return;
        }

        if (session.canRefresh) {
          const refreshed = await refreshSessionCookies();
          if (!active) return;
          if (refreshed.status === 'refreshed') {
            if (refreshed.auth) {
              setUser(refreshed.auth.user);
            } else {
              const me = await fetchCurrentUser();
              if (active) {
                setUser(me);
              }
            }
            return;
          }
        }

        setSessionActiveHint(false);
        setUser(null);
      } catch {
        if (active) {
          setSessionActiveHint(false);
          setUser(null);
        }
      } finally {
        if (active) {
          setIsInitializing(false);
        }
      }
    })();

    return () => {
      active = false;
    };
  }, []);

  const applyAuthSession = useCallback((auth: AuthResponse) => {
    setSessionActiveHint(true);
    setUser(auth.user);
    broadcastSessionUpdated(auth.user);
  }, []);

  const signIn = useCallback(async (payload: LoginRequest): Promise<AuthResponse> => {
    const auth = await loginAccount(payload);
    applyAuthSession(auth);
    return auth;
  }, [applyAuthSession]);

  const signUp = useCallback(async (payload: RegisterRequest): Promise<AuthResponse> => {
    const auth = await registerAccount(payload);
    if (!auth.verificationRequired) {
      applyAuthSession(auth);
    }
    return auth;
  }, [applyAuthSession]);

  const verifyEmail = useCallback(async (payload: VerifyEmailRequest): Promise<AuthResponse> => {
    const auth = await verifyEmailAccount(payload);
    applyAuthSession(auth);
    return auth;
  }, [applyAuthSession]);

  const signOut = useCallback(async (): Promise<void> => {
    try {
      await logoutAccount();
      setUser(null);
      broadcastSignedOut();
    } catch (err) {
      // Only clear signed-in UI state if the backend confirmed cookies were cleared.
      if (typeof err === 'object' && err !== null && 'cookiesCleared' in err && err.cookiesCleared === true) {
        setUser(null);
        broadcastSignedOut();
        return;
      }
      throw err;
    }
  }, []);

  const syncUserProfile = useCallback(
    (displayName: string, username?: string, avatarUrl?: string | null) => {
      setUser((prev) => {
        if (!prev) return prev;
        const next = {
          ...prev,
          displayName,
          username: username ?? prev.username,
          avatarUrl: avatarUrl !== undefined ? avatarUrl : prev.avatarUrl,
        };
        broadcastSessionUpdated(next);
        return next;
      });
    },
    []
  );

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      isAuthenticated: Boolean(user),
      isInitializing,
      oauthProviders,
      emailDeliveryConfigured,
      emailVerificationRequired,
      mediaUploadConfigured,
      signIn,
      signUp,
      verifyEmail,
      applyAuthSession,
      signOut,
      syncUserProfile,
    }),
    [
      user,
      isInitializing,
      oauthProviders,
      emailDeliveryConfigured,
      emailVerificationRequired,
      mediaUploadConfigured,
      signIn,
      signUp,
      verifyEmail,
      applyAuthSession,
      signOut,
      syncUserProfile,
    ]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useOptionalAuth(): AuthContextValue | null {
  return useContext(AuthContext);
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}

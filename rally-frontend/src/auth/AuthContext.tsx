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
  clearAuthTokens,
  getStoredRefreshToken,
  onAuthInvalidated,
  onSessionRefreshed,
  refreshSessionTokens,
  storeAuthTokens,
} from '../api/client';
import {
  fetchCurrentUser,
  loginAccount,
  logoutAccount,
  registerAccount,
} from '../api/endpoints';
import type {
  AuthResponse,
  LoginRequest,
  RegisterRequest,
  UserIdentityResponse,
} from '../api/types';

interface AuthContextValue {
  user: UserIdentityResponse | null;
  isAuthenticated: boolean;
  isInitializing: boolean;
  signIn: (payload: LoginRequest) => Promise<AuthResponse>;
  signUp: (payload: RegisterRequest) => Promise<AuthResponse>;
  signOut: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserIdentityResponse | null>(null);
  const [isInitializing, setIsInitializing] = useState<boolean>(() => Boolean(getStoredRefreshToken()));

  useEffect(() => {
    const unsubInvalidate = onAuthInvalidated(() => {
      setUser(null);
    });
    const unsubRefresh = onSessionRefreshed((auth) => {
      setUser(auth.user);
    });
    return () => {
      unsubInvalidate();
      unsubRefresh();
    };
  }, []);

  useEffect(() => {
    let active = true;
    const storedRefresh = getStoredRefreshToken();
    if (!storedRefresh) {
      setIsInitializing(false);
      return;
    }

    (async () => {
      try {
        const refreshed = await refreshSessionTokens();
        if (!active) return;
        if (refreshed) {
          // Confirm current user identity from backend source of truth
          const me = await fetchCurrentUser();
          if (active) {
            setUser(me);
          }
        } else {
          setUser(null);
        }
      } catch {
        if (active) {
          clearAuthTokens();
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

  const signIn = useCallback(async (payload: LoginRequest): Promise<AuthResponse> => {
    const auth = await loginAccount(payload);
    storeAuthTokens(auth);
    setUser(auth.user);
    return auth;
  }, []);

  const signUp = useCallback(async (payload: RegisterRequest): Promise<AuthResponse> => {
    const auth = await registerAccount(payload);
    storeAuthTokens(auth);
    setUser(auth.user);
    return auth;
  }, []);

  const signOut = useCallback(async (): Promise<void> => {
    const refreshToken = getStoredRefreshToken();
    try {
      if (refreshToken) {
        await logoutAccount(refreshToken);
      }
    } catch {
      // Clear local session cleanly even if token was already invalidated server-side
    } finally {
      clearAuthTokens();
      setUser(null);
    }
  }, []);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      isAuthenticated: Boolean(user),
      isInitializing,
      signIn,
      signUp,
      signOut,
    }),
    [user, isInitializing, signIn, signUp, signOut]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}

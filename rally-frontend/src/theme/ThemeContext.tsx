import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react';

export type RallyTheme = 'light' | 'dark';

const STORAGE_KEY = 'rally_theme';

interface ThemeContextValue {
  theme: RallyTheme;
  isDark: boolean;
  setTheme: (next: RallyTheme) => void;
  toggleTheme: () => void;
}

const ThemeContext = createContext<ThemeContextValue | null>(null);

function readInitialTheme(): RallyTheme {
  if (typeof document !== 'undefined' && document.documentElement.dataset.theme === 'dark') {
    return 'dark';
  }
  try {
    if (typeof window !== 'undefined' && window.localStorage.getItem(STORAGE_KEY) === 'dark') {
      return 'dark';
    }
  } catch {
    // Ignore storage access errors in private browsing or locked sandboxes.
  }
  return 'light';
}

function applyDocumentTheme(theme: RallyTheme) {
  if (typeof document === 'undefined') {
    return;
  }
  const root = document.documentElement;
  root.dataset.theme = theme;
  root.style.colorScheme = theme;
}

export function ThemeProvider({ children }: { children: ReactNode }) {
  const [theme, setThemeState] = useState<RallyTheme>(readInitialTheme);

  useEffect(() => {
    applyDocumentTheme(theme);
    try {
      window.localStorage.setItem(STORAGE_KEY, theme);
    } catch {
      // Ignore storage failures.
    }
  }, [theme]);

  const setTheme = useCallback((next: RallyTheme) => {
    setThemeState(next);
  }, []);

  const toggleTheme = useCallback(() => {
    setThemeState((prev) => (prev === 'dark' ? 'light' : 'dark'));
  }, []);

  return (
    <ThemeContext.Provider
      value={{
        theme,
        isDark: theme === 'dark',
        setTheme,
        toggleTheme,
      }}
    >
      {children}
    </ThemeContext.Provider>
  );
}

const FALLBACK_THEME: ThemeContextValue = {
  theme: 'light',
  isDark: false,
  setTheme: () => {},
  toggleTheme: () => {},
};

export function useTheme(): ThemeContextValue {
  return useContext(ThemeContext) ?? FALLBACK_THEME;
}

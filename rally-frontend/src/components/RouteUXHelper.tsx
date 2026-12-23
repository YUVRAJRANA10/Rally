import { useEffect, useState } from 'react';
import { useLocation } from 'react-router';
import { ArrowUp } from 'lucide-react';
import { useOptionalAuth } from '../auth/AuthContext';

function prefersReducedMotion(): boolean {
  return (
    typeof window !== 'undefined' &&
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches
  );
}

/**
 * Restores scroll position on route transitions (#hash targets or top-of-page)
 * and renders a floating Back-to-Top control opposite MiniCallDock.
 */
export function RouteUXHelper() {
  const { pathname, hash } = useLocation();
  const isAuthenticated = Boolean(useOptionalAuth()?.isAuthenticated);
  const [showBackToTop, setShowBackToTop] = useState(false);

  useEffect(() => {
    if (hash) {
      const targetId = hash.slice(1);
      const element = targetId ? document.getElementById(targetId) : null;
      if (element && typeof element.scrollIntoView === 'function') {
        element.scrollIntoView({
          behavior: prefersReducedMotion() ? 'auto' : 'smooth',
          block: 'start',
        });
        return;
      }
    }

    if (typeof window !== 'undefined' && typeof window.scrollTo === 'function') {
      try {
        window.scrollTo({ top: 0, behavior: 'auto' });
      } catch {
        // Ignore in non-browser environments where scrollTo is stubbed without options.
      }
    }
  }, [pathname, hash]);

  useEffect(() => {
    if (typeof window === 'undefined') {
      return;
    }

    const onScroll = () => {
      setShowBackToTop(window.scrollY > 520);
    };

    onScroll();
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => window.removeEventListener('scroll', onScroll);
  }, []);

  if (!showBackToTop) {
    return null;
  }

  return (
    <button
      type="button"
      className={`back-to-top-btn${isAuthenticated ? ' has-notif-bell' : ''}`}
      onClick={() => {
        if (typeof window !== 'undefined' && typeof window.scrollTo === 'function') {
          window.scrollTo({
            top: 0,
            behavior: prefersReducedMotion() ? 'auto' : 'smooth',
          });
        }
      }}
      aria-label="Back to top"
      title="Back to top"
    >
      <ArrowUp size={16} strokeWidth={2.25} aria-hidden="true" />
      <span>Top</span>
    </button>
  );
}

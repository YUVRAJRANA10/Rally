import { useEffect, useRef, useState, type CSSProperties, type ReactNode } from 'react';

interface RevealProps {
  children: ReactNode;
  className?: string;
  delayMs?: number;
  as?: 'div' | 'section' | 'article';
}

function shouldRevealImmediately(): boolean {
  if (typeof window === 'undefined' || typeof IntersectionObserver === 'undefined') {
    return true;
  }
  if (typeof window.matchMedia === 'function') {
    return window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  }
  return false;
}

/**
 * Scroll-triggered entrance wrapper using IntersectionObserver with instant
 * fallback for reduced-motion preferences and non-observer test environments.
 */
export function Reveal({ children, className = '', delayMs = 0, as = 'div' }: RevealProps) {
  const ref = useRef<HTMLElement | null>(null);
  const [revealed, setRevealed] = useState<boolean>(() => shouldRevealImmediately());

  useEffect(() => {
    if (revealed) {
      return;
    }

    const node = ref.current;
    if (!node) {
      setRevealed(true);
      return;
    }

    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((entry) => entry.isIntersecting)) {
          setRevealed(true);
          observer.disconnect();
        }
      },
      { threshold: 0.12, rootMargin: '0px 0px -40px 0px' },
    );

    observer.observe(node);
    return () => observer.disconnect();
  }, [revealed]);

  const style: CSSProperties | undefined = delayMs
    ? { transitionDelay: `${delayMs}ms` }
    : undefined;

  const classes = `reveal-block${revealed ? ' is-revealed' : ''}${className ? ` ${className}` : ''}`;

  if (as === 'section') {
    return (
      <section ref={ref as React.RefObject<HTMLElement>} className={classes} style={style}>
        {children}
      </section>
    );
  }

  if (as === 'article') {
    return (
      <article ref={ref as React.RefObject<HTMLElement>} className={classes} style={style}>
        {children}
      </article>
    );
  }

  return (
    <div ref={ref as React.RefObject<HTMLDivElement>} className={classes} style={style}>
      {children}
    </div>
  );
}

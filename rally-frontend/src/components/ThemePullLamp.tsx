import { useEffect, useRef, useState } from 'react';
import { useTheme } from '../theme/ThemeContext';

interface ThemePullLampProps {
  variant?: 'header' | 'auth';
}

export function ThemePullLamp({ variant = 'header' }: ThemePullLampProps) {
  const { isDark, toggleTheme } = useTheme();
  const [pulling, setPulling] = useState(false);
  const timerRef = useRef<number | null>(null);

  useEffect(() => {
    return () => {
      if (timerRef.current !== null) {
        window.clearTimeout(timerRef.current);
      }
    };
  }, []);

  const handlePull = () => {
    setPulling(false);
    window.requestAnimationFrame(() => setPulling(true));
    if (timerRef.current !== null) {
      window.clearTimeout(timerRef.current);
    }
    timerRef.current = window.setTimeout(() => {
      setPulling(false);
    }, 560);
    toggleTheme();
  };

  return (
    <div
      className={`pull-lamp-anchor pull-lamp-anchor--${variant}${isDark ? ' is-lit' : ''}`}
      data-testid="theme-pull-lamp"
    >
      {/* Subtle warm radial canopy glow cast downward in dark mode */}
      <span className="pull-lamp-beam" aria-hidden="true" />
      <button
        type="button"
        className={`pull-lamp-btn${pulling ? ' is-pulling' : ''}${isDark ? ' is-lit' : ''}`}
        onClick={handlePull}
        aria-label={isDark ? 'Switch to day light mode' : 'Switch to night dark mode'}
        aria-pressed={isDark}
        title={isDark ? 'Pull chain to switch to Day mode' : 'Pull chain to switch to Night mode'}
      >
        <svg
          width="52"
          height="68"
          viewBox="0 0 52 68"
          fill="none"
          xmlns="http://www.w3.org/2000/svg"
          className="pull-lamp-svg"
          aria-hidden="true"
        >
          {/* Ceiling escutcheon flush with navbar hairline */}
          <rect x="19" y="0" width="14" height="3.5" rx="1.75" className="lamp-mount" />
          <line x1="26" y1="3" x2="26" y2="11" className="lamp-cord" strokeWidth="1.7" />

          {/* Pendulum assembly (swings gently on pull) */}
          <g className="lamp-fixture">
            {/* Brass neck */}
            <rect x="23" y="10.5" width="6" height="4" rx="1.5" className="lamp-brass" />
            {/* Architect pendant conical shade */}
            <path
              d="M15 24.5C15.8 18.6 20 14.5 26 14.5C32 14.5 36.2 18.6 37 24.5H15Z"
              className="lamp-shade"
            />
            {/* Inner shade rim */}
            <ellipse cx="26" cy="24.6" rx="10.4" ry="1.8" className="lamp-rim" />
            {/* Glowing bulb */}
            <circle cx="26" cy="26.3" r="3.4" className="lamp-bulb" />

            {/* Pull chain + weighted acorn knob */}
            <g className="lamp-chain">
              <line x1="33.5" y1="24.5" x2="33.5" y2="49" className="lamp-chain-line" strokeWidth="1.35" strokeDasharray="1.8 1.9" strokeLinecap="round" />
              <circle cx="33.5" cy="31" r="1.25" className="lamp-bead" />
              <circle cx="33.5" cy="36.5" r="1.25" className="lamp-bead" />
              <circle cx="33.5" cy="42" r="1.25" className="lamp-bead" />
              <rect x="30.8" y="48.5" width="5.4" height="7.5" rx="2.7" className="lamp-knob" />
              <circle cx="33.5" cy="52" r="1.15" className="lamp-knob-glint" />
            </g>
          </g>
        </svg>
        <span className="pull-lamp-tag" aria-hidden="true">
          {isDark ? 'Night' : 'Day'}
        </span>
      </button>
    </div>
  );
}

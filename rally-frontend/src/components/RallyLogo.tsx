import { useEffect, useState } from 'react';
import { getInitials, isValidHttpUrl } from '../utils/formatters';

interface RallyLogoProps {
  title: string;
  logoUrl?: string | null;
  size?: 'sm' | 'md' | 'lg';
  showFallback?: boolean;
}

export function RallyLogo({
  title,
  logoUrl,
  size = 'md',
  showFallback = false,
}: RallyLogoProps) {
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    setFailed(false);
  }, [logoUrl]);

  const validUrl = Boolean(logoUrl && isValidHttpUrl(logoUrl));
  const sizeClass =
    size === 'lg'
      ? 'rally-logo-thumb rally-logo-thumb-lg'
      : size === 'sm'
        ? 'rally-logo-thumb rally-logo-thumb-sm'
        : 'rally-logo-thumb';

  if (validUrl && !failed) {
    return (
      <img
        src={logoUrl!}
        alt={`${title} logo`}
        className={sizeClass}
        onError={() => setFailed(true)}
      />
    );
  }

  if (!showFallback) {
    return null;
  }

  return (
    <span className={`rally-logo-fallback ${sizeClass}`} aria-hidden="true">
      {getInitials(title)}
    </span>
  );
}

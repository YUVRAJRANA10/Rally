import { useEffect, useState } from 'react';
import { getInitials, isValidHttpUrl } from '../utils/formatters';

interface BuilderAvatarProps {
  displayName: string;
  avatarUrl?: string | null;
  size?: 'sm' | 'md' | 'lg';
  subtle?: boolean;
  className?: string;
}

export function BuilderAvatar({
  displayName,
  avatarUrl,
  size = 'md',
  subtle = false,
  className,
}: BuilderAvatarProps) {
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    setFailed(false);
  }, [avatarUrl]);

  const sizeClass = size === 'sm' ? ' avatar-sm' : size === 'lg' ? ' avatar-lg' : '';
  const extraClass = className ? ` ${className}` : '';

  if (avatarUrl && isValidHttpUrl(avatarUrl) && !failed) {
    return (
      <img
        src={avatarUrl}
        alt={`${displayName}'s avatar`}
        className={`avatar-photo${sizeClass}${extraClass}`}
        onError={() => setFailed(true)}
      />
    );
  }

  return (
    <span
      className={`avatar-initials${sizeClass}${subtle ? ' avatar-subtle' : ''}${extraClass}`}
      aria-hidden="true"
    >
      {getInitials(displayName)}
    </span>
  );
}

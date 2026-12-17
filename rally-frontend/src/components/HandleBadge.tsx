import { useState } from 'react';
import { Check, Copy } from 'lucide-react';
import { Link } from 'react-router';

interface HandleBadgeProps {
  username: string;
  showCopy?: boolean;
}

/** Displays a unique @username pill with optional one-click copy feedback. */
export function HandleBadge({ username, showCopy = true }: HandleBadgeProps) {
  const [copied, setCopied] = useState(false);

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(`@${username}`);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1800);
    } catch {
      // Clipboard API may be restricted in some browser contexts.
    }
  };

  return (
    <div className="handle-row">
      <span className="handle-pill">@{username}</span>
      {showCopy && (
        <button
          type="button"
          className="copy-handle-btn"
          onClick={handleCopy}
          aria-label={`Copy @${username}`}
        >
          {copied ? (
            <>
              <Check size={12} aria-hidden="true" />
              <span>Copied</span>
            </>
          ) : (
            <>
              <Copy size={12} aria-hidden="true" />
              <span>Copy handle</span>
            </>
          )}
        </button>
      )}
    </div>
  );
}

interface BuilderIdentityLinkProps {
  userId: string;
  displayName: string;
  username?: string | null;
  className?: string;
  openInNewTab?: boolean;
}

/** Links to a builder's public profile and renders their compact @username handle when available. */
export function BuilderIdentityLink({
  userId,
  displayName,
  username,
  className = 'builder-link',
  openInNewTab = false,
}: BuilderIdentityLinkProps) {
  return (
    <>
      <Link
        to={`/builders/${userId}`}
        className={className}
        target={openInNewTab ? '_blank' : undefined}
        rel={openInNewTab ? 'noopener noreferrer' : undefined}
      >
        {displayName}
      </Link>
      {username && (
        <span className="mono-meta" style={{ marginLeft: 5, fontWeight: 600 }}>
          @{username}
        </span>
      )}
    </>
  );
}

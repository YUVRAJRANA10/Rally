import { useState } from 'react';
import { Check, Copy } from 'lucide-react';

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

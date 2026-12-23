import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Check, Copy, Link2, RefreshCw, Share2, Trash2 } from 'lucide-react';
import {
  createRallyInviteLink,
  fetchRallyInviteLink,
  revokeRallyInviteLink,
} from '../api/endpoints';

interface ShareableInviteLinkCardProps {
  rallyId: string;
  rallyTitle: string;
  isReadOnly: boolean;
  canRecruit: boolean;
}

export function ShareableInviteLinkCard({
  rallyId,
  rallyTitle,
  isReadOnly,
  canRecruit,
}: ShareableInviteLinkCardProps) {
  const queryClient = useQueryClient();
  const [copied, setCopied] = useState(false);
  const [linkBanner, setLinkBanner] = useState<string | null>(null);
  const [linkError, setLinkError] = useState<string | null>(null);
  const [confirmRevoke, setConfirmRevoke] = useState(false);

  const linkQuery = useQuery({
    queryKey: ['rally-invite-link', rallyId],
    queryFn: ({ signal }) => fetchRallyInviteLink(rallyId, signal),
    enabled: Boolean(rallyId),
    retry: false,
  });

  const generateMutation = useMutation({
    mutationFn: () => createRallyInviteLink(rallyId),
    onMutate: () => {
      setLinkError(null);
      setCopied(false);
      setConfirmRevoke(false);
    },
    onSuccess: (updated) => {
      queryClient.setQueryData(['rally-invite-link', rallyId], updated);
      setLinkBanner('Shareable invite link generated. Anyone who requests to join still needs your approval in Applications.');
    },
    onError: (err) => {
      setLinkError(
        err instanceof Error ? err.message : 'Unable to generate shareable invite link right now.'
      );
    },
  });

  const revokeMutation = useMutation({
    mutationFn: () => revokeRallyInviteLink(rallyId),
    onMutate: () => {
      setLinkError(null);
      setCopied(false);
    },
    onSuccess: () => {
      setConfirmRevoke(false);
      queryClient.setQueryData(['rally-invite-link', rallyId], {
        active: false,
        id: null,
        rallyId,
        token: null,
        createdAt: null,
      });
      setLinkBanner('Invite link revoked. Previous shared URLs will no longer accept join requests.');
    },
    onError: (err) => {
      setLinkError(err instanceof Error ? err.message : 'Unable to revoke invite link.');
    },
  });

  const activeLink = linkQuery.data?.active && linkQuery.data.token ? linkQuery.data : null;
  const fullUrl =
    activeLink && typeof window !== 'undefined'
      ? `${window.location.origin}/join/${activeLink.token}`
      : activeLink
        ? `/join/${activeLink.token}`
        : '';

  const handleCopy = async () => {
    if (!fullUrl) return;
    try {
      await navigator.clipboard.writeText(fullUrl);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 2000);
    } catch {
      setLinkError('Could not copy automatically. Select and copy the link text directly.');
    }
  };

  const handleShare = async () => {
    if (!fullUrl || typeof navigator === 'undefined' || typeof navigator.share !== 'function') {
      return;
    }
    try {
      await navigator.share({
        title: `Join ${rallyTitle} on Rally`,
        text: `Request to join ${rallyTitle} on Rally:`,
        url: fullUrl,
      });
    } catch {
      // Ignore native share sheet cancellations
    }
  };

  const canNativeShare =
    typeof navigator !== 'undefined' && typeof navigator.share === 'function';

  return (
    <section className="card" style={{ marginBottom: 20 }} aria-label="Shareable team invite link">
      <div className="card-head" style={{ alignItems: 'flex-start' }}>
        <div>
          <h2 className="section-h2" style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
            <Link2 size={19} aria-hidden="true" />
            <span>Shareable Invite Link</span>
          </h2>
          <p className="field-hint" style={{ marginTop: 4 }}>
            Share one link in WhatsApp, Discord, or group chat. Builders who open it can apply to
            join, and you approve or decline requests in Applications.
          </p>
        </div>

        {!activeLink && !isReadOnly && !linkQuery.isPending && (
          <button
            type="button"
            className="btn btn-primary btn-sm"
            disabled={generateMutation.isPending}
            onClick={() => generateMutation.mutate()}
          >
            <Link2 size={14} aria-hidden="true" />
            <span>{generateMutation.isPending ? 'Generating...' : 'Generate Invite Link'}</span>
          </button>
        )}
      </div>

      {linkQuery.isPending && (
        <div className="skeleton" style={{ width: '100%', height: 40 }} aria-label="Loading invite link" />
      )}

      {linkBanner && (
        <div className="alert alert-success" role="status">
          <span>{linkBanner}</span>
          <button
            type="button"
            className="btn-text"
            style={{ color: 'var(--success-ink)' }}
            onClick={() => setLinkBanner(null)}
          >
            Dismiss
          </button>
        </div>
      )}

      {linkError && (
        <div className="alert alert-error" role="alert">
          <span>{linkError}</span>
          <button type="button" className="btn-text" onClick={() => setLinkError(null)}>
            Dismiss
          </button>
        </div>
      )}

      {!canRecruit && activeLink && (
        <div className="alert alert-info" role="status">
          <span>
            People with this link can preview <strong>{rallyTitle}</strong>, and can submit join
            requests again once recruitment is open and capacity allows.
          </span>
        </div>
      )}

      {activeLink ? (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <div className="invite-link-row">
            <input
              type="text"
              readOnly
              className="control mono-meta"
              aria-label="Shareable invite link URL"
              value={fullUrl}
              onFocus={(e) => e.currentTarget.select()}
              style={{ fontSize: 13 }}
            />
            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
              <button
                type="button"
                className="btn btn-primary btn-sm"
                onClick={() => void handleCopy()}
              >
                {copied ? <Check size={14} aria-hidden="true" /> : <Copy size={14} aria-hidden="true" />}
                <span>{copied ? 'Copied!' : 'Copy Link'}</span>
              </button>

              {canNativeShare && (
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => void handleShare()}
                >
                  <Share2 size={14} aria-hidden="true" />
                  <span>Share</span>
                </button>
              )}

              {!isReadOnly && (
                <>
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    disabled={generateMutation.isPending || revokeMutation.isPending}
                    onClick={() => generateMutation.mutate()}
                    title="Replace this link with a brand-new URL (disables the old URL)"
                  >
                    <RefreshCw size={14} aria-hidden="true" />
                    <span>{generateMutation.isPending ? 'Resetting...' : 'Reset Link'}</span>
                  </button>

                  {!confirmRevoke && (
                    <button
                      type="button"
                      className="btn btn-destructive-outline btn-sm"
                      disabled={generateMutation.isPending || revokeMutation.isPending}
                      onClick={() => setConfirmRevoke(true)}
                    >
                      <Trash2 size={14} aria-hidden="true" />
                      <span>Revoke</span>
                    </button>
                  )}
                </>
              )}
            </div>
          </div>

          {confirmRevoke && (
            <div className="confirm-box" role="alert">
              <span className="confirm-text">
                Disable this shareable invite link? People opening it will no longer be able to
                apply.
              </span>
              <div style={{ display: 'flex', gap: 8 }}>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={revokeMutation.isPending}
                  onClick={() => setConfirmRevoke(false)}
                >
                  Keep Link
                </button>
                <button
                  type="button"
                  className="btn btn-destructive-outline btn-sm"
                  disabled={revokeMutation.isPending}
                  onClick={() => revokeMutation.mutate()}
                >
                  {revokeMutation.isPending ? 'Revoking...' : 'Confirm Revoke'}
                </button>
              </div>
            </div>
          )}
        </div>
      ) : (
        !linkQuery.isPending && (
          <p className="field-hint" style={{ fontSize: 13.5 }}>
            No active shareable link yet. Click <strong>Generate Invite Link</strong> to create one
            you can paste anywhere, alongside sending direct username invitations below.
          </p>
        )
      )}
    </section>
  );
}

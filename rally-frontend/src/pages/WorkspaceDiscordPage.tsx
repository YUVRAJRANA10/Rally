import { useQuery } from '@tanstack/react-query';
import { Calendar, CheckCircle2, Shield } from 'lucide-react';
import { fetchDiscordStatus } from '../api/endpoints';
import { DiscordIcon } from '../components/BrandIcons';
import { DiscordIntegrationCard } from '../components/DiscordIntegrationCard';
import { ErrorBanner } from '../components/Feedback';
import { useWorkspaceOverview } from '../layouts/WorkspaceLayout';

export function WorkspaceDiscordPage() {
  const { overview } = useWorkspaceOverview();
  const { rally } = overview;
  const isOwner = rally.currentUserRole === 'OWNER';
  const isReadOnly = rally.status === 'ARCHIVED' || rally.status === 'CANCELLED';

  const statusQuery = useQuery({
    queryKey: ['discord-status', rally.id],
    queryFn: ({ signal }) => fetchDiscordStatus(rally.id, signal),
    enabled: !isOwner,
  });

  return (
    <div className="ws-grid">
      <div className="col-stack">
        {isOwner ? (
          <DiscordIntegrationCard rallyId={rally.id} isReadOnly={isReadOnly} />
        ) : (
          <section className="card" aria-label="Team Discord status">
            <div className="card-head">
              <div style={{ display: 'flex', alignItems: 'center', gap: 11 }}>
                <span className="brand-icon-well is-discord">
                  <DiscordIcon size={18} />
                </span>
                <div>
                  <h2 className="section-h2">Discord Channel Sync</h2>
                  <p className="field-hint">
                    Managed by {rally.owner.displayName} for this workspace.
                  </p>
                </div>
              </div>
              {statusQuery.data && (
                <span
                  className={`chip ${
                    statusQuery.data.configured && statusQuery.data.enabled
                      ? 'chip-evergreen'
                      : 'chip-neutral'
                  }`}
                >
                  {statusQuery.data.configured
                    ? statusQuery.data.enabled
                      ? 'Connected'
                      : 'Paused'
                    : 'Not connected'}
                </span>
              )}
            </div>

            {statusQuery.isPending && (
              <div className="skeleton" style={{ width: '100%', height: 64 }} />
            )}
            {statusQuery.isError && (
              <ErrorBanner
                title="Could not check Discord status"
                message={statusQuery.error.message}
              />
            )}

            {statusQuery.data && (
              <div className="callout-inset">
                <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                  <Shield size={15} aria-hidden="true" style={{ color: 'var(--brand-evergreen)' }} />
                  <strong>
                    {statusQuery.data.configured
                      ? statusQuery.data.enabled
                        ? 'Real-time alerts are active in your Discord server'
                        : 'Discord sync is currently paused by the owner'
                      : 'No Discord channel has been connected yet'}
                  </strong>
                </div>
                {statusQuery.data.configured && (
                  <div className="discord-member-feeds">
                    {statusQuery.data.notifyMeetings && (
                      <span className="chip chip-neutral">Meetings &amp; schedules</span>
                    )}
                    {statusQuery.data.notifyTasks && (
                      <span className="chip chip-neutral">Task assignments</span>
                    )}
                    {statusQuery.data.notifyMembers && (
                      <span className="chip chip-neutral">Joined teammates</span>
                    )}
                    {statusQuery.data.notifyApplications && (
                      <span className="chip chip-neutral">Applications</span>
                    )}
                  </div>
                )}
              </div>
            )}
          </section>
        )}
      </div>

      <div className="col-stack">
        <section className="card" aria-label="Discord alert preview">
          <div className="card-head">
            <h2 className="section-h2">What arrives in Discord</h2>
            <span className="mono-meta">LIVE EMBED PREVIEW</span>
          </div>

          <div className="discord-preview-shell">
            <div className="discord-preview-author">
              <span className="discord-bot-badge">R</span>
              <strong>Rally</strong>
              <span className="discord-app-tag">APP</span>
              <span className="discord-preview-time">Today at 8:30 PM</span>
            </div>

            <div className="discord-preview-embed">
              <div className="discord-preview-title">
                Meeting Scheduled in {rally.title}
              </div>
              <p className="discord-preview-desc">
                <strong>{rally.owner.displayName}</strong> scheduled <strong>Sprint Planning</strong>.
              </p>
              <div className="discord-preview-fields">
                <div>
                  <span className="discord-field-k">When</span>
                  <span className="discord-field-v">Tomorrow · 10:00 AM</span>
                </div>
                <div>
                  <span className="discord-field-k">Duration</span>
                  <span className="discord-field-v">30 min</span>
                </div>
              </div>
              <div className="discord-preview-footer">
                <Calendar size={11} aria-hidden="true" />
                <span>Rally Workspace · Direct room link included</span>
              </div>
            </div>
          </div>

          <div className="callout-inset">
            <strong style={{ fontSize: 13 }}>Quick setup in Discord</strong>
            <ol className="setup-steps-list">
              <li>Open your Discord server and click <strong>Server Settings</strong>.</li>
              <li>Go to <strong>Integrations → Webhooks → New Webhook</strong>.</li>
              <li>Choose a channel (like <code>#updates</code>), click <strong>Copy Webhook URL</strong>, and paste it here.</li>
            </ol>
            <div style={{ display: 'flex', alignItems: 'center', gap: 6, marginTop: 4, fontSize: 12.5, color: 'var(--brand-evergreen)' }}>
              <CheckCircle2 size={14} aria-hidden="true" />
              <span>One-way webhook only — Rally never reads your Discord messages.</span>
            </div>
          </div>
        </section>
      </div>
    </div>
  );
}

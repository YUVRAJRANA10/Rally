import { useEffect, useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Send, ShieldCheck, Trash2 } from 'lucide-react';
import {
  deleteDiscordWebhook,
  fetchDiscordWebhook,
  saveDiscordWebhook,
  testDiscordWebhook,
} from '../api/endpoints';
import { ApiError } from '../api/client';
import { DiscordIcon } from './BrandIcons';
import { ErrorBanner } from './Feedback';

interface DiscordIntegrationCardProps {
  rallyId: string;
  isReadOnly: boolean;
}

export function DiscordIntegrationCard({ rallyId, isReadOnly }: DiscordIntegrationCardProps) {
  const queryClient = useQueryClient();
  const [webhookUrlInput, setWebhookUrlInput] = useState('');
  const [editingUrl, setEditingUrl] = useState(false);
  const [enabled, setEnabled] = useState(true);
  const [notifyApplications, setNotifyApplications] = useState(true);
  const [notifyMembers, setNotifyMembers] = useState(true);
  const [notifyTasks, setNotifyTasks] = useState(true);
  const [notifyMeetings, setNotifyMeetings] = useState(true);
  const [confirmDisconnect, setConfirmDisconnect] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [validationError, setValidationError] = useState<string | null>(null);

  const webhookQuery = useQuery({
    queryKey: ['discord-webhook', rallyId],
    queryFn: ({ signal }) => fetchDiscordWebhook(rallyId, signal),
    enabled: Boolean(rallyId),
    retry: (count, err) => {
      if (err instanceof ApiError && (err.status === 401 || err.status === 403 || err.status === 404)) {
        return false;
      }
      return count < 1;
    },
  });

  useEffect(() => {
    const cfg = webhookQuery.data;
    if (!cfg) return;
    setEnabled(cfg.enabled || !cfg.configured);
    setNotifyApplications(cfg.notifyApplications);
    setNotifyMembers(cfg.notifyMembers);
    setNotifyTasks(cfg.notifyTasks);
    setNotifyMeetings(cfg.notifyMeetings);
    if (!cfg.configured) {
      setEditingUrl(true);
    } else {
      setEditingUrl(false);
      setWebhookUrlInput('');
    }
  }, [webhookQuery.data]);

  const saveMutation = useMutation({
    mutationFn: () =>
      saveDiscordWebhook(rallyId, {
        webhookUrl: webhookUrlInput.trim() || null,
        enabled,
        notifyApplications,
        notifyMembers,
        notifyTasks,
        notifyMeetings,
      }),
    onMutate: () => {
      setNotice(null);
      setValidationError(null);
    },
    onSuccess: (saved) => {
      queryClient.setQueryData(['discord-webhook', rallyId], saved);
      queryClient.invalidateQueries({ queryKey: ['discord-status', rallyId] });
      setWebhookUrlInput('');
      setEditingUrl(false);
      setNotice('Discord channel notifications updated.');
    },
  });

  const testMutation = useMutation({
    mutationFn: () => testDiscordWebhook(rallyId),
    onMutate: () => {
      setNotice(null);
    },
    onSuccess: (res) => {
      setNotice(res.message);
    },
  });

  const deleteMutation = useMutation({
    mutationFn: () => deleteDiscordWebhook(rallyId),
    onMutate: () => {
      setNotice(null);
    },
    onSuccess: () => {
      setConfirmDisconnect(false);
      setWebhookUrlInput('');
      setEditingUrl(true);
      queryClient.invalidateQueries({ queryKey: ['discord-webhook', rallyId] });
      queryClient.invalidateQueries({ queryKey: ['discord-status', rallyId] });
      setNotice('Discord webhook disconnected.');
    },
  });

  const handleSave = (e: FormEvent) => {
    e.preventDefault();
    if (isReadOnly) return;
    const isConfigured = Boolean(webhookQuery.data?.configured);
    const trimmed = webhookUrlInput.trim();
    if (!isConfigured && !trimmed) {
      setValidationError('Paste your Discord channel webhook URL to connect.');
      return;
    }
    if (trimmed && !trimmed.toLowerCase().startsWith('https://')) {
      setValidationError('Discord webhook URL must start with https://.');
      return;
    }
    saveMutation.mutate();
  };

  if (webhookQuery.isPending) {
    return (
      <section className="card" aria-label="Discord webhook integration">
        <div className="skeleton" style={{ width: '48%', height: 22 }} />
        <div className="skeleton" style={{ width: '100%', height: 48 }} />
        <div className="skeleton" style={{ width: '100%', height: 96 }} />
      </section>
    );
  }

  const config = webhookQuery.data;
  const isConfigured = Boolean(config?.configured);

  return (
    <section className="card" aria-label="Discord webhook integration">
      <div className="card-head">
        <div style={{ display: 'flex', alignItems: 'center', gap: 11 }}>
          <span className="brand-icon-well is-discord">
            <DiscordIcon size={18} />
          </span>
          <div>
            <h2 className="section-h2">Discord Channel Sync</h2>
            <p className="field-hint">Stream key workspace events directly to your team channel.</p>
          </div>
        </div>
        <span
          className={`chip ${
            isConfigured && config?.enabled
              ? 'chip-evergreen'
              : isConfigured
                ? 'chip-marigold'
                : 'chip-neutral'
          }`}
        >
          {isConfigured ? (config?.enabled ? 'Connected' : 'Paused') : 'Not connected'}
        </span>
      </div>

      {notice && (
        <div className="alert alert-success" role="status">
          <CheckCircle2 size={16} aria-hidden="true" style={{ flexShrink: 0, marginTop: 2 }} />
          <span>{notice}</span>
        </div>
      )}

      {webhookQuery.isError && (
        <ErrorBanner title="Could not load Discord settings" message={webhookQuery.error.message} />
      )}
      {saveMutation.isError && (
        <ErrorBanner title="Could not save Discord webhook" message={saveMutation.error.message} />
      )}
      {testMutation.isError && (
        <ErrorBanner title="Test ping failed" message={testMutation.error.message} />
      )}
      {deleteMutation.isError && (
        <ErrorBanner title="Could not disconnect Discord" message={deleteMutation.error.message} />
      )}

      <form className="form-stack" style={{ gap: 14, paddingBottom: 0 }} onSubmit={handleSave} noValidate>
        {isConfigured && config?.maskedUrl && !editingUrl ? (
          <div className="discord-masked-row">
            <div style={{ minWidth: 0 }}>
              <div className="mono-meta">ACTIVE CHANNEL WEBHOOK</div>
              <code className="discord-masked-code">{config.maskedUrl}</code>
            </div>
            {!isReadOnly && (
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => {
                  setEditingUrl(true);
                  setValidationError(null);
                }}
              >
                Replace URL
              </button>
            )}
          </div>
        ) : (
          <div className="field">
            <div className="label-row">
              <label className="field-label" htmlFor={`discord-url-${rallyId}`}>
                Discord Webhook URL
              </label>
              {isConfigured && (
                <button
                  type="button"
                  className="btn-text"
                  style={{ fontSize: 12 }}
                  onClick={() => {
                    setEditingUrl(false);
                    setWebhookUrlInput('');
                    setValidationError(null);
                  }}
                >
                  Keep existing URL
                </button>
              )}
            </div>
            <input
              id={`discord-url-${rallyId}`}
              type="url"
              disabled={isReadOnly}
              className={`control${validationError ? ' is-error' : ''}`}
              placeholder="https://discord.com/api/webhooks/..."
              value={webhookUrlInput}
              onChange={(e) => {
                setWebhookUrlInput(e.target.value);
                if (validationError) setValidationError(null);
              }}
            />
            {validationError ? (
              <span className="field-error">{validationError}</span>
            ) : (
              <span className="field-hint" style={{ display: 'inline-flex', alignItems: 'center', gap: 5 }}>
                <ShieldCheck size={13} aria-hidden="true" />
                Only official discord.com webhook links are accepted and stored privately.
              </span>
            )}
          </div>
        )}

        <div className="field">
          <span className="field-label">Events to broadcast</span>
          <div className="discord-toggle-grid">
            <label className="discord-toggle-item">
              <input
                type="checkbox"
                disabled={isReadOnly}
                checked={enabled}
                onChange={(e) => setEnabled(e.target.checked)}
              />
              <span>Channel alerts active</span>
            </label>
            <label className="discord-toggle-item">
              <input
                type="checkbox"
                disabled={isReadOnly || !enabled}
                checked={notifyApplications}
                onChange={(e) => setNotifyApplications(e.target.checked)}
              />
              <span>Applications &amp; join requests</span>
            </label>
            <label className="discord-toggle-item">
              <input
                type="checkbox"
                disabled={isReadOnly || !enabled}
                checked={notifyMembers}
                onChange={(e) => setNotifyMembers(e.target.checked)}
              />
              <span>Teammates joined</span>
            </label>
            <label className="discord-toggle-item">
              <input
                type="checkbox"
                disabled={isReadOnly || !enabled}
                checked={notifyTasks}
                onChange={(e) => setNotifyTasks(e.target.checked)}
              />
              <span>Task assignments</span>
            </label>
            <label className="discord-toggle-item">
              <input
                type="checkbox"
                disabled={isReadOnly || !enabled}
                checked={notifyMeetings}
                onChange={(e) => setNotifyMeetings(e.target.checked)}
              />
              <span>Live &amp; scheduled meetings</span>
            </label>
          </div>
        </div>

        {!isReadOnly && (
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center' }}>
            <button
              type="submit"
              className="btn btn-primary btn-sm"
              disabled={saveMutation.isPending}
            >
              {saveMutation.isPending
                ? 'Saving...'
                : isConfigured
                  ? 'Save Discord Settings'
                  : 'Connect Discord'}
            </button>

            {isConfigured && (
              <>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={testMutation.isPending}
                  onClick={() => testMutation.mutate()}
                >
                  <Send size={13} aria-hidden="true" />
                  <span>{testMutation.isPending ? 'Sending...' : 'Send Test Ping'}</span>
                </button>

                {!confirmDisconnect && (
                  <button
                    type="button"
                    className="btn btn-destructive-outline btn-sm"
                    onClick={() => setConfirmDisconnect(true)}
                  >
                    <Trash2 size={13} aria-hidden="true" />
                    <span>Disconnect</span>
                  </button>
                )}
              </>
            )}
          </div>
        )}

        {confirmDisconnect && (
          <div className="confirm-box" role="alert">
            <span className="confirm-text">Disconnect this Discord channel integration?</span>
            <div style={{ display: 'flex', gap: 8 }}>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                disabled={deleteMutation.isPending}
                onClick={() => setConfirmDisconnect(false)}
              >
                Cancel
              </button>
              <button
                type="button"
                className="btn btn-destructive-outline btn-sm"
                disabled={deleteMutation.isPending}
                onClick={() => deleteMutation.mutate()}
              >
                {deleteMutation.isPending ? 'Disconnecting...' : 'Confirm Disconnect'}
              </button>
            </div>
          </div>
        )}
      </form>
    </section>
  );
}

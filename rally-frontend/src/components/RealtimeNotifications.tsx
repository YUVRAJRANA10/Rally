import { useEffect, useRef, useState } from 'react';
import { Client } from '@stomp/stompjs';
import { useQueryClient } from '@tanstack/react-query';
import { Bell, X } from 'lucide-react';
import { Link } from 'react-router';
import { API_BASE_URL, refreshSessionCookies } from '../api/client';
import { markNotificationRead } from '../api/endpoints';
import type { NotificationResponse } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useMeetingSession } from '../meeting/MeetingSessionContext';
import { formatDateTimeShort } from '../utils/formatters';
import { resolveNotificationDestination } from '../utils/notifications';
import { buildStompWebSocketUrl } from '../utils/websocket';

const TOAST_TTL_MS = 9000;
const MAX_VISIBLE_TOASTS = 3;

export function RealtimeNotifications() {
  const { user, isAuthenticated, isInitializing } = useAuth();
  const { activeCall, leaveCall } = useMeetingSession();
  const queryClient = useQueryClient();
  const [toasts, setToasts] = useState<NotificationResponse[]>([]);
  const timersRef = useRef<Map<string, number>>(new Map());
  const hasConnectedOnceRef = useRef(false);
  const activeCallRallyRef = useRef<string | null>(null);
  const leaveCallRef = useRef(leaveCall);
  activeCallRallyRef.current = activeCall?.rallyId ?? null;
  leaveCallRef.current = leaveCall;

  const dismissToast = (id: string) => {
    const timer = timersRef.current.get(id);
    if (timer) {
      window.clearTimeout(timer);
      timersRef.current.delete(id);
    }
    setToasts((prev) => prev.filter((item) => item.id !== id));
  };

  useEffect(() => {
    if (isInitializing || !isAuthenticated || !user) {
      setToasts([]);
      return;
    }

    let active = true;
    hasConnectedOnceRef.current = false;

    const client = new Client({
      brokerURL: buildStompWebSocketUrl(API_BASE_URL),
      reconnectDelay: 5000,
      heartbeatIncoming: 15000,
      heartbeatOutgoing: 15000,
      beforeConnect: async () => {
        if (hasConnectedOnceRef.current) {
          try {
            await refreshSessionCookies();
          } catch {
            // Reconnect attempts handle expired sessions cleanly
          }
        }
      },
      onConnect: () => {
        if (!active) return;
        hasConnectedOnceRef.current = true;

        client.subscribe('/user/queue/notifications', (frame) => {
          if (!active) return;
          try {
            const incoming = JSON.parse(frame.body) as NotificationResponse;

            queryClient.invalidateQueries({ queryKey: ['notifications'] });
            queryClient.invalidateQueries({ queryKey: ['notifications-unread-count'] });

            // Refresh affected screens automatically when membership/recruitment state changes
            if (
              incoming.type === 'APPLICATION_RECEIVED' ||
              incoming.type === 'APPLICATION_ACCEPTED' ||
              incoming.type === 'APPLICATION_REJECTED'
            ) {
              queryClient.invalidateQueries({ queryKey: ['my-applications'] });
              if (incoming.rallyId) {
                queryClient.invalidateQueries({ queryKey: ['rally-applications', incoming.rallyId] });
              }
            }
            if (
              incoming.type === 'INVITATION_RECEIVED' ||
              incoming.type === 'INVITATION_ACCEPTED' ||
              incoming.type === 'INVITATION_DECLINED'
            ) {
              queryClient.invalidateQueries({ queryKey: ['my-invitations'] });
              if (incoming.rallyId) {
                queryClient.invalidateQueries({ queryKey: ['rally-invitations', incoming.rallyId] });
              }
            }
            if (
              incoming.type === 'APPLICATION_ACCEPTED' ||
              incoming.type === 'INVITATION_ACCEPTED' ||
              incoming.type === 'MEMBER_JOINED' ||
              incoming.type === 'MEMBER_LEFT' ||
              incoming.type === 'MEMBER_REMOVED'
            ) {
              queryClient.invalidateQueries({ queryKey: ['my-rallies'] });
              if (incoming.rallyId) {
                queryClient.invalidateQueries({ queryKey: ['rally', incoming.rallyId] });
                queryClient.invalidateQueries({ queryKey: ['workspace-overview', incoming.rallyId] });
              }
            }
            if (incoming.type === 'TASK_ASSIGNED' && incoming.rallyId) {
              queryClient.invalidateQueries({ queryKey: ['workspace-tasks', incoming.rallyId] });
              queryClient.invalidateQueries({ queryKey: ['workspace-overview', incoming.rallyId] });
            }
            if (incoming.type === 'MEETING_STARTED' && incoming.rallyId) {
              queryClient.invalidateQueries({ queryKey: ['workspace-meetings', incoming.rallyId] });
              queryClient.invalidateQueries({ queryKey: ['workspace-overview', incoming.rallyId] });
            }
            if (
              incoming.type === 'MEMBER_REMOVED' &&
              incoming.rallyId &&
              incoming.rallyId === activeCallRallyRef.current
            ) {
              leaveCallRef.current(
                'You were removed from the Rally and disconnected from the active meeting.'
              );
            }

            setToasts((prev) => {
              const filtered = prev.filter((item) => item.id !== incoming.id);
              return [incoming, ...filtered].slice(0, MAX_VISIBLE_TOASTS);
            });

            const existingTimer = timersRef.current.get(incoming.id);
            if (existingTimer) {
              window.clearTimeout(existingTimer);
            }
            const timer = window.setTimeout(() => {
              if (active) {
                dismissToast(incoming.id);
              }
            }, TOAST_TTL_MS);
            timersRef.current.set(incoming.id, timer);
          } catch {
            // Ignore malformed notification frame
          }
        });
      },
    });

    client.activate();

    return () => {
      active = false;
      for (const timer of timersRef.current.values()) {
        window.clearTimeout(timer);
      }
      timersRef.current.clear();
      void client.deactivate();
    };
  }, [isInitializing, isAuthenticated, user?.id, queryClient]);

  if (toasts.length === 0) {
    return null;
  }

  return (
    <div className="toast-stack" aria-live="polite" aria-label="Live notifications">
      {toasts.map((notif) => {
        const destination = resolveNotificationDestination(notif);
        return (
          <div key={notif.id} className="notif-toast" role="status">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 10 }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: 8, fontWeight: 700, fontSize: 13.5 }}>
                <Bell size={15} style={{ color: 'var(--brand-evergreen)', flexShrink: 0 }} aria-hidden="true" />
                <span>{notif.title}</span>
              </div>
              <button
                type="button"
                className="btn-text"
                style={{ padding: 2, color: 'var(--ink-muted)' }}
                onClick={() => dismissToast(notif.id)}
                aria-label="Dismiss notification"
              >
                <X size={15} aria-hidden="true" />
              </button>
            </div>

            {notif.body && notif.body.trim() !== notif.title.trim() && (
              <p style={{ fontSize: 13, color: 'var(--ink-muted)' }}>{notif.body}</p>
            )}

            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 10 }}>
              <span className="mono-meta">{formatDateTimeShort(notif.createdAt)}</span>
              {destination && (
                <Link
                  to={destination.to}
                  className="btn btn-secondary btn-sm"
                  onClick={() => {
                    dismissToast(notif.id);
                    if (!notif.isRead) {
                      void markNotificationRead(notif.id).then(() => {
                        queryClient.invalidateQueries({ queryKey: ['notifications'] });
                        queryClient.invalidateQueries({ queryKey: ['notifications-unread-count'] });
                      });
                    }
                  }}
                >
                  {destination.label}
                </Link>
              )}
            </div>
          </div>
        );
      })}
    </div>
  );
}

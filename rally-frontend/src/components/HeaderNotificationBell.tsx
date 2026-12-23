import { useEffect, useRef, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Bell, Calendar, CheckCheck, ExternalLink, Video, X } from 'lucide-react';
import { Link } from 'react-router';
import {
  fetchNotifications,
  fetchUnreadNotificationCount,
  markAllNotificationsRead,
  markNotificationRead,
} from '../api/endpoints';
import type { NotificationResponse } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { formatDateTimeShort } from '../utils/formatters';
import { resolveNotificationDestination } from '../utils/notifications';

const RECENT_MEETING_PING_WINDOW_MS = 2 * 60 * 1000;

export function HeaderNotificationBell() {
  const { user, isAuthenticated, isInitializing } = useAuth();
  const queryClient = useQueryClient();

  const [isOpen, setIsOpen] = useState(false);
  const [filterUnread, setFilterUnread] = useState(false);
  const [bellPulsing, setBellPulsing] = useState(false);

  const containerRef = useRef<HTMLDivElement | null>(null);
  const prevUnreadCountRef = useRef<number | null>(null);
  const initializedSyncRef = useRef(false);
  const seenNotificationIdsRef = useRef<Set<string>>(new Set());

  const unreadQuery = useQuery({
    queryKey: ['notifications-unread-count', user?.id ?? 'anon'],
    queryFn: ({ signal }) => fetchUnreadNotificationCount(signal),
    enabled: !isInitializing && isAuthenticated && Boolean(user),
    staleTime: 10_000,
    refetchInterval: 15_000,
    refetchOnWindowFocus: true,
  });

  const unreadCount = unreadQuery.data?.unreadCount ?? 0;

  const bellListQuery = useQuery({
    queryKey: ['notifications-bell', user?.id ?? 'anon', filterUnread],
    queryFn: ({ signal }) =>
      fetchNotifications({ unread: filterUnread, page: 0, size: 12 }, signal),
    enabled:
      !isInitializing &&
      isAuthenticated &&
      Boolean(user) &&
      (isOpen || unreadCount > 0),
    staleTime: 8_000,
    refetchOnWindowFocus: true,
  });

  useEffect(() => {
    setIsOpen(false);
    setBellPulsing(false);
    prevUnreadCountRef.current = null;
    initializedSyncRef.current = false;
    seenNotificationIdsRef.current.clear();
  }, [user?.id, isAuthenticated]);

  useEffect(() => {
    let timer: number | undefined;
    const handlePing = () => {
      setBellPulsing(true);
      if (timer) window.clearTimeout(timer);
      timer = window.setTimeout(() => setBellPulsing(false), 1800);
    };
    window.addEventListener('rally:notification-ping', handlePing);
    return () => {
      window.removeEventListener('rally:notification-ping', handlePing);
      if (timer) window.clearTimeout(timer);
    };
  }, []);

  useEffect(() => {
    if (typeof unreadQuery.data?.unreadCount !== 'number') return;
    const prev = prevUnreadCountRef.current;
    prevUnreadCountRef.current = unreadCount;

    if (prev !== null && unreadCount > prev) {
      setBellPulsing(true);
      queryClient.invalidateQueries({ queryKey: ['notifications-bell'] });
      const timer = window.setTimeout(() => setBellPulsing(false), 1800);
      return () => window.clearTimeout(timer);
    }
    return undefined;
  }, [unreadCount, unreadQuery.data?.unreadCount, queryClient]);

  useEffect(() => {
    const items = bellListQuery.data?.content;
    if (!items) return;

    if (!initializedSyncRef.current) {
      initializedSyncRef.current = true;
      for (const item of items) {
        seenNotificationIdsRef.current.add(item.id);
      }
      return;
    }

    const nowMs = Date.now();
    for (const item of items) {
      if (seenNotificationIdsRef.current.has(item.id)) continue;
      seenNotificationIdsRef.current.add(item.id);

      if (!item.isRead && item.type === 'MEETING_STARTED') {
        const createdMs = Date.parse(item.createdAt);
        if (!Number.isNaN(createdMs) && nowMs - createdMs <= RECENT_MEETING_PING_WINDOW_MS) {
          window.dispatchEvent(
            new CustomEvent<NotificationResponse>('rally:fallback-meeting-notification', {
              detail: item,
            })
          );
        }
      }
    }
  }, [bellListQuery.data]);

  useEffect(() => {
    if (!isOpen) return undefined;
    const handlePointerDown = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setIsOpen(false);
      }
    };
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setIsOpen(false);
      }
    };
    document.addEventListener('mousedown', handlePointerDown);
    window.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handlePointerDown);
      window.removeEventListener('keydown', handleKeyDown);
    };
  }, [isOpen]);

  const invalidateNotificationQueries = () => {
    queryClient.invalidateQueries({ queryKey: ['notifications'] });
    queryClient.invalidateQueries({ queryKey: ['notifications-bell'] });
    queryClient.invalidateQueries({ queryKey: ['notifications-unread-count'] });
  };

  const markReadMutation = useMutation({
    mutationFn: (id: string) => markNotificationRead(id),
    onSuccess: invalidateNotificationQueries,
  });

  const markAllMutation = useMutation({
    mutationFn: () => markAllNotificationsRead(),
    onSuccess: invalidateNotificationQueries,
  });

  if (isInitializing || !isAuthenticated || !user) {
    return null;
  }

  const items = bellListQuery.data?.content ?? [];
  const badgeText = unreadCount > 99 ? '99+' : String(unreadCount);

  return (
    <div ref={containerRef} className="header-notif-anchor">
      <button
        type="button"
        className={`header-bell-btn${unreadCount > 0 ? ' has-unread' : ''}${bellPulsing ? ' is-pulsing' : ''}`}
        onClick={() => {
          setIsOpen((prev) => {
            const next = !prev;
            if (next) {
              queryClient.invalidateQueries({ queryKey: ['notifications-bell'] });
            }
            return next;
          });
        }}
        aria-expanded={isOpen}
        aria-haspopup="dialog"
        aria-label={
          unreadCount > 0
            ? `Notifications (${unreadCount} unread)`
            : 'Notifications'
        }
        title="Notifications"
      >
        <Bell size={18} aria-hidden="true" />
        {unreadCount > 0 && (
          <span className="header-bell-badge" aria-hidden="true">
            {badgeText}
          </span>
        )}
      </button>

      {isOpen && (
        <section
          className="notif-header-popover"
          role="dialog"
          aria-label="Notifications"
        >
          <div className="notif-popover-head">
            <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              <strong style={{ fontSize: 15, color: 'var(--ink-primary)' }}>
                Notifications
              </strong>
              {unreadCount > 0 && (
                <span className="nav-badge">{badgeText}</span>
              )}
            </div>
            <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
              {unreadCount > 0 && (
                <button
                  type="button"
                  className="btn-text"
                  style={{ fontSize: 12.5, display: 'inline-flex', alignItems: 'center', gap: 4 }}
                  disabled={markAllMutation.isPending}
                  onClick={() => markAllMutation.mutate()}
                >
                  <CheckCheck size={14} aria-hidden="true" />
                  <span>Mark all read</span>
                </button>
              )}
              <button
                type="button"
                className="btn-text"
                style={{ padding: 4, color: 'var(--ink-muted)' }}
                onClick={() => setIsOpen(false)}
                aria-label="Close notifications panel"
              >
                <X size={16} aria-hidden="true" />
              </button>
            </div>
          </div>

          <div className="notif-popover-filters">
            <button
              type="button"
              className={`preset-chip-btn${!filterUnread ? ' is-selected' : ''}`}
              onClick={() => setFilterUnread(false)}
            >
              All recent
            </button>
            <button
              type="button"
              className={`preset-chip-btn${filterUnread ? ' is-selected' : ''}`}
              onClick={() => setFilterUnread(true)}
            >
              Unread {unreadCount > 0 ? `(${badgeText})` : ''}
            </button>
          </div>

          <div className="notif-popover-list">
            {bellListQuery.isPending && (
              <div style={{ padding: 14, display: 'flex', flexDirection: 'column', gap: 10 }}>
                <div className="skeleton" style={{ width: '75%', height: 18 }} />
                <div className="skeleton" style={{ width: '100%', height: 34 }} />
              </div>
            )}

            {bellListQuery.isError && (
              <div style={{ padding: 14, fontSize: 13.5, color: 'var(--destructive)' }}>
                Could not load notifications right now.
              </div>
            )}

            {!bellListQuery.isPending && !bellListQuery.isError && items.length === 0 && (
              <div className="notif-popover-empty">
                <Bell size={22} aria-hidden="true" style={{ color: 'var(--ink-subtle)' }} />
                <strong>{filterUnread ? 'No unread notifications' : 'All caught up'}</strong>
                <span className="field-hint" style={{ fontSize: 12.5 }}>
                  {filterUnread
                    ? 'You have read every notification.'
                    : 'Meeting invites, live calls, and team updates appear here.'}
                </span>
              </div>
            )}

            {items.map((notif) => {
              const destination = resolveNotificationDestination(notif);
              const isLiveMeeting = notif.type === 'MEETING_STARTED';
              const isScheduledMeeting = notif.type === 'MEETING_SCHEDULED';
              return (
                <article
                  key={notif.id}
                  className={`notif-popover-item${!notif.isRead ? ' is-unread' : ''}${
                    isLiveMeeting ? ' is-meeting-ping' : ''
                  }`}
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 8 }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 6, minWidth: 0 }}>
                      {isLiveMeeting && (
                        <Video size={14} aria-hidden="true" style={{ color: 'var(--brand-evergreen)', flexShrink: 0 }} />
                      )}
                      {isScheduledMeeting && (
                        <Calendar size={14} aria-hidden="true" style={{ color: 'var(--brand-evergreen)', flexShrink: 0 }} />
                      )}
                      <strong style={{ fontSize: 13.5, overflowWrap: 'anywhere' }}>
                        {notif.title}
                      </strong>
                    </div>
                    {!notif.isRead && (
                      <span className="notif-unread-dot" aria-label="Unread" title="Unread" />
                    )}
                  </div>

                  <p style={{ fontSize: 13, color: 'var(--ink-muted)', margin: 0 }}>
                    {notif.body}
                  </p>

                  <div className="notif-popover-item-foot">
                    <span className="mono-meta" style={{ fontSize: 11 }}>
                      {formatDateTimeShort(notif.createdAt)}
                    </span>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                      {!notif.isRead && (
                        <button
                          type="button"
                          className="btn-text"
                          style={{ fontSize: 12 }}
                          disabled={markReadMutation.isPending}
                          onClick={() => markReadMutation.mutate(notif.id)}
                        >
                          Mark read
                        </button>
                      )}
                      {destination && (
                        <Link
                          to={destination.to}
                          className={isLiveMeeting ? 'btn btn-primary btn-sm' : 'btn-text'}
                          style={isLiveMeeting ? undefined : { fontSize: 12 }}
                          onClick={() => {
                            if (!notif.isRead) {
                              markReadMutation.mutate(notif.id);
                            }
                            setIsOpen(false);
                          }}
                        >
                          {destination.label}
                        </Link>
                      )}
                    </div>
                  </div>
                </article>
              );
            })}
          </div>

          <div className="notif-popover-foot">
            <Link
              to="/notifications"
              className="btn btn-secondary btn-sm btn-block"
              onClick={() => setIsOpen(false)}
            >
              <span>All Notifications</span>
              <ExternalLink size={13} aria-hidden="true" />
            </Link>
          </div>
        </section>
      )}
    </div>
  );
}

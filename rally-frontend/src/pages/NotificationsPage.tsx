import { useState } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowRight, CheckCheck } from 'lucide-react';
import { Link } from 'react-router';
import {
  fetchNotifications,
  fetchUnreadNotificationCount,
  markAllNotificationsRead,
  markNotificationRead,
} from '../api/endpoints';
import type { NotificationResponse } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { EmptyState, ErrorBanner } from '../components/Feedback';
import { formatDateTimeShort } from '../utils/formatters';

interface NotificationDestination {
  to: string;
  label: string;
}

/**
 * Resolves only frontend routes that are supported directly by the notification's type
 * and returned `rallyId` without inventing unsupported endpoints or parameters.
 */
function resolveNotificationDestination(
  notification: NotificationResponse
): NotificationDestination | null {
  const { type, rallyId } = notification;

  switch (type) {
    case 'APPLICATION_RECEIVED':
      return rallyId
        ? { to: `/rallies/${rallyId}/applications`, label: 'Review Applications' }
        : null;
    case 'APPLICATION_ACCEPTED':
    case 'INVITATION_ACCEPTED':
    case 'MEMBER_JOINED':
    case 'MEMBER_LEFT':
      return rallyId ? { to: `/rallies/${rallyId}/workspace`, label: 'Open Workspace' } : null;
    case 'APPLICATION_REJECTED':
      return { to: '/applications', label: 'My Applications' };
    case 'INVITATION_RECEIVED':
      return { to: '/invitations', label: 'View Invitations' };
    case 'INVITATION_DECLINED':
      return rallyId ? { to: `/rallies/${rallyId}`, label: 'View Rally' } : null;
    case 'MEMBER_REMOVED':
      return { to: '/my-rallies', label: 'My Rallies' };
    case 'TASK_ASSIGNED':
      return rallyId ? { to: `/rallies/${rallyId}/workspace/tasks`, label: 'View Tasks' } : null;
    default:
      return rallyId ? { to: `/rallies/${rallyId}`, label: 'Open Rally' } : null;
  }
}

export function NotificationsPage() {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const [unreadOnly, setUnreadOnly] = useState(false);
  const [page, setPage] = useState(0);
  const [statusNotice, setStatusNotice] = useState<string | null>(null);

  const notificationsQuery = useQuery({
    queryKey: ['notifications', user?.id ?? 'anon', unreadOnly, page],
    queryFn: ({ signal }) => fetchNotifications({ unread: unreadOnly, page, size: 20 }, signal),
    placeholderData: keepPreviousData,
  });

  const unreadCountQuery = useQuery({
    queryKey: ['notifications-unread-count', user?.id ?? 'anon'],
    queryFn: ({ signal }) => fetchUnreadNotificationCount(signal),
    staleTime: 30_000,
  });

  const invalidateNotificationQueries = () => {
    queryClient.invalidateQueries({ queryKey: ['notifications'] });
    queryClient.invalidateQueries({ queryKey: ['notifications-unread-count'] });
  };

  const markReadMutation = useMutation({
    mutationFn: (notificationId: string) => markNotificationRead(notificationId),
    onSuccess: () => {
      invalidateNotificationQueries();
    },
  });

  const markAllMutation = useMutation({
    mutationFn: () => markAllNotificationsRead(),
    onMutate: () => {
      setStatusNotice(null);
      markReadMutation.reset();
    },
    onSuccess: (res) => {
      invalidateNotificationQueries();
      setPage(0);
      setStatusNotice(
        res.markedRead === 0
          ? 'All notifications are already read.'
          : `Marked ${res.markedRead} notification${res.markedRead === 1 ? '' : 's'} as read.`
      );
    },
  });

  const unreadCount = unreadCountQuery.data?.unreadCount ?? 0;
  const pageData = notificationsQuery.data;
  const notifications = pageData?.content ?? [];
  const mutationError = markReadMutation.error || markAllMutation.error;

  const handleToggleFilter = (nextUnreadOnly: boolean) => {
    if (nextUnreadOnly === unreadOnly) return;
    setUnreadOnly(nextUnreadOnly);
    setPage(0);
  };

  return (
    <div className="container">
      <div className="page-head">
        <div>
          <h1 className="page-title">Notifications</h1>
          <p className="page-sub">
            Stay updated on applications, invitations, and activity across your Rallies.
          </p>
        </div>
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          disabled={unreadCount === 0 || markAllMutation.isPending}
          onClick={() => markAllMutation.mutate()}
        >
          <CheckCheck size={15} aria-hidden="true" />
          <span>{markAllMutation.isPending ? 'Marking all read...' : 'Mark all as read'}</span>
        </button>
      </div>

      {statusNotice && (
        <div className="alert alert-success" role="status" style={{ marginBottom: 18 }}>
          <span>{statusNotice}</span>
          <button
            type="button"
            className="btn-text"
            onClick={() => setStatusNotice(null)}
            aria-label="Dismiss message"
            style={{ color: 'var(--success-ink)' }}
          >
            Dismiss
          </button>
        </div>
      )}

      {mutationError && (
        <div style={{ marginBottom: 18 }}>
          <ErrorBanner title="Could not update notification" message={mutationError.message} />
        </div>
      )}

      <div className="filter-pills" role="group" aria-label="Filter notifications">
        <button
          type="button"
          className={`filter-pill${!unreadOnly ? ' active' : ''}`}
          aria-pressed={!unreadOnly}
          onClick={() => handleToggleFilter(false)}
        >
          All
        </button>
        <button
          type="button"
          className={`filter-pill${unreadOnly ? ' active' : ''}`}
          aria-pressed={unreadOnly}
          onClick={() => handleToggleFilter(true)}
        >
          Unread only{unreadCount > 0 ? ` (${unreadCount})` : ''}
        </button>
      </div>

      {notificationsQuery.isPending && (
        <div className="notif-list" aria-label="Loading notifications">
          {[1, 2, 3].map((n) => (
            <div key={n} className="notif-card">
              <div style={{ flex: 1, display: 'flex', flexDirection: 'column', gap: 8 }}>
                <div className="skeleton" style={{ width: '75%', height: 18 }} />
                <div className="skeleton" style={{ width: '48%', height: 12 }} />
              </div>
              <div className="skeleton" style={{ width: 92, height: 30 }} />
            </div>
          ))}
        </div>
      )}

      {notificationsQuery.isError && (
        <ErrorBanner
          title="Could not load notifications"
          message={notificationsQuery.error.message}
          onRetry={() => notificationsQuery.refetch()}
        />
      )}

      {pageData && notifications.length === 0 && (
        <EmptyState
          title={unreadOnly ? 'No unread notifications' : 'You are all caught up'}
          description={
            unreadOnly
              ? 'All your notifications have been read. Switch back to All to review past updates.'
              : 'Updates about applications, invitations, and team activity will appear here.'
          }
          action={
            unreadOnly ? (
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => handleToggleFilter(false)}
              >
                Show All Notifications
              </button>
            ) : (
              <Link to="/discover" className="btn btn-primary">
                <span>Discover Rallies</span>
                <ArrowRight size={15} aria-hidden="true" />
              </Link>
            )
          }
        />
      )}

      {pageData && notifications.length > 0 && (
        <>
          <section className="notif-list" aria-label="Notification items">
            {notifications.map((notif) => {
              const destination = resolveNotificationDestination(notif);
              const isMarkingThis =
                markReadMutation.isPending && markReadMutation.variables === notif.id;

              return (
                <article
                  key={notif.id}
                  className={`notif-card${notif.isRead ? '' : ' unread'}`}
                >
                  <div className="notif-left">
                    <span
                      className={notif.isRead ? 'read-dot' : 'unread-dot'}
                      aria-label={notif.isRead ? 'Read' : 'Unread'}
                    />
                    <div style={{ minWidth: 0 }}>
                      <p className="notif-title">{notif.title}</p>
                      {notif.body && notif.body.trim() !== notif.title.trim() && (
                        <p className="notif-body">{notif.body}</p>
                      )}
                      <p className="notif-meta">
                        {notif.isRead ? 'Read' : 'Unread'} · {formatDateTimeShort(notif.createdAt)}
                      </p>
                    </div>
                  </div>

                  <div className="notif-actions">
                    {!notif.isRead && (
                      <button
                        type="button"
                        className="btn-text"
                        disabled={isMarkingThis}
                        onClick={() => markReadMutation.mutate(notif.id)}
                      >
                        {isMarkingThis ? 'Marking...' : 'Mark as read'}
                      </button>
                    )}
                    {destination && (
                      <Link
                        to={destination.to}
                        className="btn btn-secondary btn-sm"
                        onClick={() => {
                          if (!notif.isRead) {
                            markReadMutation.mutate(notif.id);
                          }
                        }}
                      >
                        {destination.label}
                      </Link>
                    )}
                  </div>
                </article>
              );
            })}
          </section>

          {pageData.totalPages > 1 && (
            <div
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                gap: 12,
                maxWidth: 840,
                paddingBottom: 56,
              }}
            >
              <span className="mono-meta">
                Page {pageData.page + 1} of {pageData.totalPages} ({pageData.totalElements} total)
              </span>
              <div style={{ display: 'flex', gap: 8 }}>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={page === 0 || notificationsQuery.isFetching}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                >
                  Previous
                </button>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={pageData.last || notificationsQuery.isFetching}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                </button>
              </div>
            </div>
          )}
        </>
      )}
    </div>
  );
}

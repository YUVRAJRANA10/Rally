import type { NotificationResponse } from '../api/types';

export interface NotificationDestination {
  to: string;
  label: string;
}

/**
 * Resolves only frontend routes supported directly by the notification's type
 * and returned `rallyId`.
 */
export function resolveNotificationDestination(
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
    case 'OWNERSHIP_TRANSFERRED':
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
    case 'MEETING_STARTED':
      return rallyId ? { to: `/rallies/${rallyId}/workspace/meetings`, label: 'Join Meeting' } : null;
    case 'MEETING_SCHEDULED':
      return rallyId ? { to: `/rallies/${rallyId}/workspace/meetings`, label: 'View Meeting' } : null;
    default:
      return rallyId ? { to: `/rallies/${rallyId}`, label: 'Open Rally' } : null;
  }
}

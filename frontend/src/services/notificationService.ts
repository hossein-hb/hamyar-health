import { apiRequest } from './apiClient';
import type { PageResponse } from './appointmentService';

export interface NotificationItem {
  id: number;
  title: string;
  body: string;
  type: string;
  read: boolean;
  referenceId?: number | null;
  referenceType?: string | null;
  createdAt: string;
}

export const notificationService = {
  list: (params: { unreadOnly?: boolean; page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.unreadOnly !== undefined) query.set('unreadOnly', String(params.unreadOnly));
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageResponse<NotificationItem>>(`/notifications${qs ? `?${qs}` : ''}`);
  },

  markRead: (id: number) =>
    apiRequest<NotificationItem>(`/notifications/${id}/read`, { method: 'PATCH' }),

  markAllRead: () =>
    apiRequest<void>('/notifications/read-all', { method: 'POST' })
};

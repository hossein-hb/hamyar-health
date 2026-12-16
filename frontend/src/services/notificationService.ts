import { apiRequest } from './apiClient';
import type { PageEnvelope } from './pagination';

export type NotificationType =
  | 'REMINDER_DUE'
  | 'APPOINTMENT_BOOKED'
  | 'APPOINTMENT_RESCHEDULED'
  | 'APPOINTMENT_CANCELLED'
  | 'APPOINTMENT_COMPLETED'
  | 'APPOINTMENT_PAYMENT_EXPIRED'
  | 'DOCTOR_VERIFIED'
  | 'DOCTOR_REJECTED'
  | 'TEST'
  | 'OTP'
  | 'TICKET_UPDATED';

export type NotificationEntityType = 'REMINDER' | 'APPOINTMENT' | 'DOCTOR' | 'TICKET';

export interface NotificationItem {
  id: number;
  type: NotificationType;
  title: string;
  body: string;
  entityType?: NotificationEntityType | null;
  entityId?: number | null;
  isRead: boolean;
  createdAt: string;
}

export const notificationService = {
  list: (params: { unreadOnly?: boolean; page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.unreadOnly !== undefined) query.set('unreadOnly', String(params.unreadOnly));
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageEnvelope<NotificationItem>>(`/notifications${qs ? `?${qs}` : ''}`);
  },

  markRead: (id: number) =>
    apiRequest<NotificationItem>(`/notifications/${id}/read`, { method: 'PATCH' }),

  markAllRead: () =>
    apiRequest<void>('/notifications/read-all', { method: 'POST' })
};

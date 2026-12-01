import { apiRequest } from './apiClient';

export interface ScheduleItem {
  id: number;
  kind: 'APPOINTMENT' | 'REMINDER' | string;
  title: string;
  description?: string | null;
  scheduledAt: string;
  status: string;
  referenceId?: number | null;
}

export const scheduleService = {
  getSchedule: (params: { from?: string; to?: string } = {}) => {
    const query = new URLSearchParams();
    if (params.from) query.set('from', params.from);
    if (params.to) query.set('to', params.to);
    const qs = query.toString();
    return apiRequest<ScheduleItem[]>(`/schedule${qs ? `?${qs}` : ''}`);
  }
};

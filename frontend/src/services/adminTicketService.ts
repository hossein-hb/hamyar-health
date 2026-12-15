import { apiRequest } from './apiClient';
import type { PageEnvelope } from './pagination';
import type {
  TicketAppointmentSummary,
  TicketCategory,
  TicketDoctorFinancialTransactionSummary,
  TicketIssueType,
  TicketPriority,
  TicketSenderType,
  TicketStatus,
  TicketWalletTransactionSummary
} from './ticketService';

export interface TicketRequesterSummary {
  id: number;
  displayName: string;
  role: 'PATIENT' | 'DOCTOR' | string;
}

export interface TicketAssigneeSummary {
  id: number;
  displayName: string;
}

export interface AdminTicketSummary {
  id: number;
  category: TicketCategory;
  issueType: TicketIssueType;
  subject: string;
  status: TicketStatus;
  priority: TicketPriority | null;
  createdAt: string;
  updatedAt: string;
  messageCount: number;
  requester: TicketRequesterSummary | null;
  assignedTo: TicketAssigneeSummary | null;
}

export interface AdminTicketMessage {
  id: number;
  message: string;
  createdAt: string;
  senderType: TicketSenderType;
  senderId: number | null;
  senderName: string | null;
  senderRole: string | null;
}

export interface AdminTicketDetail {
  id: number;
  category: TicketCategory;
  issueType: TicketIssueType;
  subject: string;
  description: string;
  status: TicketStatus;
  priority: TicketPriority | null;
  createdAt: string;
  updatedAt: string;
  messageCount: number;
  requester: TicketRequesterSummary | null;
  requesterEmail: string | null;
  requesterPhone: string | null;
  assignedTo: TicketAssigneeSummary | null;
  walletTransaction: TicketWalletTransactionSummary | null;
  doctorFinancialTransaction: TicketDoctorFinancialTransactionSummary | null;
  appointment: TicketAppointmentSummary | null;
  resolvedAt: string | null;
  messages: AdminTicketMessage[];
}

export interface AdminTicketStats {
  total: number;
  open: number;
  inReview: number;
  resolved: number;
  rejected: number;
  unassigned: number;
}

export type AdminTicketSort = 'newest' | 'oldest';

export interface AdminTicketListParams {
  status?: TicketStatus;
  category?: TicketCategory;
  issueType?: TicketIssueType;
  userRole?: 'PATIENT' | 'DOCTOR';
  priority?: TicketPriority;
  assignedToMe?: boolean;
  unassigned?: boolean;
  q?: string;
  sort?: AdminTicketSort;
  page?: number;
  size?: number;
}

export interface UpdateTicketStatusRequest {
  status: TicketStatus;
  note?: string;
}

export interface UpdateTicketPriorityRequest {
  priority: TicketPriority | null;
}

export interface ReplyTicketRequest {
  message: string;
}

export type AdminTicketPageResponse = PageEnvelope<AdminTicketSummary>;

function buildQuery(params: AdminTicketListParams): string {
  const query = new URLSearchParams();
  if (params.status) query.set('status', params.status);
  if (params.category) query.set('category', params.category);
  if (params.issueType) query.set('issueType', params.issueType);
  if (params.userRole) query.set('userRole', params.userRole);
  if (params.priority) query.set('priority', params.priority);
  if (params.assignedToMe === true) query.set('assignedToMe', 'true');
  if (params.unassigned === true) query.set('unassigned', 'true');
  if (params.q && params.q.trim()) query.set('q', params.q.trim());
  if (params.sort) query.set('sort', params.sort);
  if (params.page !== undefined) query.set('page', String(params.page));
  if (params.size !== undefined) query.set('size', String(params.size));
  return query.toString();
}

/** True when the API rejected an action with 409 BIZ-004 (invalid state or closed ticket). */
export function isTicketConflict(err: unknown): boolean {
  if (!err || typeof err !== 'object') return false;
  const record = err as Record<string, unknown>;
  return record.status === 409 && record.code === 'BIZ-004';
}

export const adminTicketService = {
  list: (params: AdminTicketListParams = {}) => {
    const qs = buildQuery(params);
    return apiRequest<AdminTicketPageResponse>(`/admin/tickets${qs ? `?${qs}` : ''}`);
  },

  stats: () => apiRequest<AdminTicketStats>('/admin/tickets/stats'),

  detail: (id: number) => apiRequest<AdminTicketDetail>(`/admin/tickets/${id}`),

  updateStatus: (id: number, payload: UpdateTicketStatusRequest) =>
    apiRequest<AdminTicketDetail>(`/admin/tickets/${id}/status`, {
      method: 'PATCH',
      body: payload.note && payload.note.trim() ? payload : { status: payload.status }
    }),

  updatePriority: (id: number, priority: TicketPriority | null) =>
    apiRequest<AdminTicketDetail>(`/admin/tickets/${id}/priority`, {
      method: 'PATCH',
      body: { priority } satisfies UpdateTicketPriorityRequest
    }),

  reply: (id: number, message: string) =>
    apiRequest<AdminTicketMessage>(`/admin/tickets/${id}/messages`, {
      method: 'POST',
      body: { message } satisfies ReplyTicketRequest
    })
};

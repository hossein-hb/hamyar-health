import { apiRequest } from './apiClient';
import type { PageEnvelope } from './pagination';
import type { PaymentResponse } from './paymentService';
import type { RefundRequestStatus } from '../utils/refundStatus';

export interface PatientRefundRequest {
  id: number;
  paymentId: number;
  appointmentId?: number | null;
  amount: number | string;
  currency: string;
  reason: string;
  status: RefundRequestStatus | string;
  statusMessage?: string | null;
  executionMode?: string | null;
  decisionReason?: string | null;
  decidedAt?: string | null;
  refundId?: number | null;
  refundStatus?: string | null;
  createdAt?: string;
  updatedAt?: string;
  completedAt?: string | null;
}

export interface RefundRequestEventItem {
  id: number;
  fromStatus?: string | null;
  toStatus: string;
  actorId?: number | null;
  actorLabel: string;
  reason?: string | null;
  metadata?: string | null;
  createdAt: string;
}

export interface AdminRefundRequest {
  id: number;
  paymentId: number;
  appointmentId?: number | null;
  requesterId: number;
  requesterName?: string | null;
  requesterEmail?: string | null;
  amount: number | string;
  currency: string;
  reason: string;
  status: RefundRequestStatus | string;
  statusMessage?: string | null;
  reviewerId?: number | null;
  reviewerName?: string | null;
  decisionReason?: string | null;
  decidedAt?: string | null;
  executionMode?: string | null;
  refundId?: number | null;
  refundStatus?: string | null;
  refundAttemptCount?: number | null;
  providerReference?: string | null;
  failureCode?: string | null;
  failureMessage?: string | null;
  paymentStatus?: string | null;
  paymentPurpose?: string | null;
  fundingSource?: string | null;
  paymentAmount?: number | string | null;
  capturedAmount?: number | string | null;
  amountRefunded?: number | string | null;
  refundReservedAmount?: number | string | null;
  refundableAmount?: number | string | null;
  paymentGateway?: string | null;
  paymentGatewayReference?: string | null;
  appointmentStatus?: string | null;
  doctorId?: number | null;
  doctorName?: string | null;
  createdAt?: string;
  updatedAt?: string;
  completedAt?: string | null;
}

export interface AdminRefundRequestDetail {
  request: AdminRefundRequest;
  events: RefundRequestEventItem[];
}

function cleanPage<T>(value: unknown): T[] {
  if (!value || typeof value !== 'object') return [];
  const content = (value as { content?: unknown }).content;
  return Array.isArray(content) ? (content as T[]) : [];
}

export const refundService = {
  async listEligiblePayments(): Promise<PaymentResponse[]> {
    const result = await apiRequest<PageEnvelope<PaymentResponse>>('/payments?page=0&size=100');
    return cleanPage<PaymentResponse>(result).filter(
      (payment) =>
        payment.purpose === 'APPOINTMENT' &&
        (payment.status === 'APPROVED' || payment.status === 'PARTIALLY_REFUNDED') &&
        payment.appointmentStatus !== 'CANCELLED' &&
        payment.appointmentStatus !== 'EXPIRED'
    );
  },

  listMyRequests: (params: { paymentId?: number; page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.paymentId !== undefined) query.set('paymentId', String(params.paymentId));
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageEnvelope<PatientRefundRequest>>(
      `/payments/me/refund-requests${qs ? `?${qs}` : ''}`
    );
  },

  create: (
    paymentId: number,
    payload: { amount: number; reason: string },
    idempotencyKey: string
  ) =>
    apiRequest<PatientRefundRequest>(`/payments/${paymentId}/refund-requests`, {
      method: 'POST',
      headers: { 'Idempotency-Key': idempotencyKey },
      body: payload
    }),

  adminList: (params: { status?: string; page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.status) query.set('status', params.status);
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageEnvelope<AdminRefundRequest>>(
      `/admin/refund-requests${qs ? `?${qs}` : ''}`
    );
  },

  adminGet: (id: number) =>
    apiRequest<AdminRefundRequestDetail>(`/admin/refund-requests/${id}`),

  adminApprove: (id: number, reason: string) =>
    apiRequest<AdminRefundRequest>(`/admin/refund-requests/${id}/approve`, {
      method: 'POST',
      body: { reason }
    }),

  adminReject: (id: number, reason: string) =>
    apiRequest<AdminRefundRequest>(`/admin/refund-requests/${id}/reject`, {
      method: 'POST',
      body: { reason }
    }),

  adminCompleteManual: (id: number, reference: string, note?: string) =>
    apiRequest<AdminRefundRequest>(`/admin/refund-requests/${id}/complete-manual`, {
      method: 'POST',
      body: {
        reference,
        ...(note && note.trim() ? { note: note.trim() } : {})
      }
    })
};

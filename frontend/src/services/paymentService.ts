import { apiRequest } from './apiClient';
import type { PageEnvelope } from './pagination';

export interface PaymentLogResponse {
  id: number;
  event: string;
  actor?: string | null;
  message?: string | null;
  metadata?: string | null;
  createdAt: string;
}

export interface PaymentResponse {
  id: number;
  userId?: number;
  amount: number | string;
  currency?: string;
  status: string;
  gateway?: string | null;
  gatewayReference?: string | null;
  description?: string | null;
  createdAt?: string;
  updatedAt?: string;
  paidAt?: string | null;
  purpose?: string | null;
  fundingSource?: string | null;
  appointmentId?: number | null;
  appointmentStatus?: string | null;
  doctorId?: number | null;
  doctorAllocationAmount?: number | string | null;
  hamyarCommissionAmount?: number | string | null;
  commissionRate?: number | string | null;
}

export interface PatientFinancialTransaction {
  entryType: 'APPOINTMENT_PAYMENT' | 'APPOINTMENT_REFUND' | string;
  id: number;
  paymentId: number;
  appointmentId?: number | null;
  refundId?: number | null;
  amount: number | string;
  capturedAmount?: number | string | null;
  currency?: string;
  status: string;
  statusMessage?: string | null;
  publicFailureCode?: string | null;
  refundDestination?: 'WALLET' | 'GATEWAY' | string | null;
  doctorAllocationAmount?: number | string | null;
  hamyarCommissionAmount?: number | string | null;
  commissionRate?: number | string | null;
  cancellationPenaltyAmount?: number | string | null;
  createdAt?: string;
  completedAt?: string | null;
  description?: string | null;
}

export const paymentService = {
  payAppointmentFromWallet: (appointmentId: number) =>
    apiRequest<PaymentResponse>(`/payments/appointments/${appointmentId}/wallet`, {
      method: 'POST'
    }),

  adminListPayments: (params: { status?: string; page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.status) query.set('status', params.status);
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageEnvelope<PaymentResponse>>(`/admin/payments${qs ? `?${qs}` : ''}`);
  },

  adminListPaymentLogs: (paymentId: number, params: { page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageEnvelope<PaymentLogResponse>>(
      `/admin/payments/${paymentId}/logs${qs ? `?${qs}` : ''}`
    );
  },

  listPatientTransactions: (params: { page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<{ content: PatientFinancialTransaction[] }>(
      `/payments/me/transactions${qs ? `?${qs}` : ''}`
    );
  }
};

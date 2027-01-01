import { apiRequest } from './apiClient';
import type { PageEnvelope } from './pagination';

export interface DoctorLedgerEntry {
  id: number;
  transactionType: string;
  amount: number | string;
  balanceAfter: number | string;
  referenceType?: string | null;
  referenceId?: number | null;
  appointmentId?: number | null;
  paymentId?: number | null;
  createdAt: string;
  executionMode?: string;
}

export interface PlatformFinanceRangeParams {
  from?: string;
  to?: string;
}

export interface PlatformFinancialSummary {
  balance: number | string;
  currency: string;
  executionMode?: string;
  successfulIncomingPayments?: number | string;
  totalRefunds?: number | string;
  netPlatformRevenue?: number | string;
}

export interface CancellationRule {
  minimumMinutesBefore: number;
  penaltyRate: number | string;
}

export interface CancellationPolicy {
  id: number;
  version: number;
  active: boolean;
  hamyarPenaltyShareRate: number | string;
  doctorPenaltyShareRate: number | string;
  patientRules: CancellationRule[];
  doctorRules: CancellationRule[];
  createdAt: string;
}

export interface CancellationPolicyRequest {
  patientRules: Array<{ minimumMinutesBefore: number; penaltyRate: string }>;
  doctorRules: Array<{ minimumMinutesBefore: number; penaltyRate: string }>;
  hamyarPenaltyShareRate?: string;
  doctorPenaltyShareRate?: string;
}

export const financialService = {
  getPlatformSummary: (params: PlatformFinanceRangeParams = {}) => {
    const query = new URLSearchParams();
    if (params.from !== undefined) query.set('from', params.from);
    if (params.to !== undefined) query.set('to', params.to);
    const qs = query.toString();
    return apiRequest<PlatformFinancialSummary>(
      `/financial/admin/platform/summary${qs ? `?${qs}` : ''}`
    );
  },

  listPlatformLedger: (
    params: { page?: number; size?: number; from?: string; to?: string } = {}
  ) => {
    const query = new URLSearchParams();
    if (params.from !== undefined) query.set('from', params.from);
    if (params.to !== undefined) query.set('to', params.to);
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageEnvelope<DoctorLedgerEntry>>(
      `/financial/admin/platform/ledger${qs ? `?${qs}` : ''}`
    );
  },

  getCancellationPolicy: () =>
    apiRequest<CancellationPolicy>('/financial/admin/cancellation-policy'),

  createCancellationPolicy: (payload: CancellationPolicyRequest) =>
    apiRequest<CancellationPolicy>('/financial/admin/cancellation-policy', {
      method: 'POST',
      body: payload
    }),

  listDoctorLedger: (params: { page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageEnvelope<DoctorLedgerEntry>>(
      `/financial/doctor/me/ledger${qs ? `?${qs}` : ''}`
    );
  }
};

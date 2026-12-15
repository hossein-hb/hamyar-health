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

export const financialService = {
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

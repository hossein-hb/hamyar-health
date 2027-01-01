import { apiRequest } from './apiClient';
import type { PageEnvelope } from './pagination';

export type DoctorWalletTransactionType =
  | 'APPOINTMENT_EARNING'
  | 'CANCELLATION_COMPENSATION'
  | 'CANCELLATION_PENALTY'
  | 'DEBT_CREATED'
  | 'DEBT_REPAID'
  | 'EARNING_REVERSAL'
  | 'WITHDRAWAL';

export type DoctorWalletTransactionDirection =
  | 'CREDIT'
  | 'DEBIT'
  | 'DEBT_INCREASE'
  | 'DEBT_DECREASE';

export interface DoctorWallet {
  id: number;
  doctorId: number;
  balance: number | string;
  outstandingDebt: number | string;
  currency: string;
  executionMode?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface DoctorWalletTransaction {
  id: number;
  transactionType: DoctorWalletTransactionType | string;
  direction: DoctorWalletTransactionDirection | string;
  amount: number | string;
  balanceAfter: number | string;
  outstandingDebtAfter: number | string;
  currency?: string;
  status: string;
  referenceType?: string | null;
  referenceId?: number | null;
  appointmentId?: number | null;
  paymentId?: number | null;
  withdrawalId?: number | null;
  createdAt: string;
  executionMode?: string;
}

export const doctorWalletService = {
  getWallet: () => apiRequest<DoctorWallet>('/wallet/doctor'),

  listTransactions: (params: { page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageEnvelope<DoctorWalletTransaction>>(
      `/wallet/doctor/transactions${qs ? `?${qs}` : ''}`
    );
  }
};

import { apiRequest } from './apiClient';
import type { PageEnvelope } from './pagination';

export interface WalletTransactionItem {
  id: number;
  type: 'CREDIT' | 'DEBIT';
  amount: number | string;
  balanceAfter: number | string;
  referenceType?: string | null;
  referenceId?: number | null;
  description?: string | null;
  createdAt: string;
}

export interface WalletResponse {
  id: number;
  balance: number | string;
  currency?: string;
  createdAt?: string;
  updatedAt?: string;
}

export const walletService = {
  getWallet: () => apiRequest<WalletResponse>('/wallet'),

  listTransactions: (params: { page?: number; size?: number } = {}) => {
    const query = new URLSearchParams();
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<PageEnvelope<WalletTransactionItem>>(
      `/wallet/transactions${qs ? `?${qs}` : ''}`
    );
  }
};

import { ApiError, apiRequest } from './apiClient';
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

export interface WalletTopUpResponse {
  paymentId: number;
  status: string;
  amount: number | string;
  currency?: string;
  gatewayUrl: string;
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
  },

  topUp: (amount: number, description = 'شارژ کیف پول') =>
    apiRequest<WalletTopUpResponse>('/wallet/topup', {
      method: 'POST',
      body: { amount, description }
    }),

  // The backend returns a payment destination for the existing top-up flow. Follow it without
  // exposing any gateway choice in the appointment payment UI, then refresh the wallet balance.
  completeTopUp: async (gatewayUrl: string): Promise<void> => {
    let response: Response;
    try {
      response = await fetch(gatewayUrl, { credentials: 'include' });
    } catch {
      throw new ApiError('ارتباط با سرویس پرداخت برقرار نشد. لطفاً دوباره تلاش کنید.', 0, 'NET-001');
    }
    if (!response.ok) {
      throw new ApiError('تکمیل شارژ کیف پول ناموفق بود. لطفاً دوباره تلاش کنید.', response.status);
    }
  }
};

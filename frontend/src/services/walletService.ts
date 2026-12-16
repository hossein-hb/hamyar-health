import { API_BASE_URL, ApiError, apiRequest } from './apiClient';
import type { PageEnvelope } from './pagination';
import type { PaymentResponse } from './paymentService';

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

const TOPUP_NOT_APPROVED_MESSAGE =
  'شارژ کیف پول توسط سرور تأیید نشد. لطفاً وضعیت کیف پول را دوباره بررسی کنید.';

/**
 * Accept only HTTP(S) gateway destinations on this host (or the configured API origin).
 * The URL comes from the backend, never from user input, and must not send credentials to an
 * arbitrary third-party host.
 */
function resolveGatewayUrl(rawUrl: string): string {
  if (typeof rawUrl !== 'string' || !rawUrl.trim()) {
    throw new ApiError('نشانی تکمیل شارژ از سرور دریافت نشد.', 400);
  }
  let url: URL;
  try {
    url = new URL(rawUrl, window.location.origin);
  } catch {
    throw new ApiError('نشانی تکمیل شارژ نامعتبر است.', 400);
  }
  if (url.protocol !== 'http:' && url.protocol !== 'https:') {
    throw new ApiError('نشانی تکمیل شارژ نامعتبر است.', 400);
  }
  if (url.username || url.password) {
    throw new ApiError('نشانی تکمیل شارژ نامعتبر است.', 400);
  }
  const allowedOrigins = new Set<string>([window.location.origin]);
  if (/^https?:\/\//i.test(API_BASE_URL)) {
    try {
      allowedOrigins.add(new URL(API_BASE_URL).origin);
    } catch {
      // Keep the current origin as the only allowlisted origin.
    }
  }
  if (!allowedOrigins.has(url.origin) && url.hostname !== window.location.hostname) {
    throw new ApiError('نشانی تکمیل شارژ با این سامانه سازگار نیست.', 400);
  }
  return url.toString();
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
  // exposing any gateway choice in the appointment payment UI, then verify the persisted payment
  // state from the backend. The callback acknowledgement alone is not proof of success.
  completeTopUp: async (topUp: WalletTopUpResponse): Promise<PaymentResponse> => {
    if (!topUp || !Number.isSafeInteger(topUp.paymentId) || topUp.paymentId <= 0) {
      throw new ApiError('شناسه پرداخت شارژ از سرور دریافت نشد.', 400);
    }
    const gatewayUrl = resolveGatewayUrl(topUp.gatewayUrl);
    let response: Response;
    try {
      response = await fetch(gatewayUrl, { credentials: 'include' });
    } catch {
      throw new ApiError('ارتباط با سرویس پرداخت برقرار نشد. لطفاً دوباره تلاش کنید.', 0, 'NET-001');
    }
    if (!response.ok) {
      throw new ApiError('تکمیل شارژ کیف پول ناموفق بود. لطفاً دوباره تلاش کنید.', response.status);
    }
    const payment = await apiRequest<PaymentResponse>(`/payments/${topUp.paymentId}`);
    if (
      !payment ||
      payment.id !== topUp.paymentId ||
      payment.status !== 'APPROVED' ||
      payment.purpose !== 'WALLET_TOP_UP'
    ) {
      throw new ApiError(TOPUP_NOT_APPROVED_MESSAGE, 409);
    }
    return payment;
  }
};

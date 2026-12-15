import { apiRequest } from './apiClient';
import { extractErrorMessage, extractFieldErrors } from '../utils/errorUtils';
import type { PageEnvelope } from './pagination';

export type TicketCategory = 'WALLET_TRANSACTION' | 'APPOINTMENT_SESSION' | 'OTHER';

export type TicketStatus = 'OPEN' | 'IN_REVIEW' | 'RESOLVED' | 'REJECTED';

export type TicketIssueType =
  | 'FAILED_WITHDRAWAL'
  | 'MONEY_DEDUCTED'
  | 'FAILED_DEPOSIT'
  | 'FAILED_REFUND'
  | 'EARNINGS_NOT_CREDITED'
  | 'DOCTOR_NO_SHOW'
  | 'POOR_INTERNET_QUALITY'
  | 'REFUND_REQUEST'
  | 'PATIENT_NO_SHOW'
  | 'PATIENT_POOR_INTERNET_QUALITY'
  | 'SESSION_TECHNICAL_ISSUE'
  | 'OTHER';

export type TicketPriority = 'LOW' | 'MEDIUM' | 'HIGH';

export type TicketSenderType = 'USER' | 'SUPPORT';

export interface TicketIssueOption {
  issueType: TicketIssueType;
  label: string;
}

export interface TicketCategoryMeta {
  category: TicketCategory;
  label: string;
  issueTypes: TicketIssueOption[];
}

export interface TicketMetaResponse {
  categories: TicketCategoryMeta[];
}

export interface TicketSummaryResponse {
  id: number;
  category: TicketCategory;
  issueType: TicketIssueType;
  subject: string;
  status: TicketStatus;
  createdAt: string;
  updatedAt: string;
  messageCount: number;
}

export interface TicketMessageResponse {
  id: number;
  message: string;
  createdAt: string;
  senderType: TicketSenderType;
  senderLabel: string;
}

export interface TicketWalletTransactionSummary {
  id: number;
  type: 'CREDIT' | 'DEBIT';
  amount: number | string;
  balanceAfter: number | string;
  referenceType?: string | null;
  referenceId?: number | null;
  description?: string | null;
  createdAt: string;
}

export interface TicketDoctorFinancialTransactionSummary {
  id: number;
  transactionType: string;
  amount: number | string;
  availableBalanceAfter: number | string;
  outstandingDebtAfter: number | string;
  currency?: string | null;
  referenceType?: string | null;
  referenceId?: number | null;
  appointmentId?: number | null;
  paymentId?: number | null;
  createdAt: string;
}

export interface TicketAppointmentSummary {
  id: number;
  startAt: string;
  endAt: string;
  sessionType: 'VIRTUAL' | 'IN_PERSON';
  status: string;
  doctorName?: string | null;
  patientName?: string | null;
}

export interface TicketDetailResponse {
  id: number;
  category: TicketCategory;
  issueType: TicketIssueType;
  subject: string;
  description: string;
  status: TicketStatus;
  createdAt: string;
  updatedAt: string;
  messageCount: number;
  walletTransaction?: TicketWalletTransactionSummary | null;
  doctorFinancialTransaction?: TicketDoctorFinancialTransactionSummary | null;
  appointment?: TicketAppointmentSummary | null;
  /** Sent by admin detail; the user endpoint may omit it, so the UI falls back to updatedAt. */
  resolvedAt?: string | null;
  messages: TicketMessageResponse[];
}

export interface CreateTicketRequest {
  category: TicketCategory;
  issueType: TicketIssueType;
  subject: string;
  description: string;
  walletTransactionId?: number | null;
  doctorFinancialTransactionId?: number | null;
  appointmentId?: number | null;
}

export type TicketPageResponse = PageEnvelope<TicketSummaryResponse>;

export interface TicketListParams {
  page?: number;
  size?: number;
  status?: TicketStatus;
  category?: TicketCategory;
}

export interface TicketErrorInfo {
  message: string;
  fieldErrors: Record<string, string>;
  code?: string;
  status?: number;
}

const DUPLICATE_TICKET_MESSAGE =
  'برای این تراکنش یا نوبت یک تیکت باز وجود دارد. ابتدا همان تیکت را پیگیری کنید.';

/** Converts an API or network error into the shape the ticket screens display. */
export function toTicketError(
  err: unknown,
  fallback = 'خطایی در انجام عملیات تیکت رخ داد. لطفاً دوباره تلاش کنید.'
): TicketErrorInfo {
  const record = err && typeof err === 'object' ? (err as Record<string, unknown>) : null;
  const status = typeof record?.status === 'number' ? record.status : undefined;
  const code = typeof record?.code === 'string' ? record.code : undefined;
  const fieldErrors = extractFieldErrors(err);
  let message = extractErrorMessage(err, fallback);
  if (status === 409 && code === 'BIZ-004') {
    message = DUPLICATE_TICKET_MESSAGE;
  }
  return { message, fieldErrors, code, status };
}

export const ticketService = {
  getMeta: () => apiRequest<TicketMetaResponse>('/tickets/meta'),

  create: (payload: CreateTicketRequest) =>
    apiRequest<TicketDetailResponse>('/tickets', {
      method: 'POST',
      body: payload
    }),

  list: (params: TicketListParams = {}) => {
    const query = new URLSearchParams();
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    if (params.status) query.set('status', params.status);
    if (params.category) query.set('category', params.category);
    const qs = query.toString();
    return apiRequest<TicketPageResponse>(`/tickets${qs ? `?${qs}` : ''}`);
  },

  detail: (id: number) => apiRequest<TicketDetailResponse>(`/tickets/${id}`)
};

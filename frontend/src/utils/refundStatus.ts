export type RefundRequestStatus =
  | 'PENDING_REVIEW'
  | 'APPROVED'
  | 'PROCESSING'
  | 'SUCCEEDED'
  | 'FAILED'
  | 'EXHAUSTED'
  | 'MANUAL_PROCESSING'
  | 'REJECTED';

const LABELS: Record<string, string> = {
  PENDING_REVIEW: 'در انتظار بررسی',
  APPROVED: 'تأییدشده',
  PROCESSING: 'در حال پردازش',
  SUCCEEDED: 'بازپرداخت‌شده',
  FAILED: 'ناموفق - در انتظار تلاش مجدد',
  EXHAUSTED: 'ناموفق - پایان تلاش‌های خودکار',
  MANUAL_PROCESSING: 'در حال پردازش دستی',
  REJECTED: 'ردشده'
};

const COLORS: Record<string, 'warning' | 'info' | 'success' | 'error' | 'default'> = {
  PENDING_REVIEW: 'warning',
  APPROVED: 'info',
  PROCESSING: 'info',
  SUCCEEDED: 'success',
  FAILED: 'error',
  EXHAUSTED: 'error',
  MANUAL_PROCESSING: 'warning',
  REJECTED: 'error'
};

export function refundRequestStatusLabel(status?: string | null): string {
  if (!status) return '—';
  return LABELS[status] || status;
}

export function refundRequestStatusColor(
  status?: string | null
): 'warning' | 'info' | 'success' | 'error' | 'default' {
  if (!status) return 'default';
  return COLORS[status] || 'default';
}

export function refundExecutionModeLabel(mode?: string | null): string {
  switch (mode) {
    case 'WALLET':
      return 'کیف پول داخلی';
    case 'MANUAL':
      return 'پردازش دستی پشتیبانی';
    case 'SIMULATED':
      return 'درگاه شبیه‌سازی‌شده';
    default:
      return '—';
  }
}

export const OPEN_REFUND_REQUEST_STATUSES = new Set<string>([
  'PENDING_REVIEW',
  'APPROVED',
  'PROCESSING',
  'FAILED',
  'EXHAUSTED',
  'MANUAL_PROCESSING'
]);

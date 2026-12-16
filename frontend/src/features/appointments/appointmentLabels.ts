import type { AppointmentStatus } from '../../services/appointmentService';

export type AppointmentChipColor = 'default' | 'primary' | 'success' | 'warning' | 'error' | 'info';

const STATUS_LABELS: Record<string, string> = {
  PENDING: 'در انتظار تأیید',
  PENDING_PAYMENT: 'در انتظار پرداخت',
  CONFIRMED: 'تأییدشده',
  CANCELLED: 'لغوشده',
  COMPLETED: 'تکمیل‌شده',
  EXPIRED: 'منقضی‌شده',
  NO_SHOW: 'عدم حضور'
};

export function appointmentStatusLabel(status?: AppointmentStatus | string | null): string {
  if (!status) return '—';
  return STATUS_LABELS[status] ?? String(status);
}

export function appointmentStatusColor(status?: AppointmentStatus | string | null): AppointmentChipColor {
  switch (status) {
    case 'PENDING_PAYMENT':
      return 'warning';
    case 'CONFIRMED':
      return 'success';
    case 'CANCELLED':
      return 'error';
    case 'EXPIRED':
      return 'error';
    case 'COMPLETED':
      return 'info';
    case 'PENDING':
      return 'primary';
    default:
      return 'default';
  }
}

export function appointmentSessionTypeLabel(sessionType?: string | null): string {
  if (sessionType === 'VIRTUAL') return 'ویزیت مجازی';
  if (sessionType === 'IN_PERSON') return 'ویزیت حضوری';
  return sessionType || '—';
}

export function currencyLabel(currency?: string | null): string {
  if (!currency) return 'تومان';
  return currency === 'IRT' ? 'تومان (IRT)' : currency;
}

/** Formats a remaining duration in MM:SS with Persian digits. */
export function formatCountdown(seconds: number | null | undefined): string {
  const safe = Math.max(0, Math.floor(seconds ?? 0));
  const minutes = Math.floor(safe / 60);
  const rest = safe % 60;
  const pad = (value: number) =>
    value.toLocaleString('fa-IR', { minimumIntegerDigits: 2, useGrouping: false });
  return `${pad(minutes)}:${pad(rest)}`;
}

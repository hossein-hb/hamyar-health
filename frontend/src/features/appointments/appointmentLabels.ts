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

const SESSION_STATUS_LABELS: Record<string, string> = {
  PENDING: 'در انتظار',
  CONFIRMED: 'تأییدشده',
  CANCELLED: 'لغوشده',
  COMPLETED: 'تکمیل‌شده',
  SCHEDULED: 'زمان‌بندی‌شده',
  IN_PROGRESS: 'در حال انجام',
  STARTED: 'شروع‌شده',
  ENDED: 'پایان‌یافته',
  ACTIVE: 'فعال',
  EXPIRED: 'منقضی‌شده',
  NO_SHOW: 'عدم حضور'
};

/** Persian label of a virtual session state; unknown values are shown as they are. */
export function sessionStatusLabel(status?: string | null): string {
  if (!status) return '—';
  return SESSION_STATUS_LABELS[status] ?? String(status);
}

export function currencyLabel(currency?: string | null): string {
  if (!currency) return 'تومان';
  return currency === 'IRT' ? 'تومان (IRT)' : currency;
}

const PAYMENT_STATUS_LABELS: Record<string, string> = {
  PENDING: 'در انتظار پرداخت',
  APPROVED: 'پرداخت‌شده',
  REJECTED: 'پرداخت ردشده',
  CANCELED: 'پرداخت لغوشده',
  EXPIRED: 'پرداخت منقضی‌شده',
  PARTIALLY_REFUNDED: 'بازپرداخت جزئی',
  REFUNDED: 'بازپرداخت‌شده'
};

export function paymentStatusLabel(status?: string | null): string {
  if (!status) return '—';
  return PAYMENT_STATUS_LABELS[status] ?? String(status);
}

/** Appointments are displayed in the configured application time zone. */
export const APPOINTMENT_TIME_ZONE = 'Asia/Tehran';

export function formatAppointmentDate(iso?: string | null): string {
  if (!iso) return '—';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return '—';
  return date.toLocaleDateString('fa-IR-u-ca-persian', {
    weekday: 'long',
    year: 'numeric',
    month: 'long',
    day: 'numeric',
    timeZone: APPOINTMENT_TIME_ZONE
  });
}

export function formatAppointmentTime(iso?: string | null): string {
  if (!iso) return '—';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return '—';
  return date.toLocaleTimeString('fa-IR-u-ca-persian', {
    hour: '2-digit',
    minute: '2-digit',
    timeZone: APPOINTMENT_TIME_ZONE
  });
}

/** Calendar day key (YYYY-MM-DD) of an instant in Tehran, for slot grouping and day filters. */
export function appointmentDateKey(value?: string | Date | null): string {
  const date = value instanceof Date ? value : value ? new Date(value) : new Date(NaN);
  if (Number.isNaN(date.getTime())) return '';
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: APPOINTMENT_TIME_ZONE,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit'
  }).formatToParts(date);
  const pick = (type: string) => parts.find((part) => part.type === type)?.value ?? '';
  return `${pick('year')}-${pick('month')}-${pick('day')}`;
}

/** Persian label of a Tehran calendar day key, independent of the browser time zone. */
export function appointmentDayLabel(key: string): string {
  const date = new Date(`${key}T12:00:00Z`);
  if (Number.isNaN(date.getTime())) return key;
  return date.toLocaleDateString('fa-IR-u-ca-persian', {
    weekday: 'short',
    day: 'numeric',
    month: 'short',
    timeZone: 'UTC'
  });
}

export function appointmentDurationMinutes(
  startAt?: string | null,
  endAt?: string | null
): number | null {
  if (!startAt || !endAt) return null;
  const milliseconds = new Date(endAt).getTime() - new Date(startAt).getTime();
  if (!Number.isFinite(milliseconds) || milliseconds <= 0) return null;
  return Math.round(milliseconds / 60000);
}

export function formatDurationMinutes(minutes?: number | null): string {
  if (minutes === null || minutes === undefined) return '—';
  return `${minutes.toLocaleString('fa-IR')} دقیقه`;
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

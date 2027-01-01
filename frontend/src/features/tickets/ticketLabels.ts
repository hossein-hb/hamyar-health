import type {
  TicketCategory,
  TicketIssueType,
  TicketMetaResponse,
  TicketPriority
} from '../../services/ticketService';

export const TICKET_CATEGORY_TITLES: Record<TicketCategory, string> = {
  WALLET_TRANSACTION: 'کیف پول و تراکنش‌ها',
  APPOINTMENT_SESSION: 'جلسه‌های پزشک و بیمار',
  OTHER: 'سایر مشکلات'
};

export const TICKET_CATEGORY_DESCRIPTIONS: Record<TicketCategory, string> = {
  WALLET_TRANSACTION: 'مشکل واریز، برداشت یا تراکنش‌های کیف پول و درآمد جلسه‌ها',
  APPOINTMENT_SESSION: 'مشکل ثبت نوبت، حضور در جلسه یا کیفیت جلسه پزشکی',
  OTHER: 'هر مشکل دیگری که در دسته‌های بالا قرار نمی‌گیرد'
};

export function ticketCategoryTitle(category: TicketCategory | string): string {
  return TICKET_CATEGORY_TITLES[category as TicketCategory] ?? String(category);
}

export function issueTypeLabel(
  meta: TicketMetaResponse | null,
  issueType: TicketIssueType | string
): string {
  const option = meta?.categories
    ?.flatMap((category) => category.issueTypes || [])
    .find((item) => item.issueType === issueType);
  return option?.label || issueTypeTitle(issueType);
}

/** Persian labels of all ticket issue types, matching the backend enum labels. */
export const TICKET_ISSUE_TYPE_LABELS: Record<TicketIssueType, string> = {
  FAILED_WITHDRAWAL: 'برداشت ناموفق',
  MONEY_DEDUCTED: 'کسر وجه از حساب',
  FAILED_DEPOSIT: 'واریز ناموفق',
  FAILED_REFUND: 'استرداد ناموفق',
  EARNINGS_NOT_CREDITED: 'واریز نشدن درآمد جلسه به کیف پول',
  DOCTOR_NO_SHOW: 'حضور نداشتن پزشک در جلسه',
  POOR_INTERNET_QUALITY: 'کیفیت نامناسب اینترنت',
  REFUND_REQUEST: 'درخواست استرداد وجه',
  PATIENT_NO_SHOW: 'حضور نداشتن بیمار در جلسه',
  PATIENT_POOR_INTERNET_QUALITY: 'کیفیت نامناسب اینترنت بیمار',
  SESSION_TECHNICAL_ISSUE: 'مشکل فنی جلسه',
  OTHER: 'سایر'
};

/** Issue types that can appear in each category (union of patient and doctor policies). */
export const TICKET_CATEGORY_ISSUES: Record<TicketCategory, TicketIssueType[]> = {
  WALLET_TRANSACTION: [
    'FAILED_WITHDRAWAL',
    'MONEY_DEDUCTED',
    'FAILED_DEPOSIT',
    'FAILED_REFUND',
    'EARNINGS_NOT_CREDITED'
  ],
  APPOINTMENT_SESSION: [
    'DOCTOR_NO_SHOW',
    'POOR_INTERNET_QUALITY',
    'REFUND_REQUEST',
    'PATIENT_NO_SHOW',
    'PATIENT_POOR_INTERNET_QUALITY',
    'SESSION_TECHNICAL_ISSUE',
    'OTHER'
  ],
  OTHER: ['OTHER']
};

export const ALL_TICKET_ISSUE_TYPES = Object.keys(
  TICKET_ISSUE_TYPE_LABELS
) as TicketIssueType[];

/** Safe Persian label for an issue type; unknown values are returned as they are. */
export function issueTypeTitle(issueType?: TicketIssueType | string | null): string {
  if (!issueType) return '—';
  return TICKET_ISSUE_TYPE_LABELS[issueType as TicketIssueType] ?? String(issueType);
}

export const TICKET_PRIORITY_LABELS: Record<TicketPriority, string> = {
  LOW: 'کم',
  MEDIUM: 'متوسط',
  HIGH: 'زیاد'
};

/** Safe Persian label for a priority; null or empty means no priority is set. */
export function ticketPriorityLabel(priority?: TicketPriority | string | null): string {
  if (!priority) return 'بدون اولویت';
  return TICKET_PRIORITY_LABELS[priority as TicketPriority] ?? String(priority);
}

const TICKET_ROLE_LABELS: Record<string, string> = {
  PATIENT: 'بیمار',
  DOCTOR: 'پزشک',
  ADMIN: 'ادمین',
  ELDERLY: 'سالمند'
};

/** Safe Persian label for a user role; unknown values are returned as they are. */
export function ticketRoleLabel(role?: string | null): string {
  if (!role) return '—';
  return TICKET_ROLE_LABELS[role] ?? String(role);
}

export function sessionTypeLabel(sessionType?: string | null): string {
  if (sessionType === 'VIRTUAL') return 'ویزیت مجازی';
  if (sessionType === 'IN_PERSON') return 'مراجعه حضوری';
  return sessionType || '—';
}

export function walletTransactionTypeLabel(type?: string | null): string {
  if (type === 'CREDIT') return 'واریز';
  if (type === 'DEBIT') return 'برداشت';
  return type || '—';
}

const DOCTOR_TRANSACTION_LABELS: Record<string, string> = {
  APPOINTMENT_EARNING: 'درآمد جلسه',
  CANCELLATION_COMPENSATION: 'غرامت لغو نوبت',
  CANCELLATION_PENALTY: 'جریمه لغو نوبت',
  DEBT_CREATED: 'ثبت بدهی',
  DEBT_REPAID: 'بازپرداخت بدهی',
  EARNING_REVERSAL: 'برگشت درآمد',
  WITHDRAWAL: 'برداشت',
  REFUND_DEDUCTION: 'کسر وجه استرداد',
  ADJUSTMENT: 'تعدیل'
};

export function doctorTransactionTypeLabel(type?: string | null): string {
  if (!type) return '—';
  return DOCTOR_TRANSACTION_LABELS[type] || type;
}

export function formatToman(amount: number | string | null | undefined): string {
  if (amount === null || amount === undefined || amount === '') return '—';
  const value = Number(amount);
  if (Number.isFinite(value)) {
    return `${value.toLocaleString('fa-IR')} تومان`;
  }
  return `${amount} تومان`;
}

/**
 * Standard date and time display across the app: Persian (Jalali) calendar, Tehran time zone,
 * Persian digits. The backend value stays a Gregorian UTC instant.
 */
export function formatDateTime(value?: string | null): string {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '—';
  return date.toLocaleString('fa-IR-u-ca-persian', {
    year: 'numeric',
    month: 'long',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    timeZone: 'Asia/Tehran'
  });
}

/** Date only, Persian (Jalali) calendar in Tehran time zone. */
export function formatDate(value?: string | null): string {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '—';
  return date.toLocaleDateString('fa-IR-u-ca-persian', {
    year: 'numeric',
    month: 'long',
    day: 'numeric',
    timeZone: 'Asia/Tehran'
  });
}

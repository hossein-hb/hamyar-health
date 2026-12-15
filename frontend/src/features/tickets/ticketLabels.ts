import type {
  TicketCategory,
  TicketIssueType,
  TicketMetaResponse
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
  return option?.label || String(issueType);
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
  REFUND_DEDUCTION: 'کسر وجه استرداد',
  WITHDRAWAL: 'برداشت',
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

export function formatDateTime(value?: string | null): string {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '—';
  return date.toLocaleString('fa-IR', {
    year: 'numeric',
    month: 'long',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit'
  });
}

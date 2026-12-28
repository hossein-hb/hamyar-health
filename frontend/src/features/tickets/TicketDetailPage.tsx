import React, { useCallback, useEffect, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Divider,
  Stack,
  Typography
} from '@mui/material';
import {
  ArrowForward as BackIcon,
  ConfirmationNumber as TicketIcon,
  Schedule as TimeIcon
} from '@mui/icons-material';
import { ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { TicketStatusChip } from '../../components/tickets/TicketStatusChip';
import { formatPersianPlainNumber } from '../../utils/text';
import {
  ticketService,
  toTicketError,
  type TicketDetailResponse,
  type TicketMetaResponse
} from '../../services/ticketService';
import {
  doctorTransactionTypeLabel,
  formatDateTime,
  formatToman,
  issueTypeLabel,
  sessionTypeLabel,
  ticketCategoryTitle,
  walletTransactionTypeLabel
} from './ticketLabels';

interface TicketDetailPageProps {
  ticketId: number;
  onNavigate: (screenId: string, params?: Record<string, unknown>) => void;
}

const APPOINTMENT_STATUS_LABELS: Record<string, string> = {
  PENDING: 'در انتظار',
  PENDING_PAYMENT: 'در انتظار پرداخت',
  CONFIRMED: 'تأییدشده',
  CANCELLED: 'لغوشده',
  COMPLETED: 'تکمیل‌شده',
  EXPIRED: 'منقضی‌شده',
  NO_SHOW: 'عدم حضور'
};

function InfoRow({ label, value }: { label: string; value: React.ReactNode }) {
  return (
    <Stack direction={{ xs: 'column', sm: 'row' }} spacing={{ xs: 0.25, sm: 1 }}>
      <Typography variant="body2" color="text.secondary" sx={{ minWidth: 150, fontWeight: 600 }}>
        {label}:
      </Typography>
      <Typography variant="body2">{value}</Typography>
    </Stack>
  );
}

export default function TicketDetailPage({ ticketId, onNavigate }: TicketDetailPageProps) {
  const [ticket, setTicket] = useState<TicketDetailResponse | null>(null);
  const [meta, setMeta] = useState<TicketMetaResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [successMessage, setSuccessMessage] = useState(() => {
    if (typeof window === 'undefined' || !window.history.state) return '';
    const state = window.history.state as Record<string, unknown>;
    return typeof state.successMessage === 'string' ? state.successMessage : '';
  });

  const loadTicket = useCallback(async () => {
    if (!Number.isSafeInteger(ticketId) || ticketId <= 0) {
      setError('شناسه تیکت معتبر نیست.');
      setLoading(false);
      return;
    }
    setLoading(true);
    setError('');
    try {
      const [ticketRes, metaRes] = await Promise.all([
        ticketService.detail(ticketId),
        ticketService.getMeta().catch(() => null)
      ]);
      setTicket(ticketRes);
      setMeta(metaRes);
    } catch (err: unknown) {
      setError(toTicketError(err, 'خطا در دریافت جزئیات تیکت.').message);
    } finally {
      setLoading(false);
    }
  }, [ticketId]);

  useEffect(() => {
    loadTicket();
  }, [loadTicket]);

  if (loading) {
    return <LoadingState message="در حال دریافت جزئیات تیکت..." />;
  }

  if (error || !ticket) {
    return (
      <Stack spacing={2}>
        <ErrorState message={error || 'تیکت یافت نشد.'} onRetry={loadTicket} />
        <Button
          variant="outlined"
          startIcon={<BackIcon />}
          onClick={() => onNavigate('tickets-list')}
          sx={{ alignSelf: 'flex-start' }}
        >
          بازگشت به تیکت‌های من
        </Button>
      </Stack>
    );
  }

  const messages = [...(ticket.messages || [])].sort((a, b) => {
    const diff = new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime();
    return diff !== 0 ? diff : a.id - b.id;
  });

  return (
    <Stack spacing={3}>
      <Box>
        <Button
          variant="text"
          startIcon={<BackIcon />}
          onClick={() => onNavigate('tickets-list')}
          sx={{ mb: 1 }}
        >
          بازگشت به تیکت‌های من
        </Button>
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap', mb: 1 }}>
          <TicketIcon color="primary" />
          <Typography variant="h4" sx={{ fontWeight: 800 }}>
            {ticket.subject}
          </Typography>
          <TicketStatusChip status={ticket.status} size="medium" />
        </Stack>
        <Typography variant="body2" color="text.secondary">
          شماره تیکت: #{ticket.id.toLocaleString('fa-IR')}
        </Typography>
      </Box>

      {successMessage && (
        <Alert severity="success" onClose={() => setSuccessMessage('')}>
          {successMessage}
        </Alert>
      )}

      {(ticket.status === 'RESOLVED' || ticket.status === 'REJECTED') && (
        <Alert severity={ticket.status === 'RESOLVED' ? 'success' : 'error'} role="status">
          <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
            {ticket.status === 'RESOLVED' ? 'این تیکت حل شده است.' : 'این تیکت رد شده است.'}
          </Typography>
          <Typography variant="body2">تاریخ ثبت نتیجه: {formatDateTime(ticket.resolvedAt)}</Typography>
        </Alert>
      )}

      <Card>
        <CardContent>
          <Stack spacing={1.5}>
            <Typography variant="h6" sx={{ fontWeight: 700 }}>
              اطلاعات تیکت
            </Typography>
            <Divider />
            <InfoRow label="دسته" value={ticketCategoryTitle(ticket.category)} />
            <InfoRow label="نوع مشکل" value={issueTypeLabel(meta, ticket.issueType)} />
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center', color: 'text.secondary' }}>
              <TimeIcon fontSize="small" />
              <Typography variant="caption">
                تاریخ ثبت: {formatDateTime(ticket.createdAt)}
              </Typography>
            </Stack>
            <Typography variant="caption" color="text.secondary">
              آخرین به‌روزرسانی: {formatDateTime(ticket.updatedAt)}
            </Typography>
            <Divider sx={{ my: 1 }} />
            <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
              شرح تیکت
            </Typography>
            <Typography variant="body1" sx={{ whiteSpace: 'pre-wrap' }}>
              {ticket.description}
            </Typography>
          </Stack>
        </CardContent>
      </Card>

      {ticket.walletTransaction && (
        <Card>
          <CardContent>
            <Stack spacing={1.5}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                تراکنش کیف پول مرتبط
              </Typography>
              <Divider />
              <InfoRow
                label="شناسه تراکنش"
                value={`#${formatPersianPlainNumber(ticket.walletTransaction.id)}`}
              />
              <InfoRow
                label="نوع تراکنش"
                value={walletTransactionTypeLabel(ticket.walletTransaction.type)}
              />
              <InfoRow label="مبلغ" value={formatToman(ticket.walletTransaction.amount)} />
              <InfoRow
                label="موجودی پس از تراکنش"
                value={formatToman(ticket.walletTransaction.balanceAfter)}
              />
              {ticket.walletTransaction.description && (
                <InfoRow label="توضیح" value={ticket.walletTransaction.description} />
              )}
              {ticket.walletTransaction.referenceType && (
                <InfoRow
                  label="مرجع"
                  value={
                    <span dir="ltr">
                      {ticket.walletTransaction.referenceType}
                      {ticket.walletTransaction.referenceId
                        ? ` — #${formatPersianPlainNumber(ticket.walletTransaction.referenceId)}`
                        : ''}
                    </span>
                  }
                />
              )}
              <InfoRow
                label="تاریخ تراکنش"
                value={formatDateTime(ticket.walletTransaction.createdAt)}
              />
            </Stack>
          </CardContent>
        </Card>
      )}

      {ticket.doctorFinancialTransaction && (
        <Card>
          <CardContent>
            <Stack spacing={1.5}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                تراکنش مالی پزشک مرتبط
              </Typography>
              <Divider />
              <InfoRow
                label="شناسه تراکنش"
                value={`#${formatPersianPlainNumber(ticket.doctorFinancialTransaction.id)}`}
              />
              <InfoRow
                label="نوع تراکنش"
                value={doctorTransactionTypeLabel(ticket.doctorFinancialTransaction.transactionType)}
              />
              <InfoRow label="مبلغ" value={formatToman(ticket.doctorFinancialTransaction.amount)} />
              <InfoRow
                label="موجودی پس از تراکنش"
                value={formatToman(ticket.doctorFinancialTransaction.availableBalanceAfter)}
              />
              <InfoRow
                label="بدهی پس از تراکنش"
                value={formatToman(ticket.doctorFinancialTransaction.outstandingDebtAfter)}
              />
              {ticket.doctorFinancialTransaction.referenceType && (
                <InfoRow
                  label="مرجع"
                  value={
                    <span dir="ltr">
                      {ticket.doctorFinancialTransaction.referenceType}
                      {ticket.doctorFinancialTransaction.referenceId
                        ? ` — #${formatPersianPlainNumber(ticket.doctorFinancialTransaction.referenceId)}`
                        : ''}
                    </span>
                  }
                />
              )}
              {ticket.doctorFinancialTransaction.appointmentId && (
                <InfoRow
                  label="شناسه نوبت"
                  value={`#${formatPersianPlainNumber(ticket.doctorFinancialTransaction.appointmentId)}`}
                />
              )}
              {ticket.doctorFinancialTransaction.paymentId && (
                <InfoRow
                  label="شناسه پرداخت"
                  value={`#${formatPersianPlainNumber(ticket.doctorFinancialTransaction.paymentId)}`}
                />
              )}
              <InfoRow
                label="تاریخ تراکنش"
                value={formatDateTime(ticket.doctorFinancialTransaction.createdAt)}
              />
            </Stack>
          </CardContent>
        </Card>
      )}

      {ticket.appointment && (
        <Card>
          <CardContent>
            <Stack spacing={1.5}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                نوبت مرتبط
              </Typography>
              <Divider />
              <InfoRow label="شماره نوبت" value={`#${formatPersianPlainNumber(ticket.appointment.id)}`} />
              <InfoRow
                label="زمان شروع"
                value={formatDateTime(ticket.appointment.startAt)}
              />
              <InfoRow label="زمان پایان" value={formatDateTime(ticket.appointment.endAt)} />
              <InfoRow
                label="نوع جلسه"
                value={sessionTypeLabel(ticket.appointment.sessionType)}
              />
              <InfoRow
                label="وضعیت نوبت"
                value={
                  APPOINTMENT_STATUS_LABELS[ticket.appointment.status] ||
                  ticket.appointment.status
                }
              />
              {ticket.appointment.doctorName && (
                <InfoRow label="پزشک" value={ticket.appointment.doctorName} />
              )}
              {ticket.appointment.patientName && (
                <InfoRow label="بیمار" value={ticket.appointment.patientName} />
              )}
            </Stack>
          </CardContent>
        </Card>
      )}

      <Card>
        <CardContent>
          <Stack spacing={2}>
            <Typography variant="h6" sx={{ fontWeight: 700 }}>
              گفتگو با پشتیبانی
            </Typography>
            <Divider />
            {messages.length === 0 ? (
              <Alert severity="info">درخواست شما ثبت شده و در انتظار رسیدگی است.</Alert>
            ) : (
              <Stack spacing={1.5}>
                {messages.map((message) => {
                  const support = message.senderType === 'SUPPORT';
                  return (
                    <Box
                      key={message.id}
                      component="article"
                      aria-label={support ? 'پیام پشتیبانی' : 'پیام شما'}
                      sx={{
                        p: 2,
                        borderRadius: 2,
                        border: '1px solid',
                        borderColor: support ? 'divider' : 'primary.light',
                        bgcolor: support ? 'background.paper' : 'rgba(15, 118, 110, 0.06)',
                        alignSelf: support ? 'flex-start' : 'flex-end',
                        width: { xs: '100%', sm: '85%' }
                      }}
                    >
                      <Stack spacing={0.75}>
                        <Stack
                          direction="row"
                          spacing={1}
                          sx={{ justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap' }}
                        >
                          <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                            {support ? 'پشتیبان همیار' : 'شما'}
                          </Typography>
                          <Typography variant="caption" color="text.secondary">
                            {formatDateTime(message.createdAt)}
                          </Typography>
                        </Stack>
                        <Typography variant="body1" sx={{ whiteSpace: 'pre-wrap' }}>
                          {message.message}
                        </Typography>
                      </Stack>
                    </Box>
                  );
                })}
              </Stack>
            )}
          </Stack>
        </CardContent>
      </Card>
    </Stack>
  );
}

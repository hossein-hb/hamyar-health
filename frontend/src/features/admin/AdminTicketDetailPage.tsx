import React, { useCallback, useEffect, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Divider,
  FormControl,
  Grid,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  TextField,
  Typography
} from '@mui/material';
import {
  ArrowForward as BackIcon,
  ConfirmationNumber as TicketIcon,
  Refresh as RefreshIcon,
  WarningAmber as WarningIcon
} from '@mui/icons-material';
import { ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { TicketStatusChip } from '../../components/tickets/TicketStatusChip';
import {
  adminTicketService,
  isTicketConflict,
  type AdminTicketDetail,
  type AdminTicketMessage
} from '../../services/adminTicketService';
import type { TicketPriority, TicketStatus } from '../../services/ticketService';
import { extractErrorMessage, extractFieldErrors } from '../../utils/errorUtils';
import {
  doctorTransactionTypeLabel,
  formatDateTime,
  formatToman,
  issueTypeTitle,
  sessionTypeLabel,
  ticketCategoryTitle,
  ticketPriorityLabel,
  ticketRoleLabel,
  walletTransactionTypeLabel
} from '../tickets/ticketLabels';

const MAX_TEXT = 2000;

const APPOINTMENT_STATUS_LABELS: Record<string, string> = {
  PENDING: 'در انتظار',
  CONFIRMED: 'تأییدشده',
  CANCELLED: 'لغوشده',
  COMPLETED: 'انجام‌شده',
  NO_SHOW: 'عدم حضور'
};

const PRIORITY_OPTIONS: TicketPriority[] = ['LOW', 'MEDIUM', 'HIGH'];

interface StatusAction {
  target: TicketStatus;
  label: string;
  color: 'primary' | 'success' | 'error';
}

const STATUS_ACTIONS: Record<TicketStatus, StatusAction[]> = {
  OPEN: [
    { target: 'IN_REVIEW', label: 'شروع بررسی', color: 'primary' },
    { target: 'REJECTED', label: 'رد تیکت', color: 'error' }
  ],
  IN_REVIEW: [
    { target: 'RESOLVED', label: 'حل تیکت', color: 'success' },
    { target: 'REJECTED', label: 'رد تیکت', color: 'error' }
  ],
  RESOLVED: [],
  REJECTED: []
};

const DIALOG_META: Record<
  'IN_REVIEW' | 'RESOLVED' | 'REJECTED',
  { title: string; confirmLabel: string; requiresNote: boolean }
> = {
  IN_REVIEW: {
    title: 'شروع بررسی تیکت',
    confirmLabel: 'شروع بررسی',
    requiresNote: false
  },
  RESOLVED: {
    title: 'حل تیکت',
    confirmLabel: 'ثبت حل‌شدن',
    requiresNote: true
  },
  REJECTED: {
    title: 'رد تیکت',
    confirmLabel: 'ثبت رد تیکت',
    requiresNote: true
  }
};

function InfoRow({ label, value }: { label: string; value: React.ReactNode }) {
  return (
    <Stack direction={{ xs: 'column', sm: 'row' }} spacing={{ xs: 0.25, sm: 1 }}>
      <Typography variant="body2" color="text.secondary" sx={{ minWidth: 170, fontWeight: 600 }}>
        {label}:
      </Typography>
      <Typography variant="body2">{value}</Typography>
    </Stack>
  );
}

function isClosedStatus(status: TicketStatus): boolean {
  return status === 'RESOLVED' || status === 'REJECTED';
}

function readReturnQuery(initialParams?: Record<string, unknown>): string {
  if (initialParams && typeof initialParams.returnQuery === 'string') {
    return initialParams.returnQuery;
  }
  if (
    typeof window !== 'undefined' &&
    window.history.state &&
    typeof window.history.state === 'object'
  ) {
    const value = (window.history.state as Record<string, unknown>).returnQuery;
    if (typeof value === 'string') return value;
  }
  return '';
}

function parseQueryParams(raw: string): Record<string, string> {
  const params: Record<string, string> = {};
  const query = new URLSearchParams(raw.replace(/^\?/, ''));
  query.forEach((value, key) => {
    params[key] = value;
  });
  return params;
}

interface AdminTicketDetailPageProps {
  ticketId: number;
  initialParams?: Record<string, unknown>;
  onNavigate: (screenId: string, params?: Record<string, unknown>) => void;
}

export default function AdminTicketDetailPage({
  ticketId,
  initialParams,
  onNavigate
}: AdminTicketDetailPageProps) {
  const [ticket, setTicket] = useState<AdminTicketDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [actionError, setActionError] = useState('');
  const [successMessage, setSuccessMessage] = useState('');
  const [refreshing, setRefreshing] = useState(false);

  // Status transition dialog
  const [pendingTarget, setPendingTarget] = useState<TicketStatus | null>(null);
  const [note, setNote] = useState('');
  const [noteError, setNoteError] = useState('');
  const [dialogError, setDialogError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  // Priority and reply
  const [priorityUpdating, setPriorityUpdating] = useState(false);
  const [replyText, setReplyText] = useState('');
  const [replyError, setReplyError] = useState('');
  const [replying, setReplying] = useState(false);

  const loadTicket = useCallback(async () => {
    if (!Number.isSafeInteger(ticketId) || ticketId <= 0) {
      setError('شناسه تیکت معتبر نیست.');
      setLoading(false);
      return;
    }
    setLoading(true);
    setError('');
    try {
      const res = await adminTicketService.detail(ticketId);
      setTicket(res);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در دریافت جزئیات تیکت.'));
    } finally {
      setLoading(false);
    }
  }, [ticketId]);

  useEffect(() => {
    loadTicket();
  }, [loadTicket]);

  const refreshTicket = useCallback(async () => {
    try {
      const fresh = await adminTicketService.detail(ticketId);
      setTicket(fresh);
    } catch {
      // Keep the current view; the next user action or retry can reload it.
    }
  }, [ticketId]);

  const handleRefresh = async () => {
    setRefreshing(true);
    setActionError('');
    await refreshTicket();
    setRefreshing(false);
  };

  const handleBack = () => {
    onNavigate('admin-tickets', parseQueryParams(readReturnQuery(initialParams)));
  };

  const openStatusDialog = (target: TicketStatus) => {
    setPendingTarget(target);
    setNote('');
    setNoteError('');
    setDialogError('');
    setActionError('');
  };

  const closeStatusDialog = () => {
    if (submitting) return;
    setPendingTarget(null);
    setNote('');
    setNoteError('');
    setDialogError('');
  };

  const handleStatusSubmit = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!pendingTarget || !ticket) return;
    const meta = DIALOG_META[pendingTarget as 'IN_REVIEW' | 'RESOLVED' | 'REJECTED'];
    const trimmedNote = note.trim();

    if (meta.requiresNote && !trimmedNote) {
      setNoteError('ثبت توضیح برای این وضعیت الزامی است.');
      return;
    }
    if (trimmedNote.length > MAX_TEXT) {
      setNoteError('توضیح تیکت حداکثر ۲۰۰۰ کاراکتر است.');
      return;
    }

    setSubmitting(true);
    setDialogError('');
    setNoteError('');
    setSuccessMessage('');
    try {
      const updated = await adminTicketService.updateStatus(ticketId, {
        status: pendingTarget,
        note: trimmedNote || undefined
      });
      setTicket(updated);
      setPendingTarget(null);
      setNote('');
      setActionError('');
      setSuccessMessage(`وضعیت تیکت به «${statusLabel(pendingTarget)}» تغییر کرد.`);
    } catch (err: unknown) {
      if (isTicketConflict(err)) {
        setPendingTarget(null);
        setNote('');
        setNoteError('');
        setSuccessMessage('');
        setActionError(
          'وضعیت این تیکت تغییر کرده است؛ اطلاعات تیکت به‌روزرسانی شد. لطفاً دوباره بررسی کنید.'
        );
        await refreshTicket();
      } else {
        const fieldErrors = extractFieldErrors(err);
        setNoteError(fieldErrors.note || '');
        setDialogError(extractErrorMessage(err, 'خطا در تغییر وضعیت تیکت.'));
      }
    } finally {
      setSubmitting(false);
    }
  };

  const handlePriorityChange = async (value: string) => {
    if (!ticket || isClosedStatus(ticket.status)) return;
    setPriorityUpdating(true);
    setActionError('');
    setSuccessMessage('');
    try {
      const updated = await adminTicketService.updatePriority(
        ticketId,
        value === 'LOW' || value === 'MEDIUM' || value === 'HIGH' ? value : null
      );
      setTicket(updated);
    } catch (err: unknown) {
      if (isTicketConflict(err)) {
        setActionError(
          'این تیکت بسته شده است؛ اطلاعات تیکت به‌روزرسانی شد. تغییر اولویت مجاز نیست.'
        );
        await refreshTicket();
      } else {
        setActionError(extractErrorMessage(err, 'خطا در تغییر اولویت تیکت.'));
      }
    } finally {
      setPriorityUpdating(false);
    }
  };

  const handleReply = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!ticket) return;
    const trimmed = replyText.trim();
    if (!trimmed) {
      setReplyError('متن پاسخ الزامی است.');
      return;
    }
    if (trimmed.length > MAX_TEXT) {
      setReplyError('متن پاسخ حداکثر ۲۰۰۰ کاراکتر است.');
      return;
    }

    setReplying(true);
    setActionError('');
    setSuccessMessage('');
    setReplyError('');
    try {
      await adminTicketService.reply(ticketId, trimmed);
      setReplyText('');
      setSuccessMessage('پاسخ شما ثبت شد.');
      const fresh = await adminTicketService.detail(ticketId).catch(() => null);
      if (fresh) setTicket(fresh);
    } catch (err: unknown) {
      if (isTicketConflict(err)) {
        setActionError(
          'این تیکت بسته شده است؛ اطلاعات تیکت به‌روزرسانی شد و پاسخ جدیدی ثبت نشد.'
        );
        await refreshTicket();
      } else {
        const fieldErrors = extractFieldErrors(err);
        if (fieldErrors.message) setReplyError(fieldErrors.message);
        setActionError(extractErrorMessage(err, 'خطا در ثبت پاسخ.'));
      }
    } finally {
      setReplying(false);
    }
  };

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
          onClick={handleBack}
          sx={{ alignSelf: 'flex-start' }}
        >
          بازگشت به لیست تیکت‌ها
        </Button>
      </Stack>
    );
  }

  const closed = isClosedStatus(ticket.status);
  const messages = [...(ticket.messages || [])].sort(
    (a: AdminTicketMessage, b: AdminTicketMessage) => {
      const diff = new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime();
      return diff !== 0 && !Number.isNaN(diff) ? diff : a.id - b.id;
    }
  );
  const hasFinancialLink = Boolean(
    ticket.walletTransaction || ticket.doctorFinancialTransaction
  );
  const actions = STATUS_ACTIONS[ticket.status] || [];
  const dialogMeta = pendingTarget
    ? DIALOG_META[pendingTarget as 'IN_REVIEW' | 'RESOLVED' | 'REJECTED']
    : null;

  return (
    <Stack spacing={3}>
      <Box>
        <Button
          variant="text"
          startIcon={<BackIcon />}
          onClick={handleBack}
          sx={{ mb: 1 }}
        >
          بازگشت به لیست تیکت‌ها
        </Button>
        <Stack
          direction="row"
          spacing={1}
          sx={{ alignItems: 'center', flexWrap: 'wrap', mb: 1 }}
        >
          <TicketIcon color="primary" />
          <Typography variant="h4" sx={{ fontWeight: 800 }}>
            {ticket.subject}
          </Typography>
          <TicketStatusChip status={ticket.status} size="medium" />
        </Stack>
        <Stack direction="row" spacing={2} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
          <Typography variant="body2" color="text.secondary">
            شماره تیکت: #{ticket.id.toLocaleString('fa-IR')}
          </Typography>
          <Button
            variant="text"
            size="small"
            startIcon={<RefreshIcon />}
            onClick={handleRefresh}
            disabled={refreshing}
          >
            {refreshing ? 'در حال به‌روزرسانی...' : 'به‌روزرسانی'}
          </Button>
        </Stack>
      </Box>

      {successMessage && (
        <Alert severity="success" onClose={() => setSuccessMessage('')}>
          {successMessage}
        </Alert>
      )}

      {actionError && (
        <Alert severity="error" role="alert" onClose={() => setActionError('')}>
          {actionError}
        </Alert>
      )}

      {closed && (
        <Alert severity={ticket.status === 'RESOLVED' ? 'success' : 'error'} role="status">
          <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
            {ticket.status === 'RESOLVED' ? 'این تیکت حل شده است.' : 'این تیکت رد شده است.'}
          </Typography>
          <Typography variant="body2">
            تاریخ ثبت نتیجه: {formatDateTime(ticket.resolvedAt)}
          </Typography>
          <Typography variant="body2">
            این تیکت بسته است و پاسخ یا تغییر وضعیت جدید مجاز نیست.
          </Typography>
        </Alert>
      )}

      {hasFinancialLink && (
        <Alert severity="warning" icon={<WarningIcon />} role="note">
          <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
            هشدار مالی
          </Typography>
          <Typography variant="body2">
            این تیکت به یک تراکنش مالی مرتبط است. تغییر وضعیت یا ثبت پاسخ در این صفحه هیچ وجهی را
            به‌صورت خودکار استرداد یا واریز نمی‌کند. هرگونه بازگشت وجه باید جداگانه از مسیر
            عملیات مالی انجام شود.
          </Typography>
        </Alert>
      )}

      <Grid container spacing={2.5}>
        <Grid size={{ xs: 12, md: 8 }}>
          <Card sx={{ height: '100%' }}>
            <CardContent>
              <Stack spacing={1.5}>
                <Typography variant="h6" sx={{ fontWeight: 700 }}>
                  اطلاعات تیکت
                </Typography>
                <Divider />
                <InfoRow label="دسته" value={ticketCategoryTitle(ticket.category)} />
                <InfoRow label="نوع مشکل" value={issueTypeTitle(ticket.issueType)} />
                <InfoRow label="اولویت" value={ticketPriorityLabel(ticket.priority)} />
                <InfoRow label="تاریخ ثبت" value={formatDateTime(ticket.createdAt)} />
                <InfoRow label="آخرین به‌روزرسانی" value={formatDateTime(ticket.updatedAt)} />
                {ticket.resolvedAt && (
                  <InfoRow label="تاریخ ثبت نتیجه" value={formatDateTime(ticket.resolvedAt)} />
                )}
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
        </Grid>

        <Grid size={{ xs: 12, md: 4 }}>
          <Stack spacing={2.5}>
            <Card>
              <CardContent>
                <Stack spacing={1.25}>
                  <Typography variant="h6" sx={{ fontWeight: 700 }}>
                    ثبت‌کننده
                  </Typography>
                  <Divider />
                  <InfoRow label="نام" value={ticket.requester?.displayName || '—'} />
                  <InfoRow label="نقش" value={ticketRoleLabel(ticket.requester?.role)} />
                  <InfoRow label="ایمیل" value={ticket.requesterEmail || '—'} />
                  <InfoRow label="تلفن" value={ticket.requesterPhone || '—'} />
                </Stack>
              </CardContent>
            </Card>

            <Card>
              <CardContent>
                <Stack spacing={1.25}>
                  <Typography variant="h6" sx={{ fontWeight: 700 }}>
                    مسئول رسیدگی
                  </Typography>
                  <Divider />
                  <Typography variant="body2">
                    {ticket.assignedTo?.displayName || 'تخصیص نیافته'}
                  </Typography>
                </Stack>
              </CardContent>
            </Card>

            <Card>
              <CardContent>
                <Stack spacing={1.5}>
                  <Typography variant="h6" sx={{ fontWeight: 700 }}>
                    اولویت و وضعیت
                  </Typography>
                  <Divider />
                  <FormControl fullWidth size="small" disabled={closed || priorityUpdating}>
                    <InputLabel id="admin-detail-priority-label">اولویت</InputLabel>
                    <Select
                      labelId="admin-detail-priority-label"
                      label="اولویت"
                      value={ticket.priority || ''}
                      onChange={(event) => handlePriorityChange(event.target.value)}
                    >
                      <MenuItem value="">بدون اولویت</MenuItem>
                      {PRIORITY_OPTIONS.map((priority) => (
                        <MenuItem key={priority} value={priority}>
                          {ticketPriorityLabel(priority)}
                        </MenuItem>
                      ))}
                    </Select>
                  </FormControl>
                  {closed ? (
                    <Typography variant="caption" color="text.secondary">
                      تیکت بسته است؛ تغییر وضعیت و اولویت مجاز نیست.
                    </Typography>
                  ) : actions.length > 0 ? (
                    <Stack spacing={1}>
                      {actions.map((action) => (
                        <Button
                          key={action.target}
                          variant="contained"
                          color={action.color}
                          onClick={() => openStatusDialog(action.target)}
                          disabled={submitting}
                        >
                          {action.label}
                        </Button>
                      ))}
                    </Stack>
                  ) : null}
                </Stack>
              </CardContent>
            </Card>
          </Stack>
        </Grid>
      </Grid>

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
                value={`#${ticket.walletTransaction.id.toLocaleString('fa-IR')}`}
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
                  value={`${ticket.walletTransaction.referenceType}${
                    ticket.walletTransaction.referenceId
                      ? ` — #${ticket.walletTransaction.referenceId}`
                      : ''
                  }`}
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
                value={`#${ticket.doctorFinancialTransaction.id.toLocaleString('fa-IR')}`}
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
              {ticket.doctorFinancialTransaction.currency && (
                <InfoRow label="واحد پول" value={ticket.doctorFinancialTransaction.currency} />
              )}
              {ticket.doctorFinancialTransaction.referenceType && (
                <InfoRow
                  label="مرجع"
                  value={`${ticket.doctorFinancialTransaction.referenceType}${
                    ticket.doctorFinancialTransaction.referenceId
                      ? ` — #${ticket.doctorFinancialTransaction.referenceId}`
                      : ''
                  }`}
                />
              )}
              {ticket.doctorFinancialTransaction.appointmentId && (
                <InfoRow
                  label="شناسه نوبت"
                  value={`#${ticket.doctorFinancialTransaction.appointmentId}`}
                />
              )}
              {ticket.doctorFinancialTransaction.paymentId && (
                <InfoRow
                  label="شناسه پرداخت"
                  value={`#${ticket.doctorFinancialTransaction.paymentId}`}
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
              <InfoRow
                label="شماره نوبت"
                value={`#${ticket.appointment.id.toLocaleString('fa-IR')}`}
              />
              <InfoRow label="زمان شروع" value={formatDateTime(ticket.appointment.startAt)} />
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
              گفتگوی تیکت
            </Typography>
            <Divider />
            {messages.length === 0 ? (
              <Alert severity="info">هنوز پیامی در این تیکت ثبت نشده است.</Alert>
            ) : (
              <Stack spacing={1.5}>
                {messages.map((message) => {
                  const support = message.senderType === 'SUPPORT';
                  return (
                    <Box
                      key={message.id}
                      component="article"
                      aria-label={support ? 'پیام پشتیبانی' : 'پیام کاربر'}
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
                            {message.senderName || (support ? 'پشتیبان' : 'کاربر')}
                            {message.senderRole ? ` — ${ticketRoleLabel(message.senderRole)}` : ''}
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

            <Divider />

            {closed ? (
              <Alert severity="info">
                این تیکت بسته شده است و پاسخ جدید مجاز نیست.
              </Alert>
            ) : (
              <Box component="form" onSubmit={handleReply} noValidate>
                <Stack spacing={1.5}>
                  <TextField
                    label="پاسخ به کاربر"
                    value={replyText}
                    onChange={(event) => {
                      setReplyText(event.target.value);
                      if (replyError) setReplyError('');
                    }}
                    multiline
                    minRows={3}
                    disabled={replying}
                    error={Boolean(replyError)}
                    helperText={
                      replyError ||
                      `${replyText.length.toLocaleString('fa-IR')} از ۲۰۰۰ کاراکتر`
                    }
                    slotProps={{ htmlInput: { maxLength: MAX_TEXT } }}
                  />
                  <Box sx={{ display: 'flex', justifyContent: 'flex-end' }}>
                    <Button type="submit" variant="contained" disabled={replying}>
                      {replying ? 'در حال ارسال...' : 'ارسال پاسخ'}
                    </Button>
                  </Box>
                </Stack>
              </Box>
            )}
          </Stack>
        </CardContent>
      </Card>

      <Dialog
        open={pendingTarget !== null}
        onClose={closeStatusDialog}
        maxWidth="sm"
        fullWidth
        aria-labelledby="admin-ticket-status-dialog-title"
      >
        <Box component="form" onSubmit={handleStatusSubmit} noValidate>
          <DialogTitle id="admin-ticket-status-dialog-title">
            {dialogMeta?.title || 'تغییر وضعیت تیکت'}
          </DialogTitle>
          <DialogContent>
            <Stack spacing={2} sx={{ mt: 1 }}>
              {dialogError && (
                <Alert severity="error" role="alert">
                  {dialogError}
                </Alert>
              )}
              <TextField
                label={dialogMeta?.requiresNote ? 'توضیح نتیجه (الزامی)' : 'توضیح (اختیاری)'}
                value={note}
                onChange={(event) => {
                  setNote(event.target.value);
                  if (noteError) setNoteError('');
                }}
                multiline
                minRows={3}
                required={Boolean(dialogMeta?.requiresNote)}
                disabled={submitting}
                error={Boolean(noteError)}
                helperText={
                  noteError || `${note.length.toLocaleString('fa-IR')} از ۲۰۰۰ کاراکتر`
                }
                slotProps={{ htmlInput: { maxLength: MAX_TEXT } }}
              />
              {dialogMeta?.requiresNote && (
                <Typography variant="caption" color="text.secondary">
                  این توضیح به‌عنوان پیام پشتیبانی در گفتگوی تیکت ثبت و به کاربر اطلاع داده می‌شود.
                </Typography>
              )}
            </Stack>
          </DialogContent>
          <DialogActions sx={{ px: 3, pb: 2 }}>
            <Button onClick={closeStatusDialog} disabled={submitting}>
              انصراف
            </Button>
            <Button
              type="submit"
              variant="contained"
              color={pendingTarget === 'REJECTED' ? 'error' : 'primary'}
              disabled={submitting}
            >
              {submitting ? 'در حال ثبت...' : dialogMeta?.confirmLabel || 'تأیید'}
            </Button>
          </DialogActions>
        </Box>
      </Dialog>
    </Stack>
  );
}

function statusLabel(status: TicketStatus): string {
  switch (status) {
    case 'OPEN':
      return 'باز';
    case 'IN_REVIEW':
      return 'در حال بررسی';
    case 'RESOLVED':
      return 'حل‌شده';
    case 'REJECTED':
      return 'رد‌شده';
    default:
      return String(status);
  }
}

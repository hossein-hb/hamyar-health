import React, { useCallback, useEffect, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Divider,
  FormControl,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  TextField,
  Typography
} from '@mui/material';
import {
  AssignmentReturn as RefundIcon,
  CheckCircle as ApproveIcon,
  Cancel as RejectIcon,
  Visibility as ViewIcon,
  TaskAlt as CompleteIcon,
  Refresh as RefreshIcon
} from '@mui/icons-material';
import {
  refundService,
  type AdminRefundRequest,
  type AdminRefundRequestDetail,
  type RefundRequestEventItem
} from '../../services/refundService';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import SimplePagination from '../../components/common/SimplePagination';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatPersianPlainNumber } from '../../utils/text';
import { formatDateTime, formatToman } from '../tickets/ticketLabels';
import {
  refundExecutionModeLabel,
  refundRequestStatusColor,
  refundRequestStatusLabel
} from '../../utils/refundStatus';

const PAGE_SIZE = 10;
const STATUS_OPTIONS = [
  'PENDING_REVIEW',
  'APPROVED',
  'PROCESSING',
  'SUCCEEDED',
  'FAILED',
  'EXHAUSTED',
  'MANUAL_PROCESSING',
  'REJECTED'
];

const PAYMENT_STATUS_LABELS: Record<string, string> = {
  PENDING: 'در انتظار',
  APPROVED: 'تأییدشده',
  REJECTED: 'ردشده',
  CANCELED: 'لغوشده',
  EXPIRED: 'منقضی',
  PARTIALLY_REFUNDED: 'بازپرداخت جزئی',
  REFUNDED: 'بازپرداخت‌شده'
};

const REFUND_STATUS_LABELS: Record<string, string> = {
  PENDING: 'در انتظار',
  PROCESSING: 'در حال پردازش',
  SUCCEEDED: 'موفق',
  FAILED: 'ناموفق',
  EXHAUSTED: 'پایان تلاش‌ها'
};

function InfoRow({ label, value }: { label: string; value: React.ReactNode }) {
  return (
    <Box
      sx={{
        display: 'grid',
        gridTemplateColumns: { xs: '1fr', sm: '160px 1fr' },
        gap: 0.5,
        py: 0.5
      }}
    >
      <Typography variant="caption" color="text.secondary">
        {label}
      </Typography>
      <Typography variant="body2" sx={{ wordBreak: 'break-word' }}>
        {value ?? '—'}
      </Typography>
    </Box>
  );
}

function actorLabel(actorLabelValue: string): string {
  if (actorLabelValue === 'SYSTEM') return 'سامانه';
  const [role, id] = actorLabelValue.split(':');
  const roleLabel =
    role === 'PATIENT' ? 'بیمار' : role === 'DOCTOR' ? 'پزشک' : role === 'ADMIN' ? 'مدیر' : role;
  return id ? `${roleLabel} #${formatPersianPlainNumber(Number(id))}` : actorLabelValue;
}

export default function AdminRefundRequestsPage() {
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);
  const [requests, setRequests] = useState<AdminRefundRequest[]>([]);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  const [detailOpen, setDetailOpen] = useState(false);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState('');
  const [detail, setDetail] = useState<AdminRefundRequestDetail | null>(null);

  const [decisionMode, setDecisionMode] = useState<'approve' | 'reject' | null>(null);
  const [decisionReason, setDecisionReason] = useState('');
  const [decisionError, setDecisionError] = useState('');
  const [actionLoading, setActionLoading] = useState(false);

  const [manualOpen, setManualOpen] = useState(false);
  const [manualReference, setManualReference] = useState('');
  const [manualNote, setManualNote] = useState('');
  const [manualError, setManualError] = useState('');

  const loadList = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const result = await refundService.adminList({
        status: statusFilter || undefined,
        page,
        size: PAGE_SIZE
      });
      setRequests(Array.isArray(result?.content) ? (result.content as AdminRefundRequest[]) : []);
      setTotalPages(result?.totalPages ?? 0);
      setTotalElements(result?.totalElements ?? 0);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در دریافت درخواست‌های استرداد.'));
    } finally {
      setLoading(false);
    }
  }, [page, statusFilter]);

  useEffect(() => {
    void loadList();
  }, [loadList, reloadKey]);

  const loadDetail = useCallback(async (id: number) => {
    setDetailLoading(true);
    setDetailError('');
    try {
      const result = await refundService.adminGet(id);
      setDetail(result);
    } catch (err: unknown) {
      setDetailError(extractErrorMessage(err, 'خطا در دریافت جزئیات درخواست استرداد.'));
    } finally {
      setDetailLoading(false);
    }
  }, []);

  const openDetail = (id: number) => {
    setDetail(null);
    setDetailError('');
    setDetailOpen(true);
    void loadDetail(id);
  };

  const refreshAll = async (id?: number) => {
    setReloadKey((value) => value + 1);
    if (id !== undefined) {
      await loadDetail(id);
    }
  };

  const openDecision = (mode: 'approve' | 'reject') => {
    setDecisionMode(mode);
    setDecisionReason('');
    setDecisionError('');
  };

  const submitDecision = async () => {
    if (!detail || !decisionMode || actionLoading) return;
    const reason = decisionReason.trim();
    if (!reason) {
      setDecisionError('ثبت دلیل تصمیم الزامی است.');
      return;
    }
    if (reason.length > 500) {
      setDecisionError('دلیل تصمیم حداکثر ۵۰۰ نویسه است.');
      return;
    }
    setActionLoading(true);
    setDecisionError('');
    try {
      if (decisionMode === 'approve') {
        await refundService.adminApprove(detail.request.id, reason);
        setSuccess(
          'درخواست استرداد تأیید شد. وضعیت پردازش بر اساس روش بازپرداخت به‌روزرسانی شد.'
        );
      } else {
        await refundService.adminReject(detail.request.id, reason);
        setSuccess('درخواست استرداد رد شد و تصمیم در سابقه ثبت گردید.');
      }
      setDecisionMode(null);
      await refreshAll(detail.request.id);
    } catch (err: unknown) {
      setDecisionError(extractErrorMessage(err, 'ثبت تصمیم ناموفق بود.'));
    } finally {
      setActionLoading(false);
    }
  };

  const openManual = () => {
    setManualReference('');
    setManualNote('');
    setManualError('');
    setManualOpen(true);
  };

  const submitManual = async () => {
    if (!detail || actionLoading) return;
    const reference = manualReference.trim();
    if (!reference) {
      setManualError('شناسه مرجع پرداخت دستی را وارد کنید.');
      return;
    }
    if (reference.length > 120) {
      setManualError('شناسه مرجع حداکثر ۱۲۰ نویسه است.');
      return;
    }
    setActionLoading(true);
    setManualError('');
    try {
      await refundService.adminCompleteManual(detail.request.id, reference, manualNote.trim());
      setSuccess('تکمیل بازپرداخت دستی با مرجع ثبت‌شده تأیید شد.');
      setManualOpen(false);
      await refreshAll(detail.request.id);
    } catch (err: unknown) {
      setManualError(extractErrorMessage(err, 'ثبت تکمیل بازپرداخت دستی ناموفق بود.'));
    } finally {
      setActionLoading(false);
    }
  };

  const currentRequest = detail?.request;
  const events: RefundRequestEventItem[] = detail?.events ?? [];

  return (
    <Stack spacing={3}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
          درخواست‌های استرداد وجه
        </Typography>
        <Typography variant="body2" color="text.secondary">
          بررسی درخواست‌های بیماران، مشاهده پرداخت و نوبت اصلی، تصمیم تأیید یا رد و ثبت تکمیل
          بازپرداخت دستی
        </Typography>
      </Box>

      {success && (
        <Alert severity="success" role="status" onClose={() => setSuccess('')}>
          {success}
        </Alert>
      )}

      <Card>
        <CardContent>
          <Stack
            direction={{ xs: 'column', sm: 'row' }}
            spacing={2}
            sx={{ alignItems: { sm: 'center' }, justifyContent: 'space-between' }}
          >
            <FormControl sx={{ minWidth: 240 }} size="small">
              <InputLabel id="admin-refund-status-label">وضعیت درخواست</InputLabel>
              <Select
                labelId="admin-refund-status-label"
                label="وضعیت درخواست"
                value={statusFilter}
                onChange={(event) => {
                  setStatusFilter(String(event.target.value));
                  setPage(0);
                }}
              >
                <MenuItem value="">همه وضعیت‌ها</MenuItem>
                {STATUS_OPTIONS.map((status) => (
                  <MenuItem key={status} value={status}>
                    {refundRequestStatusLabel(status)}
                  </MenuItem>
                ))}
              </Select>
            </FormControl>
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
              <Typography variant="caption" color="text.secondary">
                {formatPersianPlainNumber(totalElements)} درخواست
              </Typography>
              <Button
                variant="outlined"
                size="small"
                startIcon={<RefreshIcon />}
                onClick={() => setReloadKey((value) => value + 1)}
              >
                به‌روزرسانی
              </Button>
            </Stack>
          </Stack>
        </CardContent>
      </Card>

      {error && !loading ? (
        <ErrorState message={error} onRetry={() => setReloadKey((value) => value + 1)} />
      ) : loading ? (
        <LoadingState message="در حال دریافت درخواست‌های استرداد..." />
      ) : requests.length === 0 ? (
        <EmptyState
          title="درخواست استردادی با این وضعیت یافت نشد"
          description="درخواست‌های ثبت‌شده بیماران اینجا نمایش داده می‌شوند."
        />
      ) : (
        <Stack spacing={2}>
          {requests.map((request) => (
            <Card key={request.id} data-testid={`admin-refund-request-${request.id}`}>
              <CardContent>
                <Stack
                  direction={{ xs: 'column', md: 'row' }}
                  spacing={2}
                  sx={{ justifyContent: 'space-between', alignItems: { md: 'flex-start' } }}
                >
                  <Stack spacing={0.75}>
                    <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
                      <RefundIcon color="primary" fontSize="small" />
                      <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                        درخواست #{formatPersianPlainNumber(request.id)} —{' '}
                        {formatToman(request.amount)}
                      </Typography>
                      <Chip
                        size="small"
                        label={refundRequestStatusLabel(request.status)}
                        color={refundRequestStatusColor(request.status)}
                      />
                    </Stack>
                    <Typography variant="body2" color="text.secondary">
                      بیمار: {request.requesterName || '—'}
                      {request.requesterEmail ? ` (${request.requesterEmail})` : ''} — شناسه{' '}
                      {formatPersianPlainNumber(request.requesterId)}
                    </Typography>
                    <Typography variant="body2" color="text.secondary">
                      پرداخت #{formatPersianPlainNumber(request.paymentId)}
                      {request.appointmentId
                        ? ` — نوبت #${formatPersianPlainNumber(request.appointmentId)}`
                        : ''}
                      {request.doctorName ? ` — پزشک: ${request.doctorName}` : ''}
                      {` — ثبت: ${formatDateTime(request.createdAt)}`}
                    </Typography>
                    <Typography variant="body2">دلیل بیمار: {request.reason}</Typography>
                    {request.statusMessage && (
                      <Typography variant="caption" color="text.secondary">
                        {request.statusMessage}
                      </Typography>
                    )}
                  </Stack>
                  <Button
                    variant="contained"
                    size="small"
                    startIcon={<ViewIcon />}
                    onClick={() => openDetail(request.id)}
                    sx={{ alignSelf: { xs: 'flex-start', md: 'center' }, minWidth: 150 }}
                  >
                    مشاهده و بررسی
                  </Button>
                </Stack>
              </CardContent>
            </Card>
          ))}
          <SimplePagination
            page={page}
            totalPages={totalPages}
            onChange={setPage}
            disabled={loading}
            ariaLabel="صفحه‌بندی درخواست‌های استرداد"
          />
        </Stack>
      )}

      <Dialog open={detailOpen} onClose={() => setDetailOpen(false)} maxWidth="md" fullWidth>
        <DialogTitle>
          {currentRequest
            ? `جزئیات درخواست استرداد #${formatPersianPlainNumber(currentRequest.id)}`
            : 'جزئیات درخواست استرداد'}
        </DialogTitle>
        <DialogContent dividers>
          {detailLoading ? (
            <LoadingState message="در حال دریافت جزئیات درخواست..." />
          ) : detailError ? (
            <ErrorState
              message={detailError}
              onRetry={() => currentRequest && void loadDetail(currentRequest.id)}
            />
          ) : currentRequest ? (
            <Stack spacing={2.5}>
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
                <Chip
                  label={refundRequestStatusLabel(currentRequest.status)}
                  color={refundRequestStatusColor(currentRequest.status)}
                />
                {currentRequest.executionMode && (
                  <Chip
                    variant="outlined"
                    label={`روش پردازش: ${refundExecutionModeLabel(currentRequest.executionMode)}`}
                  />
                )}
              </Stack>

              {currentRequest.statusMessage && (
                <Alert severity="info">{currentRequest.statusMessage}</Alert>
              )}

              <Box>
                <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                  درخواست و تصمیم
                </Typography>
                <InfoRow label="مبلغ درخواستی" value={formatToman(currentRequest.amount)} />
                <InfoRow label="دلیل بیمار" value={currentRequest.reason} />
                <InfoRow
                  label="ثبت‌کننده"
                  value={`${currentRequest.requesterName || '—'} — شناسه ${formatPersianPlainNumber(
                    currentRequest.requesterId
                  )}`}
                />
                <InfoRow label="زمان ثبت" value={formatDateTime(currentRequest.createdAt)} />
                <InfoRow
                  label="بررسی‌کننده"
                  value={
                    currentRequest.reviewerName
                      ? `${currentRequest.reviewerName}${
                          currentRequest.reviewerId
                            ? ` — شناسه ${formatPersianPlainNumber(currentRequest.reviewerId)}`
                            : ''
                        }`
                      : '—'
                  }
                />
                <InfoRow label="دلیل تصمیم" value={currentRequest.decisionReason || '—'} />
                <InfoRow label="زمان تصمیم" value={formatDateTime(currentRequest.decidedAt)} />
                <InfoRow
                  label="تکمیل نهایی"
                  value={formatDateTime(currentRequest.completedAt)}
                />
              </Box>

              <Divider flexItem />

              <Box>
                <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                  پرداخت اصلی و نوبت
                </Typography>
                <InfoRow
                  label="شناسه پرداخت"
                  value={`#${formatPersianPlainNumber(currentRequest.paymentId)}`}
                />
                <InfoRow
                  label="وضعیت پرداخت"
                  value={
                    currentRequest.paymentStatus
                      ? PAYMENT_STATUS_LABELS[currentRequest.paymentStatus] ||
                        currentRequest.paymentStatus
                      : '—'
                  }
                />
                <InfoRow
                  label="مبلغ پرداخت"
                  value={formatToman(currentRequest.paymentAmount)}
                />
                <InfoRow
                  label="مبلغ وصول‌شده"
                  value={formatToman(currentRequest.capturedAmount)}
                />
                <InfoRow
                  label="بازپرداخت‌شده"
                  value={formatToman(currentRequest.amountRefunded)}
                />
                <InfoRow
                  label="رزرو بازپرداخت"
                  value={formatToman(currentRequest.refundReservedAmount)}
                />
                <InfoRow
                  label="مبلغ قابل استرداد"
                  value={formatToman(currentRequest.refundableAmount)}
                />
                <InfoRow
                  label="منبع پرداخت"
                  value={
                    currentRequest.fundingSource === 'WALLET'
                      ? 'کیف پول داخلی'
                      : currentRequest.fundingSource === 'GATEWAY'
                      ? 'درگاه پرداخت'
                      : '—'
                  }
                />
                <InfoRow
                  label="درگاه و مرجع"
                  value={`${currentRequest.paymentGateway || '—'}${
                    currentRequest.paymentGatewayReference
                      ? ` — ${currentRequest.paymentGatewayReference}`
                      : ''
                  }`}
                />
                <InfoRow
                  label="نوبت"
                  value={
                    currentRequest.appointmentId
                      ? `#${formatPersianPlainNumber(currentRequest.appointmentId)} — ${
                          currentRequest.appointmentStatus || 'بدون وضعیت'
                        }`
                      : '—'
                  }
                />
                <InfoRow
                  label="پزشک"
                  value={
                    currentRequest.doctorName
                      ? `${currentRequest.doctorName}${
                          currentRequest.doctorId
                            ? ` — شناسه ${formatPersianPlainNumber(currentRequest.doctorId)}`
                            : ''
                        }`
                      : '—'
                  }
                />
              </Box>

              <Divider flexItem />

              <Box>
                <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                  اجرای بازپرداخت
                </Typography>
                <InfoRow
                  label="شناسه بازپرداخت"
                  value={
                    currentRequest.refundId
                      ? `#${formatPersianPlainNumber(currentRequest.refundId)}`
                      : '—'
                  }
                />
                <InfoRow
                  label="وضعیت بازپرداخت"
                  value={
                    currentRequest.refundStatus
                      ? REFUND_STATUS_LABELS[currentRequest.refundStatus] ||
                        currentRequest.refundStatus
                      : '—'
                  }
                />
                <InfoRow
                  label="مرجع درگاه/بانک"
                  value={currentRequest.providerReference || '—'}
                />
                {currentRequest.failureCode && (
                  <InfoRow
                    label="خطای درگاه"
                    value={`${currentRequest.failureCode}${
                      currentRequest.failureMessage ? ` — ${currentRequest.failureMessage}` : ''
                    }`}
                  />
                )}
              </Box>

              <Divider flexItem />

              <Box>
                <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                  سابقه تغییر وضعیت
                </Typography>
                {events.length === 0 ? (
                  <Typography variant="body2" color="text.secondary">
                    رویدادی ثبت نشده است.
                  </Typography>
                ) : (
                  <Stack spacing={1}>
                    {events.map((event) => (
                      <Box
                        key={event.id}
                        data-testid={`refund-event-${event.id}`}
                        sx={{
                          border: '1px solid',
                          borderColor: 'divider',
                          borderRadius: 2,
                          p: 1.5
                        }}
                      >
                        <Typography variant="body2" sx={{ fontWeight: 700 }}>
                          {event.fromStatus
                            ? `${refundRequestStatusLabel(event.fromStatus)} ← ${refundRequestStatusLabel(
                                event.toStatus
                              )}`
                            : refundRequestStatusLabel(event.toStatus)}
                        </Typography>
                        <Typography variant="caption" color="text.secondary" component="div">
                          {actorLabel(event.actorLabel)} — {formatDateTime(event.createdAt)}
                        </Typography>
                        {event.reason && (
                          <Typography variant="caption" color="text.secondary" component="div">
                            دلیل: {event.reason}
                          </Typography>
                        )}
                      </Box>
                    ))}
                  </Stack>
                )}
              </Box>
            </Stack>
          ) : null}
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2, flexWrap: 'wrap', gap: 1 }}>
          {currentRequest?.status === 'PENDING_REVIEW' && (
            <>
              <Button
                variant="contained"
                color="success"
                startIcon={<ApproveIcon />}
                onClick={() => openDecision('approve')}
                disabled={actionLoading}
              >
                تأیید درخواست
              </Button>
              <Button
                variant="contained"
                color="error"
                startIcon={<RejectIcon />}
                onClick={() => openDecision('reject')}
                disabled={actionLoading}
              >
                رد درخواست
              </Button>
            </>
          )}
          {currentRequest?.status === 'MANUAL_PROCESSING' && (
            <Button
              variant="contained"
              color="primary"
              startIcon={<CompleteIcon />}
              onClick={openManual}
              disabled={actionLoading}
            >
              ثبت تکمیل بازپرداخت دستی
            </Button>
          )}
          <Button onClick={() => setDetailOpen(false)}>بستن</Button>
        </DialogActions>
      </Dialog>

      <Dialog open={decisionMode !== null} onClose={() => setDecisionMode(null)} maxWidth="xs" fullWidth>
        <DialogTitle>
          {decisionMode === 'approve' ? 'تأیید درخواست استرداد' : 'رد درخواست استرداد'}
        </DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {decisionError && <Alert severity="error">{decisionError}</Alert>}
            <Typography variant="body2" color="text.secondary">
              {decisionMode === 'approve'
                ? 'پس از تأیید، مبلغ بر اساس روش پرداخت (کیف پول، درگاه پشتیبانی‌شده یا پردازش دستی) اجرا می‌شود.'
                : 'رد درخواست هیچ مبلغی را جابه‌جا نمی‌کند و در سابقه ممیزی ثبت می‌شود.'}
            </Typography>
            <TextField
              label="دلیل تصمیم"
              value={decisionReason}
              onChange={(event) => setDecisionReason(event.target.value)}
              multiline
              minRows={2}
              required
              fullWidth
              slotProps={{ htmlInput: { maxLength: 500 } }}
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDecisionMode(null)} disabled={actionLoading}>
            انصراف
          </Button>
          <Button
            variant="contained"
            color={decisionMode === 'approve' ? 'success' : 'error'}
            onClick={() => void submitDecision()}
            disabled={actionLoading}
          >
            {actionLoading
              ? 'در حال ثبت...'
              : decisionMode === 'approve'
              ? 'ثبت تأیید'
              : 'ثبت رد'}
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog open={manualOpen} onClose={() => setManualOpen(false)} maxWidth="xs" fullWidth>
        <DialogTitle>ثبت تکمیل بازپرداخت دستی</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {manualError && <Alert severity="error">{manualError}</Alert>}
            <Typography variant="body2" color="text.secondary">
              این گزینه را فقط زمانی ثبت کنید که بازپرداخت آفلاین به بیمار انجام شده و مرجع واقعی آن
              را دارید. ثبت مرجع، رزرو مبلغ را نهایی و وضعیت درخواست را تکمیل می‌کند.
            </Typography>
            <TextField
              label="شناسه مرجع بازپرداخت دستی"
              value={manualReference}
              onChange={(event) => setManualReference(event.target.value)}
              required
              fullWidth
              slotProps={{ htmlInput: { maxLength: 120, dir: 'ltr' } }}
            />
            <TextField
              label="توضیح (اختیاری)"
              value={manualNote}
              onChange={(event) => setManualNote(event.target.value)}
              multiline
              minRows={2}
              fullWidth
              slotProps={{ htmlInput: { maxLength: 500 } }}
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setManualOpen(false)} disabled={actionLoading}>
            انصراف
          </Button>
          <Button
            variant="contained"
            onClick={() => void submitManual()}
            disabled={actionLoading}
          >
            {actionLoading ? 'در حال ثبت...' : 'ثبت تکمیل'}
          </Button>
        </DialogActions>
      </Dialog>
    </Stack>
  );
}

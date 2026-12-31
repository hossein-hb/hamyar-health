import React, { useCallback, useEffect, useState } from 'react';
import {
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  Grid,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography
} from '@mui/material';
import {
  ReceiptLong as PaymentsIcon,
  AccountBalanceWallet as WalletIcon,
  Payment as PaymentIcon,
  CheckCircle as ApprovedIcon
} from '@mui/icons-material';
import DashboardHero from '../../components/common/DashboardHero';
import SimplePagination from '../../components/common/SimplePagination';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import {
  paymentService,
  PaymentLogResponse,
  PaymentResponse
} from '../../services/paymentService';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatDateTime, formatToman } from '../tickets/ticketLabels';
import { formatPersianPlainNumber } from '../../utils/text';

const PAGE_SIZE = 10;

const STATUS_OPTIONS = [
  'PENDING',
  'APPROVED',
  'REJECTED',
  'CANCELED',
  'EXPIRED',
  'PARTIALLY_REFUNDED',
  'REFUNDED'
] as const;

const STATUS_LABELS: Record<string, string> = {
  PENDING: 'در انتظار',
  APPROVED: 'تأییدشده',
  REJECTED: 'ردشده',
  CANCELED: 'لغوشده',
  EXPIRED: 'منقضی',
  PARTIALLY_REFUNDED: 'بازپرداخت جزئی',
  REFUNDED: 'بازپرداخت‌شده'
};

const STATUS_COLORS: Record<string, 'warning' | 'success' | 'error' | 'default' | 'info'> = {
  PENDING: 'warning',
  APPROVED: 'success',
  REJECTED: 'error',
  CANCELED: 'default',
  EXPIRED: 'default',
  PARTIALLY_REFUNDED: 'info',
  REFUNDED: 'info'
};

const PURPOSE_LABELS: Record<string, string> = {
  WALLET_TOP_UP: 'شارژ کیف پول',
  APPOINTMENT: 'پرداخت نوبت'
};

const GATEWAY_LABELS: Record<string, string> = {
  ZARINPAL: 'زرین‌پال',
  SANDBOX: 'درگاه آزمایشی',
  SIMULATED: 'شبیه‌سازی‌شده',
  WALLET: 'کیف پول',
  MOCK: 'درگاه آزمایشی'
};

const EVENT_LABELS: Record<string, string> = {
  INITIATED: 'آغاز پرداخت',
  CALLBACK_RECEIVED: 'دریافت پاسخ درگاه',
  VERIFIED: 'تأیید تراکنش',
  APPROVED: 'تأیید پرداخت',
  REJECTED: 'رد پرداخت',
  CANCELED: 'لغو پرداخت',
  EXPIRED: 'انقضای پرداخت',
  REFUND_REQUESTED: 'درخواست بازپرداخت',
  REFUND_COMPLETED: 'تکمیل بازپرداخت'
};

function gatewayLabel(gateway?: string | null): string {
  if (!gateway) return '—';
  return GATEWAY_LABELS[gateway.toUpperCase()] || gateway;
}

function eventLabel(event?: string | null): string {
  if (!event) return '—';
  return EVENT_LABELS[event.toUpperCase()] || event;
}

function statusLabel(status?: string | null): string {
  if (!status) return '—';
  return STATUS_LABELS[status] || status;
}

export default function AdminPaymentsPage() {
  const [status, setStatus] = useState('');
  const [page, setPage] = useState(0);
  const [payments, setPayments] = useState<PaymentResponse[]>([]);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [logsOpen, setLogsOpen] = useState(false);
  const [logsPayment, setLogsPayment] = useState<PaymentResponse | null>(null);
  const [logs, setLogs] = useState<PaymentLogResponse[]>([]);
  const [logsLoading, setLogsLoading] = useState(false);
  const [logsError, setLogsError] = useState('');

  const loadPayments = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await paymentService.adminListPayments({
        status: status || undefined,
        page,
        size: PAGE_SIZE
      });
      setPayments(Array.isArray(res?.content) ? res.content : []);
      setTotalPages(res?.totalPages ?? 0);
      setTotalElements(res?.totalElements ?? 0);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در بارگذاری پرداخت‌ها.'));
    } finally {
      setLoading(false);
    }
  }, [status, page]);

  useEffect(() => {
    loadPayments();
  }, [loadPayments]);

  const openLogs = async (payment: PaymentResponse) => {
    setLogsPayment(payment);
    setLogsOpen(true);
    setLogs([]);
    setLogsError('');
    setLogsLoading(true);
    try {
      const res = await paymentService.adminListPaymentLogs(payment.id, { size: 50 });
      setLogs(Array.isArray(res?.content) ? res.content : []);
    } catch (err: unknown) {
      setLogsError(extractErrorMessage(err, 'خطا در دریافت رویدادهای پرداخت.'));
    } finally {
      setLogsLoading(false);
    }
  };

  const approvedCount = payments.filter((p) => p.status === 'APPROVED').length;
  const pendingCount = payments.filter((p) => p.status === 'PENDING').length;

  return (
    <Stack spacing={3}>
      <DashboardHero
        title="مدیریت پرداخت‌ها"
        subtitle="مشاهده همه پرداخت‌ها، وضعیت تراکنش‌ها و رویدادهای درگاه پرداخت"
        icon={<PaymentsIcon />}
        gradient="linear-gradient(135deg, #1E40AF 0%, #1D4ED8 45%, #0F766E 100%)"
      />

      <Grid container spacing={2}>
        {[
          { label: 'کل پرداخت‌ها', value: totalElements, icon: <PaymentIcon color="primary" /> },
          { label: 'در این صفحه', value: payments.length, icon: <PaymentsIcon color="secondary" /> },
          { label: 'تأییدشده در این صفحه', value: approvedCount, icon: <ApprovedIcon color="success" /> },
          { label: 'در انتظار در این صفحه', value: pendingCount, icon: <WalletIcon color="warning" /> }
        ].map((card) => (
          <Grid key={card.label} size={{ xs: 6, md: 3 }}>
            <Card sx={{ height: '100%' }}>
              <CardContent sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
                {card.icon}
                <Box>
                  <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                    {card.label}
                  </Typography>
                  <Typography variant="h5" sx={{ fontWeight: 800 }}>
                    {formatPersianPlainNumber(card.value)}
                  </Typography>
                </Box>
              </CardContent>
            </Card>
          </Grid>
        ))}
      </Grid>

      <Card>
        <CardContent>
          <Stack spacing={2}>
            <Grid container spacing={2} sx={{ alignItems: 'center' }}>
              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <FormControl fullWidth size="small">
                  <InputLabel id="admin-payments-status-label">وضعیت پرداخت</InputLabel>
                  <Select
                    labelId="admin-payments-status-label"
                    label="وضعیت پرداخت"
                    value={status}
                    onChange={(event) => {
                      setStatus(event.target.value);
                      setPage(0);
                    }}
                  >
                    <MenuItem value="">همه وضعیت‌ها</MenuItem>
                    {STATUS_OPTIONS.map((value) => (
                      <MenuItem key={value} value={value}>
                        {STATUS_LABELS[value]}
                      </MenuItem>
                    ))}
                  </Select>
                </FormControl>
              </Grid>
            </Grid>

            {error && <ErrorState message={error} onRetry={loadPayments} />}
            {loading ? (
              <LoadingState />
            ) : payments.length === 0 ? (
              <EmptyState title="پرداختی در این وضعیت یافت نشد" />
            ) : (
              <>
                <TableContainer>
                  <Table size="small" aria-label="فهرست پرداخت‌ها">
                    <TableHead>
                      <TableRow>
                        <TableCell>شناسه</TableCell>
                        <TableCell>کاربر</TableCell>
                        <TableCell>مبلغ</TableCell>
                        <TableCell>بابت</TableCell>
                        <TableCell>وضعیت</TableCell>
                        <TableCell>درگاه</TableCell>
                        <TableCell>تاریخ ثبت</TableCell>
                        <TableCell>رویدادها</TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {payments.map((p) => (
                        <TableRow key={p.id} hover>
                          <TableCell>#{formatPersianPlainNumber(p.id)}</TableCell>
                          <TableCell>
                            {p.userId ? formatPersianPlainNumber(p.userId) : '—'}
                          </TableCell>
                          <TableCell sx={{ fontWeight: 700 }}>{formatToman(p.amount)}</TableCell>
                          <TableCell>{p.purpose ? PURPOSE_LABELS[p.purpose] || p.purpose : '—'}</TableCell>
                          <TableCell>
                            <Chip
                              size="small"
                              label={statusLabel(p.status)}
                              color={STATUS_COLORS[p.status] ?? 'default'}
                            />
                          </TableCell>
                          <TableCell>{gatewayLabel(p.gateway)}</TableCell>
                          <TableCell>{formatDateTime(p.createdAt)}</TableCell>
                          <TableCell>
                            <Button size="small" variant="outlined" onClick={() => openLogs(p)}>
                              مشاهده رویدادها
                            </Button>
                          </TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </TableContainer>
                <SimplePagination
                  page={page}
                  totalPages={totalPages}
                  onChange={setPage}
                  disabled={loading}
                  ariaLabel="صفحه‌بندی پرداخت‌ها"
                />
              </>
            )}
          </Stack>
        </CardContent>
      </Card>

      <Dialog open={logsOpen} onClose={() => setLogsOpen(false)} maxWidth="md" fullWidth>
        <DialogTitle>
          رویدادهای پرداخت #{logsPayment ? formatPersianPlainNumber(logsPayment.id) : ''}
        </DialogTitle>
        <DialogContent dividers>
          {logsPayment && (
            <Stack spacing={1} sx={{ mb: 2 }}>
              <Typography variant="body2">
                مبلغ: {formatToman(logsPayment.amount)} — وضعیت: {statusLabel(logsPayment.status)}
              </Typography>
              {logsPayment.gatewayReference && (
                <Typography variant="caption" color="text.secondary" sx={{ wordBreak: 'break-all' }}>
                  شناسه درگاه: {logsPayment.gatewayReference}
                </Typography>
              )}
            </Stack>
          )}
          {logsError && <ErrorState message={logsError} />}
          {logsLoading ? (
            <LoadingState />
          ) : logs.length === 0 ? (
            <EmptyState title="رویدادی ثبت نشده است" />
          ) : (
            <Stack spacing={1.5}>
              {logs.map((log) => (
                <Box
                  key={log.id}
                  sx={{ p: 1.5, borderRadius: 2, border: '1px solid', borderColor: 'divider' }}
                >
                  <Stack
                    direction="row"
                    spacing={1}
                    sx={{ alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap' }}
                  >
                    <Chip size="small" label={eventLabel(log.event)} color="info" variant="outlined" />
                    <Typography variant="caption" color="text.secondary">
                      {formatDateTime(log.createdAt)}
                    </Typography>
                  </Stack>
                  {log.message && (
                    <Typography variant="body2" sx={{ mt: 1 }}>
                      {log.message}
                    </Typography>
                  )}
                  {log.actor && (
                    <Typography variant="caption" color="text.secondary">
                      ثبت‌کننده: {log.actor}
                    </Typography>
                  )}
                </Box>
              ))}
            </Stack>
          )}
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button onClick={() => setLogsOpen(false)}>بستن</Button>
        </DialogActions>
      </Dialog>
    </Stack>
  );
}

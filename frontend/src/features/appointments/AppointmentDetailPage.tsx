import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Divider,
  Stack,
  Typography
} from '@mui/material';
import {
  AccountBalanceWallet as WalletIcon,
  ArrowBack as BackIcon,
  Cancel as CancelIcon,
  EventAvailable as EventIcon,
  Payment as PaymentIcon
} from '@mui/icons-material';
import { appointmentService, type AppointmentDetail } from '../../services/appointmentService';
import type { UserRole } from '../../types/auth';
import { paymentService } from '../../services/paymentService';
import { walletService, type WalletResponse } from '../../services/walletService';
import {
  ConfirmDialog,
  ErrorState,
  LoadingState
} from '../../components/common/StateFeedback';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatDateTime, formatToman } from '../tickets/ticketLabels';
import {
  appointmentSessionTypeLabel,
  appointmentStatusColor,
  appointmentStatusLabel,
  currencyLabel,
  formatCountdown
} from './appointmentLabels';
import { isDeadlinePassed, usePaymentCountdown } from './usePaymentCountdown';
import ReviewForm from '../reviews/ReviewForm';

interface AppointmentDetailPageProps {
  appointmentId: number;
  role?: UserRole;
  onNavigate?: (screenId: string, params?: Record<string, unknown>) => void;
}

const isInsufficientBalance = (err: unknown, message: string): boolean => {
  const record = err as { code?: string } | null;
  return record?.code === 'BIZ-010' || message.includes('موجودی کیف پول');
};

const isExpiredError = (err: unknown, message: string): boolean => {
  const record = err as { status?: number; code?: string } | null;
  const conflict = record?.status === 409 || record?.code === 'BIZ-004';
  return conflict && (message.includes('مهلت پرداخت') || message.includes('منقضی'));
};

export default function AppointmentDetailPage({
  appointmentId,
  role,
  onNavigate
}: AppointmentDetailPageProps) {
  const [appointment, setAppointment] = useState<AppointmentDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [wallet, setWallet] = useState<WalletResponse | null>(null);
  const [walletError, setWalletError] = useState('');
  const [actionError, setActionError] = useState('');
  const [success, setSuccess] = useState('');
  const [insufficientBalance, setInsufficientBalance] = useState(false);
  const [localExpired, setLocalExpired] = useState(false);
  const [paying, setPaying] = useState(false);
  const payingRef = useRef(false);
  const [cancelling, setCancelling] = useState(false);
  const [cancelDialogOpen, setCancelDialogOpen] = useState(false);
  const mountedRef = useRef(true);
  const retryTimerRef = useRef<number | null>(null);

  const clearRetryTimer = useCallback(() => {
    if (retryTimerRef.current !== null) {
      window.clearTimeout(retryTimerRef.current);
      retryTimerRef.current = null;
    }
  }, []);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      clearRetryTimer();
    };
  }, [clearRetryTimer]);

  const loadAppointment = useCallback(
    async (options: { silent?: boolean } = {}): Promise<AppointmentDetail | null> => {
      if (!options.silent) {
        setLoading(true);
        setError('');
      }
      try {
        const data = await appointmentService.getAppointment(appointmentId);
        if (!mountedRef.current) return null;
        setAppointment(data);
        const passed =
          data.status === 'EXPIRED' ||
          (data.status === 'PENDING_PAYMENT' && isDeadlinePassed(data.paymentExpiresAt));
        setLocalExpired(passed);
        return data;
      } catch (err: unknown) {
        if (!mountedRef.current) return null;
        if (!options.silent) {
          setError(extractErrorMessage(err, 'خطا در دریافت جزئیات نوبت.'));
        }
        return null;
      } finally {
        if (!options.silent && mountedRef.current) setLoading(false);
      }
    },
    [appointmentId]
  );

  const loadWallet = useCallback(async () => {
    setWalletError('');
    try {
      const data = await walletService.getWallet();
      if (mountedRef.current) setWallet(data);
    } catch (err: unknown) {
      if (mountedRef.current) {
        setWalletError(extractErrorMessage(err, 'خطا در دریافت موجودی کیف پول.'));
      }
    }
  }, []);

  useEffect(() => {
    clearRetryTimer();
    setAppointment(null);
    setWallet(null);
    setActionError('');
    setSuccess('');
    setInsufficientBalance(false);
    setLocalExpired(false);
    setCancelDialogOpen(false);
    loadAppointment();
    loadWallet();
  }, [appointmentId, clearRetryTimer, loadAppointment, loadWallet]);

  const refreshOnExpiry = useCallback(
    async (attempt: number): Promise<void> => {
      if (!mountedRef.current) return;
      const data = await loadAppointment({ silent: true });
      if (!mountedRef.current) return;
      const stillPending = data?.status === 'PENDING_PAYMENT';
      if ((!data || stillPending) && attempt < 2) {
        clearRetryTimer();
        retryTimerRef.current = window.setTimeout(() => {
          retryTimerRef.current = null;
          void refreshOnExpiry(attempt + 1);
        }, 1500);
      }
    },
    [clearRetryTimer, loadAppointment]
  );

  const handleCountdownExpired = useCallback(() => {
    setLocalExpired(true);
    setActionError('');
    void refreshOnExpiry(0);
  }, [refreshOnExpiry]);

  const countdown = usePaymentCountdown(
    appointment?.status === 'PENDING_PAYMENT' ? appointment.paymentExpiresAt : null,
    handleCountdownExpired
  );

  const isPending = appointment?.status === 'PENDING_PAYMENT';
  const deadlineInvalid = Boolean(isPending && !countdown.valid);
  const deadlinePassed = Boolean(
    localExpired || (isPending && countdown.valid && countdown.expired)
  );

  const handlePayFromWallet = async () => {
    if (!appointment || payingRef.current) return;
    if (
      appointment.status !== 'PENDING_PAYMENT' ||
      !countdown.valid ||
      countdown.expired ||
      localExpired
    ) {
      if (appointment.status === 'PENDING_PAYMENT' && countdown.valid && countdown.expired) {
        void refreshOnExpiry(0);
      }
      return;
    }

    payingRef.current = true;
    setPaying(true);
    setActionError('');
    setSuccess('');
    setInsufficientBalance(false);
    try {
      const payment = await paymentService.payAppointmentFromWallet(appointment.id);
      const [updated, updatedWallet] = await Promise.all([
        appointmentService.getAppointment(appointment.id),
        walletService.getWallet().catch(() => null),
        walletService.listTransactions({ size: 5 }).catch(() => null)
      ]);
      if (!mountedRef.current) return;
      setAppointment(updated);
      if (updatedWallet) setWallet(updatedWallet);
      if (updated.status === 'CONFIRMED') {
        setLocalExpired(false);
        setInsufficientBalance(false);
        setSuccess('پرداخت با موفقیت انجام شد و نوبت تأیید شد.');
      } else if (updated.status === 'EXPIRED') {
        setLocalExpired(true);
        setActionError('مهلت پرداخت این نوبت تمام شده است و امکان پرداخت وجود ندارد.');
      } else {
        setActionError(
          payment?.appointmentStatus === 'CONFIRMED'
            ? 'پرداخت ثبت شد اما وضعیت نوبت هنوز تأیید نشده است. لطفاً دوباره بررسی کنید.'
            : 'پرداخت نوبت هنوز تأیید نشده است. لطفاً وضعیت نوبت را دوباره بررسی کنید.'
        );
        if (updated.status === 'PENDING_PAYMENT' && isDeadlinePassed(updated.paymentExpiresAt)) {
          setLocalExpired(true);
        }
      }
    } catch (err: unknown) {
      if (!mountedRef.current) return;
      const message = extractErrorMessage(err, 'خطا در پرداخت نوبت از کیف پول.');
      setActionError(message);
      if (isInsufficientBalance(err, message)) {
        setInsufficientBalance(true);
      } else if (isExpiredError(err, message)) {
        setLocalExpired(true);
        void refreshOnExpiry(0);
      } else {
        const status = (err as { status?: number } | null)?.status;
        if (status === 409 || status === 404) {
          const refreshed = await loadAppointment({ silent: true });
          if (
            refreshed?.status === 'PENDING_PAYMENT' &&
            isDeadlinePassed(refreshed.paymentExpiresAt)
          ) {
            setLocalExpired(true);
          }
        }
      }
    } finally {
      payingRef.current = false;
      if (mountedRef.current) setPaying(false);
    }
  };

  const handleCancel = async () => {
    if (!appointment || cancelling) return;
    setCancelling(true);
    setActionError('');
    setSuccess('');
    try {
      const updated = await appointmentService.cancelAppointment(appointment.id);
      if (!mountedRef.current) return;
      setAppointment(updated);
      setCancelDialogOpen(false);
      setLocalExpired(false);
      setInsufficientBalance(false);
      setSuccess('نوبت با موفقیت لغو شد.');
      void loadWallet();
    } catch (err: unknown) {
      if (!mountedRef.current) return;
      setCancelDialogOpen(false);
      setActionError(extractErrorMessage(err, 'خطا در لغو نوبت.'));
    } finally {
      if (mountedRef.current) setCancelling(false);
    }
  };

  const goToWallet = () => {
    if (!appointment) return;
    onNavigate?.('wallet', { returnAppointmentId: appointment.id });
  };

  if (loading) {
    return <LoadingState message="در حال دریافت جزئیات نوبت..." />;
  }

  if (error && !appointment) {
    return <ErrorState message={error} onRetry={() => void loadAppointment()} />;
  }

  if (!appointment) {
    return (
      <ErrorState
        message="اطلاعات این نوبت در دسترس نیست."
        onRetry={() => void loadAppointment()}
      />
    );
  }

  const canPay = Boolean(
    isPending && countdown.valid && !deadlinePassed && !paying
  );
  const canCancel =
    (isPending && !deadlinePassed) || appointment.status === 'CONFIRMED';
  const priceConfigured =
    appointment.priceAmount !== null &&
    appointment.priceAmount !== undefined &&
    appointment.priceAmount !== '';

  return (
    <Stack spacing={3} sx={{ maxWidth: 880, mx: 'auto' }}>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, flexWrap: 'wrap' }}>
        <Button
          variant="text"
          startIcon={<BackIcon />}
          onClick={() => onNavigate?.('my-schedule')}
        >
          بازگشت
        </Button>
      </Box>

      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
          جزئیات نوبت
        </Typography>
        <Typography variant="body2" color="text.secondary">
          مشاهده وضعیت، مهلت پرداخت و پرداخت نوبت از کیف پول
        </Typography>
      </Box>

      {success && (
        <Alert severity="success" role="status" onClose={() => setSuccess('')}>
          {success}
        </Alert>
      )}
      {actionError && (
        <Alert severity="error" role="alert" onClose={() => setActionError('')}>
          {actionError}
        </Alert>
      )}

      <Card>
        <CardContent>
          <Stack spacing={2}>
            <Box
              sx={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'flex-start',
                gap: 2,
                flexWrap: 'wrap'
              }}
            >
              <Box>
                <Typography variant="h6" sx={{ fontWeight: 700 }}>
                  {appointment.doctor?.name || appointment.doctorName || `نوبت #${appointment.id}`}
                </Typography>
                {appointment.doctor?.specialty?.name && (
                  <Typography variant="body2" color="text.secondary">
                    {appointment.doctor.specialty.name}
                  </Typography>
                )}
              </Box>
              <Chip
                data-testid="appointment-status"
                label={appointmentStatusLabel(appointment.status)}
                color={appointmentStatusColor(appointment.status)}
              />
            </Box>

            <Divider />

            <Stack spacing={1}>
              <Typography variant="body1">
                تاریخ و ساعت: {formatDateTime(appointment.startAt)}
              </Typography>
              <Typography variant="body1">
                نوع ویزیت: {appointmentSessionTypeLabel(appointment.sessionType)}
              </Typography>
              <Typography variant="body1" data-testid="appointment-price">
                مبلغ نوبت:{' '}
                {priceConfigured
                  ? formatToman(appointment.priceAmount)
                  : 'قیمت برای این نوبت ثبت نشده است'}
              </Typography>
              {appointment.priceCurrency && (
                <Typography variant="caption" color="text.secondary">
                  واحد پول: {currencyLabel(appointment.priceCurrency)}
                </Typography>
              )}
            </Stack>
          </Stack>
        </CardContent>
      </Card>

      {appointment.status === 'PENDING_PAYMENT' && (
        <Card>
          <CardContent>
            <Stack spacing={2}>
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                <PaymentIcon color="primary" />
                <Typography variant="h6" sx={{ fontWeight: 700 }}>
                  پرداخت نوبت
                </Typography>
              </Stack>

              {deadlineInvalid ? (
                <Alert severity="warning" data-testid="payment-deadline-warning">
                  مهلت پرداخت این نوبت نامعتبر یا ناموجود است؛ امکان پرداخت وجود ندارد.
                </Alert>
              ) : (
                <Alert
                  severity={deadlinePassed ? 'error' : 'warning'}
                  data-testid="payment-deadline"
                >
                  <Stack spacing={0.5}>
                    <Typography variant="body2">
                      مهلت پرداخت: {formatDateTime(appointment.paymentExpiresAt)}
                    </Typography>
                    <Typography variant="body1">
                      زمان باقی‌مانده:{' '}
                      <strong data-testid="payment-countdown">
                        {formatCountdown(countdown.remainingSeconds)}
                      </strong>
                    </Typography>
                  </Stack>
                </Alert>
              )}

              {deadlinePassed && (
                <Alert severity="error">
                  مهلت پرداخت این نوبت تمام شده است و امکان پرداخت وجود ندارد؛ وضعیت نوبت از سرور
                  به‌روزرسانی می‌شود.
                </Alert>
              )}

              <Box
                sx={{
                  p: 2,
                  borderRadius: 2,
                  border: '1px solid',
                  borderColor: 'divider',
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  gap: 2,
                  flexWrap: 'wrap'
                }}
              >
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                  <WalletIcon color="primary" />
                  <Box>
                    <Typography variant="body2" color="text.secondary">
                      موجودی کیف پول
                    </Typography>
                    <Typography variant="h6" data-testid="wallet-balance" sx={{ fontWeight: 700 }}>
                      {wallet
                        ? formatToman(wallet.balance)
                        : walletError
                        ? '—'
                        : 'در حال دریافت...'}
                    </Typography>
                    {wallet?.currency && (
                      <Typography variant="caption" color="text.secondary">
                        واحد پول: {currencyLabel(wallet.currency)}
                      </Typography>
                    )}
                  </Box>
                </Stack>
                <Button variant="outlined" onClick={goToWallet}>
                  کیف پول و شارژ
                </Button>
              </Box>

              {walletError && (
                <Alert
                  severity="warning"
                  action={
                    <Button color="inherit" size="small" onClick={() => void loadWallet()}>
                      تلاش مجدد
                    </Button>
                  }
                >
                  {walletError}
                </Alert>
              )}

              {insufficientBalance && (
                <Alert
                  severity="error"
                  role="alert"
                  action={
                    <Button
                      color="inherit"
                      size="small"
                      onClick={goToWallet}
                      data-testid="go-to-wallet"
                    >
                      رفتن به کیف پول و شارژ
                    </Button>
                  }
                >
                  موجودی کیف پول برای این پرداخت کافی نیست. پس از شارژ کیف پول به این صفحه بازگردید.
                </Alert>
              )}

              {!priceConfigured && (
                <Alert severity="warning">
                  مبلغ این نوبت در دسترس نیست؛ امکان پرداخت از کیف پول وجود ندارد.
                </Alert>
              )}

              <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
                <Button
                  variant="contained"
                  color="success"
                  startIcon={<PaymentIcon />}
                  onClick={() => void handlePayFromWallet()}
                  disabled={!canPay || !priceConfigured}
                >
                  {paying ? 'در حال پرداخت...' : 'پرداخت از کیف پول'}
                </Button>
                <Button
                  variant="outlined"
                  color="error"
                  startIcon={<CancelIcon />}
                  onClick={() => setCancelDialogOpen(true)}
                  disabled={!canCancel || cancelling || paying}
                >
                  لغو نوبت
                </Button>
              </Stack>

              <Typography variant="caption" color="text.secondary">
                پرداخت نوبت فقط از طریق کیف پول انجام می‌شود و تأیید نوبت پس از پاسخ سرور اعمال
                می‌شود.
              </Typography>
            </Stack>
          </CardContent>
        </Card>
      )}

      {appointment.status === 'CONFIRMED' && (
        <Alert severity="success">
          نوبت شما تأیید شده است. اطلاعات نوبت در بخش جزئیات نمایش داده شده است.
        </Alert>
      )}

      {appointment.status === 'CONFIRMED' && (
        <Box>
          <Button
            variant="outlined"
            color="error"
            startIcon={<CancelIcon />}
            onClick={() => setCancelDialogOpen(true)}
            disabled={cancelling}
          >
            لغو نوبت
          </Button>
        </Box>
      )}

      {appointment.status === 'EXPIRED' && (
        <Alert
          severity="error"
          action={
            <Button color="inherit" size="small" onClick={() => onNavigate?.('doctors-list')}>
              رزرو نوبت جدید
            </Button>
          }
        >
          مهلت پرداخت این نوبت تمام شده است و این زمان دوباره برای رزرو آزاد شد. امکان پرداخت این
          نوبت وجود ندارد.
        </Alert>
      )}

      {appointment.status === 'CANCELLED' && (
        <Alert severity="warning">
          این نوبت لغو شده است. امکان پرداخت برای نوبت لغوشده وجود ندارد.
        </Alert>
      )}

      {appointment.status === 'COMPLETED' && (
        <Alert severity="info">این نوبت تکمیل شده است.</Alert>
      )}

      {appointment.status === 'COMPLETED' && role === 'PATIENT' && (
        <Card>
          <CardContent>
            <Stack spacing={2}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                ثبت نظر و امتیاز
              </Typography>
              <ReviewForm appointmentId={appointment.id} />
            </Stack>
          </CardContent>
        </Card>
      )}

      {appointment.status === 'PENDING' && (
        <Alert severity="info">این نوبت در انتظار تأیید است.</Alert>
      )}

      <ConfirmDialog
        open={cancelDialogOpen}
        title="لغو نوبت"
        message={
          appointment.status === 'PENDING_PAYMENT'
            ? 'با لغو نوبت در انتظار پرداخت، مبلغی از شما کسر نمی‌شود. آیا مطمئن هستید؟'
            : 'آیا از لغو این نوبت مطمئن هستید؟'
        }
        confirmLabel="لغو نوبت"
        cancelLabel="انصراف"
        loading={cancelling}
        onConfirm={() => void handleCancel()}
        onCancel={() => setCancelDialogOpen(false)}
      />
    </Stack>
  );
}


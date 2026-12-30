import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Alert,
  Avatar,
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
  ArrowForward as BackIcon,
  Cancel as CancelIcon,
  EventAvailable as EventIcon,
  Payment as PaymentIcon,
  VideoCall as VideoCallIcon
} from '@mui/icons-material';
import {
  appointmentService,
  type AppointmentDetail,
  type SessionInfo,
  type SessionMeetingInfo
} from '../../services/appointmentService';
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
  appointmentDurationMinutes,
  appointmentSessionTypeLabel,
  appointmentStatusColor,
  appointmentStatusLabel,
  currencyLabel,
  formatAppointmentDate,
  formatAppointmentTime,
  formatCountdown,
  formatDurationMinutes,
  paymentStatusLabel,
  sessionStatusLabel
} from './appointmentLabels';
import { formatPersianPlainNumber } from '../../utils/text';
import { isDeadlinePassed, usePaymentCountdown } from './usePaymentCountdown';
import ReviewForm from '../reviews/ReviewForm';
import MedicalDocumentsSection from './MedicalDocumentsSection';
import PrescriptionDocumentsSection from './PrescriptionDocumentsSection';
import JaasMeeting, { type JaasMeetingConfig } from './JaasMeeting';
import FallbackLinkSection from './FallbackLinkSection';

interface AppointmentDetailPageProps {
  appointmentId: number;
  role?: UserRole;
  onNavigate?: (screenId: string, params?: Record<string, unknown>) => void;
}

const isInsufficientBalance = (_err: unknown, message: string): boolean =>
  message.includes('موجودی کیف پول');


const isExpiredError = (err: unknown, message: string): boolean => {
  const record = err as { status?: number; code?: string } | null;
  const conflict = record?.status === 409 || record?.code === 'BIZ-004';
  return conflict && (message.includes('مهلت پرداخت') || message.includes('منقضی'));
};

// Map the API session meeting (meeting.room) to the internal JaasMeeting prop (roomName).
const toJaasMeetingConfig = (
  meeting: SessionMeetingInfo | null | undefined
): JaasMeetingConfig | null => {
  if (!meeting) return null;
  const domain = meeting.domain?.trim() ?? '';
  const appId = meeting.appId?.trim() ?? '';
  const roomName = meeting.room?.trim() ?? '';
  const token = meeting.token?.trim() ?? '';
  if (!domain || !appId || !roomName || !token) return null;
  const expiresAtRaw = meeting.expiresAt?.trim();
  const expiresAt = expiresAtRaw ? Date.parse(expiresAtRaw) : Number.NaN;
  if (expiresAtRaw && (!Number.isFinite(expiresAt) || expiresAt <= Date.now())) return null;
  return { domain, appId, roomName, token, expiresAt: expiresAtRaw ? meeting.expiresAt : undefined };
};

export default function AppointmentDetailPage({
  appointmentId,
  role,
  onNavigate
}: AppointmentDetailPageProps) {
  const [appointment, setAppointment] = useState<AppointmentDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [session, setSession] = useState<SessionInfo | null>(null);
  const [sessionLoading, setSessionLoading] = useState(false);
  const [sessionNotice, setSessionNotice] = useState('');
  const [sessionError, setSessionError] = useState('');
  const [activeMeeting, setActiveMeeting] = useState<JaasMeetingConfig | null>(null);
  const [joinLoading, setJoinLoading] = useState(false);
  const [joinError, setJoinError] = useState('');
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
  const appointmentRequestRef = useRef(0);
  const sessionRequestRef = useRef(0);
  const joinRequestRef = useRef(0);
  const joiningRef = useRef(false);
  const retryTimerRef = useRef<number | null>(null);
  const isDoctor = role === 'DOCTOR';
  const isPatient = !isDoctor && role !== 'ADMIN';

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

  const loadSession = useCallback(async (data: AppointmentDetail): Promise<void> => {
    const requestId = ++sessionRequestRef.current;
    setSession(null);
    setSessionNotice('');
    setSessionError('');
    if (data.status !== 'PENDING' && data.status !== 'CONFIRMED') {
      setSessionLoading(false);
      return;
    }
    setSessionLoading(true);
    try {
      const info = await appointmentService.getSessionInfo(data.id);
      if (!mountedRef.current || requestId !== sessionRequestRef.current) return;
      setSession(info);
    } catch (err: unknown) {
      if (!mountedRef.current || requestId !== sessionRequestRef.current) return;
      const record = err as { status?: number; code?: string } | null;
      if (record?.status === 403 && record?.code === 'AUTH-012') {
        setSessionNotice(
          extractErrorMessage(err, 'لینک جلسه از ۱۵ دقیقه پیش از شروع ویزیت در دسترس است.')
        );
      } else if (record?.code === 'BIZ-004') {
        setSession(null);
        setSessionNotice(
          extractErrorMessage(err, 'وضعیت این نوبت تغییر کرده است و اطلاعات جلسه در دسترس نیست.')
        );
      } else {
        setSessionError(extractErrorMessage(err, 'خطا در دریافت اطلاعات جلسه.'));
      }
    } finally {
      if (mountedRef.current && requestId === sessionRequestRef.current) {
        setSessionLoading(false);
      }
    }
  }, []);

  const loadAppointment = useCallback(
    async (options: { silent?: boolean } = {}): Promise<AppointmentDetail | null> => {
      const requestId = ++appointmentRequestRef.current;
      if (!options.silent) {
        setLoading(true);
        setError('');
      }
      try {
        const data = await appointmentService.getAppointment(appointmentId);
        if (!mountedRef.current || requestId !== appointmentRequestRef.current) return null;
        setAppointment(data);
        const passed =
          data.status === 'EXPIRED' ||
          (data.status === 'PENDING_PAYMENT' && isDeadlinePassed(data.paymentExpiresAt));
        setLocalExpired(passed);
        void loadSession(data);
        return data;
      } catch (err: unknown) {
        if (!mountedRef.current || requestId !== appointmentRequestRef.current) return null;
        if (!options.silent) {
          setError(extractErrorMessage(err, 'خطا در دریافت جزئیات نوبت.'));
        }
        return null;
      } finally {
        if (!options.silent && mountedRef.current && requestId === appointmentRequestRef.current) {
          setLoading(false);
        }
      }
    },
    [appointmentId, loadSession]
  );

  const loadWallet = useCallback(async () => {
    if (!isPatient) {
      if (mountedRef.current) {
        setWallet(null);
        setWalletError('');
      }
      return;
    }
    setWalletError('');
    try {
      const data = await walletService.getWallet();
      if (mountedRef.current) setWallet(data);
    } catch (err: unknown) {
      if (mountedRef.current) {
        setWalletError(extractErrorMessage(err, 'خطا در دریافت موجودی کیف پول.'));
      }
    }
  }, [isPatient]);

  useEffect(() => {
    clearRetryTimer();
    appointmentRequestRef.current += 1;
    sessionRequestRef.current += 1;
    joinRequestRef.current += 1;
    joiningRef.current = false;
    setAppointment(null);
    setSession(null);
    setSessionLoading(false);
    setSessionNotice('');
    setSessionError('');
    setActiveMeeting(null);
    setJoinLoading(false);
    setJoinError('');
    setWallet(null);
    setWalletError('');
    setActionError('');
    setSuccess('');
    setInsufficientBalance(false);
    setLocalExpired(false);
    setCancelDialogOpen(false);
    loadAppointment();
    if (isPatient) {
      loadWallet();
    }
  }, [appointmentId, clearRetryTimer, isPatient, loadAppointment, loadWallet]);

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
        void loadSession(updated);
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
      setSession(null);
      setSessionNotice('');
      setSessionError('');
      setActiveMeeting(null);
      setJoinError('');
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

  const handleJoinMeeting = async () => {
    if (!appointment || joiningRef.current || activeMeeting) return;
    const requestId = ++joinRequestRef.current;
    joiningRef.current = true;
    setJoinLoading(true);
    setJoinError('');
    setSessionNotice('');
    setSessionError('');
    try {
      const info = await appointmentService.getSessionInfo(appointment.id);
      if (!mountedRef.current || requestId !== joinRequestRef.current) return;
      setSession(info);

      if (info.sessionType !== 'VIRTUAL') {
        setJoinError('این نوبت ویدیویی نیست.');
        return;
      }

      if (info.meeting == null) {
        setJoinError(
          'سرویس جلسه ویدیویی در حال حاضر در دسترس نیست. لطفاً دوباره تلاش کنید.'
        );
        return;
      }

      const meeting: SessionMeetingInfo = info.meeting;
      const domain = meeting.domain?.trim() ?? '';
      const appId = meeting.appId?.trim() ?? '';
      const roomName = meeting.room?.trim() ?? '';
      const token = meeting.token?.trim() ?? '';
      if (!domain || !appId || !roomName || !token) {
        setJoinError(
          'اطلاعات احراز هویت جلسه ویدیویی در دسترس نیست. لطفاً دوباره تلاش کنید.'
        );
        return;
      }
      const expiresAtRaw = meeting.expiresAt?.trim();
      const expiresAt = expiresAtRaw ? Date.parse(expiresAtRaw) : Number.NaN;
      if (expiresAtRaw && (!Number.isFinite(expiresAt) || expiresAt <= Date.now())) {
        setJoinError('اعتبار نشست جلسه ویدیویی پایان یافته است. لطفاً دوباره تلاش کنید.');
        return;
      }
      setActiveMeeting({
        domain,
        appId,
        roomName,
        token,
        expiresAt: expiresAtRaw ? meeting.expiresAt : undefined
      });
    } catch (err: unknown) {
      if (!mountedRef.current || requestId !== joinRequestRef.current) return;
      const record = err as { status?: number; code?: string } | null;
      if (record?.status === 403 && record?.code === 'AUTH-012') {
        setSessionNotice(
          extractErrorMessage(err, 'لینک جلسه از ۱۵ دقیقه پیش از شروع ویزیت در دسترس است.')
        );
      } else if (record?.code === 'BIZ-004') {
        setSession(null);
        setSessionNotice(
          extractErrorMessage(err, 'وضعیت این نوبت تغییر کرده است و اطلاعات جلسه در دسترس نیست.')
        );
      } else if (record?.status === 503) {
        setJoinError(
          extractErrorMessage(err, 'سرویس جلسه ویدیویی در حال حاضر پیکربندی نشده است.')
        );
      } else {
        setSessionError(extractErrorMessage(err, 'خطا در دریافت اطلاعات جلسه.'));
      }
    } finally {
      if (requestId === joinRequestRef.current) {
        joiningRef.current = false;
        if (mountedRef.current) setJoinLoading(false);
      }
    }
  };

  const handleCloseMeeting = useCallback(() => {
    setActiveMeeting(null);
  }, []);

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
  const doctorName = appointment.doctor?.name || 'پزشک';
  const patientName = appointment.patient?.name || '—';
  const headerName = isDoctor ? patientName : doctorName;
  const initials = (headerName || '—')
    .trim()
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part.charAt(0))
    .join('') || '—';
  const durationMinutes = appointmentDurationMinutes(appointment.startAt, appointment.endAt);
  const paymentStatusText = appointment.payment?.status
    ? paymentStatusLabel(appointment.payment.status)
    : appointment.status === 'PENDING_PAYMENT'
    ? 'در انتظار پرداخت'
    : 'بدون اطلاعات پرداخت';
  const cancellationReason =
    appointment.cancellationReason && appointment.cancellationReason !== 'RESCHEDULED'
      ? appointment.cancellationReason
      : appointment.cancellationReason === 'RESCHEDULED'
      ? 'جابه‌جا شده'
      : null;
  const sessionMeeting =
    session?.sessionType === 'VIRTUAL' ? toJaasMeetingConfig(session.meeting) : null;

  return (
    <Stack spacing={3} sx={{ width: '100%' }}>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, flexWrap: 'wrap' }}>
        <Button
          variant="text"
          startIcon={<BackIcon />}
          onClick={() => onNavigate?.(isDoctor ? 'doctor-dashboard' : 'my-schedule')}
        >
          بازگشت
        </Button>
      </Box>

      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
          جزئیات نوبت
        </Typography>
        <Typography variant="body2" color="text.secondary">
          {isDoctor
            ? 'مشاهده اطلاعات نوبت و بیمار'
            : 'مشاهده جزئیات کامل نوبت و وضعیت پرداخت'}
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
              <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
                <Avatar data-testid="appointment-avatar" sx={{ width: 44, height: 44 }}>
                  {initials}
                </Avatar>
                <Box>
                  {isDoctor ? (
                    <>
                      <Typography variant="h6" sx={{ fontWeight: 700 }} data-testid="detail-patient-name">
                        بیمار: {patientName}
                      </Typography>
                      <Typography variant="caption" color="text.secondary">
                        اطلاعات تماس بیمار نمایش داده نمی‌شود.
                      </Typography>
                    </>
                  ) : (
                    <>
                      <Typography variant="h6" sx={{ fontWeight: 700 }}>
                        {doctorName}
                      </Typography>
                      {appointment.doctor?.specialty?.name && (
                        <Typography variant="body2" color="text.secondary" data-testid="detail-doctor-specialty">
                          {appointment.doctor.specialty.name}
                        </Typography>
                      )}
                    </>
                  )}
                </Box>
              </Stack>
              <Chip
                data-testid="appointment-status"
                label={appointmentStatusLabel(appointment.status)}
                color={appointmentStatusColor(appointment.status)}
              />
            </Box>

            <Divider />

            <Stack spacing={1}>
              <Typography variant="body1" data-testid="appointment-id">
                شناسه نوبت: #{formatPersianPlainNumber(appointment.id)}
              </Typography>
              <Typography variant="body1" data-testid="appointment-date">
                تاریخ: {formatAppointmentDate(appointment.startAt)}
              </Typography>
              <Typography variant="body1" data-testid="appointment-start-time">
                ساعت شروع: {formatAppointmentTime(appointment.startAt)}
              </Typography>
              <Typography variant="body1" data-testid="appointment-end-time">
                ساعت پایان: {formatAppointmentTime(appointment.endAt)}
              </Typography>
              <Typography variant="body1" data-testid="appointment-duration">
                مدت نوبت: {formatDurationMinutes(durationMinutes)}
              </Typography>
              <Typography variant="body1">
                نوع ویزیت: {appointmentSessionTypeLabel(appointment.sessionType)}
              </Typography>
              {appointment.reason?.trim() && (
                <Typography variant="body1" data-testid="appointment-reason">
                  توضیح بیمار: {appointment.reason.trim()}
                </Typography>
              )}
              <Typography variant="body1" data-testid="appointment-price">
                مبلغ قابل پرداخت نوبت (شامل کارمزد پلتفرم):{' '}
                {priceConfigured
                  ? formatToman(appointment.priceAmount)
                  : 'قیمت برای این نوبت ثبت نشده است'}
              </Typography>
              {appointment.priceCurrency && (
                <Typography variant="caption" color="text.secondary">
                  واحد پول: {currencyLabel(appointment.priceCurrency)}
                </Typography>
              )}
              {isPatient && (
                <>
                  <Typography variant="body1" data-testid="appointment-payment-status">
                    وضعیت پرداخت: {paymentStatusText}
                  </Typography>
                  {appointment.payment && (
                    <>
                      <Typography variant="body1" data-testid="appointment-payment-amount">
                        مبلغ کل پرداخت (ناخالص): {formatToman(appointment.payment.amount)}
                      </Typography>
                      {appointment.payment.doctorAllocationAmount !== null &&
                        appointment.payment.doctorAllocationAmount !== undefined && (
                          <Typography variant="body2" data-testid="appointment-doctor-allocation">
                            سهم خالص پزشک: {formatToman(appointment.payment.doctorAllocationAmount)}
                          </Typography>
                        )}
                      {appointment.payment.hamyarCommissionAmount !== null &&
                        appointment.payment.hamyarCommissionAmount !== undefined && (
                          <Typography variant="body2" data-testid="appointment-platform-commission">
                            کارمزد پلتفرم: {formatToman(appointment.payment.hamyarCommissionAmount)}
                            {appointment.payment.commissionRate !== null &&
                            appointment.payment.commissionRate !== undefined
                              ? ` (${Number(appointment.payment.commissionRate).toLocaleString('fa-IR')}٪)`
                              : ''}
                          </Typography>
                        )}
                      {appointment.payment.currency && (
                        <Typography
                          variant="caption"
                          color="text.secondary"
                          data-testid="appointment-payment-currency"
                        >
                          واحد پول پرداخت: {currencyLabel(appointment.payment.currency)}
                        </Typography>
                      )}
                    </>
                  )}
                  {appointment.payment?.paidAt && (
                    <Typography variant="caption" color="text.secondary" data-testid="appointment-paid-at">
                      زمان پرداخت: {formatDateTime(appointment.payment.paidAt)}
                    </Typography>
                  )}
                </>
              )}
              {appointment.createdAt && (
                <Typography variant="caption" color="text.secondary" data-testid="appointment-created-at">
                  تاریخ ایجاد: {formatDateTime(appointment.createdAt)}
                </Typography>
              )}
              {appointment.updatedAt && (
                <Typography variant="caption" color="text.secondary" data-testid="appointment-updated-at">
                  آخرین به‌روزرسانی: {formatDateTime(appointment.updatedAt)}
                </Typography>
              )}
              {appointment.cancelledAt && (
                <Typography variant="body2" color="text.secondary" data-testid="appointment-cancelled-at">
                  زمان لغو: {formatDateTime(appointment.cancelledAt)}
                  {appointment.cancelledBy?.name ? ` — توسط ${appointment.cancelledBy.name}` : ''}
                </Typography>
              )}
              {cancellationReason && (
                <Typography variant="body2" color="text.secondary" data-testid="appointment-cancellation-reason">
                  دلیل لغو: {cancellationReason}
                </Typography>
              )}
              {isPatient && appointment.doctor?.id && (
                <Box>
                  <Button
                    variant="text"
                    size="small"
                    onClick={() => onNavigate?.('doctor-profile', { id: appointment.doctor.id })}
                  >
                    مشاهده پروفایل و نظرات پزشک
                  </Button>
                </Box>
              )}
            </Stack>
          </Stack>
        </CardContent>
      </Card>

      {(appointment.status === 'PENDING' || appointment.status === 'CONFIRMED') && (
        <Card data-testid="session-card">
          <CardContent>
            <Stack spacing={1.5}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                اطلاعات حضور
              </Typography>

              {appointment.sessionType === 'IN_PERSON' ? (
                <>
                  {sessionLoading && (
                    <Typography variant="body2" color="text.secondary" data-testid="session-loading">
                      در حال دریافت اطلاعات جلسه...
                    </Typography>
                  )}
                  {!sessionLoading && sessionError && (
                    <Alert severity="warning" data-testid="session-error">
                      {sessionError}
                    </Alert>
                  )}
                  {!sessionLoading && !sessionError && sessionNotice && (
                    <Alert severity="info" data-testid="session-unavailable">
                      {sessionNotice}
                    </Alert>
                  )}
                  {!sessionLoading && !sessionError && !sessionNotice &&
                    session?.sessionType === 'IN_PERSON' && session.locationAddress && (
                    <Typography variant="body1" data-testid="session-address">
                      نشانی مطب: {session.locationAddress}
                    </Typography>
                  )}
                  {!sessionLoading && !sessionError && !sessionNotice &&
                    session?.sessionType === 'IN_PERSON' && !session.locationAddress && (
                    <Typography variant="body2" color="text.secondary" data-testid="session-unavailable">
                      اطلاعات حضور در حال حاضر در دسترس نیست.
                    </Typography>
                  )}
                </>
              ) : (
                <Stack spacing={1.5}>
                  {sessionLoading && (
                    <Typography variant="body2" color="text.secondary" data-testid="session-loading">
                      در حال دریافت اطلاعات جلسه...
                    </Typography>
                  )}
                  {!sessionLoading && sessionError && (
                    <Alert severity="warning" data-testid="session-error">
                      {sessionError}
                    </Alert>
                  )}
                  {!sessionLoading && !sessionError && sessionNotice && (
                    <Alert severity="info" data-testid="session-unavailable">
                      {sessionNotice}
                    </Alert>
                  )}
                  {joinError && (
                    <Alert severity="error" data-testid="join-error">
                      {joinError}
                    </Alert>
                  )}
                  {!sessionLoading && !sessionError && !sessionNotice && session && (
                    <>
                      <Typography variant="body2" color="text.secondary" data-testid="session-details">
                        وضعیت جلسه: {sessionStatusLabel(session.status)} — زمان جلسه:{' '}
                        {formatDateTime(session.startAt)} تا {formatDateTime(session.endAt)}
                      </Typography>
                      {activeMeeting ? (
                        <JaasMeeting meeting={activeMeeting} onClose={handleCloseMeeting} />
                      ) : sessionMeeting ? (
                        <Stack spacing={1.5} sx={{ alignItems: 'flex-start' }}>
                          <Typography variant="body2" color="text.secondary">
                            برای ورود به جلسه ویدیویی، دکمه زیر را بزنید. اطلاعات ورود در زمان جلسه
                            از سرور دریافت می‌شود.
                          </Typography>
                          <Button
                            variant="contained"
                            startIcon={<VideoCallIcon />}
                            onClick={() => void handleJoinMeeting()}
                            disabled={joinLoading}
                            data-testid="join-meeting-button"
                          >
                            {joinLoading ? 'در حال آماده‌سازی ورود...' : 'ورود به جلسه'}
                          </Button>
                        </Stack>
                      ) : (
                        <Alert severity="info" data-testid="session-unavailable">
                          سرویس جلسه ویدیویی در حال حاضر در دسترس نیست.
                        </Alert>
                      )}
                    </>
                  )}
                  {!sessionLoading && !sessionError && !sessionNotice && !session && (
                    <Typography variant="body2" color="text.secondary" data-testid="session-unavailable">
                      اطلاعات حضور در حال حاضر در دسترس نیست.
                    </Typography>
                  )}
                </Stack>
              )}
            </Stack>
          </CardContent>
        </Card>
      )}

      {(isDoctor || isPatient) &&
        appointment.sessionType === 'VIRTUAL' &&
        (appointment.status === 'PENDING' ||
          appointment.status === 'CONFIRMED' ||
          appointment.status === 'COMPLETED') && (
          <FallbackLinkSection
            appointmentId={appointment.id}
            role={isDoctor ? 'DOCTOR' : 'PATIENT'}
            status={appointment.status}
            endAt={appointment.endAt}
          />
        )}

      <MedicalDocumentsSection
        appointmentId={appointment.id}
        role={isDoctor ? 'DOCTOR' : isPatient ? 'PATIENT' : undefined}
        sessionType={appointment.sessionType}
        status={appointment.status}
        startAt={appointment.startAt}
      />

      <PrescriptionDocumentsSection
        appointmentId={appointment.id}
        role={isDoctor ? 'DOCTOR' : isPatient ? 'PATIENT' : undefined}
        status={appointment.status}
      />

      {!isPatient && appointment.status === 'PENDING_PAYMENT' && (
        <Alert severity="warning" data-testid="doctor-pending-payment">
          این نوبت در انتظار پرداخت توسط بیمار است. پرداخت و کیف پول فقط برای بیمار نمایش داده می‌شود.
        </Alert>
      )}

      {isPatient && appointment.status === 'PENDING_PAYMENT' && (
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
          {isDoctor
            ? 'این نوبت تأیید شده است.'
            : 'نوبت شما تأیید شده است. اطلاعات نوبت در بخش جزئیات نمایش داده شده است.'}
        </Alert>
      )}

      {isPatient && appointment.status === 'CONFIRMED' && (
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
            isPatient ? (
              <Button color="inherit" size="small" onClick={() => onNavigate?.('doctors-list')}>
                رزرو نوبت جدید
              </Button>
            ) : undefined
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


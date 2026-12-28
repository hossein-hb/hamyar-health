import React, { useCallback, useEffect, useMemo, useState } from 'react';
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
  Stack,
  Typography
} from '@mui/material';
import {
  appointmentService,
  AppointmentSummary,
  AvailabilitySlot,
  SlotStatus
} from '../../services/appointmentService';
import JalaliDatePicker from '../../components/common/JalaliDatePicker';
import SimplePagination from '../../components/common/SimplePagination';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import TicketReportButton from '../../components/tickets/TicketReportButton';
import { extractErrorMessage } from '../../utils/errorUtils';
import {
  addDaysToDateKey,
  dateKeyInTehran,
  formatJalaliDateKey,
  formatJalaliDayChip,
  todayDateKey
} from '../../utils/jalali';
import { formatPersianPlainNumber } from '../../utils/text';
import {
  appointmentSessionTypeLabel,
  appointmentStatusColor,
  appointmentStatusLabel,
  formatAppointmentTime
} from '../appointments/appointmentLabels';

interface MySchedulePageProps {
  onNavigate?: (screenId: string, params?: Record<string, unknown>) => void;
}

const RESCHEDULE_WINDOW_DAYS = 14;
const APPOINTMENTS_PAGE_SIZE = 10;

const slotStatusOf = (slot: AvailabilitySlot): SlotStatus =>
  slot.status ?? (slot.isBookable === false || slot.isBooked ? 'BOOKED' : 'AVAILABLE');

export default function MySchedulePage({ onNavigate }: MySchedulePageProps) {
  const [date, setDate] = useState(() => todayDateKey());
  const [appointments, setAppointments] = useState<AppointmentSummary[]>([]);
  const [appointmentsPage, setAppointmentsPage] = useState(0);
  const [appointmentsTotalPages, setAppointmentsTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Reschedule dialog
  const [rescheduleTarget, setRescheduleTarget] = useState<AppointmentSummary | null>(null);
  const [windowSlots, setWindowSlots] = useState<AvailabilitySlot[]>([]);
  const [rescheduleDay, setRescheduleDay] = useState('');
  const [rescheduleSlotId, setRescheduleSlotId] = useState<number | null>(null);
  const [rescheduleLoading, setRescheduleLoading] = useState(false);
  const [rescheduleSaving, setRescheduleSaving] = useState(false);
  const [rescheduleError, setRescheduleError] = useState('');

  const fetchAppointments = useCallback(async () => {
    if (!date) return;
    setLoading(true);
    setError('');
    try {
      // The selected day is a Tehran calendar day; send its exact Tehran midnight bounds.
      const start = new Date(`${date}T00:00:00+03:30`);
      const end = new Date(start.getTime() + 24 * 60 * 60 * 1000);
      const result = await appointmentService.listMyAppointments({
        from: start.toISOString(),
        to: end.toISOString(),
        page: appointmentsPage,
        size: APPOINTMENTS_PAGE_SIZE
      });
      const content = result?.content || [];
      const totalPages = typeof result?.totalPages === 'number' ? result.totalPages : 0;
      setAppointmentsTotalPages(totalPages);
      if (appointmentsPage > 0 && (content.length === 0 || appointmentsPage >= totalPages)) {
        setAppointmentsPage(Math.max(0, Math.min(appointmentsPage - 1, Math.max(0, totalPages - 1))));
        return;
      }
      const list = content
        .filter((item) => dateKeyInTehran(item.startAt) === date)
        .sort((a, b) => new Date(a.startAt).getTime() - new Date(b.startAt).getTime());
      setAppointments(list);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در دریافت برنامه روزانه.'));
    } finally {
      setLoading(false);
    }
  }, [date, appointmentsPage]);

  useEffect(() => {
    void fetchAppointments();
  }, [fetchAppointments]);

  const rescheduleDays = useMemo(() => {
    const keys = windowSlots
      .filter((slot) => slotStatusOf(slot) === 'AVAILABLE')
      .map((slot) => dateKeyInTehran(slot.startAt))
      .filter(Boolean);
    return Array.from(new Set(keys)).sort();
  }, [windowSlots]);

  const rescheduleSlots = useMemo(
    () =>
      windowSlots
        .filter(
          (slot) =>
            slotStatusOf(slot) === 'AVAILABLE' && dateKeyInTehran(slot.startAt) === rescheduleDay
        )
        .sort((a, b) => new Date(a.startAt).getTime() - new Date(b.startAt).getTime()),
    [rescheduleDay, windowSlots]
  );

  const openReschedule = async (appointment: AppointmentSummary) => {
    const doctorId = appointment.doctorId ?? appointment.doctor?.id;
    setSuccess('');
    if (!doctorId) {
      setError('امکان تغییر زمان این نوبت وجود ندارد؛ شناسه پزشک در دسترس نیست.');
      return;
    }
    setRescheduleTarget(appointment);
    setWindowSlots([]);
    setRescheduleDay('');
    setRescheduleSlotId(null);
    setRescheduleError('');
    setRescheduleLoading(true);
    try {
      const from = todayDateKey();
      const to = addDaysToDateKey(from, RESCHEDULE_WINDOW_DAYS - 1);
      const slots = await appointmentService.getDoctorSlots(doctorId, {
        from,
        to,
        includeUnavailable: true
      });
      const list = Array.isArray(slots) ? slots : [];
      setWindowSlots(list);
      const freeDays = Array.from(
        new Set(
          list
            .filter((slot) => slotStatusOf(slot) === 'AVAILABLE')
            .map((slot) => dateKeyInTehran(slot.startAt))
        )
      ).sort();
      setRescheduleDay(freeDays[0] ?? '');
    } catch (err: unknown) {
      setRescheduleError(extractErrorMessage(err, 'خطا در دریافت زمان‌های آزاد پزشک.'));
    } finally {
      setRescheduleLoading(false);
    }
  };

  const closeReschedule = () => {
    if (rescheduleSaving) return;
    setRescheduleTarget(null);
    setRescheduleError('');
  };

  const handleConfirmReschedule = async () => {
    if (!rescheduleTarget || !rescheduleSlotId || rescheduleSaving) return;
    setRescheduleSaving(true);
    setRescheduleError('');
    try {
      await appointmentService.rescheduleAppointment(rescheduleTarget.id, {
        slotId: rescheduleSlotId
      });
      setRescheduleTarget(null);
      setSuccess('زمان نوبت با موفقیت تغییر کرد.');
      await fetchAppointments();
    } catch (err: unknown) {
      setRescheduleError(extractErrorMessage(err, 'خطا در تغییر زمان نوبت.'));
      setRescheduleSlotId(null);
    } finally {
      setRescheduleSaving(false);
    }
  };

  const handleCancel = async (id: number) => {
    setSuccess('');
    try {
      await appointmentService.cancelAppointment(id);
      setSuccess('نوبت با موفقیت لغو شد.');
      await fetchAppointments();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در لغو نوبت.'));
    }
  };

  return (
    <Stack spacing={3}>
      <Box
        sx={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: { xs: 'stretch', sm: 'center' },
          flexDirection: { xs: 'column', sm: 'row' },
          flexWrap: 'wrap',
          gap: 2
        }}
      >
        <Box>
          <Typography variant="h4" sx={{ fontWeight: 800 }}>
            برنامه روزانه من
          </Typography>
          <Typography variant="body2" color="text.secondary">
            نوبت‌های پزشکی در تاریخ {date ? formatJalaliDateKey(date, { withWeekday: true }) : 'انتخاب‌شده'}
          </Typography>
        </Box>
        <Box sx={{ width: { xs: '100%', sm: 260 } }}>
          <JalaliDatePicker
            label="انتخاب تاریخ"
            value={date}
            onChange={(nextDate) => {
              setSuccess('');
              setDate(nextDate);
              setAppointmentsPage(0);
            }}
            data-testid="schedule-date"
          />
        </Box>
      </Box>

      {success && (
        <Alert severity="success" role="status" onClose={() => setSuccess('')}>
          {success}
        </Alert>
      )}
      {error && <ErrorState message={error} onRetry={fetchAppointments} />}

      {loading ? (
        <LoadingState />
      ) : appointments.length === 0 ? (
        <EmptyState
          title="نوبتی برای این روز ثبت نشده است"
          description="برای این تاریخ نوبت پزشکی فعالی وجود ندارد."
        />
      ) : (
        <Stack spacing={2}>
          {appointments.map((a) => (
            <Card key={a.id}>
              <CardContent
                sx={{
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: { xs: 'flex-start', md: 'center' },
                  flexDirection: { xs: 'column', md: 'row' },
                  gap: 2
                }}
              >
                <Box sx={{ minWidth: 0 }}>
                  <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                    نوبت پزشکی: {a.doctor?.name || a.doctorName || `#${formatPersianPlainNumber(a.id)}`}
                  </Typography>
                  <Typography variant="body2" color="text.secondary">
                    ساعت {formatAppointmentTime(a.startAt)} — {appointmentSessionTypeLabel(a.sessionType)}
                  </Typography>
                </Box>
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
                  <Chip
                    label={appointmentStatusLabel(a.status)}
                    color={appointmentStatusColor(a.status)}
                    size="small"
                  />
                  <Button size="small" onClick={() => onNavigate?.('appointment-detail', { id: a.id })}>
                    {a.status === 'PENDING_PAYMENT' ? 'جزئیات و پرداخت' : 'جزئیات'}
                  </Button>
                  <TicketReportButton onNavigate={onNavigate} appointmentId={a.id} />
                  {!['PENDING_PAYMENT', 'EXPIRED', 'CANCELLED', 'COMPLETED'].includes(a.status) && (
                    <Button size="small" onClick={() => void openReschedule(a)}>
                      تغییر زمان
                    </Button>
                  )}
                  {(a.status === 'PENDING' || a.status === 'PENDING_PAYMENT' || a.status === 'CONFIRMED') && (
                    <Button size="small" color="error" onClick={() => void handleCancel(a.id)}>
                      لغو
                    </Button>
                  )}
                </Stack>
              </CardContent>
            </Card>
          ))}
          <SimplePagination
            page={appointmentsPage}
            totalPages={appointmentsTotalPages}
            onChange={setAppointmentsPage}
            disabled={loading}
            ariaLabel="صفحه‌بندی نوبت‌های روزانه"
          />
        </Stack>
      )}

      <Dialog open={Boolean(rescheduleTarget)} onClose={closeReschedule} maxWidth="sm" fullWidth>
        <DialogTitle>تغییر زمان نوبت</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            {rescheduleError && (
              <Alert severity="error" role="alert">
                {rescheduleError}
              </Alert>
            )}
            <Typography variant="body2" color="text.secondary">
              روز و ساعت جدید را از زمان‌های آزاد پزشک انتخاب کنید. همه تاریخ‌ها به تقویم شمسی هستند.
            </Typography>
            {rescheduleLoading ? (
              <LoadingState message="در حال دریافت زمان‌های آزاد..." />
            ) : rescheduleDays.length === 0 ? (
              <Alert severity="warning">در دو هفته آینده زمان آزادی برای این پزشک وجود ندارد.</Alert>
            ) : (
              <>
                <Box>
                  <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                    تاریخ (شمسی):
                  </Typography>
                  <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap', gap: 1 }}>
                    {rescheduleDays.map((day) => (
                      <Chip
                        key={day}
                        label={formatJalaliDayChip(day)}
                        clickable
                        disabled={rescheduleSaving}
                        color={rescheduleDay === day ? 'primary' : 'default'}
                        variant={rescheduleDay === day ? 'filled' : 'outlined'}
                        onClick={() => {
                          setRescheduleDay(day);
                          setRescheduleSlotId(null);
                        }}
                        aria-label={`روز ${formatJalaliDayChip(day)}`}
                      />
                    ))}
                  </Stack>
                </Box>
                <Box>
                  <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                    ساعت:
                  </Typography>
                  {rescheduleSlots.length === 0 ? (
                    <Alert severity="info">برای این روز ساعت آزادی وجود ندارد؛ روز دیگری را انتخاب کنید.</Alert>
                  ) : (
                    <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap', gap: 1 }}>
                      {rescheduleSlots.map((slot) => {
                        const selected = rescheduleSlotId === slot.id;
                        return (
                          <Chip
                            key={slot.id}
                            label={formatAppointmentTime(slot.startAt)}
                            clickable
                            disabled={rescheduleSaving}
                            color={selected ? 'primary' : 'success'}
                            variant={selected ? 'filled' : 'outlined'}
                            onClick={() => setRescheduleSlotId(slot.id)}
                            aria-label={`ساعت ${formatAppointmentTime(slot.startAt)}`}
                          />
                        );
                      })}
                    </Stack>
                  )}
                </Box>
              </>
            )}
          </Stack>
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button onClick={closeReschedule} disabled={rescheduleSaving}>
            انصراف
          </Button>
          <Button
            variant="contained"
            onClick={() => void handleConfirmReschedule()}
            disabled={!rescheduleSlotId || rescheduleSaving || rescheduleLoading}
          >
            {rescheduleSaving ? 'در حال ثبت...' : 'تأیید تغییر زمان'}
          </Button>
        </DialogActions>
      </Dialog>
    </Stack>
  );
}

import React, { useCallback, useEffect, useState } from 'react';
import { Box, Button, Card, CardContent, Chip, Stack, TextField, Typography } from '@mui/material';
import { appointmentService, AppointmentSummary } from '../../services/appointmentService';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import TicketReportButton from '../../components/tickets/TicketReportButton';
import { extractErrorMessage } from '../../utils/errorUtils';
import { appointmentSessionTypeLabel, appointmentStatusColor, appointmentStatusLabel } from '../appointments/appointmentLabels';

interface MySchedulePageProps {
  onNavigate?: (screenId: string, params?: Record<string, unknown>) => void;
}

const localDateString = (value: Date = new Date()): string =>
  `${value.getFullYear()}-${String(value.getMonth() + 1).padStart(2, '0')}-${String(value.getDate()).padStart(2, '0')}`;

export default function MySchedulePage({ onNavigate }: MySchedulePageProps) {
  const [date, setDate] = useState(() => localDateString());
  const [appointments, setAppointments] = useState<AppointmentSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const fetchAppointments = useCallback(async () => {
    setLoading(true); setError('');
    try {
      const start = new Date(`${date}T00:00:00`);
      const end = new Date(start); end.setDate(end.getDate() + 1);
      const result = await appointmentService.listMyAppointments({ from: start.toISOString(), to: end.toISOString(), size: 100 });
      setAppointments((result?.content || []).filter((item) => {
        const time = new Date(item.startAt).getTime();
        return time >= start.getTime() && time < end.getTime();
      }));
    } catch (err: unknown) { setError(extractErrorMessage(err, 'خطا در دریافت برنامه روزانه.')); }
    finally { setLoading(false); }
  }, [date]);

  useEffect(() => {
    void fetchAppointments();
  }, [fetchAppointments]);

  const handleReschedule = async (id: number) => {
    const newSlotId = window.prompt('شناسه اسلات جدید را وارد کنید:');
    if (!newSlotId) return;
    try {
      await appointmentService.rescheduleAppointment(id, { slotId: Number(newSlotId) });
      await fetchAppointments();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در تغییر زمان نوبت.'));
    }
  };

  const handleCancel = async (id: number) => {
    try {
      await appointmentService.cancelAppointment(id);
      await fetchAppointments();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در لغو نوبت.'));
    }
  };

  return <Stack spacing={3}>
    <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 2 }}>
      <Box><Typography variant="h4" sx={{ fontWeight: 800 }}>برنامه روزانه من</Typography>
        <Typography variant="body2" color="text.secondary">نوبت‌های پزشکی در تاریخ انتخاب‌شده</Typography></Box>
      <TextField label="انتخاب تاریخ" type="date" value={date} onChange={(e) => setDate(e.target.value)} sx={{ width: 200 }} slotProps={{ inputLabel: { shrink: true } }} />
    </Box>
    {error && <ErrorState message={error} onRetry={fetchAppointments} />}
    {loading ? <LoadingState /> : appointments.length === 0 ? <EmptyState title="نوبتی برای این روز ثبت نشده است" description="برای این تاریخ نوبت پزشکی فعالی وجود ندارد." /> :
      <Stack spacing={2}>{appointments.map((a) => <Card key={a.id}><CardContent sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 2 }}>
        <Box><Typography variant="subtitle1" sx={{ fontWeight: 700 }}>نوبت پزشکی: {a.doctor?.name || a.doctorName || `#${a.id}`}</Typography>
          <Typography variant="body2" color="text.secondary">ساعت {new Date(a.startAt).toLocaleTimeString('fa-IR', { hour: '2-digit', minute: '2-digit' })} — {appointmentSessionTypeLabel(a.sessionType)}</Typography></Box>
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
          <Chip label={appointmentStatusLabel(a.status)} color={appointmentStatusColor(a.status)} size="small" />
          <Button size="small" onClick={() => onNavigate?.('appointment-detail', { id: a.id })}>
            {a.status === 'PENDING_PAYMENT' ? 'جزئیات و پرداخت' : 'جزئیات'}
          </Button>
          <TicketReportButton onNavigate={onNavigate} appointmentId={a.id} />
        </Stack>
        {!['PENDING_PAYMENT', 'EXPIRED', 'CANCELLED', 'COMPLETED'].includes(a.status) && (
          <Button size="small" onClick={() => handleReschedule(a.id)}>تغییر زمان</Button>
        )}
        {(a.status === 'PENDING' || a.status === 'PENDING_PAYMENT' || a.status === 'CONFIRMED') && (
          <Button size="small" color="error" onClick={() => handleCancel(a.id)}>لغو</Button>
        )}
      </CardContent></Card>)}</Stack>}
  </Stack>;
}

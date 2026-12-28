import React, { useCallback, useEffect, useState } from 'react';
import { Box, Button, Card, CardContent, Chip, Grid, Stack, Typography } from '@mui/material';
import { AccountBalanceWallet as WalletIcon, Add as AddIcon, CalendarMonth as ScheduleIcon, LocalHospital as DoctorIcon, MedicalServices as AssessmentIcon } from '@mui/icons-material';
import { appointmentService, AppointmentSummary } from '../../services/appointmentService';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import TicketReportButton from '../../components/tickets/TicketReportButton';
import { extractErrorMessage } from '../../utils/errorUtils';
import {
  appointmentSessionTypeLabel,
  appointmentStatusColor,
  appointmentStatusLabel
} from '../appointments/appointmentLabels';
import { formatDateTime } from '../tickets/ticketLabels';
import { formatPersianPlainNumber } from '../../utils/text';

interface PatientDashboardPageProps {
  onNavigate: (screenId: string, params?: Record<string, unknown>) => void;
}

export default function PatientDashboardPage({ onNavigate }: PatientDashboardPageProps) {
  const [appointments, setAppointments] = useState<AppointmentSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await appointmentService.listMyAppointments({ page: 0, size: 20 });
      const now = Date.now();
      const sorted = [...(data?.content || [])].sort((a, b) => {
        const aTime = new Date(a.startAt).getTime();
        const bTime = new Date(b.startAt).getTime();
        const aUpcoming = aTime >= now;
        const bUpcoming = bTime >= now;
        if (aUpcoming && bUpcoming) return aTime - bTime;
        if (aUpcoming !== bUpcoming) return aUpcoming ? -1 : 1;
        return bTime - aTime;
      });
      setAppointments(sorted.slice(0, 5));
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در بارگذاری داشبورد.'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { loadDashboard(); }, [loadDashboard]);

  return (
    <Stack spacing={3}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>داشبورد سلامت من</Typography>
        <Typography variant="body2" color="text.secondary">مدیریت نوبت‌های پزشکی و دسترسی به خدمات سلامت</Typography>
      </Box>

      <Grid container spacing={2}>
        {[
          { title: 'نوبت‌دهی پزشک', description: 'رزرو نوبت حضوری یا مجازی', action: 'جستجوی پزشک', screen: 'doctors-list', icon: <DoctorIcon color="secondary" fontSize="large" /> },
          { title: 'ارزیابی علائم', description: 'پیشنهاد تخصص پزشکی مناسب', action: 'شروع ارزیابی', screen: 'initial-assessment', icon: <AssessmentIcon color="warning" fontSize="large" /> },
          { title: 'برنامه روزانه', description: 'مشاهده نوبت‌های پزشکی', action: 'مشاهده برنامه', screen: 'my-schedule', icon: <ScheduleIcon color="success" fontSize="large" /> },
          { title: 'کیف پول', description: 'مشاهده موجودی و شارژ کیف پول', action: 'کیف پول من', screen: 'wallet', icon: <WalletIcon color="primary" fontSize="large" /> }
        ].map((item) => (
          <Grid key={item.screen} size={{ xs: 12, sm: 6, md: 3 }}>
            <Card sx={{ height: '100%' }}><CardContent><Stack spacing={1.5} sx={{ alignItems: 'flex-start' }}>
              {item.icon}<Typography variant="h6" sx={{ fontWeight: 700 }}>{item.title}</Typography>
              <Typography variant="body2" color="text.secondary">{item.description}</Typography>
              <Button variant="outlined" size="small" onClick={() => onNavigate(item.screen)}>{item.action}</Button>
            </Stack></CardContent></Card>
          </Grid>
        ))}
      </Grid>

      {error && <ErrorState message={error} onRetry={loadDashboard} />}
      {loading ? <LoadingState /> : (
        <Card><CardContent><Stack spacing={2}>
          <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <Typography variant="h6" sx={{ fontWeight: 700 }}>نوبت‌های پزشکی من</Typography>
            <Button size="small" startIcon={<AddIcon />} onClick={() => onNavigate('doctors-list')}>رزرو نوبت</Button>
          </Box>
          {appointments.length === 0 ? <EmptyState title="نوبتی ثبت نشده است" /> : <Stack spacing={1.5}>
            {appointments.map((a) => <Box key={a.id} sx={{ p: 1.5, borderRadius: 2, border: '1px solid', borderColor: 'divider', display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 2 }}>
              <Box><Typography variant="subtitle2" sx={{ fontWeight: 700 }}>{a.doctor?.name || a.doctorName || `نوبت #${formatPersianPlainNumber(a.id)}`}</Typography>
                <Typography variant="caption" color="text.secondary">{formatDateTime(a.startAt)} — {appointmentSessionTypeLabel(a.sessionType)}</Typography></Box>
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
                <Chip size="small" label={appointmentStatusLabel(a.status)} color={appointmentStatusColor(a.status)} />
                <Button size="small" onClick={() => onNavigate('appointment-detail', { id: a.id })}>
                  {a.status === 'PENDING_PAYMENT' ? 'جزئیات و پرداخت' : 'جزئیات'}
                </Button>
                <TicketReportButton onNavigate={onNavigate} appointmentId={a.id} />
              </Stack>
            </Box>)}
          </Stack>}
        </Stack></CardContent></Card>
      )}
    </Stack>
  );
}

import React, { useCallback, useEffect, useState } from 'react';
import { Box, Button, Card, CardContent, Chip, Grid, Stack, Typography } from '@mui/material';
import { AddCircle as AddIcon, CalendarMonth as ScheduleIcon, LocalHospital as DoctorIcon, Settings as SettingsIcon } from '@mui/icons-material';
import { appointmentService, AppointmentSummary } from '../../services/appointmentService';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { extractErrorMessage } from '../../utils/errorUtils';

interface SeniorDashboardPageProps {
  onNavigate: (screenId: string, params?: Record<string, unknown>) => void;
}

export default function SeniorDashboardPage({ onNavigate }: SeniorDashboardPageProps) {
  const [appointments, setAppointments] = useState<AppointmentSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const loadDashboard = useCallback(async () => {
    setLoading(true); setError('');
    try { const data = await appointmentService.listMyAppointments({ size: 5 }); setAppointments(data?.content || []); }
    catch (err: unknown) { setError(extractErrorMessage(err, 'خطا در بارگذاری صفحه سالمند.')); }
    finally { setLoading(false); }
  }, []);
  useEffect(() => { loadDashboard(); }, [loadDashboard]);

  const actions = [
    { label: 'برنامه من', icon: <ScheduleIcon />, screen: 'my-schedule' },
    { label: 'نوبت پزشک', icon: <DoctorIcon />, screen: 'doctors-list' },
    { label: 'تنظیمات', icon: <SettingsIcon />, screen: 'settings' }
  ];
  return (
    <Stack spacing={3.5} aria-label="داشبورد ویژه سالمندان">
      <Box><Typography variant="h3" sx={{ fontWeight: 800 }} gutterBottom>سلام! برنامه امروز شما</Typography>
        <Typography variant="body1" color="text.secondary">دسترسی آسان به نوبت‌های پزشکی و خدمات سلامت با متن درشت و خوانا</Typography></Box>
      <Grid container spacing={2.5}>{actions.map((action) => <Grid key={action.screen} size={{ xs: 12, sm: 6, md: 4 }}>
        <Button variant="outlined" fullWidth size="large" startIcon={action.icon} onClick={() => onNavigate(action.screen)} sx={{ minHeight: 68, fontWeight: 700, borderRadius: 3, borderWidth: 2 }}>{action.label}</Button>
      </Grid>)}</Grid>
      {error && <ErrorState message={error} onRetry={loadDashboard} />}
      {loading ? <LoadingState /> : <Card sx={{ borderWidth: 2 }}><CardContent sx={{ p: 3 }}><Stack spacing={2.5}>
        <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 1 }}>
          <Typography variant="h5" sx={{ fontWeight: 800 }}>نوبت‌های پزشکی من</Typography>
          <Button variant="text" size="large" startIcon={<AddIcon />} onClick={() => onNavigate('doctors-list')} sx={{ fontWeight: 700 }}>گرفتن نوبت</Button>
        </Box>
        {appointments.length === 0 ? <EmptyState title="نوبتی ثبت نشده است" actionLabel="رزرو نوبت پزشک" onAction={() => onNavigate('doctors-list')} /> : <Stack spacing={2}>
          {appointments.map((a) => <Box key={a.id} sx={{ p: 2, borderRadius: 2.5, border: '2px solid', borderColor: 'divider', display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 2 }}>
            <Box><Typography variant="h6" sx={{ fontWeight: 700 }}>{a.doctor?.name || a.doctorName || `نوبت #${a.id}`}</Typography>
              <Typography variant="body1" color="text.secondary">{new Date(a.startAt).toLocaleString('fa-IR')} — {a.sessionType === 'VIRTUAL' ? 'ویزیت مجازی' : 'مراجعه حضوری'}</Typography></Box>
            <Chip label={a.status === 'CONFIRMED' ? 'تأیید شده' : a.status === 'CANCELLED' ? 'لغو شده' : a.status === 'COMPLETED' ? 'برگزار شده' : a.status} color={a.status === 'CANCELLED' ? 'default' : 'primary'} />
          </Box>)}
        </Stack>}
      </Stack></CardContent></Card>}
    </Stack>
  );
}

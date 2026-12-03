import React, { useCallback, useEffect, useState } from 'react';
import {
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Grid,
  Stack,
  Typography
} from '@mui/material';
import {
  AddCircle as AddIcon,
  CalendarMonth as ScheduleIcon,
  CheckCircle as CompleteIcon,
  LocalHospital as DoctorIcon,
  Settings as SettingsIcon
} from '@mui/icons-material';
import { apiRequest } from '../../services/apiClient';
import { appointmentService, AppointmentSummary } from '../../services/appointmentService';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import CreateReminderDialog from '../reminders/CreateReminderDialog';
import { extractErrorMessage } from '../../utils/errorUtils';

interface TodayReminder {
  id: number;
  title: string;
  remindAt: string;
  status?: string;
  overdue?: boolean;
}

interface SeniorDashboardPageProps {
  onNavigate: (screenId: string, params?: Record<string, unknown>) => void;
}

export default function SeniorDashboardPage({ onNavigate }: SeniorDashboardPageProps) {
  const [todayReminders, setTodayReminders] = useState<TodayReminder[]>([]);
  const [appointments, setAppointments] = useState<AppointmentSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [createOpen, setCreateOpen] = useState(false);

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [remData, apptData] = await Promise.all([
        apiRequest<TodayReminder[]>('/reminders/today'),
        appointmentService.listMyAppointments({ size: 5 })
      ]);
      setTodayReminders(Array.isArray(remData) ? remData : []);
      setAppointments(apptData?.content || []);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در بارگذاری صفحه سالمند.'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard]);

  const handleCompleteReminder = async (id: number) => {
    try {
      await apiRequest(`/reminders/${id}/complete`, { method: 'PATCH' });
      loadDashboard();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در ثبت انجام یادآور.'));
    }
  };

  return (
    <Stack spacing={3.5} aria-label="داشبورد ویژه سالمندان">
      <Box>
        <Typography variant="h3" sx={{ fontWeight: 800 }} gutterBottom>
          سلام! برنامه امروز شما
        </Typography>
        <Typography variant="body1" color="text.secondary">
          دسترسی سریع و آسان به یادآورها و نوبت‌های پزشکی با متن درشت و خوانا
        </Typography>
      </Box>

      {/* Primary Senior Quick Actions (Proposal NFR-01 & section 5) */}
      <Grid container spacing={2.5}>
        <Grid size={{ xs: 12, sm: 6, md: 3 }}>
          <Button
            variant="contained"
            color="primary"
            fullWidth
            size="large"
            startIcon={<AddIcon />}
            onClick={() => setCreateOpen(true)}
            sx={{ minHeight: 68, fontWeight: 800, borderRadius: 3 }}
          >
            یادآور جدید
          </Button>
        </Grid>
        <Grid size={{ xs: 12, sm: 6, md: 3 }}>
          <Button
            variant="outlined"
            color="primary"
            fullWidth
            size="large"
            startIcon={<ScheduleIcon />}
            onClick={() => onNavigate('my-schedule')}
            sx={{ minHeight: 68, fontWeight: 700, borderRadius: 3, borderWidth: 2 }}
          >
            برنامه من
          </Button>
        </Grid>
        <Grid size={{ xs: 12, sm: 6, md: 3 }}>
          <Button
            variant="outlined"
            color="secondary"
            fullWidth
            size="large"
            startIcon={<DoctorIcon />}
            onClick={() => onNavigate('doctors-list')}
            sx={{ minHeight: 68, fontWeight: 700, borderRadius: 3, borderWidth: 2 }}
          >
            نوبت پزشک
          </Button>
        </Grid>
        <Grid size={{ xs: 12, sm: 6, md: 3 }}>
          <Button
            variant="outlined"
            color="inherit"
            fullWidth
            size="large"
            startIcon={<SettingsIcon />}
            onClick={() => onNavigate('settings')}
            sx={{ minHeight: 68, fontWeight: 700, borderRadius: 3, borderWidth: 2 }}
          >
            تنظیمات
          </Button>
        </Grid>
      </Grid>

      {error && <ErrorState message={error} onRetry={loadDashboard} />}

      {loading ? (
        <LoadingState />
      ) : (
        <Grid container spacing={3}>
          <Grid size={{ xs: 12, md: 6 }}>
            <Card sx={{ borderWidth: 2 }}>
              <CardContent sx={{ p: 3 }}>
                <Stack spacing={2.5}>
                  <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 1 }}>
                    <Typography variant="h5" sx={{ fontWeight: 800 }}>
                      یادآورهای امروز
                    </Typography>
                    <Button
                      variant="text"
                      size="large"
                      onClick={() => onNavigate('reminders-list')}
                      sx={{ fontWeight: 700 }}
                    >
                      همه یادآورها
                    </Button>
                  </Box>

                  {todayReminders.length === 0 ? (
                    <EmptyState
                      title="برای امروز یادآوری ندارید"
                      actionLabel="یادآور جدید"
                      onAction={() => setCreateOpen(true)}
                    />
                  ) : (
                    <Stack spacing={2}>
                      {todayReminders.map((r) => {
                        const completed = r.status === 'COMPLETED';
                        return (
                          <Box
                            key={r.id}
                            sx={{
                              p: 2,
                              borderRadius: 2.5,
                              border: '2px solid',
                              borderColor: completed ? 'success.light' : 'divider',
                              display: 'flex',
                              justifyContent: 'space-between',
                              alignItems: 'center',
                              gap: 2
                            }}
                          >
                            <Box>
                              <Typography
                                variant="h6"
                                sx={{ fontWeight: 700, textDecoration: completed ? 'line-through' : 'none' }}
                              >
                                {r.title}
                              </Typography>
                              <Typography variant="body1" color="text.secondary">
                                ساعت{' '}
                                {r.remindAt
                                  ? new Date(r.remindAt).toLocaleTimeString('fa-IR', {
                                      hour: '2-digit',
                                      minute: '2-digit'
                                    })
                                  : '—'}
                              </Typography>
                            </Box>
                            {completed ? (
                              <Chip label="انجام شد" color="success" />
                            ) : (
                              <Button
                                variant="contained"
                                color="success"
                                size="large"
                                startIcon={<CompleteIcon />}
                                onClick={() => handleCompleteReminder(r.id)}
                                sx={{ minHeight: 48, flexShrink: 0 }}
                              >
                                انجام شد
                              </Button>
                            )}
                          </Box>
                        );
                      })}
                    </Stack>
                  )}
                </Stack>
              </CardContent>
            </Card>
          </Grid>

          <Grid size={{ xs: 12, md: 6 }}>
            <Card sx={{ borderWidth: 2 }}>
              <CardContent sx={{ p: 3 }}>
                <Stack spacing={2.5}>
                  <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 1 }}>
                    <Typography variant="h5" sx={{ fontWeight: 800 }}>
                      نوبت‌های پزشکی من
                    </Typography>
                    <Button
                      variant="text"
                      size="large"
                      onClick={() => onNavigate('doctors-list')}
                      sx={{ fontWeight: 700 }}
                    >
                      گرفتن نوبت
                    </Button>
                  </Box>

                  {appointments.length === 0 ? (
                    <EmptyState
                      title="نوبتی ثبت نشده است"
                      actionLabel="رزرو نوبت پزشک"
                      onAction={() => onNavigate('doctors-list')}
                    />
                  ) : (
                    <Stack spacing={2}>
                      {appointments.map((a) => (
                        <Box
                          key={a.id}
                          sx={{
                            p: 2,
                            borderRadius: 2.5,
                            border: '2px solid',
                            borderColor: 'divider',
                            display: 'flex',
                            justifyContent: 'space-between',
                            alignItems: 'center',
                            gap: 2
                          }}
                        >
                          <Box>
                            <Typography variant="h6" sx={{ fontWeight: 700 }}>
                              {a.doctor?.name || a.doctorName || `نوبت #${a.id}`}
                            </Typography>
                            <Typography variant="body1" color="text.secondary">
                              {new Date(a.startAt).toLocaleString('fa-IR')} —{' '}
                              {a.sessionType === 'VIRTUAL' ? 'ویزیت مجازی' : 'مراجعه حضوری'}
                            </Typography>
                          </Box>
                          <Chip
                            label={
                              a.status === 'CONFIRMED'
                                ? 'تأیید شده'
                                : a.status === 'CANCELLED'
                                ? 'لغو شده'
                                : a.status === 'COMPLETED'
                                ? 'برگزار شده'
                                : a.status
                            }
                            color={a.status === 'CANCELLED' ? 'default' : 'primary'}
                          />
                        </Box>
                      ))}
                    </Stack>
                  )}
                </Stack>
              </CardContent>
            </Card>
          </Grid>
        </Grid>
      )}

      <CreateReminderDialog
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        onCreated={loadDashboard}
        largeControls
      />
    </Stack>
  );
}

import React, { useCallback, useEffect, useState } from 'react';
import {
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Grid,
  IconButton,
  Stack,
  Tooltip,
  Typography
} from '@mui/material';
import {
  Add as AddIcon,
  CalendarMonth as ScheduleIcon,
  CheckCircle as CompleteIcon,
  LocalHospital as DoctorIcon,
  MedicalServices as AssessmentIcon,
  NotificationsActive as ReminderIcon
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
  isCompleted?: boolean;
}

interface PatientDashboardPageProps {
  onNavigate: (screenId: string, params?: Record<string, unknown>) => void;
}

export default function PatientDashboardPage({ onNavigate }: PatientDashboardPageProps) {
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
      setError(extractErrorMessage(err, 'خطا در بارگذاری داشبورد.'));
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
      setError(extractErrorMessage(err, 'خطا در تکمیل یادآور.'));
    }
  };

  return (
    <Stack spacing={3}>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 2 }}>
        <Box>
          <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
            داشبورد سلامت من
          </Typography>
          <Typography variant="body2" color="text.secondary">
            خلاصه برنامه امروز، یادآورهای دارویی و نوبت‌های پزشکی شما
          </Typography>
        </Box>
        <Button variant="contained" startIcon={<AddIcon />} onClick={() => setCreateOpen(true)}>
          یادآور جدید
        </Button>
      </Box>

      {/* Quick Actions */}
      <Grid container spacing={2}>
        <Grid size={{ xs: 12, sm: 6, md: 3 }}>
          <Card sx={{ height: '100%' }}>
            <CardContent>
              <Stack spacing={1.5} sx={{ alignItems: 'flex-start' }}>
                <ReminderIcon color="primary" fontSize="large" />
                <Typography variant="h6" sx={{ fontWeight: 700 }}>یادآورهای من</Typography>
                <Typography variant="body2" color="text.secondary">مدیریت داروها و کارهای روزانه</Typography>
                <Button variant="outlined" size="small" onClick={() => onNavigate('reminders-list')}>
                  مشاهده یادآورها
                </Button>
              </Stack>
            </CardContent>
          </Card>
        </Grid>

        <Grid size={{ xs: 12, sm: 6, md: 3 }}>
          <Card sx={{ height: '100%' }}>
            <CardContent>
              <Stack spacing={1.5} sx={{ alignItems: 'flex-start' }}>
                <DoctorIcon color="secondary" fontSize="large" />
                <Typography variant="h6" sx={{ fontWeight: 700 }}>نوبت‌دهی پزشک</Typography>
                <Typography variant="body2" color="text.secondary">رزرو نوبت حضوری یا مجازی</Typography>
                <Button variant="outlined" size="small" color="secondary" onClick={() => onNavigate('doctors-list')}>
                  جستجوی پزشک
                </Button>
              </Stack>
            </CardContent>
          </Card>
        </Grid>

        <Grid size={{ xs: 12, sm: 6, md: 3 }}>
          <Card sx={{ height: '100%' }}>
            <CardContent>
              <Stack spacing={1.5} sx={{ alignItems: 'flex-start' }}>
                <AssessmentIcon color="warning" fontSize="large" />
                <Typography variant="h6" sx={{ fontWeight: 700 }}>ارزیابی علائم</Typography>
                <Typography variant="body2" color="text.secondary">پیشنهاد تخصص پزشکی مناسب</Typography>
                <Button variant="outlined" size="small" color="warning" onClick={() => onNavigate('initial-assessment')}>
                  شروع ارزیابی
                </Button>
              </Stack>
            </CardContent>
          </Card>
        </Grid>

        <Grid size={{ xs: 12, sm: 6, md: 3 }}>
          <Card sx={{ height: '100%' }}>
            <CardContent>
              <Stack spacing={1.5} sx={{ alignItems: 'flex-start' }}>
                <ScheduleIcon color="success" fontSize="large" />
                <Typography variant="h6" sx={{ fontWeight: 700 }}>برنامه روزانه</Typography>
                <Typography variant="body2" color="text.secondary">نمای یکپارچه تقویم سلامت</Typography>
                <Button variant="outlined" size="small" color="success" onClick={() => onNavigate('my-schedule')}>
                  مشاهده تقویم
                </Button>
              </Stack>
            </CardContent>
          </Card>
        </Grid>
      </Grid>

      {error && <ErrorState message={error} onRetry={loadDashboard} />}

      {loading ? (
        <LoadingState />
      ) : (
        <Grid container spacing={3}>
          <Grid size={{ xs: 12, md: 6 }}>
            <Card>
              <CardContent>
                <Stack spacing={2}>
                  <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <Typography variant="h6" sx={{ fontWeight: 700 }}>
                      یادآورهای امروز
                    </Typography>
                    <Button size="small" startIcon={<AddIcon />} onClick={() => onNavigate('reminders-list')}>
                      مدیریت
                    </Button>
                  </Box>
                  {todayReminders.length === 0 ? (
                    <EmptyState title="یادآوری برای امروز ثبت نشده است" />
                  ) : (
                    <Stack spacing={1.5}>
                      {todayReminders.map((r) => {
                        const completed = r.isCompleted || r.status === 'COMPLETED';
                        return (
                          <Box
                            key={r.id}
                            sx={{
                              p: 1.5,
                              borderRadius: 2,
                              border: '1px solid',
                              borderColor: 'divider',
                              display: 'flex',
                              justifyContent: 'space-between',
                              alignItems: 'center'
                            }}
                          >
                            <Box>
                              <Typography variant="subtitle2" sx={{ fontWeight: 700, textDecoration: completed ? 'line-through' : 'none' }}>
                                {r.title}
                              </Typography>
                              <Typography variant="caption" color="text.secondary">
                                {r.remindAt ? new Date(r.remindAt).toLocaleTimeString('fa-IR', { hour: '2-digit', minute: '2-digit' }) : '—'}
                              </Typography>
                            </Box>
                            {completed ? (
                              <Chip label="انجام شد" size="small" color="success" />
                            ) : (
                              <Tooltip title="تکمیل">
                                <IconButton color="success" onClick={() => handleCompleteReminder(r.id)}>
                                  <CompleteIcon />
                                </IconButton>
                              </Tooltip>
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
            <Card>
              <CardContent>
                <Stack spacing={2}>
                  <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <Typography variant="h6" sx={{ fontWeight: 700 }}>
                      نوبت‌های پزشکی من
                    </Typography>
                    <Button size="small" onClick={() => onNavigate('doctors-list')}>
                      رزرو نوبت
                    </Button>
                  </Box>
                  {appointments.length === 0 ? (
                    <EmptyState title="نوبتی ثبت نشده است" />
                  ) : (
                    <Stack spacing={1.5}>
                      {appointments.map((a) => (
                        <Box
                          key={a.id}
                          sx={{
                            p: 1.5,
                            borderRadius: 2,
                            border: '1px solid',
                            borderColor: 'divider',
                            display: 'flex',
                            justifyContent: 'space-between',
                            alignItems: 'center'
                          }}
                        >
                          <Box>
                            <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                              {a.doctor?.name || a.doctorName || `نوبت #${a.id}`}
                            </Typography>
                            <Typography variant="caption" color="text.secondary">
                              {new Date(a.startAt).toLocaleString('fa-IR')} — {a.sessionType === 'VIRTUAL' ? 'مجازی' : 'حضوری'}
                            </Typography>
                          </Box>
                          <Chip
                            size="small"
                            label={a.status}
                            color={a.status === 'CONFIRMED' ? 'success' : a.status === 'CANCELLED' ? 'error' : 'default'}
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
      />
    </Stack>
  );
}

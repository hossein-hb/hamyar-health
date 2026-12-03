import React, { useCallback, useEffect, useState } from 'react';
import {
  Box,
  Card,
  CardContent,
  Chip,
  Stack,
  TextField,
  Typography
} from '@mui/material';
import { apiRequest } from '../../services/apiClient';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { extractErrorMessage } from '../../utils/errorUtils';

interface ScheduleResponse {
  date?: string;
  reminders?: Array<{ id: number; title: string; remindAt: string; status?: string }>;
  appointments?: Array<{
    id: number;
    doctorName?: string;
    doctor?: { id: number; name: string };
    startAt: string;
    sessionType: string;
    status: string;
  }>;
}

export default function MySchedulePage() {
  const [date, setDate] = useState(() => new Date().toISOString().slice(0, 10));
  const [schedule, setSchedule] = useState<ScheduleResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const fetchSchedule = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await apiRequest<ScheduleResponse>(`/schedule?date=${date}`);
      setSchedule(data);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در دریافت برنامه روزانه.'));
    } finally {
      setLoading(false);
    }
  }, [date]);

  useEffect(() => {
    fetchSchedule();
  }, [fetchSchedule]);

  const reminders = schedule?.reminders || [];
  const appointments = schedule?.appointments || [];

  return (
    <Stack spacing={3}>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 2 }}>
        <Box>
          <Typography variant="h4" sx={{ fontWeight: 800 }}>
            برنامه روزانه من
          </Typography>
          <Typography variant="body2" color="text.secondary">
            مشاهده یکپارچه یادآورها و نوبت‌های پزشکی در تاریخ انتخاب‌شده
          </Typography>
        </Box>
        <TextField
          label="انتخاب تاریخ"
          type="date"
          value={date}
          onChange={(e) => setDate(e.target.value)}
          sx={{ width: 200 }}
          slotProps={{ inputLabel: { shrink: true } }}
        />
      </Box>

      {error && <ErrorState message={error} onRetry={fetchSchedule} />}

      {loading ? (
        <LoadingState />
      ) : reminders.length === 0 && appointments.length === 0 ? (
        <EmptyState
          title="برنامه‌ای برای این روز ثبت نشده است"
          description="در تاریخ انتخاب‌شده هیچ یادآور یا نوبت پزشکی فعالی وجود ندارد."
        />
      ) : (
        <Stack spacing={2}>
          {appointments.map((a) => (
            <Card key={`appt-${a.id}`}>
              <CardContent sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <Box>
                  <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                    نوبت پزشکی: {a.doctor?.name || a.doctorName || `#${a.id}`}
                  </Typography>
                  <Typography variant="body2" color="text.secondary">
                    ساعت {new Date(a.startAt).toLocaleTimeString('fa-IR', { hour: '2-digit', minute: '2-digit' })} — {a.sessionType === 'VIRTUAL' ? 'مجازی' : 'حضوری'}
                  </Typography>
                </Box>
                <Chip label={a.status} color="secondary" size="small" />
              </CardContent>
            </Card>
          ))}

          {reminders.map((r) => (
            <Card key={`rem-${r.id}`}>
              <CardContent sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <Box>
                  <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                    یادآور: {r.title}
                  </Typography>
                  <Typography variant="body2" color="text.secondary">
                    ساعت {new Date(r.remindAt).toLocaleTimeString('fa-IR', { hour: '2-digit', minute: '2-digit' })}
                  </Typography>
                </Box>
                <Chip label={r.status || 'فعال'} color="primary" size="small" />
              </CardContent>
            </Card>
          ))}
        </Stack>
      )}
    </Stack>
  );
}

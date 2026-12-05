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
  IconButton,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  TextField,
  Typography
} from '@mui/material';
import { Add as AddIcon, Delete as DeleteIcon } from '@mui/icons-material';
import {
  appointmentService,
  AppointmentSummary,
  AvailabilitySlot
} from '../../services/appointmentService';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';

export default function DoctorDashboardPage() {
  const [appointments, setAppointments] = useState<AppointmentSummary[]>([]);
  const [slots, setSlots] = useState<AvailabilitySlot[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // New slot dialog
  const [slotDialogOpen, setSlotDialogOpen] = useState(false);
  const [startAt, setStartAt] = useState('');
  const [endAt, setEndAt] = useState('');
  const [sessionType, setSessionType] = useState<'VIRTUAL' | 'IN_PERSON'>('VIRTUAL');
  const [saving, setSaving] = useState(false);

  const loadDoctorData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [apptsRes, slotsRes] = await Promise.all([
        appointmentService.getDoctorOwnAppointments({ size: 20 }),
        appointmentService.getDoctorOwnSlots(false)
      ]);
      setAppointments(apptsRes?.content || []);
      setSlots(Array.isArray(slotsRes) ? slotsRes : []);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'خطا در بارگذاری میز کار پزشک.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadDoctorData();
  }, [loadDoctorData]);

  const handleCreateSlot = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!startAt || !endAt) return;
    setSaving(true);
    try {
      await appointmentService.createDoctorSlot({
        startAt: new Date(startAt).toISOString(),
        endAt: new Date(endAt).toISOString(),
        sessionType
      });
      setSlotDialogOpen(false);
      loadDoctorData();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'خطا در ثبت ساعت حضور.');
    } finally {
      setSaving(false);
    }
  };

  const handleDeleteSlot = async (slotId: number) => {
    try {
      await appointmentService.deleteDoctorSlot(slotId);
      loadDoctorData();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'خطا در حذف ساعت حضور.');
    }
  };

  return (
    <Stack spacing={3}>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 2 }}>
        <Box>
          <Typography variant="h4" sx={{ fontWeight: 800 }}>
            میز کار پزشک
          </Typography>
          <Typography variant="body2" color="text.secondary">
            مدیریت نوبت‌های بیماران و زمان‌های آزاد ویزیت
          </Typography>
        </Box>
        <Button variant="contained" startIcon={<AddIcon />} onClick={() => setSlotDialogOpen(true)}>
          افزودن ساعت حضور
        </Button>
      </Box>

      {error && <ErrorState message={error} onRetry={loadDoctorData} />}

      {loading ? (
        <LoadingState />
      ) : (
        <Grid container spacing={3}>
          <Grid size={{ xs: 12, md: 6 }}>
            <Card>
              <CardContent>
                <Typography variant="h6" sx={{ fontWeight: 700, mb: 2 }}>
                  نوبت‌های رزروشده
                </Typography>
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
                            {a.patientName || `بیمار #${a.patientId || a.id}`}
                          </Typography>
                          <Typography variant="caption" color="text.secondary">
                            {new Date(a.startAt).toLocaleString('fa-IR')} — {a.sessionType === 'VIRTUAL' ? 'مجازی' : 'حضوری'}
                          </Typography>
                        </Box>
                        <Chip size="small" label={a.status} color="primary" />
                      </Box>
                    ))}
                  </Stack>
                )}
              </CardContent>
            </Card>
          </Grid>

          <Grid size={{ xs: 12, md: 6 }}>
            <Card>
              <CardContent>
                <Typography variant="h6" sx={{ fontWeight: 700, mb: 2 }}>
                  ساعات حضور تعریف‌شده
                </Typography>
                {slots.length === 0 ? (
                  <EmptyState title="ساعت حضوری تعریف نشده است" />
                ) : (
                  <Stack spacing={1.5}>
                    {slots.map((s) => (
                      <Box
                        key={s.id}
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
                            {new Date(s.startAt).toLocaleString('fa-IR')}
                          </Typography>
                          <Typography variant="caption" color="text.secondary">
                            {s.sessionType === 'VIRTUAL' ? 'مجازی' : 'حضوری'}
                          </Typography>
                        </Box>
                        <IconButton color="error" onClick={() => handleDeleteSlot(s.id)} aria-label="حذف">
                          <DeleteIcon />
                        </IconButton>
                      </Box>
                    ))}
                  </Stack>
                )}
              </CardContent>
            </Card>
          </Grid>
        </Grid>
      )}

      <Dialog open={slotDialogOpen} onClose={() => setSlotDialogOpen(false)} maxWidth="xs" fullWidth>
        <Box component="form" onSubmit={handleCreateSlot}>
          <DialogTitle>افزودن ساعت حضور جدید</DialogTitle>
          <DialogContent>
            <Stack spacing={2.5} sx={{ mt: 1 }}>
              <TextField
                label="زمان شروع"
                type="datetime-local"
                value={startAt}
                onChange={(e) => setStartAt(e.target.value)}
                required
                slotProps={{ inputLabel: { shrink: true } }}
              />
              <TextField
                label="زمان پایان"
                type="datetime-local"
                value={endAt}
                onChange={(e) => setEndAt(e.target.value)}
                required
                slotProps={{ inputLabel: { shrink: true } }}
              />
              <FormControl fullWidth size="small">
                <InputLabel>نوع ویزیت</InputLabel>
                <Select
                  value={sessionType}
                  label="نوع ویزیت"
                  onChange={(e) => setSessionType(e.target.value as 'VIRTUAL' | 'IN_PERSON')}
                >
                  <MenuItem value="VIRTUAL">مجازی</MenuItem>
                  <MenuItem value="IN_PERSON">حضوری</MenuItem>
                </Select>
              </FormControl>
            </Stack>
          </DialogContent>
          <DialogActions sx={{ px: 3, pb: 2 }}>
            <Button onClick={() => setSlotDialogOpen(false)}>انصراف</Button>
            <Button type="submit" variant="contained" disabled={saving}>
              {saving ? 'در حال ثبت...' : 'ثبت ساعت'}
            </Button>
          </DialogActions>
        </Box>
      </Dialog>
    </Stack>
  );
}

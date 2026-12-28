import React, { useCallback, useEffect, useState } from 'react';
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
  FormControl,
  Grid,
  IconButton,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  TextField,
  Tooltip,
  Typography
} from '@mui/material';
import {
  Add as AddIcon,
  CheckCircle as CompleteIcon,
  Delete as DeleteIcon
} from '@mui/icons-material';
import {
  appointmentService,
  AppointmentSummary,
  AvailabilitySlot
} from '../../services/appointmentService';
import JalaliDateTimePicker from '../../components/common/JalaliDateTimePicker';
import SimplePagination from '../../components/common/SimplePagination';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import TicketReportButton from '../../components/tickets/TicketReportButton';
import { extractErrorMessage, extractFieldErrors } from '../../utils/errorUtils';
import { formatDateTime } from '../tickets/ticketLabels';
import {
  appointmentStatusColor,
  appointmentStatusLabel
} from '../appointments/appointmentLabels';
import { formatPersianPlainNumber } from '../../utils/text';

interface DoctorDashboardPageProps {
  initialSection?: 'overview' | 'availability';
  onNavigate?: (screenId: string, params?: Record<string, unknown>) => void;
}

const APPOINTMENTS_PAGE_SIZE = 10;
const SLOTS_PAGE_SIZE = 5;

const byStartAtAscending = (a: AppointmentSummary, b: AppointmentSummary): number =>
  new Date(a.startAt).getTime() - new Date(b.startAt).getTime();

export default function DoctorDashboardPage({ initialSection = 'overview', onNavigate }: DoctorDashboardPageProps) {
  const [appointments, setAppointments] = useState<AppointmentSummary[]>([]);
  const [appointmentsPage, setAppointmentsPage] = useState(0);
  const [appointmentsTotalPages, setAppointmentsTotalPages] = useState(0);
  const [slots, setSlots] = useState<AvailabilitySlot[]>([]);
  const [slotsPage, setSlotsPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // New slot dialog
  const [slotDialogOpen, setSlotDialogOpen] = useState(false);
  const [startAt, setStartAt] = useState('');
  const [endAt, setEndAt] = useState('');
  const [sessionType, setSessionType] = useState<'VIRTUAL' | 'IN_PERSON' | 'BOTH'>('VIRTUAL');
  const [locationAddress, setLocationAddress] = useState('');
  const [dialogError, setDialogError] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);

  const loadDoctorData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [apptsRes, slotsRes] = await Promise.all([
        appointmentService.getDoctorOwnAppointments({
          page: appointmentsPage,
          size: APPOINTMENTS_PAGE_SIZE
        }),
        appointmentService.getDoctorOwnSlots(false)
      ]);
      const content = [...(apptsRes?.content || [])].sort(byStartAtAscending);
      setAppointments(content);
      setAppointmentsTotalPages(apptsRes?.totalPages ?? 0);
      const loadedSlots = Array.isArray(slotsRes) ? slotsRes : [];
      setSlots(loadedSlots);
      setSlotsPage((previous) =>
        Math.min(previous, Math.max(0, Math.ceil(loadedSlots.length / SLOTS_PAGE_SIZE) - 1))
      );
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در بارگذاری میز کار پزشک.'));
    } finally {
      setLoading(false);
    }
  }, [appointmentsPage]);

  useEffect(() => {
    loadDoctorData();
  }, [loadDoctorData]);

  const openSlotDialog = () => {
    setDialogError('');
    setFieldErrors({});
    setSlotDialogOpen(true);
  };

  const handleCreateSlot = async (e: React.FormEvent) => {
    e.preventDefault();
    if (saving) return;

    const nextFieldErrors: Record<string, string> = {};
    if (!startAt) nextFieldErrors.startAt = 'تاریخ و ساعت شروع را انتخاب کنید.';
    if (!endAt) nextFieldErrors.endAt = 'تاریخ و ساعت پایان را انتخاب کنید.';
    if (startAt && endAt && new Date(endAt) <= new Date(startAt)) {
      nextFieldErrors.endAt = 'زمان پایان باید بعد از زمان شروع باشد.';
    }
    if ((sessionType === 'IN_PERSON' || sessionType === 'BOTH') && !locationAddress.trim()) {
      nextFieldErrors.locationAddress = 'برای ویزیت حضوری، نشانی مطب الزامی است.';
    }

    if (Object.keys(nextFieldErrors).length > 0) {
      setFieldErrors(nextFieldErrors);
      setDialogError('لطفاً خطاهای فرم را برطرف کنید.');
      return;
    }

    setSaving(true);
    setDialogError('');
    setFieldErrors({});
    try {
      await appointmentService.createDoctorSlot({
        startAt: new Date(startAt).toISOString(),
        endAt: new Date(endAt).toISOString(),
        sessionType,
        locationAddress:
          sessionType === 'IN_PERSON' || sessionType === 'BOTH'
            ? locationAddress.trim()
            : undefined
      });
      setSlotDialogOpen(false);
      setStartAt('');
      setEndAt('');
      setLocationAddress('');
      loadDoctorData();
    } catch (err: unknown) {
      setDialogError(extractErrorMessage(err, 'خطا در ثبت ساعت حضور.'));
      setFieldErrors(extractFieldErrors(err));
    } finally {
      setSaving(false);
    }
  };

  const handleDeleteSlot = async (slotId: number) => {
    try {
      await appointmentService.deleteDoctorSlot(slotId);
      loadDoctorData();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در حذف ساعت حضور.'));
    }
  };

  const handleCompleteAppointment = async (appointmentId: number) => {
    try {
      await appointmentService.completeAppointment(appointmentId);
      loadDoctorData();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در تکمیل نوبت.'));
    }
  };

  const appointmentsCard = (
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
                  alignItems: 'center',
                  flexWrap: 'wrap',
                  gap: 1.5,
                  transition: 'border-color .2s ease, box-shadow .2s ease',
                  '&:hover': { borderColor: 'primary.light', boxShadow: '0 4px 14px rgba(15,118,110,.08)' }
                }}
              >
                <Box sx={{ minWidth: 0 }}>
                  <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                    {a.patient?.name || a.patientName || `بیمار #${formatPersianPlainNumber(a.patientId || a.id)}`}
                  </Typography>
                  <Typography variant="caption" color="text.secondary">
                    {formatDateTime(a.startAt)} — {a.sessionType === 'VIRTUAL' ? 'مجازی' : 'حضوری'}
                  </Typography>
                </Box>
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
                  {onNavigate && (
                    <Button
                      variant="outlined"
                      size="small"
                      onClick={() => onNavigate('appointment-detail', { id: a.id })}
                    >
                      جزئیات
                    </Button>
                  )}
                  <TicketReportButton onNavigate={onNavigate} appointmentId={a.id} />
                  {a.status === 'CONFIRMED' && (
                    <Tooltip title="ثبت اتمام ویزیت">
                      <IconButton
                        color="success"
                        size="small"
                        onClick={() => handleCompleteAppointment(a.id)}
                        aria-label="اتمام ویزیت"
                      >
                        <CompleteIcon />
                      </IconButton>
                    </Tooltip>
                  )}
                  <Chip
                    size="small"
                    label={appointmentStatusLabel(a.status)}
                    color={appointmentStatusColor(a.status)}
                  />
                </Stack>
              </Box>
            ))}
            <SimplePagination
              page={appointmentsPage}
              totalPages={appointmentsTotalPages}
              onChange={(nextPage) => setAppointmentsPage(nextPage)}
              disabled={loading}
              ariaLabel="صفحه‌بندی نوبت‌های پزشک"
            />
          </Stack>
        )}
      </CardContent>
    </Card>
  );

  const slotsTotalPages = Math.ceil(slots.length / SLOTS_PAGE_SIZE);
  const pagedSlots = slots.slice(
    slotsPage * SLOTS_PAGE_SIZE,
    slotsPage * SLOTS_PAGE_SIZE + SLOTS_PAGE_SIZE
  );

  const slotsCard = (
    <Card sx={{ height: '100%' }}>
      <CardContent>
        <Typography variant="h6" sx={{ fontWeight: 700, mb: 2 }}>
          ساعات حضور تعریف‌شده
        </Typography>
        {slots.length === 0 ? (
          <EmptyState
            title="ساعت حضوری تعریف نشده است"
            actionLabel="افزودن ساعت حضور"
            onAction={openSlotDialog}
          />
        ) : (
          <Stack spacing={1.5}>
            {pagedSlots.map((s) => (
              <Box
                key={s.id}
                sx={{
                  p: 1.5,
                  borderRadius: 2,
                  border: '1px solid',
                  borderColor: 'divider',
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  flexWrap: 'wrap',
                  gap: 1.5
                }}
              >
                <Box sx={{ minWidth: 0 }}>
                  <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                    {formatDateTime(s.startAt)}
                  </Typography>
                  <Typography variant="caption" color="text.secondary">
                    {s.sessionType === 'VIRTUAL'
                      ? 'مجازی'
                      : s.sessionType === 'BOTH'
                      ? 'حضوری و مجازی'
                      : 'حضوری'}
                    {s.locationAddress ? ` — ${s.locationAddress}` : ''}
                  </Typography>
                </Box>
                <IconButton color="error" onClick={() => handleDeleteSlot(s.id)} aria-label="حذف">
                  <DeleteIcon />
                </IconButton>
              </Box>
            ))}
            <SimplePagination
              page={slotsPage}
              totalPages={slotsTotalPages}
              onChange={setSlotsPage}
              ariaLabel="صفحه‌بندی ساعات حضور"
            />
          </Stack>
        )}
      </CardContent>
    </Card>
  );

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
            {initialSection === 'availability' ? 'مدیریت ساعات حضور پزشک' : 'میز کار پزشک'}
          </Typography>
          <Typography variant="body2" color="text.secondary">
            مدیریت نوبت‌های بیماران و زمان‌های آزاد ویزیت حضوری و مجازی
          </Typography>
        </Box>
        <Button variant="contained" startIcon={<AddIcon />} onClick={openSlotDialog}>
          افزودن ساعت حضور
        </Button>
      </Box>

      {error && <ErrorState message={error} onRetry={loadDoctorData} />}

      {loading ? (
        <LoadingState />
      ) : initialSection === 'availability' ? (
        slotsCard
      ) : (
        <Grid container spacing={3} sx={{ alignItems: 'stretch' }}>
          <Grid size={{ xs: 12, md: 6 }}>{appointmentsCard}</Grid>
          <Grid size={{ xs: 12, md: 6 }}>{slotsCard}</Grid>
        </Grid>
      )}

      <Dialog open={slotDialogOpen} onClose={() => !saving && setSlotDialogOpen(false)} maxWidth="sm" fullWidth>
        <Box component="form" onSubmit={handleCreateSlot} noValidate>
          <DialogTitle>افزودن ساعت حضور جدید</DialogTitle>
          <DialogContent>
            <Stack spacing={2.5} sx={{ mt: 1 }}>
              {dialogError && (
                <Alert severity="error" role="alert">
                  {dialogError}
                </Alert>
              )}
              <JalaliDateTimePicker
                label="زمان شروع"
                value={startAt}
                onChange={(next) => {
                  setStartAt(next);
                  if (fieldErrors.startAt) setFieldErrors((p) => ({ ...p, startAt: '' }));
                }}
                required
                disabled={saving}
                error={Boolean(fieldErrors.startAt)}
                helperText={fieldErrors.startAt}
              />
              <JalaliDateTimePicker
                label="زمان پایان"
                value={endAt}
                onChange={(next) => {
                  setEndAt(next);
                  if (fieldErrors.endAt) setFieldErrors((p) => ({ ...p, endAt: '' }));
                }}
                required
                disabled={saving}
                error={Boolean(fieldErrors.endAt)}
                helperText={fieldErrors.endAt}
              />
              <FormControl fullWidth size="small">
                <InputLabel>نوع ویزیت</InputLabel>
                <Select
                  value={sessionType}
                  label="نوع ویزیت"
                  disabled={saving}
                  onChange={(e) => setSessionType(e.target.value as 'VIRTUAL' | 'IN_PERSON' | 'BOTH')}
                >
                  <MenuItem value="VIRTUAL">مجازی</MenuItem>
                  <MenuItem value="IN_PERSON">حضوری</MenuItem>
                  <MenuItem value="BOTH">هر دو (حضوری و مجازی)</MenuItem>
                </Select>
              </FormControl>
              {(sessionType === 'IN_PERSON' || sessionType === 'BOTH') && (
                <TextField
                  label="نشانی مطب / مرکز درمانی"
                  value={locationAddress}
                  onChange={(e) => {
                    setLocationAddress(e.target.value);
                    if (fieldErrors.locationAddress) setFieldErrors((p) => ({ ...p, locationAddress: '' }));
                  }}
                  required
                  disabled={saving}
                  error={Boolean(fieldErrors.locationAddress)}
                  helperText={fieldErrors.locationAddress}
                />
              )}
            </Stack>
          </DialogContent>
          <DialogActions sx={{ px: 3, pb: 2 }}>
            <Button onClick={() => setSlotDialogOpen(false)} disabled={saving}>
              انصراف
            </Button>
            <Button type="submit" variant="contained" disabled={saving}>
              {saving ? 'در حال ثبت...' : 'ثبت ساعت'}
            </Button>
          </DialogActions>
        </Box>
      </Dialog>
    </Stack>
  );
}

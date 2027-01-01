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
  FormControl,
  Grid,
  IconButton,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  Tooltip,
  Typography
} from '@mui/material';
import {
  Add as AddIcon,
  CheckCircle as CompleteIcon,
  Delete as DeleteIcon,
  EventAvailable as AvailabilityIcon,
  Payments as PaymentsIcon,
  AccountBalanceWallet as WalletIcon,
  NotificationsActive as ReminderIcon,
  ConfirmationNumber as TicketIcon,
  CalendarMonth as TodayIcon,
  Event as UpcomingIcon,
  ListAlt as TotalIcon,
  Schedule as SlotIcon,
  MedicalServices as DoctorIcon,
  ArrowBack as ArrowIcon
} from '@mui/icons-material';
import {
  appointmentService,
  AppointmentSummary,
  AvailabilitySlot,
  SavedAddress
} from '../../services/appointmentService';
import JalaliDateTimePicker from '../../components/common/JalaliDateTimePicker';
import SimplePagination from '../../components/common/SimplePagination';
import DashboardHero from '../../components/common/DashboardHero';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import TicketReportButton from '../../components/tickets/TicketReportButton';
import { extractErrorMessage, extractFieldErrors } from '../../utils/errorUtils';
import { formatDateTime } from '../tickets/ticketLabels';
import {
  appointmentStatusColor,
  appointmentStatusLabel
} from '../appointments/appointmentLabels';
import { formatPersianPlainNumber } from '../../utils/text';
import { formatAddressText } from '../../utils/address';
import DoctorAddressDialog from './DoctorAddressDialog';

interface DoctorDashboardPageProps {
  initialSection?: 'overview' | 'availability';
  onNavigate?: (screenId: string, params?: Record<string, unknown>) => void;
}

const APPOINTMENTS_PAGE_SIZE = 10;
const SLOTS_PAGE_SIZE = 20;

const byStartAtAscending = <T extends { startAt: string }>(a: T, b: T): number =>
  new Date(a.startAt).getTime() - new Date(b.startAt).getTime();

function isSameDay(a: Date, b: Date): boolean {
  return (
    a.getFullYear() === b.getFullYear() &&
    a.getMonth() === b.getMonth() &&
    a.getDate() === b.getDate()
  );
}

export default function DoctorDashboardPage({ initialSection = 'overview', onNavigate }: DoctorDashboardPageProps) {
  const [appointments, setAppointments] = useState<AppointmentSummary[]>([]);
  const [appointmentsPage, setAppointmentsPage] = useState(0);
  const [appointmentsTotalPages, setAppointmentsTotalPages] = useState(0);
  const [appointmentsTotalElements, setAppointmentsTotalElements] = useState(0);
  const [slots, setSlots] = useState<AvailabilitySlot[]>([]);
  const [slotsPage, setSlotsPage] = useState(0);
  const [slotsTotalPages, setSlotsTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // New slot dialog
  const [slotDialogOpen, setSlotDialogOpen] = useState(false);
  const [startAt, setStartAt] = useState('');
  const [endAt, setEndAt] = useState('');
  const [sessionType, setSessionType] = useState<'VIRTUAL' | 'IN_PERSON' | 'BOTH'>('VIRTUAL');
  const [addresses, setAddresses] = useState<SavedAddress[]>([]);
  const [addressesLoading, setAddressesLoading] = useState(false);
  const [selectedAddressId, setSelectedAddressId] = useState<number | ''>('');
  const [addressDialogOpen, setAddressDialogOpen] = useState(false);
  const [dialogError, setDialogError] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);

  const loadAddresses = useCallback(async () => {
    setAddressesLoading(true);
    try {
      const data = await appointmentService.getDoctorAddresses();
      const items = Array.isArray(data) ? data : [];
      setAddresses(items);
      setSelectedAddressId((previous) => {
        if (previous !== '' && items.some((item) => item.id === previous)) return previous;
        const primary = items.find((item) => item.isPrimary);
        return primary?.id ?? items[0]?.id ?? '';
      });
    } catch {
      setAddresses([]);
      setSelectedAddressId('');
    } finally {
      setAddressesLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadAddresses();
  }, [loadAddresses]);

  const loadDoctorData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [apptsRes, slotsRes] = await Promise.all([
        appointmentService.getDoctorOwnAppointments({
          page: appointmentsPage,
          size: APPOINTMENTS_PAGE_SIZE
        }),
        appointmentService.getDoctorOwnSlots(false, { page: slotsPage, size: SLOTS_PAGE_SIZE })
      ]);
      const content = [...(apptsRes?.content || [])].sort(byStartAtAscending);
      setAppointments(content);
      setAppointmentsTotalPages(apptsRes?.totalPages ?? 0);
      setAppointmentsTotalElements(apptsRes?.totalElements ?? content.length);
      setSlots(slotsRes?.content ?? []);
      setSlotsTotalPages(slotsRes?.totalPages ?? 0);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در بارگذاری میز کار پزشک.'));
    } finally {
      setLoading(false);
    }
  }, [appointmentsPage, slotsPage]);

  useEffect(() => {
    loadDoctorData();
  }, [loadDoctorData]);

  const stats = useMemo(() => {
    const now = new Date();
    const todayCount = appointments.filter(
      (a) => !Number.isNaN(new Date(a.startAt).getTime()) && isSameDay(new Date(a.startAt), now)
    ).length;
    const upcomingCount = appointments.filter(
      (a) => new Date(a.startAt).getTime() >= now.getTime()
    ).length;
    const nowMs = now.getTime();
    const futureSlots = slots.filter((s) => new Date(s.startAt).getTime() >= nowMs);
    const nextSlot = [...(futureSlots.length > 0 ? futureSlots : slots)].sort(byStartAtAscending)[0];
    return { todayCount, upcomingCount, nextSlot };
  }, [appointments, slots]);

  const openSlotDialog = () => {
    setDialogError('');
    setFieldErrors({});
    void loadAddresses();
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
    if ((sessionType === 'IN_PERSON' || sessionType === 'BOTH') && selectedAddressId === '') {
      nextFieldErrors.addressId = 'برای ویزیت حضوری، انتخاب آدرس مطب الزامی است.';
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
      const physical = sessionType === 'IN_PERSON' || sessionType === 'BOTH';
      await appointmentService.createDoctorSlot({
        startAt: new Date(startAt).toISOString(),
        endAt: new Date(endAt).toISOString(),
        sessionType,
        ...(physical ? { addressId: Number(selectedAddressId) } : {})
      });
      setSlotDialogOpen(false);
      setStartAt('');
      setEndAt('');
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
        <Stack
          direction="row"
          sx={{ alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: 1, mb: 2 }}
        >
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
            <TodayIcon color="primary" />
            <Typography variant="h6" sx={{ fontWeight: 700 }}>
              نوبت‌های رزروشده
            </Typography>
          </Stack>
          <Chip
            size="small"
            variant="outlined"
            label={`${formatPersianPlainNumber(appointmentsTotalElements)} نوبت`}
          />
        </Stack>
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

  const slotsCard = (
    <Card sx={{ height: '100%' }}>
      <CardContent>
        <Stack
          direction="row"
          sx={{ alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: 1, mb: 2 }}
        >
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
            <SlotIcon color="secondary" />
            <Typography variant="h6" sx={{ fontWeight: 700 }}>
              ساعات حضور تعریف‌شده
            </Typography>
          </Stack>
          <Chip size="small" variant="outlined" label={`${formatPersianPlainNumber(slots.length)} ساعت`} />
        </Stack>
        {slots.length === 0 ? (
          <EmptyState
            title="ساعت حضوری تعریف نشده است"
            description="برای اینکه بیماران بتوانند نوبت رزرو کنند، ساعت‌های حضور خود را ثبت کنید."
            actionLabel="افزودن ساعت حضور"
            onAction={openSlotDialog}
          />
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
                  alignItems: 'center',
                  flexWrap: 'wrap',
                  gap: 1.5,
                  transition: 'border-color .2s ease, box-shadow .2s ease',
                  '&:hover': { borderColor: 'secondary.light', boxShadow: '0 4px 14px rgba(29,78,216,.08)' }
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
              disabled={loading}
              ariaLabel="صفحه‌بندی ساعات حضور پزشک"
            />
          </Stack>
        )}
      </CardContent>
    </Card>
  );

  const statCards = (
    <Grid container spacing={2}>
      {[
        {
          label: 'نوبت‌های امروز',
          value: stats.todayCount,
          icon: <TodayIcon fontSize="small" />,
          color: 'primary'
        },
        {
          label: 'نوبت‌های پیش‌رو (این صفحه)',
          value: stats.upcomingCount,
          icon: <UpcomingIcon fontSize="small" />,
          color: 'info'
        },
        {
          label: 'کل نوبت‌ها',
          value: appointmentsTotalElements,
          icon: <TotalIcon fontSize="small" />,
          color: 'secondary'
        },
        {
          label: 'ساعات حضور فعال',
          value: slots.length,
          icon: <SlotIcon fontSize="small" />,
          color: 'success'
        }
      ].map((card) => (
        <Grid key={card.label} size={{ xs: 6, md: 3 }}>
          <Card
            sx={{
              height: '100%',
              transition: 'transform .2s ease, box-shadow .2s ease',
              '&:hover': { transform: 'translateY(-3px)', boxShadow: '0 12px 26px -18px rgba(15,23,42,.35)' }
            }}
          >
            <CardContent>
              <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
                <Box
                  sx={{
                    width: 44,
                    height: 44,
                    borderRadius: 2.5,
                    display: 'grid',
                    placeItems: 'center',
                    bgcolor: `${card.color}.main`,
                    color: '#fff'
                  }}
                >
                  {card.icon}
                </Box>
                <Box sx={{ minWidth: 0 }}>
                  <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                    {card.label}
                  </Typography>
                  <Typography variant="h5" sx={{ fontWeight: 800 }}>
                    {formatPersianPlainNumber(card.value)}
                  </Typography>
                </Box>
              </Stack>
            </CardContent>
          </Card>
        </Grid>
      ))}
    </Grid>
  );

  const quickActions =
    initialSection === 'overview' && onNavigate ? (
      <Grid container spacing={2}>
        {[
          {
            screen: 'doctor-availability',
            title: 'مدیریت ساعات حضور',
            description: 'تعریف و حذف زمان‌های آزاد ویزیت',
            icon: <AvailabilityIcon color="primary" fontSize="large" />
          },
          {
            screen: 'doctor-pricing',
            title: 'تعرفه‌های ویزیت',
            description: 'تعیین مبلغ ویزیت حضوری و مجازی',
            icon: <PaymentsIcon color="success" fontSize="large" />
          },
          {
            screen: 'doctor-wallet',
            title: 'کیف پول پزشک',
            description: 'مشاهده موجودی و تراکنش‌های مالی',
            icon: <WalletIcon color="info" fontSize="large" />
          },
          {
            screen: 'reminders-list',
            title: 'یادآورهای من',
            description: 'مشاهده یادآورهای نوبت‌ها',
            icon: <ReminderIcon color="warning" fontSize="large" />
          },
          {
            screen: 'tickets-list',
            title: 'تیکت‌ها',
            description: 'پیگیری درخواست‌های پشتیبانی',
            icon: <TicketIcon color="secondary" fontSize="large" />
          }
        ].map((item) => (
          <Grid key={item.screen} size={{ xs: 12, sm: 6, md: 3 }}>
            <Card sx={{ height: '100%' }}>
              <CardContent>
                <Stack spacing={1.5} sx={{ alignItems: 'flex-start' }}>
                  {item.icon}
                  <Typography variant="h6" sx={{ fontWeight: 700 }}>
                    {item.title}
                  </Typography>
                  <Typography variant="body2" color="text.secondary">
                    {item.description}
                  </Typography>
                  <Button
                    variant="outlined"
                    size="small"
                    endIcon={<ArrowIcon />}
                    onClick={() => onNavigate(item.screen)}
                  >
                    مشاهده
                  </Button>
                </Stack>
              </CardContent>
            </Card>
          </Grid>
        ))}
      </Grid>
    ) : null;

  return (
    <Stack spacing={3}>
      <DashboardHero
        title={initialSection === 'availability' ? 'مدیریت ساعات حضور پزشک' : 'میز کار پزشک'}
        subtitle="مدیریت نوبت‌های بیماران و زمان‌های آزاد ویزیت حضوری و مجازی"
        icon={<DoctorIcon />}
        gradient="linear-gradient(135deg, #115E59 0%, #0F766E 45%, #1D4ED8 100%)"
        actions={
          <>
            {initialSection === 'availability' && onNavigate && (
              <Button
                size="small"
                variant="contained"
                color="inherit"
                startIcon={<ArrowIcon />}
                onClick={() => onNavigate('doctor-dashboard')}
                sx={{
                  bgcolor: 'rgba(255,255,255,.18)',
                  color: '#fff',
                  '&:hover': { bgcolor: 'rgba(255,255,255,.28)' }
                }}
              >
                بازگشت به میز کار
              </Button>
            )}
            <Button
              variant="contained"
              color="inherit"
              startIcon={<AddIcon />}
              onClick={openSlotDialog}
              sx={{
                bgcolor: 'rgba(255,255,255,.18)',
                color: '#fff',
                '&:hover': { bgcolor: 'rgba(255,255,255,.28)' }
              }}
            >
              افزودن ساعت حضور
            </Button>
          </>
        }
      >
        {initialSection === 'overview' && stats.nextSlot && (
          <Box
            sx={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: 1,
              px: 1.5,
              py: 0.75,
              borderRadius: 2,
              bgcolor: 'rgba(255,255,255,.14)',
              border: '1px solid rgba(255,255,255,.22)'
            }}
          >
            <UpcomingIcon fontSize="small" />
            <Typography variant="caption" sx={{ color: 'rgba(255,255,255,.92)' }}>
              نزدیک‌ترین ساعت حضور: {formatDateTime(stats.nextSlot.startAt)}
            </Typography>
          </Box>
        )}
      </DashboardHero>

      {error && <ErrorState message={error} onRetry={loadDoctorData} />}

      {loading ? (
        <LoadingState />
      ) : initialSection === 'availability' ? (
        slotsCard
      ) : (
        <>
          {statCards}
          {quickActions}
          <Grid container spacing={3} sx={{ alignItems: 'stretch' }}>
            <Grid size={{ xs: 12, md: 7 }}>{appointmentsCard}</Grid>
            <Grid size={{ xs: 12, md: 5 }}>{slotsCard}</Grid>
          </Grid>
        </>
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
                <Stack spacing={1.5}>
                  {addresses.length === 0 ? (
                    <Stack spacing={1}>
                      <Alert severity="info">
                        هنوز آدرسی ثبت نشده است. برای ویزیت حضوری، ابتدا آدرس مطب خود را اضافه
                        کنید.
                      </Alert>
                      {fieldErrors.addressId && (
                        <Typography variant="caption" color="error">
                          {fieldErrors.addressId}
                        </Typography>
                      )}
                    </Stack>
                  ) : (
                    <FormControl fullWidth size="small" error={Boolean(fieldErrors.addressId)}>
                      <InputLabel id="slot-address-label">آدرس مطب</InputLabel>
                      <Select
                        labelId="slot-address-label"
                        id="slot-address"
                        label="آدرس مطب"
                        value={selectedAddressId === '' ? '' : String(selectedAddressId)}
                        onChange={(e) => {
                          setSelectedAddressId(Number(e.target.value));
                          if (fieldErrors.addressId) setFieldErrors((p) => ({ ...p, addressId: '' }));
                        }}
                        disabled={saving || addressesLoading}
                        renderValue={(value) => {
                          const selected = addresses.find(
                            (item) => String(item.id) === String(value)
                          );
                          if (!selected) return '';
                          return formatAddressText(selected) || selected.label?.trim() || '';
                        }}
                      >
                        {addresses.map((address, index) => (
                          <MenuItem key={address.id ?? index} value={String(address.id)}>
                            <Stack
                              direction="row"
                              spacing={1}
                              sx={{ alignItems: 'center', flexWrap: 'wrap' }}
                            >
                              <span>{address.label?.trim() || formatAddressText(address)}</span>
                              {address.label?.trim() && formatAddressText(address) && (
                                <Typography component="span" variant="caption" color="text.secondary">
                                  {formatAddressText(address)}
                                </Typography>
                              )}
                              {address.isPrimary && (
                                <Chip size="small" color="primary" label="پیش‌فرض" />
                              )}
                            </Stack>
                          </MenuItem>
                        ))}
                      </Select>
                      {fieldErrors.addressId && (
                        <Typography variant="caption" color="error">
                          {fieldErrors.addressId}
                        </Typography>
                      )}
                    </FormControl>
                  )}
                  <Button
                    variant="outlined"
                    size="small"
                    onClick={() => setAddressDialogOpen(true)}
                    disabled={saving}
                    sx={{ alignSelf: 'flex-start' }}
                  >
                    مدیریت آدرس‌ها
                  </Button>
                </Stack>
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

      <DoctorAddressDialog
        open={addressDialogOpen}
        onClose={() => setAddressDialogOpen(false)}
        onAddressesChanged={() => void loadAddresses()}
      />
    </Stack>
  );
}

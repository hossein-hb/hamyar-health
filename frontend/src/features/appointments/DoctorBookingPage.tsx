import React, { useCallback, useEffect, useRef, useState } from 'react';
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
  InputLabel,
  MenuItem,
  Select,
  Stack,
  TextField,
  Typography
} from '@mui/material';
import {
  Search as SearchIcon,
  EventAvailable as BookIcon,
  VideoCall as VirtualIcon,
  LocalHospital as InPersonIcon,
  CheckCircle as SelectedIcon,
  RateReview as ReviewsIcon
} from '@mui/icons-material';
import {
  appointmentService,
  AppointmentPreview,
  AvailabilitySlot,
  DoctorProfile,
  SlotStatus,
  Specialty
} from '../../services/appointmentService';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatDateTime, formatToman } from '../tickets/ticketLabels';
import { appointmentSessionTypeLabel, currencyLabel } from './appointmentLabels';

/** The slot window loaded per doctor, matching the endpoint's own 14-day default. */
const SLOT_WINDOW_DAYS = 14;
const NO_FREE_APPOINTMENT = 'در حال حاضر نوبت آزادی وجود ندارد.';

const dateKeyOf = (date: Date): string => {
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${date.getFullYear()}-${month}-${day}`;
};

const dayLabel = (key: string): string =>
  new Date(`${key}T00:00:00`).toLocaleDateString('fa-IR', {
    weekday: 'short',
    day: 'numeric',
    month: 'short'
  });

const timeLabel = (startAt: string): string =>
  new Date(startAt).toLocaleTimeString('fa-IR', { hour: '2-digit', minute: '2-digit' });

/**
 * The backend sends the booking state of every slot. Older responses only carry `isBookable`, and
 * a false value there always meant "taken", so it degrades to BOOKED.
 */
const statusOf = (slot: AvailabilitySlot): SlotStatus =>
  slot.status ?? (slot.isBookable === false || slot.isBooked ? 'BOOKED' : 'AVAILABLE');

const hasFee = (fee: number | string | null | undefined): boolean => {
  if (fee === null || fee === undefined || fee === '') return false;
  const value = Number(fee);
  return Number.isFinite(value) && value > 0;
};

const ratingAverageOf = (doc: DoctorProfile): number | null => {
  const value = doc.ratingAverage ?? doc.averageRating;
  return typeof value === 'number' && Number.isFinite(value) ? value : null;
};

const ratingCountOf = (doc: DoctorProfile): number | null => {
  const value = doc.ratingCount ?? doc.reviewCount;
  return typeof value === 'number' && Number.isFinite(value) && value > 0 ? value : null;
};

const slotLabel = (slot: AvailabilitySlot, selected: boolean): string => {
  const time = timeLabel(slot.startAt);
  switch (statusOf(slot)) {
    case 'AVAILABLE':
      return selected ? `${time} — انتخاب‌شده` : time;
    case 'BOOKED':
      return `${time} — رزرو شده`;
    case 'PAST':
      return `${time} — گذشته`;
    default:
      return `${time} — قابل رزرو نیست`;
  }
};

interface DoctorBookingPageProps {
  onNavigate?: (screenId: string, params?: Record<string, unknown>) => void;
}

export default function DoctorBookingPage({ onNavigate }: DoctorBookingPageProps = {}) {
  const [specialties, setSpecialties] = useState<Specialty[]>([]);
  const [doctors, setDoctors] = useState<DoctorProfile[]>([]);
  const [selectedSpecialty, setSelectedSpecialty] = useState<string>('');
  const [searchQuery, setSearchQuery] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Booking dialog state
  const [activeDoctor, setActiveDoctor] = useState<DoctorProfile | null>(null);
  const [days, setDays] = useState<string[]>([]);
  const [selectedDate, setSelectedDate] = useState('');
  const [slots, setSlots] = useState<AvailabilitySlot[]>([]);
  const [loadingSlots, setLoadingSlots] = useState(false);
  const [selectedSlotId, setSelectedSlotId] = useState<number | null>(null);
  const [sessionType, setSessionType] = useState<'VIRTUAL' | 'IN_PERSON'>('VIRTUAL');
  const [preview, setPreview] = useState<AppointmentPreview | null>(null);
  const [previewing, setPreviewing] = useState(false);
  const previewingRef = useRef(false);
  const [booking, setBooking] = useState(false);
  const bookingRef = useRef(false);
  const [bookingSuccess, setBookingSuccess] = useState('');
  const [dialogError, setDialogError] = useState('');

  const loadDoctors = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [specs, docs] = await Promise.all([
        appointmentService.getSpecialties(),
        appointmentService.searchDoctors({
          specialtyId: selectedSpecialty ? Number(selectedSpecialty) : undefined,
          q: searchQuery.trim() || undefined
        })
      ]);
      setSpecialties(Array.isArray(specs) ? specs : []);
      setDoctors(docs?.content || []);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در دریافت لیست پزشکان.'));
    } finally {
      setLoading(false);
    }
  }, [selectedSpecialty, searchQuery]);

  useEffect(() => {
    loadDoctors();
  }, [loadDoctors]);

  /**
   * One day of the doctor's windows, booked and closed ones included: the previous day's rows and
   * the previous selection are dropped before the request, so nothing stale stays on screen.
   */
  const loadDaySlots = useCallback(async (doctorId: number, date: string) => {
    setLoadingSlots(true);
    setSlots([]);
    setSelectedSlotId(null);
    setPreview(null);
    try {
      const data = await appointmentService.getDoctorSlots(doctorId, {
        from: date,
        to: date,
        includeUnavailable: true
      });
      setSlots(Array.isArray(data) ? data : []);
    } catch (err: unknown) {
      setSlots([]);
      setDialogError(extractErrorMessage(err, 'خطا در دریافت زمان‌های پزشک.'));
    } finally {
      setLoadingSlots(false);
    }
  }, []);

  const handleSelectDay = (date: string) => {
    if (!activeDoctor || previewing || booking) return;
    setSelectedDate(date);
    setDialogError('');
    loadDaySlots(activeDoctor.id, date);
  };

  const openBookingDialog = async (doctor: DoctorProfile) => {
    setActiveDoctor(doctor);
    setDays([]);
    setSelectedDate('');
    setSlots([]);
    setSelectedSlotId(null);
    setPreview(null);
    setSessionType(hasFee(doctor.virtualFee) ? 'VIRTUAL' : hasFee(doctor.inPersonFee) ? 'IN_PERSON' : 'VIRTUAL');
    setBookingSuccess('');
    setDialogError('');
    setLoadingSlots(true);
    try {
      // The day chips come from one window request; the default day is the first one that still
      // has a bookable window, otherwise the first day the doctor works at all.
      const from = dateKeyOf(new Date());
      const toDate = new Date();
      toDate.setDate(toDate.getDate() + SLOT_WINDOW_DAYS - 1);
      const window = await appointmentService.getDoctorSlots(doctor.id, {
        from,
        to: dateKeyOf(toDate),
        includeUnavailable: true
      });
      const list = Array.isArray(window) ? window : [];
      const workingDays = Array.from(new Set(list.map((slot) => dateKeyOf(new Date(slot.startAt))))).sort();
      const firstFreeDay = list
        .filter((slot) => statusOf(slot) === 'AVAILABLE')
        .map((slot) => dateKeyOf(new Date(slot.startAt)))
        .sort()[0];

      setDays(workingDays);
      if (workingDays.length === 0) {
        setLoadingSlots(false);
        return;
      }
      const preferred = firstFreeDay ?? workingDays[0];
      setSelectedDate(preferred);
      await loadDaySlots(doctor.id, preferred);
    } catch (err: unknown) {
      setDialogError(extractErrorMessage(err, 'خطا در دریافت زمان‌های پزشک.'));
      setLoadingSlots(false);
    }
  };

  const handleSelectSlot = (slotId: number) => {
    if (previewing || booking) return;
    setSelectedSlotId(slotId);
    setPreview(null);
    setDialogError('');
  };

  const handleSessionTypeChange = (nextType: 'VIRTUAL' | 'IN_PERSON') => {
    if (previewing || booking) return;
    setSessionType(nextType);
    setPreview(null);
    setDialogError('');
  };

  const selectedFeeAvailable = activeDoctor
    ? sessionType === 'VIRTUAL'
      ? hasFee(activeDoctor.virtualFee)
      : hasFee(activeDoctor.inPersonFee)
    : false;

  const handlePreview = async () => {
    if (!activeDoctor || !selectedSlotId || previewingRef.current || bookingRef.current) return;
    if (!selectedFeeAvailable) {
      setPreview(null);
      setDialogError('پزشک برای این نوع جلسه تعرفه‌ای تعیین نکرده است');
      return;
    }
    previewingRef.current = true;
    setPreviewing(true);
    setDialogError('');
    try {
      const result = await appointmentService.previewAppointment({
        doctorId: activeDoctor.id,
        slotId: selectedSlotId,
        sessionType
      });
      setPreview(result);
    } catch (err: unknown) {
      setPreview(null);
      setDialogError(extractErrorMessage(err, 'خطا در دریافت پیش‌نمایش نوبت.'));
      if (selectedDate) await loadDaySlots(activeDoctor.id, selectedDate);
    } finally {
      previewingRef.current = false;
      setPreviewing(false);
    }
  };

  const handleConfirmBooking = async () => {
    if (!activeDoctor || !selectedSlotId || !preview || bookingRef.current) return;
    bookingRef.current = true;
    setBooking(true);
    setDialogError('');
    try {
      const booked = await appointmentService.bookAppointment({
        doctorId: activeDoctor.id,
        slotId: selectedSlotId,
        sessionType
      });
      setBookingSuccess(
        booked?.status === 'PENDING_PAYMENT'
          ? `نوبت ثبت شد و در انتظار پرداخت است. مهلت پرداخت: ${formatDateTime(booked.paymentExpiresAt)}`
          : 'نوبت شما ثبت شد.'
      );
      setPreview(null);
      setActiveDoctor(null);
      if (onNavigate && booked?.id) {
        onNavigate('appointment-detail', { id: booked.id });
      }
    } catch (err: unknown) {
      setPreview(null);
      setDialogError(extractErrorMessage(err, 'خطا در ثبت نوبت.'));
      // Another patient may have taken the window between the list and the confirmation: reload
      // the day so the screen shows the real state instead of a slot that can no longer be booked.
      if (selectedDate) {
        await loadDaySlots(activeDoctor.id, selectedDate);
      }
    } finally {
      bookingRef.current = false;
      setBooking(false);
    }
  };

  const freeSlots = slots.filter((slot) => statusOf(slot) === 'AVAILABLE');

  return (
    <Stack spacing={3}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
          جستجو و نوبت‌دهی پزشکان
        </Typography>
        <Typography variant="body2" color="text.secondary">
          انتخاب پزشک تأییدشده و رزرو نوبت حضوری یا ویزیت مجازی
        </Typography>
      </Box>

      {bookingSuccess && (
        <Alert severity="success" onClose={() => setBookingSuccess('')}>
          {bookingSuccess}
        </Alert>
      )}

      <Card>
        <CardContent>
          <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
            <TextField
              label="جستجوی نام پزشک یا تخصص"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
            />
            <FormControl sx={{ minWidth: 220 }} size="small">
              <InputLabel>تخصص</InputLabel>
              <Select
                value={selectedSpecialty}
                label="تخصص"
                onChange={(e) => setSelectedSpecialty(e.target.value)}
              >
                <MenuItem value="">همه تخصص‌ها</MenuItem>
                {specialties.map((s) => (
                  <MenuItem key={s.id} value={String(s.id)}>
                    {s.name}
                  </MenuItem>
                ))}
              </Select>
            </FormControl>
            <Button variant="contained" startIcon={<SearchIcon />} onClick={loadDoctors}>
              جستجو
            </Button>
          </Stack>
        </CardContent>
      </Card>

      {error && <ErrorState message={error} onRetry={loadDoctors} />}

      {loading ? (
        <LoadingState />
      ) : doctors.length === 0 ? (
        <EmptyState
          title="پزشکی یافت نشد"
          description="با فیلترهای انتخاب‌شده پزشکی پیدا نشد. فیلترها را تغییر دهید."
        />
      ) : (
        <Grid container spacing={2.5}>
          {doctors.map((doc) => (
            <Grid key={doc.id} size={{ xs: 12, md: 6, lg: 4 }}>
              <Card sx={{ height: '100%', display: 'flex', flexDirection: 'column' }}>
                <CardContent sx={{ flexGrow: 1 }}>
                  <Stack spacing={1.5}>
                    <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start' }}>
                      <Typography variant="h6" sx={{ fontWeight: 700 }}>
                        {doc.name || doc.fullName}
                      </Typography>
                      <Chip size="small" label={doc.specialty?.name || doc.specialtyName || 'متخصص'} color="primary" variant="outlined" />
                    </Box>

                    {ratingAverageOf(doc) !== null && ratingCountOf(doc) !== null && (
                      <Typography variant="body2" data-testid={`doctor-rating-${doc.id}`}>
                        امتیاز {(ratingAverageOf(doc) as number).toLocaleString('fa-IR', {
                          minimumFractionDigits: 1,
                          maximumFractionDigits: 2
                        })}{' '}
                        از ۵ ({(ratingCountOf(doc) as number).toLocaleString('fa-IR')} نظر)
                      </Typography>
                    )}

                    {doc.bio && (
                      <Typography variant="body2" color="text.secondary">
                        {doc.bio}
                      </Typography>
                    )}

                    <Stack direction="row" spacing={1}>
                      {doc.supportsVirtual !== false && (
                        <Chip size="small" icon={<VirtualIcon />} label="ویزیت مجازی" />
                      )}
                      {doc.supportsInPerson !== false && (
                        <Chip size="small" icon={<InPersonIcon />} label="حضوری" />
                      )}
                    </Stack>

                    <Stack spacing={0.5}>
                      <Typography variant="body2" data-testid={`doctor-in-person-fee-${doc.id}`}>
                        تعرفه ویزیت حضوری:{' '}
                        {hasFee(doc.inPersonFee)
                          ? formatToman(doc.inPersonFee)
                          : 'تعرفه ثبت نشده — غیرقابل رزرو'}
                      </Typography>
                      <Typography variant="body2" data-testid={`doctor-virtual-fee-${doc.id}`}>
                        تعرفه ویزیت مجازی:{' '}
                        {hasFee(doc.virtualFee)
                          ? formatToman(doc.virtualFee)
                          : 'تعرفه ثبت نشده — غیرقابل رزرو'}
                      </Typography>
                      {doc.currency && (
                        <Typography variant="caption" color="text.secondary">
                          واحد پول: {currencyLabel(doc.currency)}
                        </Typography>
                      )}
                    </Stack>

                    {/* First bookable window, computed by the backend for the doctor list. */}
                    <Stack direction="row" spacing={1} sx={{ alignItems: 'center', color: 'text.secondary' }}>
                      <BookIcon fontSize="small" />
                      <Typography variant="body2">
                        {doc.firstAvailableSlot
                          ? `اولین نوبت آزاد: ${new Date(doc.firstAvailableSlot).toLocaleString('fa-IR', {
                              weekday: 'short',
                              month: 'short',
                              day: 'numeric',
                              hour: '2-digit',
                              minute: '2-digit'
                            })}`
                          : NO_FREE_APPOINTMENT}
                      </Typography>
                    </Stack>

                    <Button
                      variant="outlined"
                      startIcon={<ReviewsIcon />}
                      onClick={() => onNavigate?.('doctor-profile', { id: doc.id })}
                      fullWidth
                    >
                      مشاهده پروفایل و نظرات
                    </Button>
                    <Button
                      variant="contained"
                      startIcon={<BookIcon />}
                      onClick={() => openBookingDialog(doc)}
                      disabled={!hasFee(doc.inPersonFee) && !hasFee(doc.virtualFee)}
                      fullWidth
                    >
                      {hasFee(doc.inPersonFee) || hasFee(doc.virtualFee)
                        ? 'مشاهده زمان‌ها و رزرو'
                        : 'تعرفه‌ای برای رزرو ثبت نشده'}
                    </Button>
                  </Stack>
                </CardContent>
              </Card>
            </Grid>
          ))}
        </Grid>
      )}

      <Dialog open={Boolean(activeDoctor)} onClose={() => !booking && setActiveDoctor(null)} maxWidth="sm" fullWidth>
        <DialogTitle>رزرو نوبت با {activeDoctor?.name || activeDoctor?.fullName}</DialogTitle>
        <DialogContent>
          <Stack spacing={2.5} sx={{ mt: 1 }}>
            {dialogError && <Alert severity="error" role="alert">{dialogError}</Alert>}
            <FormControl fullWidth size="small">
              <InputLabel>نوع ویزیت</InputLabel>
              <Select
                value={sessionType}
                label="نوع ویزیت"
                disabled={previewing || booking}
                onChange={(e) => handleSessionTypeChange(e.target.value as 'VIRTUAL' | 'IN_PERSON')}
              >
                <MenuItem value="VIRTUAL" disabled={!hasFee(activeDoctor?.virtualFee)}>
                  {hasFee(activeDoctor?.virtualFee)
                    ? `ویزیت مجازی (آنلاین) — ${formatToman(activeDoctor?.virtualFee)}`
                    : 'ویزیت مجازی (آنلاین) — تعرفه ثبت نشده (غیرقابل رزرو)'}
                </MenuItem>
                <MenuItem value="IN_PERSON" disabled={!hasFee(activeDoctor?.inPersonFee)}>
                  {hasFee(activeDoctor?.inPersonFee)
                    ? `مراجعه حضوری — ${formatToman(activeDoctor?.inPersonFee)}`
                    : 'مراجعه حضوری — تعرفه ثبت نشده (غیرقابل رزرو)'}
                </MenuItem>
              </Select>
            </FormControl>

            {activeDoctor && (
              <Typography variant="body2" color="text.secondary" data-testid="selected-session-fee">
                تعرفه اعلام‌شده پزشک برای {appointmentSessionTypeLabel(sessionType)}:{' '}
                {selectedFeeAvailable
                  ? formatToman(sessionType === 'VIRTUAL' ? activeDoctor.virtualFee : activeDoctor.inPersonFee)
                  : 'تعرفه ثبت نشده — غیرقابل رزرو'}
              </Typography>
            )}

            {days.length > 0 && (
              <Box>
                <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                  تاریخ:
                </Typography>
                <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap', gap: 1 }}>
                  {days.map((day) => (
                    <Chip
                      key={day}
                      size="small"
                      label={dayLabel(day)}
                      clickable
                      disabled={previewing || booking}
                      color={selectedDate === day ? 'primary' : 'default'}
                      variant={selectedDate === day ? 'filled' : 'outlined'}
                      onClick={() => handleSelectDay(day)}
                      aria-label={`روز ${dayLabel(day)}`}
                    />
                  ))}
                </Stack>
              </Box>
            )}

            <Box>
              <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                زمان‌ها:
              </Typography>
              {loadingSlots ? (
                <LoadingState message="در حال دریافت زمان‌های آزاد..." />
              ) : slots.length === 0 ? (
                <Alert severity="warning">{NO_FREE_APPOINTMENT}</Alert>
              ) : (
                <Stack spacing={1.5}>
                  {freeSlots.length === 0 && (
                    <Alert severity="info">
                      همه زمان‌های این روز رزرو شده یا قابل رزرو نیستند؛ روز دیگری را انتخاب کنید.
                    </Alert>
                  )}
                  <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap', gap: 1 }}>
                    {slots.map((slot) => {
                      const status = statusOf(slot);
                      const selected = selectedSlotId === slot.id;
                      return (
                        <Chip
                          key={slot.id}
                          data-testid="slot-chip"
                          data-status={status}
                          data-selected={selected ? 'true' : 'false'}
                          label={slotLabel(slot, selected)}
                          icon={selected ? <SelectedIcon /> : undefined}
                          color={selected ? 'primary' : status === 'AVAILABLE' ? 'success' : 'default'}
                          variant={selected ? 'filled' : 'outlined'}
                          clickable={status === 'AVAILABLE' && !previewing && !booking}
                          disabled={status !== 'AVAILABLE' || previewing || booking}
                          onClick={status === 'AVAILABLE' ? () => handleSelectSlot(slot.id) : undefined}
                          aria-label={slotLabel(slot, selected)}
                          sx={status === 'AVAILABLE' ? undefined : { textDecoration: 'line-through' }}
                        />
                      );
                    })}
                  </Stack>
                </Stack>
              )}
            </Box>

            {preview && (
              <Card variant="outlined" data-testid="booking-preview">
                <CardContent>
                  <Stack spacing={1}>
                    <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                      پیش‌نمایش نوبت
                    </Typography>
                    <Typography variant="body2">
                      پزشک: {preview.doctor?.name}
                    </Typography>
                    <Typography variant="body2">
                      تاریخ و ساعت: {formatDateTime(preview.slot?.startAt)}
                    </Typography>
                    <Typography variant="body2">
                      نوع ویزیت: {appointmentSessionTypeLabel(preview.sessionType)}
                    </Typography>
                    <Typography variant="body2" data-testid="preview-price" sx={{ fontWeight: 700 }}>
                      مبلغ قابل پرداخت: {formatToman(preview.priceAmount)}
                    </Typography>
                    <Typography variant="caption" color="text.secondary">
                      واحد پول: {currencyLabel(preview.priceCurrency)}
                    </Typography>
                    <Typography variant="body2" data-testid="preview-timeout">
                      مهلت پرداخت پس از ثبت نوبت:{' '}
                      {Number(preview.paymentTimeoutMinutes).toLocaleString('fa-IR')} دقیقه
                    </Typography>
                  </Stack>
                </CardContent>
              </Card>
            )}
          </Stack>
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button onClick={() => setActiveDoctor(null)} disabled={booking || previewing}>انصراف</Button>
          {preview ? (
            <Button
              variant="contained"
              disabled={booking || previewing}
              onClick={handleConfirmBooking}
            >
              {booking ? 'در حال ثبت...' : 'تأیید و رزرو نوبت'}
            </Button>
          ) : (
            <Button
              variant="contained"
              disabled={!selectedSlotId || !selectedFeeAvailable || previewing || booking || loadingSlots}
              onClick={handlePreview}
            >
              {previewing ? 'در حال دریافت پیش‌نمایش...' : 'مشاهده پیش‌نمایش و ادامه'}
            </Button>
          )}
        </DialogActions>
      </Dialog>
    </Stack>
  );
}

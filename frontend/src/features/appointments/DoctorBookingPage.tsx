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
  CheckCircle as SelectedIcon
} from '@mui/icons-material';
import {
  appointmentService,
  AvailabilitySlot,
  DoctorProfile,
  SlotStatus,
  Specialty
} from '../../services/appointmentService';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { extractErrorMessage } from '../../utils/errorUtils';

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

export default function DoctorBookingPage() {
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
  const [notes, setNotes] = useState('');
  const [booking, setBooking] = useState(false);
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
    if (!activeDoctor) return;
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
    setNotes('');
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

  const handleConfirmBooking = async () => {
    if (!activeDoctor || !selectedSlotId || booking) return;
    setBooking(true);
    setDialogError('');
    try {
      await appointmentService.bookAppointment({
        doctorId: activeDoctor.id,
        slotId: selectedSlotId,
        sessionType,
        notes: notes.trim() || undefined
      });
      setBookingSuccess('نوبت شما با موفقیت ثبت شد.');
      setActiveDoctor(null);
    } catch (err: unknown) {
      setDialogError(extractErrorMessage(err, 'خطا در ثبت نوبت.'));
      // Another patient may have taken the window between the list and the confirmation: reload
      // the day so the screen shows the real state instead of a slot that can no longer be booked.
      if (selectedDate) {
        await loadDaySlots(activeDoctor.id, selectedDate);
      }
    } finally {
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
                      variant="contained"
                      startIcon={<BookIcon />}
                      onClick={() => openBookingDialog(doc)}
                      fullWidth
                    >
                      مشاهده زمان‌ها و رزرو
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
                onChange={(e) => setSessionType(e.target.value as 'VIRTUAL' | 'IN_PERSON')}
              >
                <MenuItem value="VIRTUAL">ویزیت مجازی (آنلاین)</MenuItem>
                <MenuItem value="IN_PERSON">مراجعه حضوری</MenuItem>
              </Select>
            </FormControl>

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
                          clickable={status === 'AVAILABLE'}
                          disabled={status !== 'AVAILABLE'}
                          onClick={status === 'AVAILABLE' ? () => setSelectedSlotId(slot.id) : undefined}
                          aria-label={slotLabel(slot, selected)}
                          sx={status === 'AVAILABLE' ? undefined : { textDecoration: 'line-through' }}
                        />
                      );
                    })}
                  </Stack>
                </Stack>
              )}
            </Box>

            <TextField
              label="توضیحات برای پزشک (اختیاری)"
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              multiline
              rows={2}
            />
          </Stack>
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button onClick={() => setActiveDoctor(null)} disabled={booking}>انصراف</Button>
          <Button
            variant="contained"
            disabled={!selectedSlotId || booking || loadingSlots}
            onClick={handleConfirmBooking}
          >
            {booking ? 'در حال ثبت...' : 'تأیید و رزرو نوبت'}
          </Button>
        </DialogActions>
      </Dialog>
    </Stack>
  );
}

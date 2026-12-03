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
  LocalHospital as InPersonIcon
} from '@mui/icons-material';
import {
  appointmentService,
  AvailabilitySlot,
  DoctorProfile,
  Specialty
} from '../../services/appointmentService';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function DoctorBookingPage() {
  const [specialties, setSpecialties] = useState<Specialty[]>([]);
  const [doctors, setDoctors] = useState<DoctorProfile[]>([]);
  const [selectedSpecialty, setSelectedSpecialty] = useState<string>('');
  const [searchQuery, setSearchQuery] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Booking dialog state
  const [activeDoctor, setActiveDoctor] = useState<DoctorProfile | null>(null);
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

  const openBookingDialog = async (doctor: DoctorProfile) => {
    setActiveDoctor(doctor);
    setSelectedSlotId(null);
    setNotes('');
    setBookingSuccess('');
    setDialogError('');
    setLoadingSlots(true);
    try {
      const data = await appointmentService.getDoctorSlots(doctor.id);
      setSlots(Array.isArray(data) ? data : []);
    } catch (err: unknown) {
      setSlots([]);
      setDialogError(extractErrorMessage(err, 'خطا در دریافت زمان‌های آزاد پزشک.'));
    } finally {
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
      setBookingSuccess('نوبت شما با موفقیت ثبت شد و یادآور آن به صورت خودکار ایجاد گردید.');
      setActiveDoctor(null);
    } catch (err: unknown) {
      setDialogError(extractErrorMessage(err, 'خطا در ثبت نوبت.'));
    } finally {
      setBooking(false);
    }
  };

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

            <Box>
              <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                زمان‌های آزاد:
              </Typography>
              {loadingSlots ? (
                <LoadingState message="در حال دریافت زمان‌های آزاد..." />
              ) : slots.length === 0 ? (
                <Alert severity="warning">در حال حاضر زمان آزادی برای این پزشک ثبت نشده است.</Alert>
              ) : (
                <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap', gap: 1 }}>
                  {slots.map((slot) => (
                    <Chip
                      key={slot.id}
                      label={new Date(slot.startAt).toLocaleString('fa-IR', {
                        month: 'short',
                        day: 'numeric',
                        hour: '2-digit',
                        minute: '2-digit'
                      })}
                      color={selectedSlotId === slot.id ? 'primary' : 'default'}
                      variant={selectedSlotId === slot.id ? 'filled' : 'outlined'}
                      onClick={() => setSelectedSlotId(slot.id)}
                      clickable
                    />
                  ))}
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
            disabled={!selectedSlotId || booking}
            onClick={handleConfirmBooking}
          >
            {booking ? 'در حال ثبت...' : 'تأیید و رزرو نوبت'}
          </Button>
        </DialogActions>
      </Dialog>
    </Stack>
  );
}

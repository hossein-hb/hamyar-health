import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Divider,
  FormControl,
  FormControlLabel,
  FormLabel,
  Radio,
  RadioGroup,
  Rating,
  Stack,
  Typography
} from '@mui/material';
import { ArrowForward as BackIcon } from '@mui/icons-material';
import {
  appointmentService,
  type AppointmentSummary,
  type DoctorProfile,
  type DoctorReview
} from '../../services/appointmentService';
import type { UserRole } from '../../types/auth';
import SimplePagination from '../../components/common/SimplePagination';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import ReviewForm from '../reviews/ReviewForm';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatDateTime, formatToman } from '../tickets/ticketLabels';
import { currencyLabel } from '../appointments/appointmentLabels';
import DoctorAddressDialog from '../doctor/DoctorAddressDialog';

const REVIEWS_PAGE_SIZE = 5;
const APPOINTMENTS_PAGE_SIZE = 100;

interface DoctorProfilePageProps {
  doctorId: number;
  role?: UserRole;
  onNavigate?: (screenId: string, params?: Record<string, unknown>) => void;
}

interface ProfileLoadState {
  doctorId: number;
  doctor: DoctorProfile | null;
  loading: boolean;
  error: string;
}

interface ReviewsLoadState {
  doctorId: number;
  page: number;
  reviews: DoctorReview[];
  totalPages: number;
  totalElements: number;
  loading: boolean;
  error: string;
}

interface AppointmentsLoadState {
  doctorId: number;
  role?: UserRole;
  appointments: AppointmentSummary[];
  loading: boolean;
  error: string;
}

const hasFee = (fee: number | string | null | undefined): boolean => {
  if (fee === null || fee === undefined || fee === '') return false;
  const value = Number(fee);
  return Number.isFinite(value) && value > 0;
};

const hasValidRating = (doctor: DoctorProfile): boolean =>
  typeof doctor.ratingAverage === 'number' &&
  Number.isFinite(doctor.ratingAverage) &&
  typeof doctor.ratingCount === 'number' &&
  doctor.ratingCount > 0;

const formatRating = (value: number): string =>
  value.toLocaleString('fa-IR', { minimumFractionDigits: 1, maximumFractionDigits: 2 });

const addressOf = (doctor: DoctorProfile): string => {
  if (doctor.clinicAddress && doctor.clinicAddress.trim()) return doctor.clinicAddress.trim();
  const address = doctor.address;
  if (!address) return '';
  return [address.addressLine, address.district, address.city, address.province]
    .filter((part): part is string => Boolean(part && part.trim()))
    .join('، ');
};

const isAppointmentForDoctor = (
  appointment: AppointmentSummary,
  doctorId: number
): boolean =>
  appointment.status === 'COMPLETED' &&
  (appointment.doctor?.id === doctorId || appointment.doctorId === doctorId);

export default function DoctorProfilePage({ doctorId, role, onNavigate }: DoctorProfilePageProps) {
  const [profileState, setProfileState] = useState<ProfileLoadState>(() => ({
    doctorId,
    doctor: null,
    loading: true,
    error: ''
  }));
  const profileRequestIdRef = useRef(0);

  const [reviewPage, setReviewPage] = useState(0);
  const [reviewsState, setReviewsState] = useState<ReviewsLoadState>(() => ({
    doctorId,
    page: 0,
    reviews: [],
    totalPages: 0,
    totalElements: 0,
    loading: true,
    error: ''
  }));
  const reviewsRequestIdRef = useRef(0);

  const [appointmentsState, setAppointmentsState] = useState<AppointmentsLoadState>(() => ({
    doctorId,
    role,
    appointments: [],
    loading: role === 'PATIENT',
    error: ''
  }));
  const appointmentsRequestIdRef = useRef(0);

  const [selection, setSelection] = useState<{ doctorId: number; appointmentId: number | null }>(
    () => ({ doctorId, appointmentId: null })
  );
  const [submittedAppointmentIds, setSubmittedAppointmentIds] = useState<Set<number>>(
    () => new Set()
  );
  const [addressDialogOpen, setAddressDialogOpen] = useState(false);

  const loadDoctor = useCallback(async () => {
    const targetDoctorId = doctorId;
    const requestId = ++profileRequestIdRef.current;
    setProfileState({
      doctorId: targetDoctorId,
      doctor: null,
      loading: true,
      error: ''
    });
    try {
      const data = await appointmentService.getDoctorProfile(targetDoctorId);
      if (profileRequestIdRef.current !== requestId) return;
      setProfileState({
        doctorId: targetDoctorId,
        doctor: data,
        loading: false,
        error: ''
      });
    } catch (err: unknown) {
      if (profileRequestIdRef.current !== requestId) return;
      setProfileState({
        doctorId: targetDoctorId,
        doctor: null,
        loading: false,
        error: extractErrorMessage(err, 'خطا در دریافت پروفایل پزشک.')
      });
    }
  }, [doctorId]);

  const loadReviews = useCallback(async (targetDoctorId: number, targetPage: number) => {
    const requestId = ++reviewsRequestIdRef.current;
    setReviewsState({
      doctorId: targetDoctorId,
      page: targetPage,
      reviews: [],
      totalPages: 0,
      totalElements: 0,
      loading: true,
      error: ''
    });
    try {
      const page = await appointmentService.listDoctorReviews(targetDoctorId, {
        page: targetPage,
        size: REVIEWS_PAGE_SIZE
      });
      if (reviewsRequestIdRef.current !== requestId) return;
      setReviewsState({
        doctorId: targetDoctorId,
        page: targetPage,
        reviews: Array.isArray(page?.content) ? page.content : [],
        totalPages: page?.totalPages ?? 0,
        totalElements: page?.totalElements ?? 0,
        loading: false,
        error: ''
      });
    } catch (err: unknown) {
      if (reviewsRequestIdRef.current !== requestId) return;
      setReviewsState({
        doctorId: targetDoctorId,
        page: targetPage,
        reviews: [],
        totalPages: 0,
        totalElements: 0,
        loading: false,
        error: extractErrorMessage(err, 'خطا در دریافت نظرات پزشک.')
      });
    }
  }, []);

  const loadAppointments = useCallback(async () => {
    const targetDoctorId = doctorId;
    const requestId = ++appointmentsRequestIdRef.current;
    if (role !== 'PATIENT') {
      setAppointmentsState({
        doctorId: targetDoctorId,
        role,
        appointments: [],
        loading: false,
        error: ''
      });
      return;
    }
    setAppointmentsState({
      doctorId: targetDoctorId,
      role,
      appointments: [],
      loading: true,
      error: ''
    });
    try {
      const eligibleById = new Map<number, AppointmentSummary>();
      let pageNumber = 0;
      let totalPages = 1;
      let hasMorePages = true;
      while (hasMorePages) {
        const page = await appointmentService.listMyAppointments({
          status: 'COMPLETED',
          page: pageNumber,
          size: APPOINTMENTS_PAGE_SIZE
        });
        if (appointmentsRequestIdRef.current !== requestId) return;
        const content = page?.content || [];
        content.forEach((appointment) => {
          if (
            isAppointmentForDoctor(appointment, targetDoctorId) &&
            !eligibleById.has(appointment.id)
          ) {
            eligibleById.set(appointment.id, appointment);
          }
        });
        totalPages =
          typeof page?.totalPages === 'number' && Number.isFinite(page.totalPages)
            ? page.totalPages
            : 0;
        pageNumber += 1;
        hasMorePages = pageNumber < totalPages && content.length > 0;
      }
      if (appointmentsRequestIdRef.current !== requestId) return;
      setAppointmentsState({
        doctorId: targetDoctorId,
        role,
        appointments: Array.from(eligibleById.values()),
        loading: false,
        error: ''
      });
    } catch (err: unknown) {
      if (appointmentsRequestIdRef.current !== requestId) return;
      setAppointmentsState({
        doctorId: targetDoctorId,
        role,
        appointments: [],
        loading: false,
        error: extractErrorMessage(err, 'خطا در دریافت نوبت‌های تکمیل‌شده.')
      });
    }
  }, [doctorId, role]);

  useEffect(() => {
    void loadDoctor();
  }, [loadDoctor]);

  useEffect(() => {
    setReviewPage(0);
    void loadReviews(doctorId, 0);
  }, [doctorId, loadReviews]);

  useEffect(() => {
    void loadAppointments();
  }, [loadAppointments]);

  useEffect(
    () => () => {
      profileRequestIdRef.current += 1;
      reviewsRequestIdRef.current += 1;
      appointmentsRequestIdRef.current += 1;
    },
    []
  );

  const profileForCurrent = profileState.doctorId === doctorId ? profileState : null;
  const profileLoading = !profileForCurrent || profileForCurrent.loading;
  const doctor = profileForCurrent?.doctor ?? null;
  const error = profileForCurrent?.error ?? '';

  const reviewsForCurrent =
    reviewsState.doctorId === doctorId && reviewsState.page === reviewPage
      ? reviewsState
      : null;
  const reviewsLoading = !reviewsForCurrent || reviewsForCurrent.loading;
  const reviews = reviewsForCurrent?.reviews ?? [];
  const reviewsError = reviewsForCurrent?.error ?? '';
  const reviewTotalPages = reviewsForCurrent?.totalPages ?? 0;
  const reviewTotalElements = reviewsForCurrent?.totalElements ?? 0;

  const appointmentsForCurrent =
    appointmentsState.doctorId === doctorId && appointmentsState.role === role
      ? appointmentsState
      : null;
  const eligibleAppointments = appointmentsForCurrent?.appointments ?? [];
  const appointmentsLoading =
    role === 'PATIENT' ? !appointmentsForCurrent || appointmentsForCurrent.loading : false;
  const appointmentsError = appointmentsForCurrent?.error ?? '';

  const selectedAppointmentId =
    selection.doctorId === doctorId &&
    selection.appointmentId !== null &&
    eligibleAppointments.some((appointment) => appointment.id === selection.appointmentId)
      ? selection.appointmentId
      : eligibleAppointments[0]?.id ?? null;

  const handleReviewPageChange = (nextPage: number) => {
    setReviewPage(nextPage);
    void loadReviews(doctorId, nextPage);
  };

  const markAppointmentSubmitted = (appointmentId: number) => {
    setSubmittedAppointmentIds((current) => {
      if (current.has(appointmentId)) return current;
      const next = new Set(current);
      next.add(appointmentId);
      return next;
    });
  };

  if (profileLoading) {
    return <LoadingState message="در حال دریافت پروفایل پزشک..." />;
  }

  if (error && !doctor) {
    return <ErrorState message={error} onRetry={() => void loadDoctor()} />;
  }

  if (!doctor) {
    return (
      <ErrorState
        message="اطلاعات این پزشک در دسترس نیست."
        onRetry={() => void loadDoctor()}
      />
    );
  }

  const validRating = hasValidRating(doctor);
  const address = addressOf(doctor);
  const selectedAppointmentSubmitted =
    selectedAppointmentId !== null && submittedAppointmentIds.has(selectedAppointmentId);

  return (
    <Stack spacing={3} sx={{ width: '100%' }}>
      <Box>
        <Button
          variant="text"
          startIcon={<BackIcon />}
          onClick={() => onNavigate?.('doctors-list')}
        >
          بازگشت به پزشکان
        </Button>
      </Box>

      <Card>
        <CardContent>
          <Stack spacing={2}>
            <Stack
              direction={{ xs: 'column', sm: 'row' }}
              spacing={2}
              sx={{ justifyContent: 'space-between', alignItems: { sm: 'flex-start' } }}
            >
              <Box>
                <Typography variant="h4" sx={{ fontWeight: 800 }} data-testid="doctor-profile-name">
                  {doctor.name || doctor.fullName}
                </Typography>
                <Chip
                  size="small"
                  label={doctor.specialty?.name || doctor.specialtyName || 'متخصص'}
                  color="primary"
                  variant="outlined"
                  sx={{ mt: 1 }}
                />
              </Box>
              {validRating ? (
                <Stack spacing={0.5} sx={{ alignItems: { xs: 'flex-start', sm: 'flex-end' } }}>
                  <Rating
                    value={doctor.ratingAverage}
                    precision={0.1}
                    readOnly
                    size="small"
                    getLabelText={(value) => `امتیاز ${Number(value).toLocaleString('fa-IR')}`}
                    aria-label="میانگین امتیاز"
                  />
                  <Typography variant="body2" data-testid="doctor-rating-summary">
                    {formatRating(doctor.ratingAverage as number)} از ۵ (
                    {(doctor.ratingCount as number).toLocaleString('fa-IR')} نظر)
                  </Typography>
                </Stack>
              ) : (
                <Typography variant="body2" color="text.secondary" data-testid="doctor-no-rating">
                  هنوز نظر تأییدشده‌ای ثبت نشده است.
                </Typography>
              )}
            </Stack>

            <Divider />

            <Stack spacing={1}>
              {doctor.bio && (
                <Typography variant="body1" data-testid="doctor-profile-bio">
                  {doctor.bio}
                </Typography>
              )}
              {address && (
                <Typography variant="body2" color="text.secondary" data-testid="doctor-profile-address">
                  نشانی مطب: {address}
                </Typography>
              )}
              <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
                <Typography variant="body2" data-testid="doctor-profile-in-person-fee">
                  تعرفه ویزیت حضوری:{' '}
                  {hasFee(doctor.inPersonFee)
                    ? formatToman(doctor.inPersonFee)
                    : 'تعرفه ثبت نشده'}
                </Typography>
                <Typography variant="body2" data-testid="doctor-profile-virtual-fee">
                  تعرفه ویزیت مجازی:{' '}
                  {hasFee(doctor.virtualFee) ? formatToman(doctor.virtualFee) : 'تعرفه ثبت نشده'}
                </Typography>
              </Stack>
              {doctor.currency && (
                <Typography variant="caption" color="text.secondary">
                  واحد پول: {currencyLabel(doctor.currency)}
                </Typography>
              )}
            </Stack>
          </Stack>
        </CardContent>
      </Card>

      {role === 'DOCTOR' && (
        <Card>
          <CardContent>
            <Stack spacing={1.5} sx={{ alignItems: 'flex-start' }}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                آدرس‌های مطب
              </Typography>
              <Typography variant="body2" color="text.secondary">
                آدرس‌های ذخیره‌شده خود را اضافه، ویرایش یا حذف کنید.
              </Typography>
              <Button variant="outlined" onClick={() => setAddressDialogOpen(true)}>
                مدیریت آدرس‌ها
              </Button>
            </Stack>
          </CardContent>
        </Card>
      )}

      {role === 'PATIENT' && (
        <Card>
          <CardContent>
            <Stack spacing={2}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                ثبت نظر و امتیاز
              </Typography>
              {appointmentsLoading ? (
                <LoadingState message="در حال بررسی نوبت‌های شما..." />
              ) : appointmentsError ? (
                <ErrorState
                  message={appointmentsError}
                  onRetry={() => void loadAppointments()}
                />
              ) : eligibleAppointments.length === 0 ? (
                <Alert severity="info" data-testid="review-no-eligible-appointment">
                  برای ثبت نظر، به یک نوبت تکمیل‌شده با این پزشک نیاز دارید. نظر شما پس از تأیید
                  مدیر به‌صورت عمومی نمایش داده می‌شود.
                </Alert>
              ) : (
                <>
                  {eligibleAppointments.length > 1 ? (
                    <FormControl>
                      <FormLabel>انتخاب نوبت</FormLabel>
                      <RadioGroup
                        value={selectedAppointmentId ?? ''}
                        onChange={(event) =>
                          setSelection({
                            doctorId,
                            appointmentId: Number(event.target.value)
                          })
                        }
                      >
                        {eligibleAppointments.map((appointment) => (
                          <FormControlLabel
                            key={appointment.id}
                            value={String(appointment.id)}
                            control={<Radio />}
                            label={`نوبت ${formatDateTime(appointment.startAt)}`}
                          />
                        ))}
                      </RadioGroup>
                    </FormControl>
                  ) : (
                    <Typography variant="body2" color="text.secondary">
                      نوبت تکمیل‌شده: {formatDateTime(eligibleAppointments[0].startAt)}
                    </Typography>
                  )}
                  {selectedAppointmentId !== null &&
                    (selectedAppointmentSubmitted ? (
                      <Alert severity="success" role="status" data-testid="review-pending-approval">
                        نظر شما با موفقیت ثبت شد و پس از تأیید مدیر در پروفایل پزشک نمایش داده
                        می‌شود.
                      </Alert>
                    ) : (
                      <ReviewForm
                        key={selectedAppointmentId}
                        appointmentId={selectedAppointmentId}
                        onSuccess={() => markAppointmentSubmitted(selectedAppointmentId)}
                      />
                    ))}
                </>
              )}
            </Stack>
          </CardContent>
        </Card>
      )}

      <Card>
        <CardContent>
          <Stack spacing={2}>
            <Typography variant="h6" sx={{ fontWeight: 700 }}>
              نظرات تأییدشده
              {reviewTotalElements > 0 && (
                <Typography component="span" variant="body2" color="text.secondary" sx={{ mr: 1 }}>
                  ({reviewTotalElements.toLocaleString('fa-IR')} نظر)
                </Typography>
              )}
            </Typography>

            {reviewsLoading ? (
              <LoadingState message="در حال دریافت نظرات..." />
            ) : reviewsError ? (
              <ErrorState
                message={reviewsError}
                onRetry={() => void loadReviews(doctorId, reviewPage)}
              />
            ) : reviews.length === 0 ? (
              <EmptyState
                title="هنوز نظری ثبت نشده است"
                description="نظرات بیماران پس از تأیید مدیر در این بخش نمایش داده می‌شوند."
              />
            ) : (
              <>
                <Stack spacing={2}>
                  {reviews.map((review) => (
                    <Card key={review.id} variant="outlined" data-testid="approved-review">
                      <CardContent>
                        <Stack spacing={1}>
                          <Stack
                            direction="row"
                            spacing={1.5}
                            sx={{
                              alignItems: 'center',
                              justifyContent: 'space-between',
                              flexWrap: 'wrap'
                            }}
                          >
                            <Rating
                              value={review.rating}
                              readOnly
                              size="small"
                              getLabelText={(value) => `امتیاز ${value.toLocaleString('fa-IR')}`}
                              aria-label={`امتیاز ${review.rating.toLocaleString('fa-IR')} از ۵`}
                            />
                            <Typography variant="caption" color="text.secondary">
                              {formatDateTime(review.createdAt)}
                            </Typography>
                          </Stack>
                          {review.comment && (
                            <Typography variant="body2">{review.comment}</Typography>
                          )}
                        </Stack>
                      </CardContent>
                    </Card>
                  ))}
                </Stack>
                {reviewTotalPages > 1 && (
                  <Box data-testid="reviews-pagination">
                    <SimplePagination
                      page={reviewPage}
                      totalPages={reviewTotalPages}
                      onChange={handleReviewPageChange}
                      ariaLabel="صفحه‌بندی نظرات پزشک"
                    />
                  </Box>
                )}
              </>
            )}
          </Stack>
        </CardContent>
      </Card>

      <DoctorAddressDialog
        open={addressDialogOpen}
        onClose={() => setAddressDialogOpen(false)}
      />
    </Stack>
  );
}

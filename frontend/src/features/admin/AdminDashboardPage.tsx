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
  Divider,
  Stack,
  Tab,
  Tabs,
  TextField,
  Typography
} from '@mui/material';
import {
  CheckCircle as ApproveIcon,
  Cancel as RejectIcon,
  Add as AddIcon
} from '@mui/icons-material';
import {
  adminService,
  AdminReviewItem,
  CommissionPolicy,
  ReviewModerationStatus
} from '../../services/adminService';
import { appointmentService, DoctorProfile, Specialty } from '../../services/appointmentService';
import SimplePagination from '../../components/common/SimplePagination';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { formatPersianPlainNumber } from '../../utils/text';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatDateTime } from '../tickets/ticketLabels';

type ReviewStatusFilter = 'ALL' | ReviewModerationStatus;

const PAGE_SIZE = 10;
const SPECIALTIES_PAGE_SIZE = 8;

const REVIEW_STATUS_LABELS: Record<ReviewModerationStatus, string> = {
  PENDING: 'در انتظار بررسی',
  APPROVED: 'تأیید شده',
  REJECTED: 'رد شده'
};

const REVIEW_STATUS_COLORS: Record<
  ReviewModerationStatus,
  'warning' | 'success' | 'error'
> = {
  PENDING: 'warning',
  APPROVED: 'success',
  REJECTED: 'error'
};

const REVIEW_STATUS_FILTERS: Array<{ value: ReviewStatusFilter; label: string }> = [
  { value: 'ALL', label: 'همه' },
  { value: 'PENDING', label: REVIEW_STATUS_LABELS.PENDING },
  { value: 'APPROVED', label: REVIEW_STATUS_LABELS.APPROVED },
  { value: 'REJECTED', label: REVIEW_STATUS_LABELS.REJECTED }
];

function reviewStatusLabel(status: ReviewModerationStatus): string {
  return REVIEW_STATUS_LABELS[status] ?? String(status);
}

function formatPercent(value: number | string): string {
  const parsed = Number(value);
  return Number.isFinite(parsed)
    ? parsed.toLocaleString('fa-IR', { maximumFractionDigits: 2 })
    : String(value);
}

export default function AdminDashboardPage() {
  const [tab, setTab] = useState<'DOCTORS' | 'REVIEWS' | 'SPECIALTIES' | 'COMMISSION'>('DOCTORS');
  const [doctorStatus, setDoctorStatus] = useState<'PENDING' | 'VERIFIED' | 'REJECTED'>('PENDING');
  const [reviewStatus, setReviewStatus] = useState<ReviewStatusFilter>('PENDING');
  const [doctors, setDoctors] = useState<DoctorProfile[]>([]);
  const [doctorsPage, setDoctorsPage] = useState(0);
  const [doctorsTotalPages, setDoctorsTotalPages] = useState(0);
  const [reviews, setReviews] = useState<AdminReviewItem[]>([]);
  const [reviewsPage, setReviewsPage] = useState(0);
  const [reviewsTotalPages, setReviewsTotalPages] = useState(0);
  const [selectedReview, setSelectedReview] = useState<AdminReviewItem | null>(null);
  const [specialties, setSpecialties] = useState<Specialty[]>([]);
  const [specialtiesPage, setSpecialtiesPage] = useState(0);
  const [commissionPolicy, setCommissionPolicy] = useState<CommissionPolicy | null>(null);
  const [commissionRate, setCommissionRate] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [successMsg, setSuccessMsg] = useState('');

  // Reject doctor dialog
  const [rejectDoctorId, setRejectDoctorId] = useState<number | null>(null);
  const [rejectReason, setRejectReason] = useState('');
  const [submitting, setSubmitting] = useState(false);

  // New specialty form
  const [specName, setSpecName] = useState('');
  const [specSlug, setSpecSlug] = useState('');

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      if (tab === 'DOCTORS') {
        const res = await adminService.listDoctors({
          status: doctorStatus,
          page: doctorsPage,
          size: PAGE_SIZE
        });
        const content = res?.content || [];
        const totalPages = typeof res?.totalPages === 'number' ? res.totalPages : 0;
        setDoctorsTotalPages(totalPages);
        if (doctorsPage > 0 && (content.length === 0 || doctorsPage >= totalPages)) {
          setDoctorsPage(Math.max(0, Math.min(doctorsPage - 1, Math.max(0, totalPages - 1))));
          return;
        }
        setDoctors(content);
      } else if (tab === 'REVIEWS') {
        const res = await adminService.listReviews({
          status: reviewStatus === 'ALL' ? undefined : reviewStatus,
          page: reviewsPage,
          size: PAGE_SIZE
        });
        const content = res?.content || [];
        const totalPages = typeof res?.totalPages === 'number' ? res.totalPages : 0;
        setReviewsTotalPages(totalPages);
        if (reviewsPage > 0 && (content.length === 0 || reviewsPage >= totalPages)) {
          setReviewsPage(Math.max(0, Math.min(reviewsPage - 1, Math.max(0, totalPages - 1))));
          return;
        }
        setReviews(content);
      } else if (tab === 'COMMISSION') {
        try {
          const res = await adminService.getCommissionPolicy();
          setCommissionPolicy(res);
        } catch (err: unknown) {
          if ((err as { status?: number } | null)?.status === 404) {
            setCommissionPolicy(null);
          } else {
            throw err;
          }
        }
      } else {
        const res = await appointmentService.getSpecialties();
        setSpecialties(Array.isArray(res) ? res : []);
      }
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در بارگذاری پنل مدیریت.'));
    } finally {
      setLoading(false);
    }
  }, [tab, doctorStatus, reviewStatus, doctorsPage, reviewsPage]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleVerifyDoctor = async (id: number) => {
    setSubmitting(true);
    setError('');
    setSuccessMsg('');
    try {
      await adminService.verifyDoctor(id);
      setSuccessMsg('حساب پزشک با موفقیت تأیید شد.');
      loadData();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در تأیید پزشک.'));
    } finally {
      setSubmitting(false);
    }
  };

  const handleRejectDoctor = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!rejectDoctorId) return;
    setSubmitting(true);
    setError('');
    setSuccessMsg('');
    try {
      await adminService.rejectDoctor(rejectDoctorId, rejectReason.trim() || undefined);
      setRejectDoctorId(null);
      setRejectReason('');
      setSuccessMsg('درخواست پزشک رد شد.');
      loadData();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در رد درخواست پزشک.'));
    } finally {
      setSubmitting(false);
    }
  };

  const applyReviewUpdate = (updated: AdminReviewItem) => {
    setReviews((prev) => {
      if (reviewStatus === 'PENDING' && updated.moderationStatus !== 'PENDING') {
        return prev.filter((item) => item.id !== updated.id);
      }
      return prev.map((item) => (item.id === updated.id ? updated : item));
    });
    setSelectedReview((prev) => (prev && prev.id === updated.id ? updated : prev));
  };

  const handleApproveReview = async (id: number) => {
    setSubmitting(true);
    setError('');
    setSuccessMsg('');
    try {
      const updated = await adminService.approveReview(id);
      applyReviewUpdate(updated);
      setSuccessMsg('نظر بیمار تأیید و منتشر شد.');
      await loadData();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در تأیید نظر.'));
    } finally {
      setSubmitting(false);
    }
  };

  const handleRejectReview = async (id: number) => {
    setSubmitting(true);
    setError('');
    setSuccessMsg('');
    try {
      const updated = await adminService.rejectReview(id);
      applyReviewUpdate(updated);
      setSuccessMsg('نظر بیمار رد شد.');
      await loadData();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در رد نظر.'));
    } finally {
      setSubmitting(false);
    }
  };

  const handleOpenReview = async (id: number) => {
    setError('');
    try {
      const detail = await adminService.getReview(id);
      setSelectedReview(detail);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در دریافت جزئیات نظر.'));
    }
  };

  const handleCreateCommissionPolicy = async (e: React.FormEvent) => {
    e.preventDefault();
    const rate = commissionRate.trim();
    if (!rate) return;
    setSubmitting(true);
    setError('');
    setSuccessMsg('');
    try {
      const policy = await adminService.createCommissionPolicy(rate);
      setCommissionPolicy(policy);
      setCommissionRate('');
      setSuccessMsg('سیاست کارمزد جدید ثبت و فعال شد.');
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در ثبت سیاست کارمزد.'));
    } finally {
      setSubmitting(false);
    }
  };

  const handleCreateSpecialty = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!specName.trim() || !specSlug.trim()) return;
    setSubmitting(true);
    setError('');
    setSuccessMsg('');
    try {
      await adminService.createSpecialty({ name: specName.trim(), slug: specSlug.trim() });
      setSpecName('');
      setSpecSlug('');
      setSpecialtiesPage(0);
      setSuccessMsg('تخصص جدید با موفقیت اضافه شد.');
      loadData();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در ثبت تخصص جدید.'));
    } finally {
      setSubmitting(false);
    }
  };

  const specialtiesTotalPages = Math.ceil(specialties.length / SPECIALTIES_PAGE_SIZE);
  const pagedSpecialties = specialties.slice(
    specialtiesPage * SPECIALTIES_PAGE_SIZE,
    specialtiesPage * SPECIALTIES_PAGE_SIZE + SPECIALTIES_PAGE_SIZE
  );

  return (
    <Stack spacing={3}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
          پنل مدیریت سامانه
        </Typography>
        <Typography variant="body2" color="text.secondary">
          بررسی و تأیید پزشکان، مدیریت نظرات بیماران، تخصص‌های پزشکی و سیاست کارمزد
        </Typography>
      </Box>

      <Tabs
        value={tab}
        onChange={(_, v) => {
          setTab(v);
          setDoctorsPage(0);
          setReviewsPage(0);
          setSpecialtiesPage(0);
        }}
      >
        <Tab value="DOCTORS" label="مدیریت پزشکان" />
        <Tab value="REVIEWS" label="تأیید نظرات" />
        <Tab value="SPECIALTIES" label="تخصص‌های پزشکی" />
        <Tab value="COMMISSION" label="سیاست کارمزد" />
      </Tabs>

      {error && <ErrorState message={error} onRetry={loadData} />}
      {successMsg && (
        <Alert severity="success" onClose={() => setSuccessMsg('')}>
          {successMsg}
        </Alert>
      )}

      {tab === 'DOCTORS' && (
        <Stack direction="row" spacing={1}>
          {(['PENDING', 'VERIFIED', 'REJECTED'] as const).map((status) => (
            <Chip
              key={status}
              label={
                status === 'PENDING'
                  ? 'در انتظار تأیید'
                  : status === 'VERIFIED'
                  ? 'تأییدشده'
                  : 'ردشده'
              }
              color={doctorStatus === status ? 'primary' : 'default'}
              onClick={() => {
                setDoctorStatus(status);
                setDoctorsPage(0);
              }}
            />
          ))}
        </Stack>
      )}

      {tab === 'REVIEWS' && (
        <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap' }}>
          {REVIEW_STATUS_FILTERS.map((filter) => (
            <Chip
              key={filter.value}
              label={filter.label}
              color={reviewStatus === filter.value ? 'primary' : 'default'}
              onClick={() => {
                setReviewStatus(filter.value);
                setReviewsPage(0);
              }}
            />
          ))}
        </Stack>
      )}

      {loading ? (
        <LoadingState />
      ) : tab === 'DOCTORS' ? (
        doctors.length === 0 ? (
          <EmptyState title="پزشکی در این وضعیت یافت نشد" />
        ) : (
          <Stack spacing={2}>
            {doctors.map((d) => (
              <Card key={d.id}>
                <CardContent sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 2 }}>
                  <Box>
                    <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                      {d.name || d.fullName}
                    </Typography>
                    <Typography variant="body2" color="text.secondary">
                      تخصص: {d.specialty?.name || d.specialtyName || '—'} | نظام پزشکی:{' '}
                      {d.licenseNumber || d.medicalLicense || '—'}
                    </Typography>
                  </Box>
                  {doctorStatus === 'PENDING' && (
                    <Stack direction="row" spacing={1}>
                      <Button
                        variant="contained"
                        color="success"
                        size="small"
                        startIcon={<ApproveIcon />}
                        disabled={submitting}
                        onClick={() => handleVerifyDoctor(d.id)}
                      >
                        تأیید
                      </Button>
                      <Button
                        variant="outlined"
                        color="error"
                        size="small"
                        startIcon={<RejectIcon />}
                        disabled={submitting}
                        onClick={() => setRejectDoctorId(d.id)}
                      >
                        رد
                      </Button>
                    </Stack>
                  )}
                </CardContent>
              </Card>
            ))}
            <SimplePagination
              page={doctorsPage}
              totalPages={doctorsTotalPages}
              onChange={setDoctorsPage}
              disabled={loading}
              ariaLabel="صفحه‌بندی پزشکان"
            />
          </Stack>
        )
      ) : tab === 'REVIEWS' ? (
        reviews.length === 0 ? (
          <EmptyState title="نظری در این وضعیت یافت نشد" />
        ) : (
          <Stack spacing={2}>
            {reviews.map((r) => (
              <Card key={r.id} data-testid={`review-card-${r.id}`}>
                <CardContent sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 2 }}>
                  <Box>
                    <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
                      <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                        نظر #{formatPersianPlainNumber(r.id)}
                      </Typography>
                      <Chip
                        size="small"
                        label={reviewStatusLabel(r.moderationStatus)}
                        color={REVIEW_STATUS_COLORS[r.moderationStatus] ?? 'default'}
                      />
                    </Stack>
                    <Typography variant="body2" color="text.secondary">
                      پزشک: {r.doctorName || '—'} (شناسه {formatPersianPlainNumber(r.doctorId)}) — نویسنده:{' '}
                      {r.patientName || '—'} (شناسه {formatPersianPlainNumber(r.patientId)})
                    </Typography>
                    <Typography variant="body2" sx={{ fontWeight: 600 }}>
                      امتیاز: {formatPersianPlainNumber(r.rating)} از ۵
                    </Typography>
                    {r.comment && (
                      <Typography variant="body2" color="text.secondary">
                        {r.comment}
                      </Typography>
                    )}
                    <Typography variant="caption" color="text.secondary">
                      تاریخ ثبت: {formatDateTime(r.createdAt)}
                    </Typography>
                  </Box>
                  <Stack direction="row" spacing={1}>
                    <Button
                      variant="outlined"
                      size="small"
                      onClick={() => handleOpenReview(r.id)}
                    >
                      مشاهده جزئیات
                    </Button>
                    {r.moderationStatus === 'PENDING' && (
                      <>
                        <Button
                          variant="contained"
                          color="success"
                          size="small"
                          startIcon={<ApproveIcon />}
                          disabled={submitting}
                          onClick={() => handleApproveReview(r.id)}
                        >
                          تأیید
                        </Button>
                        <Button
                          variant="outlined"
                          color="error"
                          size="small"
                          startIcon={<RejectIcon />}
                          disabled={submitting}
                          onClick={() => handleRejectReview(r.id)}
                        >
                          رد
                        </Button>
                      </>
                    )}
                  </Stack>
                </CardContent>
              </Card>
            ))}
            <SimplePagination
              page={reviewsPage}
              totalPages={reviewsTotalPages}
              onChange={setReviewsPage}
              disabled={loading}
              ariaLabel="صفحه‌بندی نظرات"
            />
          </Stack>
        )
      ) : tab === 'SPECIALTIES' ? (
        <Stack spacing={2}>
          <Card>
            <CardContent>
              <Box component="form" onSubmit={handleCreateSpecialty}>
                <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
                  <TextField
                    label="نام تخصص"
                    value={specName}
                    onChange={(e) => setSpecName(e.target.value)}
                    required
                  />
                  <TextField
                    label="شناسه انگلیسی (slug)"
                    value={specSlug}
                    onChange={(e) => setSpecSlug(e.target.value)}
                    placeholder="cardiology"
                    required
                    slotProps={{ htmlInput: { dir: 'ltr' } }}
                  />
                  <Button type="submit" variant="contained" startIcon={<AddIcon />} disabled={submitting} sx={{ flexShrink: 0 }}>
                    افزودن
                  </Button>
                </Stack>
              </Box>
            </CardContent>
          </Card>

          {specialties.length === 0 ? (
            <EmptyState title="تخصصی ثبت نشده است" />
          ) : (
            <Stack spacing={1.5}>
              {pagedSpecialties.map((s) => (
                <Card key={s.id}>
                  <CardContent sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                      {s.name}
                    </Typography>
                    <Chip label={s.slug || `#${s.id}`} size="small" />
                  </CardContent>
                </Card>
              ))}
              <SimplePagination
                page={specialtiesPage}
                totalPages={specialtiesTotalPages}
                onChange={setSpecialtiesPage}
                ariaLabel="صفحه‌بندی تخصص‌ها"
              />
            </Stack>
          )}
        </Stack>
      ) : (
        <Stack spacing={2}>
          <Card>
            <CardContent>
              {commissionPolicy ? (
                <Stack spacing={1}>
                  <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                    سیاست کارمزد فعال
                  </Typography>
                  <Typography variant="body2">
                    نسخه: {commissionPolicy.version.toLocaleString('fa-IR')}
                  </Typography>
                  <Typography variant="body2">
                    درصد کارمزد پلتفرم: {formatPercent(commissionPolicy.rate)}٪
                  </Typography>
                  <Typography variant="caption" color="text.secondary">
                    تاریخ ثبت: {formatDateTime(commissionPolicy.createdAt)}
                  </Typography>
                </Stack>
              ) : (
                <Alert severity="warning">
                  هنوز سیاست کارمزد فعالی ثبت نشده است. پرداخت نوبت‌ها تا ثبت سیاست ممکن نیست.
                </Alert>
              )}
            </CardContent>
          </Card>
          <Card>
            <CardContent>
              <Box component="form" noValidate onSubmit={handleCreateCommissionPolicy}>
                <Stack
                  direction={{ xs: 'column', sm: 'row' }}
                  spacing={2}
                  sx={{ alignItems: { sm: 'center' } }}
                >
                  <TextField
                    label="درصد کارمزد پلتفرم"
                    value={commissionRate}
                    onChange={(e) => setCommissionRate(e.target.value)}
                    required
                    type="number"
                    helperText="درصدی از مبلغ نوبت؛ از ۰ تا کمتر از ۱۰۰ با حداکثر دو رقم اعشار"
                    slotProps={{
                      htmlInput: { dir: 'ltr', min: 0, max: 99.99, step: 0.01 },
                      formHelperText: { sx: { mx: 0 } }
                    }}
                  />
                  <Button
                    type="submit"
                    variant="contained"
                    disabled={submitting}
                    sx={{ flexShrink: 0 }}
                  >
                    ثبت و فعال‌سازی نسخه جدید
                  </Button>
                </Stack>
              </Box>
              <Typography variant="caption" color="text.secondary">
                تغییر نرخ، نسخه جدید می‌سازد؛ پرداخت‌های قبلی نرخ ثبت‌شده خود را نگه می‌دارند.
              </Typography>
            </CardContent>
          </Card>
        </Stack>
      )}

      <Dialog open={rejectDoctorId !== null} onClose={() => setRejectDoctorId(null)} maxWidth="xs" fullWidth>
        <Box component="form" onSubmit={handleRejectDoctor}>
          <DialogTitle>رد درخواست پزشک</DialogTitle>
          <DialogContent>
            <TextField
              label="دلیل رد درخواست (اختیاری)"
              value={rejectReason}
              onChange={(e) => setRejectReason(e.target.value)}
              multiline
              rows={3}
              sx={{ mt: 1 }}
            />
          </DialogContent>
          <DialogActions sx={{ px: 3, pb: 2 }}>
            <Button onClick={() => setRejectDoctorId(null)}>انصراف</Button>
            <Button type="submit" variant="contained" color="error" disabled={submitting}>
              تأیید رد
            </Button>
          </DialogActions>
        </Box>
      </Dialog>

      <Dialog
        open={selectedReview !== null}
        onClose={() => setSelectedReview(null)}
        maxWidth="sm"
        fullWidth
      >
        {selectedReview && (
          <>
            <DialogTitle>جزئیات نظر #{formatPersianPlainNumber(selectedReview.id)}</DialogTitle>
            <DialogContent dividers>
              <Stack spacing={1.25}>
                <Typography variant="body2">شناسه نظر: {formatPersianPlainNumber(selectedReview.id)}</Typography>
                <Typography variant="body2">
                  متن نظر: {selectedReview.comment?.trim() ? selectedReview.comment : 'بدون متن'}
                </Typography>
                <Typography variant="body2">
                  امتیاز: {formatPersianPlainNumber(selectedReview.rating)} از ۵
                </Typography>
                <Typography variant="body2">
                  پزشک: {selectedReview.doctorName || '—'} (شناسه {formatPersianPlainNumber(selectedReview.doctorId)})
                </Typography>
                <Typography variant="body2">
                  نویسنده: {selectedReview.patientName || '—'} (شناسه {formatPersianPlainNumber(selectedReview.patientId)})
                </Typography>
                <Typography variant="body2">
                  تاریخ ثبت: {formatDateTime(selectedReview.createdAt)}
                </Typography>
                <Divider />
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                  <Typography variant="body2">وضعیت بررسی:</Typography>
                  <Chip
                    size="small"
                    label={reviewStatusLabel(selectedReview.moderationStatus)}
                    color={REVIEW_STATUS_COLORS[selectedReview.moderationStatus] ?? 'default'}
                  />
                </Stack>
                {selectedReview.moderatedAt && (
                  <Typography variant="body2">
                    تاریخ بررسی: {formatDateTime(selectedReview.moderatedAt)}
                  </Typography>
                )}
                {selectedReview.moderatorName && (
                  <Typography variant="body2">
                    بررسی‌کننده: {selectedReview.moderatorName}
                    {selectedReview.moderatorId
                      ? ` (شناسه ${formatPersianPlainNumber(selectedReview.moderatorId)})`
                      : ''}
                  </Typography>
                )}
              </Stack>
            </DialogContent>
            <DialogActions sx={{ px: 3, pb: 2 }}>
              <Button onClick={() => setSelectedReview(null)}>بستن</Button>
            </DialogActions>
          </>
        )}
      </Dialog>
    </Stack>
  );
}

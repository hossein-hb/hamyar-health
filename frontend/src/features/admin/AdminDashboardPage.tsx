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
  Grid,
  Stack,
  Tab,
  Tabs,
  TextField,
  Typography
} from '@mui/material';
import {
  AdminPanelSettings as AdminIcon,
  CheckCircle as ApproveIcon,
  Cancel as RejectIcon,
  Add as AddIcon,
  Edit as EditIcon,
  HowToReg as VerifyDoctorIcon,
  RateReview as ReviewsIcon,
  MedicalServices as SpecialtyIcon,
  Percent as CommissionIcon,
  ConfirmationNumber as TicketIcon,
  AccountBalance as FinanceIcon,
  ArrowBack as ArrowIcon
} from '@mui/icons-material';
import {
  adminService,
  AdminReviewItem,
  CommissionPolicy,
  ReviewModerationStatus
} from '../../services/adminService';
import { adminTicketService, AdminTicketStats } from '../../services/adminTicketService';
import { appointmentService, DoctorProfile, Specialty } from '../../services/appointmentService';
import DashboardHero from '../../components/common/DashboardHero';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import SimplePagination from '../../components/common/SimplePagination';
import { formatPersianPlainNumber } from '../../utils/text';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatDateTime } from '../tickets/ticketLabels';

type ReviewStatusFilter = 'ALL' | ReviewModerationStatus;
type AdminTab = 'OVERVIEW' | 'DOCTORS' | 'REVIEWS' | 'SPECIALTIES' | 'COMMISSION';

const TAB_SCREENS: Record<AdminTab, string> = {
  OVERVIEW: 'admin-dashboard',
  DOCTORS: 'admin-doctors',
  REVIEWS: 'admin-reviews',
  SPECIALTIES: 'admin-specialties',
  COMMISSION: 'admin-commission'
};

const QUICK_ACTIONS: Array<{
  screen: string;
  title: string;
  description: string;
  icon: React.ReactNode;
}> = [
  {
    screen: 'admin-doctors',
    title: 'تأیید پزشکان',
    description: 'بررسی و تأیید یا رد درخواست پزشکان جدید',
    icon: <VerifyDoctorIcon color="primary" fontSize="large" />
  },
  {
    screen: 'admin-reviews',
    title: 'مدیریت نظرات',
    description: 'بررسی و تأیید نظرات ثبت‌شده بیماران',
    icon: <ReviewsIcon color="secondary" fontSize="large" />
  },
  {
    screen: 'admin-tickets',
    title: 'تیکت‌های پشتیبانی',
    description: 'پاسخ به درخواست‌ها و پیگیری مشکلات کاربران',
    icon: <TicketIcon color="warning" fontSize="large" />
  },
  {
    screen: 'admin-payments',
    title: 'پرداخت‌ها',
    description: 'مشاهده تراکنش‌های پرداخت و رویدادهای درگاه',
    icon: <FinanceIcon color="success" fontSize="large" />
  }
];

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

function countOf(value: unknown): number {
  return typeof value === 'number' && Number.isFinite(value) ? value : 0;
}

interface AdminDashboardPageProps {
  initialTab?: AdminTab;
  onNavigate?: (screenId: string, params?: Record<string, unknown>) => void;
}

export default function AdminDashboardPage({ initialTab = 'DOCTORS', onNavigate }: AdminDashboardPageProps) {
  const [tab, setTab] = useState<AdminTab>(initialTab);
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
  const [commissionPolicy, setCommissionPolicy] = useState<CommissionPolicy | null>(null);
  const [commissionRate, setCommissionRate] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [successMsg, setSuccessMsg] = useState('');

  // Overview counters
  const [overview, setOverview] = useState<{
    pendingDoctors: number;
    pendingReviews: number;
    tickets: AdminTicketStats | null;
    commissionRate: string | null;
  } | null>(null);

  // Reject doctor dialog
  const [rejectDoctorId, setRejectDoctorId] = useState<number | null>(null);
  const [rejectReason, setRejectReason] = useState('');
  const [submitting, setSubmitting] = useState(false);

  // New specialty form
  const [specName, setSpecName] = useState('');
  const [specSlug, setSpecSlug] = useState('');

  // Edit specialty dialog
  const [editingSpecialty, setEditingSpecialty] = useState<Specialty | null>(null);
  const [editSpecName, setEditSpecName] = useState('');
  const [editSpecSlug, setEditSpecSlug] = useState('');

  useEffect(() => {
    setTab(initialTab);
  }, [initialTab]);

  const loadOverview = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [doctorsRes, reviewsRes, ticketsRes, policyRes] = await Promise.allSettled([
        adminService.listDoctors({ status: 'PENDING', size: 1 }),
        adminService.listReviews({ status: 'PENDING', size: 1 }),
        adminTicketService.stats(),
        adminService.getCommissionPolicy()
      ]);
      setOverview({
        pendingDoctors:
          doctorsRes.status === 'fulfilled' ? countOf(doctorsRes.value?.totalElements) : 0,
        pendingReviews:
          reviewsRes.status === 'fulfilled' ? countOf(reviewsRes.value?.totalElements) : 0,
        tickets: ticketsRes.status === 'fulfilled' ? ticketsRes.value ?? null : null,
        commissionRate:
          policyRes.status === 'fulfilled' && policyRes.value && typeof policyRes.value === 'object'
            ? String(policyRes.value.rate ?? '')
            : null
      });
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در بارگذاری خلاصه مدیریت.'));
    } finally {
      setLoading(false);
    }
  }, []);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      if (tab === 'OVERVIEW') {
        await loadOverview();
        return;
      }
      if (tab === 'DOCTORS') {
        const res = await adminService.listDoctors({ status: doctorStatus, page: doctorsPage, size: 20 });
        setDoctors(res?.content || []);
        setDoctorsTotalPages(res?.totalPages || 0);
      } else if (tab === 'REVIEWS') {
        const res = await adminService.listReviews({
          status: reviewStatus === 'ALL' ? undefined : reviewStatus,
          page: reviewsPage,
          size: 20
        });
        setReviews(res?.content || []);
        setReviewsTotalPages(res?.totalPages || 0);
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
  }, [tab, doctorStatus, reviewStatus, doctorsPage, reviewsPage, loadOverview]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleTabChange = (next: AdminTab) => {
    setTab(next);
    setError('');
    setSuccessMsg('');
    if (onNavigate) {
      onNavigate(TAB_SCREENS[next]);
    }
  };

  const goTo = (screen: string) => {
    if (onNavigate) onNavigate(screen);
  };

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
      setSuccessMsg('تخصص جدید با موفقیت اضافه شد.');
      loadData();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در ثبت تخصص جدید.'));
    } finally {
      setSubmitting(false);
    }
  };

  const openEditSpecialty = (specialty: Specialty) => {
    setEditingSpecialty(specialty);
    setEditSpecName(specialty.name || '');
    setEditSpecSlug(specialty.slug || '');
  };

  const handleUpdateSpecialty = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editingSpecialty || !editSpecName.trim() || !editSpecSlug.trim()) return;
    setSubmitting(true);
    setError('');
    setSuccessMsg('');
    try {
      await adminService.updateSpecialty(editingSpecialty.id, {
        name: editSpecName.trim(),
        slug: editSpecSlug.trim()
      });
      setEditingSpecialty(null);
      setSuccessMsg('تخصص با موفقیت ویرایش شد.');
      loadData();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در ویرایش تخصص.'));
    } finally {
      setSubmitting(false);
    }
  };

  const heroActions = (
    <>
      {onNavigate && (
        <Button
          variant="contained"
          color="inherit"
          size="small"
          startIcon={<TicketIcon />}
          onClick={() => onNavigate('admin-tickets')}
          sx={{
            bgcolor: 'rgba(255,255,255,.18)',
            color: '#fff',
            '&:hover': { bgcolor: 'rgba(255,255,255,.28)' }
          }}
        >
          تیکت‌های پشتیبانی
        </Button>
      )}
    </>
  );

  const statCard = (
    label: string,
    value: React.ReactNode,
    icon: React.ReactNode,
    color: string
  ) => (
    <Grid size={{ xs: 6, md: 3 }}>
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
                bgcolor: `${color}.main`,
                color: '#fff',
                opacity: 0.92
              }}
            >
              {icon}
            </Box>
            <Box sx={{ minWidth: 0 }}>
              <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                {label}
              </Typography>
              <Typography variant="h5" sx={{ fontWeight: 800 }}>
                {value}
              </Typography>
            </Box>
          </Stack>
        </CardContent>
      </Card>
    </Grid>
  );

  return (
    <Stack spacing={3}>
      <DashboardHero
        title="پنل مدیریت سامانه"
        subtitle="بررسی و تأیید پزشکان، مدیریت نظرات بیماران، تخصص‌های پزشکی و سیاست کارمزد"
        icon={<AdminIcon />}
        gradient="linear-gradient(135deg, #0F766E 0%, #115E59 45%, #1D4ED8 100%)"
        actions={heroActions}
      />

      {tab === 'OVERVIEW' && (
        <Stack spacing={2}>
          {loading ? (
            <LoadingState />
          ) : (
            <>
              <Grid container spacing={2}>
                {statCard(
                  'پزشکان در انتظار تأیید',
                  formatPersianPlainNumber(overview?.pendingDoctors ?? 0),
                  <VerifyDoctorIcon fontSize="small" />,
                  'primary'
                )}
                {statCard(
                  'نظرات در انتظار بررسی',
                  formatPersianPlainNumber(overview?.pendingReviews ?? 0),
                  <ReviewsIcon fontSize="small" />,
                  'secondary'
                )}
                {statCard(
                  'تیکت‌های باز',
                  formatPersianPlainNumber(countOf(overview?.tickets?.open)),
                  <TicketIcon fontSize="small" />,
                  'warning'
                )}
                {statCard(
                  'نرخ کارمزد فعال',
                  overview?.commissionRate ? `${formatPercent(overview.commissionRate)}٪` : '—',
                  <CommissionIcon fontSize="small" />,
                  'success'
                )}
              </Grid>

              <Grid container spacing={2}>
                {QUICK_ACTIONS.map((item) => (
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
                            onClick={() => goTo(item.screen)}
                            disabled={!onNavigate}
                          >
                            مشاهده
                          </Button>
                        </Stack>
                      </CardContent>
                    </Card>
                  </Grid>
                ))}
              </Grid>

              {overview?.tickets && (
                <Card>
                  <CardContent>
                    <Typography variant="h6" sx={{ fontWeight: 700, mb: 1.5 }}>
                      وضعیت تیکت‌های پشتیبانی
                    </Typography>
                    <Stack direction="row" spacing={1.5} sx={{ flexWrap: 'wrap' }}>
                      <Chip color="warning" variant="outlined" label={`باز: ${formatPersianPlainNumber(countOf(overview.tickets.open))}`} />
                      <Chip color="info" variant="outlined" label={`در حال بررسی: ${formatPersianPlainNumber(countOf(overview.tickets.inReview))}`} />
                      <Chip color="success" variant="outlined" label={`حل‌شده: ${formatPersianPlainNumber(countOf(overview.tickets.resolved))}`} />
                      <Chip color="error" variant="outlined" label={`ردشده: ${formatPersianPlainNumber(countOf(overview.tickets.rejected))}`} />
                      <Chip variant="outlined" label={`بدون کارشناس: ${formatPersianPlainNumber(countOf(overview.tickets.unassigned))}`} />
                    </Stack>
                  </CardContent>
                </Card>
              )}
            </>
          )}
        </Stack>
      )}

      <Card>
        <Tabs
          value={tab}
          onChange={(_, v) => handleTabChange(v)}
          variant="scrollable"
          scrollButtons="auto"
          aria-label="بخش‌های پنل مدیریت"
          sx={{
            px: 1.5,
            pt: 1,
            '& .MuiTab-root': { minHeight: 52, fontWeight: 700, px: 2 },
            '& .MuiTabs-indicator': { height: 3, borderRadius: 2 }
          }}
        >
          <Tab value="OVERVIEW" label="نمای کلی" />
          <Tab value="DOCTORS" label="مدیریت پزشکان" />
          <Tab value="REVIEWS" label="تأیید نظرات" />
          <Tab value="SPECIALTIES" label="تخصص‌های پزشکی" />
          <Tab value="COMMISSION" label="سیاست کارمزد" />
        </Tabs>
      </Card>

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

      {tab !== 'OVERVIEW' && (loading ? (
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
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
                <SpecialtyIcon color="primary" />
                <Typography variant="h6" sx={{ fontWeight: 700 }}>
                  افزودن تخصص جدید
                </Typography>
              </Stack>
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
              {specialties.map((s) => (
                <Card key={s.id}>
                  <CardContent sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 2, flexWrap: 'wrap' }}>
                    <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                      {s.name}
                    </Typography>
                    <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                      <Chip label={s.slug || `#${s.id}`} size="small" />
                      <Button
                        size="small"
                        variant="outlined"
                        startIcon={<EditIcon />}
                        onClick={() => openEditSpecialty(s)}
                      >
                        ویرایش
                      </Button>
                    </Stack>
                  </CardContent>
                </Card>
              ))}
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
                    helperText="درصدی از تعرفه خالص پزشک که به آن اضافه می‌شود؛ از ۰ تا کمتر از ۱۰۰ با حداکثر دو رقم اعشار"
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
                تغییر نرخ، نسخه جدید می‌سازد؛ نوبت‌ها و پرداخت‌های قبلی نرخ و مبلغ ثبت‌شده خود را نگه می‌دارند.
              </Typography>
            </CardContent>
          </Card>
        </Stack>
      ))}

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
        open={editingSpecialty !== null}
        onClose={() => setEditingSpecialty(null)}
        maxWidth="xs"
        fullWidth
      >
        <Box component="form" onSubmit={handleUpdateSpecialty}>
          <DialogTitle>ویرایش تخصص</DialogTitle>
          <DialogContent>
            <Stack spacing={2} sx={{ mt: 1 }}>
              <TextField
                label="نام تخصص"
                value={editSpecName}
                onChange={(e) => setEditSpecName(e.target.value)}
                required
              />
              <TextField
                label="شناسه انگلیسی (slug)"
                value={editSpecSlug}
                onChange={(e) => setEditSpecSlug(e.target.value)}
                required
                slotProps={{ htmlInput: { dir: 'ltr' } }}
              />
            </Stack>
          </DialogContent>
          <DialogActions sx={{ px: 3, pb: 2 }}>
            <Button onClick={() => setEditingSpecialty(null)}>انصراف</Button>
            <Button type="submit" variant="contained" disabled={submitting}>
              ذخیره تغییرات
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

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
import { adminService, AdminReviewItem } from '../../services/adminService';
import { appointmentService, DoctorProfile, Specialty } from '../../services/appointmentService';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function AdminDashboardPage() {
  const [tab, setTab] = useState<'DOCTORS' | 'REVIEWS' | 'SPECIALTIES'>('DOCTORS');
  const [doctorStatus, setDoctorStatus] = useState<'PENDING' | 'VERIFIED' | 'REJECTED'>('PENDING');
  const [doctors, setDoctors] = useState<DoctorProfile[]>([]);
  const [reviews, setReviews] = useState<AdminReviewItem[]>([]);
  const [specialties, setSpecialties] = useState<Specialty[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [successMsg, setSuccessMsg] = useState('');

  // Reject dialog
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
        const res = await adminService.listDoctors({ status: doctorStatus, size: 50 });
        setDoctors(res?.content || []);
      } else if (tab === 'REVIEWS') {
        const res = await adminService.listReviews({ approved: false, size: 50 });
        setReviews(res?.content || []);
      } else {
        const res = await appointmentService.getSpecialties();
        setSpecialties(Array.isArray(res) ? res : []);
      }
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در بارگذاری پنل مدیریت.'));
    } finally {
      setLoading(false);
    }
  }, [tab, doctorStatus]);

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

  const handleApproveReview = async (id: number) => {
    setSubmitting(true);
    setError('');
    setSuccessMsg('');
    try {
      await adminService.approveReview(id);
      setSuccessMsg('نظر بیمار تأیید و منتشر شد.');
      loadData();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در تأیید نظر.'));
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

  return (
    <Stack spacing={3}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
          پنل مدیریت سامانه
        </Typography>
        <Typography variant="body2" color="text.secondary">
          بررسی و تأیید پزشکان، مدیریت نظرات بیماران و تخصص‌های پزشکی
        </Typography>
      </Box>

      <Tabs value={tab} onChange={(_, v) => setTab(v)}>
        <Tab value="DOCTORS" label="مدیریت پزشکان" />
        <Tab value="REVIEWS" label="تأیید نظرات" />
        <Tab value="SPECIALTIES" label="تخصص‌های پزشکی" />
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
              onClick={() => setDoctorStatus(status)}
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
          </Stack>
        )
      ) : tab === 'REVIEWS' ? (
        reviews.length === 0 ? (
          <EmptyState title="نظری در انتظار تأیید نیست" />
        ) : (
          <Stack spacing={2}>
            {reviews.map((r) => (
              <Card key={r.id}>
                <CardContent sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 2 }}>
                  <Box>
                    <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                      امتیاز: {r.rating} از ۵ — {r.patientName || `نوبت #${r.appointmentId}`}
                    </Typography>
                    {r.comment && (
                      <Typography variant="body2" color="text.secondary">
                        {r.comment}
                      </Typography>
                    )}
                  </Box>
                  <Button
                    variant="contained"
                    size="small"
                    disabled={submitting}
                    onClick={() => handleApproveReview(r.id)}
                  >
                    انتشار نظر
                  </Button>
                </CardContent>
              </Card>
            ))}
          </Stack>
        )
      ) : (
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
              {specialties.map((s) => (
                <Card key={s.id}>
                  <CardContent sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                      {s.name}
                    </Typography>
                    <Chip label={s.slug || `#${s.id}`} size="small" />
                  </CardContent>
                </Card>
              ))}
            </Stack>
          )}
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
    </Stack>
  );
}

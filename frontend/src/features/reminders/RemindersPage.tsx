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
  Divider,
  FormControlLabel,
  Grid,
  IconButton,
  Stack,
  Switch,
  Tab,
  Tabs,
  TextField,
  Tooltip,
  Typography
} from '@mui/material';
import {
  Delete as DeleteIcon,
  Edit as EditIcon,
  AccessTime as TimeIcon,
  Event as EventIcon
} from '@mui/icons-material';
import { apiRequest } from '../../services/apiClient';
import SimplePagination from '../../components/common/SimplePagination';
import { ConfirmDialog, EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { extractErrorMessage, extractFieldErrors } from '../../utils/errorUtils';
import { formatDateTime } from '../tickets/ticketLabels';
import { formatPersianPlainNumber } from '../../utils/text';

type BackendReminderType = 'PREPARATION' | 'APPOINTMENT';

interface BackendReminder {
  id: number;
  title: string;
  description?: string;
  type?: BackendReminderType;
  remindAt: string;
  status?: string;
  isCompleted?: boolean;
  active?: boolean;
  appointmentStartAt?: string;
  leadTimeMinutes?: number;
  leadTimeCustomized?: boolean;
  remindBeforeHours?: number;
  remindBeforeMinutes?: number;
}

// Same range as UpdateReminderLeadTimeRequest (backend UserPreference.MIN/MAX_REMINDER_LEAD_TIME_MINUTES):
// the hour and the minute are independent fields, but their total stays inside 5…1440 minutes.
const MIN_LEAD_TIME_MINUTES = 5;
const MAX_LEAD_TIME_MINUTES = 1440;
const MAX_REMIND_BEFORE_HOURS = 24;
const MAX_REMIND_BEFORE_MINUTES = 59;
const REMINDERS_PAGE_SIZE = 6;

interface RemindersPageProps {
  role?: string;
}

export default function RemindersPage({ role }: RemindersPageProps = {}) {
  const [reminders, setReminders] = useState<BackendReminder[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [tab, setTab] = useState<'ALL' | 'ACTIVE' | 'COMPLETED'>('ALL');
  const [page, setPage] = useState(0);

  // A reminder is created and re-timed by the booking flow; the only user edit is its settings
  // (PATCH /reminders/{id}/lead-time): the on/off switch and the offset as hours + minutes.
  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<BackendReminder | null>(null);
  const [active, setActive] = useState(true);
  const [hours, setHours] = useState('');
  const [minutes, setMinutes] = useState('');
  const [dialogError, setDialogError] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);

  // Delete confirmation
  const [deleteId, setDeleteId] = useState<number | null>(null);
  // The card switch stores the on/off state immediately, so only one toggle runs at a time.
  const [togglingId, setTogglingId] = useState<number | null>(null);

  const fetchReminders = useCallback(async (options: { silent?: boolean } = {}) => {
    if (!options.silent) {
      setLoading(true);
      setError('');
    }
    try {
      const data = await apiRequest<{ content: BackendReminder[] } | BackendReminder[]>(
        '/reminders?size=100&sort=remindAt,asc'
      );
      const list = Array.isArray(data) ? data : data?.content || [];
      setReminders(list);
    } catch (err: unknown) {
      if (!options.silent) {
        setError(extractErrorMessage(err, 'خطا در دریافت لیست یادآورها.'));
      }
    } finally {
      if (!options.silent) setLoading(false);
    }
  }, []);

  useEffect(() => {
    void fetchReminders();
  }, [fetchReminders]);

  // New appointments create their reminders automatically; refresh on focus and periodically.
  useEffect(() => {
    const refresh = () => {
      void fetchReminders({ silent: true });
    };
    const timer = window.setInterval(refresh, 60_000);
    window.addEventListener('focus', refresh);
    window.addEventListener('hamyar:appointments-changed', refresh);
    return () => {
      window.clearInterval(timer);
      window.removeEventListener('focus', refresh);
      window.removeEventListener('hamyar:appointments-changed', refresh);
    };
  }, [fetchReminders]);

  const openEditDialog = (r: BackendReminder) => {
    const total = r.leadTimeMinutes ?? 0;
    setEditing(r);
    setActive(r.active ?? (r.status !== 'DISMISSED' && r.status !== 'COMPLETED'));
    setHours(String(r.remindBeforeHours ?? Math.floor(total / 60)));
    setMinutes(String(r.remindBeforeMinutes ?? total % 60));
    setDialogError('');
    setFieldErrors({});
    setFormOpen(true);
  };

  const handleSaveReminder = async (e: React.FormEvent) => {
    e.preventDefault();
    if (saving || !editing) return;

    // The backend owns the occurrence time: remindAt = appointmentStartAt - (hours * 60 + minutes).
    // It rejects a total outside the preference range (422 VAL-010) or one that lands in the past
    // while the reminder is on (422 BIZ-010); the ranges are checked here as well so the dialog
    // answers before the round trip.
    const hoursValue = Number(hours);
    const minutesValue = Number(minutes);
    const nextFieldErrors: Record<string, string> = {};
    if (!hours.trim() || !Number.isInteger(hoursValue)
      || hoursValue < 0 || hoursValue > MAX_REMIND_BEFORE_HOURS) {
      nextFieldErrors.hours = `ساعت را عددی بین ۰ و ${formatPersianPlainNumber(MAX_REMIND_BEFORE_HOURS)} وارد کنید.`;
    }
    if (!minutes.trim() || !Number.isInteger(minutesValue)
      || minutesValue < 0 || minutesValue > MAX_REMIND_BEFORE_MINUTES) {
      nextFieldErrors.minutes = `دقیقه را عددی بین ۰ و ${formatPersianPlainNumber(MAX_REMIND_BEFORE_MINUTES)} وارد کنید.`;
    }
    const totalMinutes = hoursValue * 60 + minutesValue;
    if (!nextFieldErrors.hours && !nextFieldErrors.minutes
      && (totalMinutes < MIN_LEAD_TIME_MINUTES || totalMinutes > MAX_LEAD_TIME_MINUTES)) {
      nextFieldErrors.minutes =
        `زمان یادآوری باید بین ${formatPersianPlainNumber(MIN_LEAD_TIME_MINUTES)} و ${formatPersianPlainNumber(MAX_LEAD_TIME_MINUTES)} دقیقه پیش از نوبت باشد.`;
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
      await apiRequest(`/reminders/${editing.id}/lead-time`, {
        method: 'PATCH',
        body: { active, hours: hoursValue, minutes: minutesValue }
      });
      setFormOpen(false);
      fetchReminders();
    } catch (err: unknown) {
      setDialogError(extractErrorMessage(err, 'خطا در ذخیره یادآور.'));
      setFieldErrors(extractFieldErrors(err));
    } finally {
      setSaving(false);
    }
  };

  // Turning a reminder on or off is the switch on its card: it sends the same lead-time body with
  // the offset the reminder already has, so the schedule stays untouched by a pure on/off change.
  const toggleReminder = async (r: BackendReminder, nextActive: boolean) => {
    if (togglingId !== null) return;
    const total = r.leadTimeMinutes ?? 0;
    const hoursValue = r.remindBeforeHours ?? Math.floor(total / 60);
    const minutesValue = r.remindBeforeMinutes ?? total % 60;
    setTogglingId(r.id);
    setError('');
    try {
      await apiRequest(`/reminders/${r.id}/lead-time`, {
        method: 'PATCH',
        body: { active: nextActive, hours: hoursValue, minutes: minutesValue }
      });
      fetchReminders();
    } catch (err: unknown) {
      setError(
        extractErrorMessage(err, nextActive ? 'خطا در روشن کردن یادآور.' : 'خطا در خاموش کردن یادآور.')
      );
    } finally {
      setTogglingId(null);
    }
  };

  const handleDelete = async () => {
    if (!deleteId) return;
    try {
      await apiRequest(`/reminders/${deleteId}`, { method: 'DELETE' });
      setDeleteId(null);
      fetchReminders();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در حذف یادآور.'));
    }
  };

  const filteredReminders = useMemo(() => {
    const now = Date.now();
    const startOf = (r: BackendReminder): number => {
      const value = r.appointmentStartAt ? new Date(r.appointmentStartAt).getTime() : Number.NaN;
      return Number.isFinite(value) ? value : Number.NaN;
    };
    return reminders
      .filter((r) => {
        const completed = r.isCompleted || r.status === 'COMPLETED';
        if (tab === 'ACTIVE') return !completed;
        if (tab === 'COMPLETED') return completed;
        return true;
      })
      .sort((a, b) => {
        const aStart = startOf(a);
        const bStart = startOf(b);
        const aUpcoming = Number.isFinite(aStart) && aStart >= now;
        const bUpcoming = Number.isFinite(bStart) && bStart >= now;
        if (aUpcoming && bUpcoming) return aStart - bStart;
        if (aUpcoming !== bUpcoming) return aUpcoming ? -1 : 1;
        if (Number.isFinite(aStart) && Number.isFinite(bStart)) return bStart - aStart;
        return new Date(a.remindAt).getTime() - new Date(b.remindAt).getTime();
      });
  }, [reminders, tab]);

  const remindersTotalPages = Math.ceil(filteredReminders.length / REMINDERS_PAGE_SIZE);
  const pagedReminders = filteredReminders.slice(
    page * REMINDERS_PAGE_SIZE,
    page * REMINDERS_PAGE_SIZE + REMINDERS_PAGE_SIZE
  );

  useEffect(() => {
    if (page > 0 && page >= remindersTotalPages) {
      setPage(Math.max(0, remindersTotalPages - 1));
    }
  }, [page, remindersTotalPages]);

  // Preview of the occurrence the backend will store for the entered offset.
  const appointmentStart = editing?.appointmentStartAt ? new Date(editing.appointmentStartAt) : null;
  const previewMinutes = Number(hours) * 60 + Number(minutes);
  const previewRemindAt =
    appointmentStart && !Number.isNaN(appointmentStart.getTime())
      && hours.trim() !== '' && minutes.trim() !== ''
      && Number.isFinite(previewMinutes)
      ? new Date(appointmentStart.getTime() - previewMinutes * 60_000)
      : null;

  return (
    <Stack spacing={3}>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 2 }}>
        <Box>
          <Typography variant="h4" sx={{ fontWeight: 800 }}>
            یادآورهای سلامت
          </Typography>
          <Typography variant="body2" color="text.secondary">
            یادآورهای نوبت‌های پزشکی؛ نوبت‌های جدید به‌صورت خودکار در این فهرست نمایش داده می‌شوند.
          </Typography>
        </Box>
      </Box>

      {role === 'DOCTOR' && (
        <Alert severity="info" data-testid="doctor-reminders-notice">
          یادآور هر نوبت به‌صورت خودکار برای بیمار ساخته می‌شود و نوبت‌های جدید پس از ثبت در این
          فهرست به‌روزرسانی می‌شوند. افزودن دستی یادآور توسط پزشک در سرویس فعلی پشتیبانی نمی‌شود.
        </Alert>
      )}

      {error && <ErrorState message={error} onRetry={() => void fetchReminders()} />}

      <Tabs
        value={tab}
        onChange={(_, v) => {
          setTab(v);
          setPage(0);
        }}
      >
        <Tab label={`همه (${formatPersianPlainNumber(reminders.length)})`} value="ALL" />
        <Tab label="فعال" value="ACTIVE" />
        <Tab label="تکمیل‌شده" value="COMPLETED" />
      </Tabs>

      {loading ? (
        <LoadingState />
      ) : filteredReminders.length === 0 ? (
        <EmptyState
          title="یادآوری یافت نشد"
          description="هنوز یادآوری در این بخش ثبت نشده است. یادآورهای مربوط به نوبت‌های پزشکی نیز اینجا نمایش داده می‌شوند."
        />
      ) : (
        <>
        <Grid container spacing={2}>
          {pagedReminders.map((r) => {
            const completed = r.isCompleted || r.status === 'COMPLETED';
            const switchedOff = !completed && r.active === false;
            return (
              <Grid key={r.id} size={{ xs: 12, md: 6 }}>
                <Card sx={{ opacity: completed ? 0.75 : 1 }}>
                  <CardContent>
                    <Stack spacing={1.5}>
                      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 1 }}>
                        <Typography variant="h6" sx={{ fontWeight: 700, textDecoration: completed ? 'line-through' : 'none' }}>
                          {r.title}
                        </Typography>
                        {completed ? (
                          <Chip size="small" label="تکمیل‌شده" color="success" />
                        ) : (
                          <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center', flexShrink: 0 }}>
                            <Typography
                              variant="caption"
                              color={switchedOff ? 'text.secondary' : 'primary'}
                              sx={{ fontWeight: 600 }}
                            >
                              {switchedOff ? 'خاموش' : 'فعال'}
                            </Typography>
                            <Tooltip title={switchedOff ? 'روشن کردن یادآوری' : 'خاموش کردن یادآوری'}>
                              <Switch
                                size="small"
                                checked={!switchedOff}
                                onChange={(e) => toggleReminder(r, e.target.checked)}
                                disabled={togglingId === r.id}
                                slotProps={{ input: { 'aria-label': `وضعیت یادآوری «${r.title}»` } }}
                              />
                            </Tooltip>
                          </Stack>
                        )}
                      </Box>

                      {r.description && (
                        <Typography variant="body2" color="text.secondary">
                          {r.description}
                        </Typography>
                      )}

                      <Stack spacing={0.75} sx={{ color: 'text.secondary' }}>
                        {r.appointmentStartAt && (
                          <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
                            <EventIcon fontSize="small" color="primary" />
                            <Typography variant="caption" sx={{ fontWeight: 600, color: 'text.primary' }}>
                              زمان نوبت: {formatDateTime(r.appointmentStartAt)}
                            </Typography>
                            {new Date(r.appointmentStartAt).getTime() >= Date.now() ? (
                              <Chip size="small" label="نوبت پیش‌رو" color="primary" variant="outlined" />
                            ) : (
                              <Chip size="small" label="نوبت گذشته" color="default" variant="outlined" />
                            )}
                          </Stack>
                        )}
                        <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
                          <TimeIcon fontSize="small" />
                          <Typography variant="caption">
                            زمان یادآوری: {r.remindAt ? formatDateTime(r.remindAt) : '—'}
                          </Typography>
                        </Stack>
                      </Stack>

                      <Divider />

                      <Stack direction="row" spacing={1} sx={{ justifyContent: 'flex-end' }}>
                        <Tooltip title="ویرایش">
                          <IconButton color="primary" onClick={() => openEditDialog(r)} aria-label="ویرایش">
                            <EditIcon />
                          </IconButton>
                        </Tooltip>
                        <Tooltip title="حذف">
                          <IconButton color="error" onClick={() => setDeleteId(r.id)} aria-label="حذف">
                            <DeleteIcon />
                          </IconButton>
                        </Tooltip>
                      </Stack>
                    </Stack>
                  </CardContent>
                </Card>
              </Grid>
            );
          })}
        </Grid>
        <SimplePagination
          page={page}
          totalPages={remindersTotalPages}
          onChange={setPage}
          disabled={loading}
          ariaLabel="صفحه‌بندی یادآورها"
        />
        </>
      )}

      {/* Edit Dialog: the switch and the hours+minutes offset are the only fields the API accepts. */}
      <Dialog open={formOpen} onClose={() => !saving && setFormOpen(false)} maxWidth="sm" fullWidth>
        <Box component="form" onSubmit={handleSaveReminder} noValidate>
          <DialogTitle>تنظیمات یادآوری</DialogTitle>
          <DialogContent>
            <Stack spacing={2.5} sx={{ mt: 1 }}>
              {dialogError && (
                <Alert severity="error" role="alert">
                  {dialogError}
                </Alert>
              )}
              {editing?.title && (
                <Typography variant="body2" color="text.secondary">
                  {editing.title}
                </Typography>
              )}
              <FormControlLabel
                control={
                  <Switch
                    checked={active}
                    onChange={(e) => setActive(e.target.checked)}
                    disabled={saving}
                    slotProps={{ input: { 'aria-label': 'یادآوری فعال باشد' } }}
                  />
                }
                label="یادآوری فعال باشد"
              />
              {!active && (
                <Typography variant="caption" color="text.secondary">
                  یادآوری خاموش است؛ پیامی ارسال نمی‌شود.
                </Typography>
              )}
              <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
                <TextField
                  label="ساعت پیش از نوبت"
                  type="number"
                  value={hours}
                  onChange={(e) => {
                    setHours(e.target.value);
                    if (fieldErrors.hours) setFieldErrors((p) => ({ ...p, hours: '' }));
                  }}
                  required
                  fullWidth
                  disabled={saving || !active}
                  error={Boolean(fieldErrors.hours)}
                  helperText={fieldErrors.hours || `بین ۰ و ${formatPersianPlainNumber(MAX_REMIND_BEFORE_HOURS)}`}
                  slotProps={{ htmlInput: { min: 0, max: MAX_REMIND_BEFORE_HOURS, step: 1 } }}
                />
                <TextField
                  label="دقیقه پیش از نوبت"
                  type="number"
                  value={minutes}
                  onChange={(e) => {
                    setMinutes(e.target.value);
                    if (fieldErrors.minutes) setFieldErrors((p) => ({ ...p, minutes: '' }));
                  }}
                  required
                  fullWidth
                  disabled={saving || !active}
                  error={Boolean(fieldErrors.minutes)}
                  helperText={fieldErrors.minutes || `بین ۰ و ${formatPersianPlainNumber(MAX_REMIND_BEFORE_MINUTES)}`}
                  slotProps={{ htmlInput: { min: 0, max: MAX_REMIND_BEFORE_MINUTES, step: 1 } }}
                />
              </Stack>
              <Typography variant="caption" color="text.secondary">
                زمان یادآوری = شروع نوبت − (ساعت × ۶۰ + دقیقه)
              </Typography>
              {previewRemindAt && (
                <Typography variant="caption" color="text.secondary">
                  زمان یادآوری جدید: {formatDateTime(previewRemindAt.toISOString())}
                </Typography>
              )}
            </Stack>
          </DialogContent>
          <DialogActions sx={{ px: 3, pb: 2 }}>
            <Button onClick={() => setFormOpen(false)} disabled={saving}>انصراف</Button>
            <Button type="submit" variant="contained" disabled={saving}>
              {saving ? 'در حال ذخیره...' : 'ذخیره'}
            </Button>
          </DialogActions>
        </Box>
      </Dialog>

      <ConfirmDialog
        open={Boolean(deleteId)}
        title="حذف یادآور"
        message="آیا از حذف این یادآور اطمینان دارید؟ این عملیات قابل بازگشت نیست."
        confirmLabel="حذف"
        onConfirm={handleDelete}
        onCancel={() => setDeleteId(null)}
      />
    </Stack>
  );
}

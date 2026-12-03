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
  FormControl,
  Grid,
  IconButton,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  Tab,
  Tabs,
  TextField,
  Tooltip,
  Typography
} from '@mui/material';
import {
  Add as AddIcon,
  AutoAwesome as AiIcon,
  CheckCircle as CompleteIcon,
  Delete as DeleteIcon,
  Edit as EditIcon,
  Snooze as SnoozeIcon,
  AccessTime as TimeIcon
} from '@mui/icons-material';
import { apiRequest } from '../../services/apiClient';
import { ConfirmDialog, EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { extractErrorMessage, extractFieldErrors } from '../../utils/errorUtils';

type BackendReminderType = 'PREPARATION' | 'APPOINTMENT';

interface BackendReminder {
  id: number;
  title: string;
  description?: string;
  type?: BackendReminderType;
  remindAt: string;
  status?: string;
  isCompleted?: boolean;
}

interface DraftReminder {
  id: number;
  title: string;
  description?: string;
  remindAt: string;
}

function toLocalDateTimeInput(isoOrDate: string | Date): string {
  const d = typeof isoOrDate === 'string' ? new Date(isoOrDate) : isoOrDate;
  if (Number.isNaN(d.getTime())) return '';
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

export default function RemindersPage() {
  const [reminders, setReminders] = useState<BackendReminder[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [tab, setTab] = useState<'ALL' | 'ACTIVE' | 'COMPLETED'>('ALL');

  // Smart text draft state
  const [smartText, setSmartText] = useState('');
  const [parsingText, setParsingText] = useState(false);
  const [draft, setDraft] = useState<DraftReminder | null>(null);

  // Create / Edit dialog state
  const [formOpen, setFormOpen] = useState(false);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [remindAt, setRemindAt] = useState('');
  const [reminderType, setReminderType] = useState<BackendReminderType>('PREPARATION');
  const [dialogError, setDialogError] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);

  // Delete confirmation
  const [deleteId, setDeleteId] = useState<number | null>(null);

  const fetchReminders = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await apiRequest<{ content: BackendReminder[] } | BackendReminder[]>('/reminders');
      const list = Array.isArray(data) ? data : data.content || [];
      setReminders(list);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در دریافت لیست یادآورها.'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchReminders();
  }, [fetchReminders]);

  const handleParseSmartText = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!smartText.trim()) return;
    setParsingText(true);
    setError('');
    try {
      const res = await apiRequest<DraftReminder>('/requests/text', {
        method: 'POST',
        body: { text: smartText.trim() }
      });
      setDraft(res);
      setSmartText('');
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در تحلیل متن یادآور.'));
    } finally {
      setParsingText(false);
    }
  };

  const handleConfirmDraft = async () => {
    if (!draft) return;
    setSaving(true);
    try {
      await apiRequest(`/drafts/${draft.id}/confirm`, { method: 'POST' });
      setDraft(null);
      fetchReminders();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در تأیید پیش‌نویس.'));
    } finally {
      setSaving(false);
    }
  };

  const handleRejectDraft = async () => {
    if (!draft) return;
    try {
      await apiRequest(`/drafts/${draft.id}`, { method: 'DELETE' });
    } catch {
      // ignore
    } finally {
      setDraft(null);
    }
  };

  const openCreateDialog = () => {
    setEditingId(null);
    setTitle('');
    setDescription('');
    setRemindAt(toLocalDateTimeInput(new Date(Date.now() + 3600000)));
    setReminderType('PREPARATION');
    setDialogError('');
    setFieldErrors({});
    setFormOpen(true);
  };

  const openEditDialog = (r: BackendReminder) => {
    setEditingId(r.id);
    setTitle(r.title);
    setDescription(r.description || '');
    setRemindAt(r.remindAt ? toLocalDateTimeInput(r.remindAt) : '');
    setReminderType(r.type === 'APPOINTMENT' ? 'APPOINTMENT' : 'PREPARATION');
    setDialogError('');
    setFieldErrors({});
    setFormOpen(true);
  };

  const handleSaveReminder = async (e: React.FormEvent) => {
    e.preventDefault();
    if (saving) return;

    const nextFieldErrors: Record<string, string> = {};
    if (!title.trim()) nextFieldErrors.title = 'عنوان یادآور الزامی است.';
    const parsed = remindAt ? new Date(remindAt) : null;
    if (!parsed || Number.isNaN(parsed.getTime())) {
      nextFieldErrors.remindAt = 'لطفاً تاریخ و ساعت معتبر انتخاب کنید.';
    } else if (!editingId && parsed.getTime() <= Date.now()) {
      nextFieldErrors.remindAt = 'زمان یادآور باید در آینده باشد.';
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
      const payload = {
        title: title.trim(),
        description: description.trim() || undefined,
        remindAt: parsed!.toISOString(),
        type: reminderType
      };
      if (editingId) {
        await apiRequest(`/reminders/${editingId}`, { method: 'PUT', body: payload });
      } else {
        await apiRequest('/reminders', { method: 'POST', body: payload });
      }
      setFormOpen(false);
      fetchReminders();
    } catch (err: unknown) {
      setDialogError(extractErrorMessage(err, 'خطا در ذخیره یادآور.'));
      setFieldErrors(extractFieldErrors(err));
    } finally {
      setSaving(false);
    }
  };

  const handleComplete = async (id: number) => {
    try {
      await apiRequest(`/reminders/${id}/complete`, { method: 'PATCH' });
      fetchReminders();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در تکمیل یادآور.'));
    }
  };

  const handleSnooze = async (id: number) => {
    try {
      await apiRequest(`/reminders/${id}/snooze`, {
        method: 'PATCH',
        body: { minutes: 15 }
      });
      fetchReminders();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در به تعویق انداختن یادآور.'));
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

  const filteredReminders = reminders.filter((r) => {
    const completed = r.isCompleted || r.status === 'COMPLETED';
    if (tab === 'ACTIVE') return !completed;
    if (tab === 'COMPLETED') return completed;
    return true;
  });

  return (
    <Stack spacing={3}>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 2 }}>
        <Box>
          <Typography variant="h4" sx={{ fontWeight: 800 }}>
            یادآورهای سلامت
          </Typography>
          <Typography variant="body2" color="text.secondary">
            مدیریت زمان مصرف داروها، آزمایش‌ها و کارهای روزانه
          </Typography>
        </Box>
        <Button variant="contained" startIcon={<AddIcon />} onClick={openCreateDialog}>
          ایجاد یادآور جدید
        </Button>
      </Box>

      {/* Smart Text-to-Reminder */}
      <Card sx={{ bgcolor: 'primary.50', borderColor: 'primary.200' }}>
        <CardContent>
          <Box component="form" onSubmit={handleParseSmartText}>
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
              <TextField
                label="ثبت سریع با متن هوشمند (مثلاً: فردا ساعت ۸ صبح قرص متفورمین)"
                value={smartText}
                onChange={(e) => setSmartText(e.target.value)}
                disabled={parsingText}
              />
              <Button
                type="submit"
                variant="contained"
                color="secondary"
                startIcon={<AiIcon />}
                disabled={parsingText || !smartText.trim()}
                sx={{ minWidth: 160 }}
              >
                {parsingText ? 'در حال تحلیل...' : 'ساخت پیش‌نویس'}
              </Button>
            </Stack>
          </Box>
        </CardContent>
      </Card>

      {error && <ErrorState message={error} onRetry={fetchReminders} />}

      <Tabs value={tab} onChange={(_, v) => setTab(v)}>
        <Tab label={`همه (${reminders.length})`} value="ALL" />
        <Tab label="فعال" value="ACTIVE" />
        <Tab label="تکمیل‌شده" value="COMPLETED" />
      </Tabs>

      {loading ? (
        <LoadingState />
      ) : filteredReminders.length === 0 ? (
        <EmptyState
          title="یادآوری یافت نشد"
          description="هنوز یادآوری در این بخش ثبت نشده است. می‌توانید یک یادآور جدید ایجاد کنید."
          actionLabel="ایجاد یادآور جدید"
          onAction={openCreateDialog}
        />
      ) : (
        <Grid container spacing={2}>
          {filteredReminders.map((r) => {
            const completed = r.isCompleted || r.status === 'COMPLETED';
            return (
              <Grid key={r.id} size={{ xs: 12, md: 6 }}>
                <Card sx={{ opacity: completed ? 0.75 : 1 }}>
                  <CardContent>
                    <Stack spacing={1.5}>
                      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 1 }}>
                        <Typography variant="h6" sx={{ fontWeight: 700, textDecoration: completed ? 'line-through' : 'none' }}>
                          {r.title}
                        </Typography>
                        <Chip
                          size="small"
                          label={completed ? 'تکمیل‌شده' : 'فعال'}
                          color={completed ? 'success' : 'primary'}
                        />
                      </Box>

                      {r.description && (
                        <Typography variant="body2" color="text.secondary">
                          {r.description}
                        </Typography>
                      )}

                      <Stack direction="row" spacing={1} sx={{ alignItems: 'center', color: 'text.secondary' }}>
                        <TimeIcon fontSize="small" />
                        <Typography variant="caption">
                          {r.remindAt ? new Date(r.remindAt).toLocaleString('fa-IR') : '—'}
                        </Typography>
                      </Stack>

                      <Divider />

                      <Stack direction="row" spacing={1} sx={{ justifyContent: 'flex-end' }}>
                        {!completed && (
                          <>
                            <Tooltip title="تکمیل">
                              <IconButton color="success" onClick={() => handleComplete(r.id)} aria-label="تکمیل">
                                <CompleteIcon />
                              </IconButton>
                            </Tooltip>
                            <Tooltip title="تعویق ۱۵ دقیقه">
                              <IconButton color="warning" onClick={() => handleSnooze(r.id)} aria-label="تعویق">
                                <SnoozeIcon />
                              </IconButton>
                            </Tooltip>
                          </>
                        )}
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
      )}

      {/* Draft Confirmation Dialog */}
      <Dialog open={Boolean(draft)} onClose={handleRejectDraft} maxWidth="sm" fullWidth>
        <DialogTitle>تأیید پیش‌نویس هوشمند یادآور</DialogTitle>
        <DialogContent>
          {draft && (
            <Stack spacing={2} sx={{ mt: 1 }}>
              <Alert severity="info">لطفاً اطلاعات استخراج‌شده زیر را پیش از ثبت نهایی بررسی کنید.</Alert>
              <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>{draft.title}</Typography>
              {draft.description && <Typography variant="body2">{draft.description}</Typography>}
              <Typography variant="body2" color="text.secondary">
                زمان: {draft.remindAt ? new Date(draft.remindAt).toLocaleString('fa-IR') : '—'}
              </Typography>
            </Stack>
          )}
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button onClick={handleRejectDraft} color="inherit">رد کردن</Button>
          <Button onClick={handleConfirmDraft} variant="contained" disabled={saving}>
            تأیید و ثبت نهایی
          </Button>
        </DialogActions>
      </Dialog>

      {/* Create / Edit Dialog */}
      <Dialog open={formOpen} onClose={() => !saving && setFormOpen(false)} maxWidth="sm" fullWidth>
        <Box component="form" onSubmit={handleSaveReminder} noValidate>
          <DialogTitle>{editingId ? 'ویرایش یادآور' : 'ایجاد یادآور جدید'}</DialogTitle>
          <DialogContent>
            <Stack spacing={2.5} sx={{ mt: 1 }}>
              {dialogError && (
                <Alert severity="error" role="alert">
                  {dialogError}
                </Alert>
              )}
              <TextField
                label="عنوان یادآور"
                value={title}
                onChange={(e) => {
                  setTitle(e.target.value);
                  if (fieldErrors.title) setFieldErrors((p) => ({ ...p, title: '' }));
                }}
                required
                disabled={saving}
                error={Boolean(fieldErrors.title)}
                helperText={fieldErrors.title}
              />
              <FormControl fullWidth size="small">
                <InputLabel>نوع یادآور</InputLabel>
                <Select
                  value={reminderType}
                  label="نوع یادآور"
                  disabled={saving}
                  onChange={(e) => setReminderType(e.target.value as BackendReminderType)}
                >
                  <MenuItem value="PREPARATION">آماده‌سازی / دارو و آزمایش</MenuItem>
                  <MenuItem value="APPOINTMENT">قرار پزشکی</MenuItem>
                </Select>
              </FormControl>
              <TextField
                label="زمان یادآوری"
                type="datetime-local"
                value={remindAt}
                onChange={(e) => {
                  setRemindAt(e.target.value);
                  if (fieldErrors.remindAt) setFieldErrors((p) => ({ ...p, remindAt: '' }));
                }}
                required
                disabled={saving}
                error={Boolean(fieldErrors.remindAt)}
                helperText={fieldErrors.remindAt}
                slotProps={{ inputLabel: { shrink: true } }}
              />
              <TextField
                label="توضیحات (اختیاری)"
                value={description}
                onChange={(e) => {
                  setDescription(e.target.value);
                  if (fieldErrors.description) setFieldErrors((p) => ({ ...p, description: '' }));
                }}
                multiline
                rows={2}
                disabled={saving}
                error={Boolean(fieldErrors.description)}
                helperText={fieldErrors.description}
              />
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

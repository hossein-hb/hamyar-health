import React, { useEffect, useRef, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  TextField,
  Typography
} from '@mui/material';
import { apiRequest } from '../../services/apiClient';
import { extractErrorMessage, extractFieldErrors } from '../../utils/errorUtils';

export type BackendReminderType = 'PREPARATION' | 'APPOINTMENT';

interface CreateReminderDialogProps {
  open: boolean;
  onClose: () => void;
  onCreated: () => void;
  largeControls?: boolean;
}

function defaultFutureDateTimeLocal(): string {
  const target = new Date(Date.now() + 60 * 60 * 1000);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${target.getFullYear()}-${pad(target.getMonth() + 1)}-${pad(target.getDate())}T${pad(target.getHours())}:${pad(target.getMinutes())}`;
}

export default function CreateReminderDialog({
  open,
  onClose,
  onCreated,
  largeControls = false
}: CreateReminderDialogProps) {
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [remindAt, setRemindAt] = useState(defaultFutureDateTimeLocal);
  const [type, setType] = useState<BackendReminderType>('PREPARATION');
  const [saving, setSaving] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const inFlightRef = useRef(false);

  useEffect(() => {
    if (open) {
      setErrorMsg('');
      setFieldErrors({});
      if (!remindAt) {
        setRemindAt(defaultFutureDateTimeLocal());
      }
    }
  }, [open]);

  const resetAndClose = () => {
    if (saving) return;
    setTitle('');
    setDescription('');
    setRemindAt(defaultFutureDateTimeLocal());
    setType('PREPARATION');
    setErrorMsg('');
    setFieldErrors({});
    onClose();
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (inFlightRef.current || saving) return;

    const nextFieldErrors: Record<string, string> = {};
    if (!title.trim()) {
      nextFieldErrors.title = 'عنوان یادآور الزامی است.';
    } else if (title.trim().length > 150) {
      nextFieldErrors.title = 'عنوان نباید بیشتر از ۱۵۰ کاراکتر باشد.';
    }

    const parsedDate = remindAt ? new Date(remindAt) : null;
    if (!parsedDate || Number.isNaN(parsedDate.getTime())) {
      nextFieldErrors.remindAt = 'لطفاً تاریخ و ساعت معتبر انتخاب کنید.';
    } else if (parsedDate.getTime() <= Date.now()) {
      nextFieldErrors.remindAt = 'زمان یادآور باید در آینده باشد.';
    }

    if (Object.keys(nextFieldErrors).length > 0) {
      setFieldErrors(nextFieldErrors);
      setErrorMsg('لطفاً خطاهای فرم را برطرف کنید.');
      return;
    }

    inFlightRef.current = true;
    setSaving(true);
    setErrorMsg('');
    setFieldErrors({});

    try {
      await apiRequest('/reminders', {
        method: 'POST',
        body: {
          title: title.trim(),
          description: description.trim() || undefined,
          remindAt: parsedDate!.toISOString(),
          type
        }
      });

      setTitle('');
      setDescription('');
      setRemindAt(defaultFutureDateTimeLocal());
      setType('PREPARATION');
      onCreated();
      onClose();
    } catch (err: unknown) {
      setErrorMsg(extractErrorMessage(err, 'خطا در ثبت یادآور جدید. لطفاً دوباره تلاش کنید.'));
      setFieldErrors(extractFieldErrors(err));
    } finally {
      inFlightRef.current = false;
      setSaving(false);
    }
  };

  return (
    <Dialog open={open} onClose={resetAndClose} maxWidth="sm" fullWidth>
      <Box component="form" onSubmit={handleSubmit} noValidate>
        <DialogTitle sx={{ fontWeight: 800 }}>یادآور جدید</DialogTitle>
        <DialogContent>
          <Stack spacing={2.5} sx={{ mt: 1 }}>
            {errorMsg && (
              <Alert severity="error" role="alert">
                {errorMsg}
              </Alert>
            )}

            <TextField
              label="عنوان یادآور"
              value={title}
              onChange={(e) => {
                setTitle(e.target.value);
                if (fieldErrors.title) setFieldErrors((prev) => ({ ...prev, title: '' }));
              }}
              placeholder="مثلاً: ناشتا بودن قبل از آزمایش خون"
              required
              disabled={saving}
              error={Boolean(fieldErrors.title)}
              helperText={fieldErrors.title}
              size={largeControls ? 'medium' : 'small'}
              slotProps={{ htmlInput: { maxLength: 150 } }}
            />

            <FormControl fullWidth size={largeControls ? 'medium' : 'small'}>
              <InputLabel>نوع یادآور</InputLabel>
              <Select
                value={type}
                label="نوع یادآور"
                onChange={(e) => setType(e.target.value as BackendReminderType)}
                disabled={saving}
              >
                <MenuItem value="PREPARATION">آماده‌سازی / دارو و آزمایش</MenuItem>
                <MenuItem value="APPOINTMENT">قرار پزشکی</MenuItem>
              </Select>
            </FormControl>

            <TextField
              label="تاریخ و ساعت یادآوری"
              type="datetime-local"
              value={remindAt}
              onChange={(e) => {
                setRemindAt(e.target.value);
                if (fieldErrors.remindAt) setFieldErrors((prev) => ({ ...prev, remindAt: '' }));
              }}
              required
              disabled={saving}
              error={Boolean(fieldErrors.remindAt)}
              helperText={fieldErrors.remindAt || 'زمان بر اساس ساعت محلی شما ثبت می‌شود'}
              size={largeControls ? 'medium' : 'small'}
              slotProps={{ inputLabel: { shrink: true } }}
            />

            <TextField
              label="توضیحات تکمیلی (اختیاری)"
              value={description}
              onChange={(e) => {
                setDescription(e.target.value);
                if (fieldErrors.description) setFieldErrors((prev) => ({ ...prev, description: '' }));
              }}
              multiline
              rows={2}
              disabled={saving}
              error={Boolean(fieldErrors.description)}
              helperText={fieldErrors.description}
              size={largeControls ? 'medium' : 'small'}
              slotProps={{ htmlInput: { maxLength: 2000 } }}
            />

            <Typography variant="caption" color="text.secondary">
              یادآور به صورت تک‌نوبته در سرور ذخیره می‌شود و در زمان مقرر اعلان ارسال خواهد شد.
            </Typography>
          </Stack>
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2.5, gap: 1 }}>
          <Button onClick={resetAndClose} disabled={saving} size={largeControls ? 'large' : 'medium'}>
            انصراف
          </Button>
          <Button
            type="submit"
            variant="contained"
            disabled={saving}
            size={largeControls ? 'large' : 'medium'}
          >
            {saving ? 'در حال ثبت...' : 'ثبت یادآور'}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}

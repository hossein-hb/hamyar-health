import React, { useEffect, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  FormControl,
  FormControlLabel,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  Switch,
  TextField,
  Typography
} from '@mui/material';
import { Save as SaveIcon } from '@mui/icons-material';
import { FontSizeOption, UserPreferences, userService } from '../../services/userService';
import { ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { extractErrorMessage, extractFieldErrors } from '../../utils/errorUtils';

interface SettingsPageProps {
  elderlyMode: boolean;
  onToggleElderlyMode: () => void;
  preferences?: UserPreferences | null;
  onPreferencesUpdated?: (prefs: UserPreferences) => void;
}

const DEFAULT_PREFS: UserPreferences = {
  fontSize: 'MEDIUM',
  simpleMode: false,
  voiceEnabled: true,
  highContrast: false,
  reminderLeadTimeMinutes: 60
};

export default function SettingsPage({
  elderlyMode,
  onToggleElderlyMode,
  preferences,
  onPreferencesUpdated
}: SettingsPageProps) {
  const [fullName, setFullName] = useState('');
  const [phone, setPhone] = useState('');
  const [prefs, setPrefs] = useState<UserPreferences>(preferences || { ...DEFAULT_PREFS, simpleMode: elderlyMode });
  const [loading, setLoading] = useState(true);
  const [savingProfile, setSavingProfile] = useState(false);
  const [savingPrefs, setSavingPrefs] = useState(false);
  const [savingFontSize, setSavingFontSize] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [success, setSuccess] = useState('');

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const [profile, loadedPrefs] = await Promise.all([
          userService.getProfile(),
          userService.getPreferences().catch(() => null)
        ]);
        if (active) {
          setFullName(profile.fullName || '');
          setPhone(profile.phone || '');
          if (loadedPrefs) {
            setPrefs(loadedPrefs);
            onPreferencesUpdated?.(loadedPrefs);
          }
        }
      } catch (err: unknown) {
        if (active) setError(extractErrorMessage(err, 'خطا در دریافت اطلاعات حساب.'));
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, []);

  const handleSaveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingProfile(true);
    setError('');
    setFieldErrors({});
    setSuccess('');
    try {
      await userService.updateProfile({ fullName: fullName.trim(), phone: phone.trim() || undefined });
      setSuccess('اطلاعات حساب کاربری با موفقیت به‌روزرسانی شد.');
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در ذخیره تغییرات.'));
      setFieldErrors(extractFieldErrors(err));
    } finally {
      setSavingProfile(false);
    }
  };

  const handleSavePreferences = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingPrefs(true);
    setError('');
    setFieldErrors({});
    setSuccess('');
    try {
      const updated = await userService.updatePreferences(prefs);
      setPrefs(updated);
      onPreferencesUpdated?.(updated);
      if (updated.simpleMode !== elderlyMode) {
        onToggleElderlyMode();
      }
      setSuccess('تنظیمات دسترسی‌پذیری و یادآور با موفقیت ذخیره شد.');
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در ذخیره تنظیمات دسترسی‌پذیری.'));
      setFieldErrors(extractFieldErrors(err));
    } finally {
      setSavingPrefs(false);
    }
  };

  const handleFontSizeChange = async (fontSize: FontSizeOption) => {
    const nextPrefs = { ...prefs, fontSize };
    setPrefs(nextPrefs);
    onPreferencesUpdated?.(nextPrefs);
    setSavingFontSize(true);
    setError('');
    setFieldErrors({});
    setSuccess('');
    try {
      const updated = await userService.updatePreferences(nextPrefs);
      setPrefs(updated);
      onPreferencesUpdated?.(updated);
      setSuccess('اندازه متن با موفقیت ذخیره شد.');
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در ذخیره اندازه متن.'));
      setFieldErrors(extractFieldErrors(err));
    } finally {
      setSavingFontSize(false);
    }
  };

  return (
    <Stack spacing={3} sx={{ maxWidth: 640 }}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
          تنظیمات حساب کاربری
        </Typography>
        <Typography variant="body2" color="text.secondary">
          مدیریت مشخصات فردی، تنظیمات نمایش ویژه سالمندان و زمان‌بندی یادآور نوبت
        </Typography>
      </Box>

      {error && <ErrorState message={error} />}
      {success && <Alert severity="success">{success}</Alert>}

      {loading ? (
        <LoadingState />
      ) : (
        <>
          <Card>
            <CardContent>
              <Box component="form" onSubmit={handleSaveProfile} noValidate>
                <Stack spacing={2.5}>
                  <Typography variant="h6" sx={{ fontWeight: 700 }}>مشخصات فردی</Typography>
                  <TextField
                    label="نام و نام خانوادگی"
                    value={fullName}
                    onChange={(e) => {
                      setFullName(e.target.value);
                      if (fieldErrors.fullName) setFieldErrors((p) => ({ ...p, fullName: '' }));
                    }}
                    required
                    error={Boolean(fieldErrors.fullName)}
                    helperText={fieldErrors.fullName}
                  />
                  <TextField
                    label="شماره تماس"
                    value={phone}
                    onChange={(e) => {
                      setPhone(e.target.value);
                      if (fieldErrors.phone) setFieldErrors((p) => ({ ...p, phone: '' }));
                    }}
                    error={Boolean(fieldErrors.phone)}
                    helperText={fieldErrors.phone}
                    slotProps={{ htmlInput: { dir: 'ltr' } }}
                  />
                  <Button type="submit" variant="contained" startIcon={<SaveIcon />} disabled={savingProfile}>
                    {savingProfile ? 'در حال ذخیره...' : 'ذخیره مشخصات'}
                  </Button>
                </Stack>
              </Box>
            </CardContent>
          </Card>

          <Card>
            <CardContent>
              <Box component="form" onSubmit={handleSavePreferences} noValidate>
                <Stack spacing={2.5}>
                  <Typography variant="h6" sx={{ fontWeight: 700 }}>
                    دسترسی‌پذیری و حالت سالمند
                  </Typography>
                  <FormControlLabel
                    control={
                      <Switch
                        checked={prefs.simpleMode}
                        onChange={(e) => setPrefs((p) => ({ ...p, simpleMode: e.target.checked }))}
                      />
                    }
                    label="حالت نمایش ساده و درشت (داشبورد ویژه سالمندان)"
                  />
                  <FormControlLabel
                    control={
                      <Switch
                        checked={prefs.highContrast}
                        onChange={(e) => setPrefs((p) => ({ ...p, highContrast: e.target.checked }))}
                      />
                    }
                    label="کنتراست بالای رنگ‌ها"
                  />
                  <FormControlLabel
                    control={
                      <Switch
                        checked={prefs.voiceEnabled}
                        onChange={(e) => setPrefs((p) => ({ ...p, voiceEnabled: e.target.checked }))}
                      />
                    }
                    label="فعال‌سازی امکانات صوتی"
                  />
                  <FormControl fullWidth size="small">
                    <InputLabel>اندازه متن</InputLabel>
                    <Select
                      value={prefs.fontSize}
                      label="اندازه متن"
                      onChange={(e) => handleFontSizeChange(e.target.value as FontSizeOption)}
                    >
                      <MenuItem value="SMALL">کوچک</MenuItem>
                      <MenuItem value="MEDIUM">معمولی</MenuItem>
                      <MenuItem value="LARGE">بزرگ (مناسب سالمندان)</MenuItem>
                    </Select>
                  </FormControl>
                  {savingFontSize && <Typography variant="caption" color="text.secondary">در حال ذخیره اندازه متن...</Typography>}
                  <TextField
                    label="زمان یادآوری پیش از نوبت (دقیقه)"
                    type="number"
                    value={prefs.reminderLeadTimeMinutes}
                    onChange={(e) =>
                      setPrefs((p) => ({
                        ...p,
                        reminderLeadTimeMinutes: Number(e.target.value) || 60
                      }))
                    }
                    error={Boolean(fieldErrors.reminderLeadTimeMinutes)}
                    helperText={fieldErrors.reminderLeadTimeMinutes || 'بین ۵ تا ۱۴۴۰ دقیقه'}
                    slotProps={{ htmlInput: { min: 5, max: 1440 } }}
                  />
                  <Button type="submit" variant="contained" startIcon={<SaveIcon />} disabled={savingPrefs}>
                    {savingPrefs ? 'در حال ذخیره...' : 'ذخیره تنظیمات دسترسی‌پذیری'}
                  </Button>
                </Stack>
              </Box>
            </CardContent>
          </Card>
        </>
      )}
    </Stack>
  );
}

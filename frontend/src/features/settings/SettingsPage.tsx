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
import { appointmentService, DoctorProfile } from '../../services/appointmentService';
import { ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { extractErrorMessage, extractFieldErrors } from '../../utils/errorUtils';
import { PHONE_HELPER_TEXT, isValidIranPhone } from '../../utils/validation';
import { normalizeDigits } from '../../utils/text';
import DoctorAddressDialog from '../doctor/DoctorAddressDialog';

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
};

export default function SettingsPage({
  elderlyMode,
  onToggleElderlyMode,
  preferences,
  onPreferencesUpdated
}: SettingsPageProps) {
  const [fullName, setFullName] = useState('');
  const [phone, setPhone] = useState('');
  const [profileRole, setProfileRole] = useState('');
  const [doctorProfile, setDoctorProfile] = useState<DoctorProfile | null>(null);
  const [prefs, setPrefs] = useState<UserPreferences>(preferences || { ...DEFAULT_PREFS, simpleMode: elderlyMode });
  const [loading, setLoading] = useState(true);
  const [savingProfile, setSavingProfile] = useState(false);
  const [savingPrefs, setSavingPrefs] = useState(false);
  const [savingFontSize, setSavingFontSize] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [success, setSuccess] = useState('');
  const [addressDialogOpen, setAddressDialogOpen] = useState(false);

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
          setProfileRole(profile.role || '');
          if (loadedPrefs) {
            setPrefs(loadedPrefs);
            onPreferencesUpdated?.(loadedPrefs);
          }
        }
        if (active && profile.role === 'DOCTOR') {
          const doctor = await appointmentService.getDoctorOwnProfile().catch(() => null);
          if (active) setDoctorProfile(doctor);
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
    setError('');
    setFieldErrors({});
    setSuccess('');
    const nextFieldErrors: Record<string, string> = {};
    if (!fullName.trim()) nextFieldErrors.fullName = 'نام و نام خانوادگی را وارد کنید.';
    if (phone.trim() && !isValidIranPhone(phone)) {
      nextFieldErrors.phone = 'شماره تماس معتبر نیست. باید ۱۱ رقم و با ۰ شروع شود؛ مانند ۰۹۱۲۳۴۵۶۷۸۹';
    }
    if (Object.keys(nextFieldErrors).length > 0) {
      setFieldErrors(nextFieldErrors);
      setError('لطفاً خطاهای فرم را برطرف کنید.');
      return;
    }
    setSavingProfile(true);
    try {
      await userService.updateProfile({
        fullName: fullName.trim(),
        phone: normalizeDigits(phone).trim() || undefined
      });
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
      setSuccess('تنظیمات دسترسی‌پذیری با موفقیت ذخیره شد.');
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

  const isDoctor = profileRole === 'DOCTOR';

  return (
    <Stack spacing={3} sx={{ width: '100%' }}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
          تنظیمات حساب کاربری
        </Typography>
        <Typography variant="body2" color="text.secondary">
          مدیریت مشخصات فردی و تنظیمات دسترسی‌پذیری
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
              {isDoctor ? (
                <Stack spacing={2.5}>
                  <Typography variant="h6" sx={{ fontWeight: 700 }}>مشخصات فردی و حرفه‌ای</Typography>
                  <Alert severity="info" data-testid="doctor-profile-readonly-notice">
                    اطلاعات پروفایل پزشکی توسط سامانه ثبت و مدیریت می‌شود و از طریق حساب کاربری قابل
                    ویرایش نیست. برای هرگونه تغییر با پشتیبانی تماس بگیرید.
                  </Alert>
                  <TextField
                    label="نام و نام خانوادگی"
                    value={fullName}
                    slotProps={{ htmlInput: { readOnly: true } }}
                  />
                  <TextField
                    label="شماره تماس"
                    value={phone}
                    slotProps={{ htmlInput: { readOnly: true, dir: 'ltr' } }}
                  />
                  {doctorProfile && (
                    <>
                      <TextField
                        label="تخصص پزشکی"
                        value={doctorProfile.specialty?.name || doctorProfile.specialtyName || ''}
                        slotProps={{ htmlInput: { readOnly: true } }}
                      />
                      <TextField
                        label="شماره نظام پزشکی"
                        value={doctorProfile.licenseNumber || doctorProfile.medicalLicense || ''}
                        slotProps={{ htmlInput: { readOnly: true, dir: 'ltr' } }}
                      />
                      <TextField
                        label="نشانی مطب"
                        value={doctorProfile.clinicAddress || ''}
                        slotProps={{ htmlInput: { readOnly: true } }}
                      />
                      <TextField
                        label="بیوگرافی حرفه‌ای"
                        value={doctorProfile.bio || ''}
                        multiline
                        minRows={2}
                        slotProps={{ htmlInput: { readOnly: true } }}
                      />
                    </>
                  )}
                  <Box>
                    <Typography variant="h6" sx={{ fontWeight: 700, mb: 0.5 }}>
                      آدرس‌های مطب
                    </Typography>
                    <Typography variant="body2" color="text.secondary" sx={{ mb: 1.5 }}>
                      آدرس‌های ذخیره‌شده خود را اضافه، ویرایش یا حذف کنید.
                    </Typography>
                    <Button
                      variant="outlined"
                      onClick={() => setAddressDialogOpen(true)}
                    >
                      مدیریت آدرس‌ها
                    </Button>
                  </Box>
                </Stack>
              ) : (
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
                      placeholder="09123456789"
                      error={Boolean(fieldErrors.phone)}
                      helperText={fieldErrors.phone || PHONE_HELPER_TEXT}
                      slotProps={{ htmlInput: { dir: 'ltr', inputMode: 'tel' } }}
                    />
                    <Button type="submit" variant="contained" startIcon={<SaveIcon />} disabled={savingProfile}>
                      {savingProfile ? 'در حال ذخیره...' : 'ذخیره مشخصات'}
                    </Button>
                  </Stack>
                </Box>
              )}
            </CardContent>
          </Card>

          <Card>
            <CardContent>
              <Box component="form" onSubmit={handleSavePreferences} noValidate>
                <Stack spacing={2.5}>
                  <Typography variant="h6" sx={{ fontWeight: 700 }}>
                    دسترسی‌پذیری و نمایش
                  </Typography>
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
                      <MenuItem value="LARGE">بزرگ</MenuItem>
                    </Select>
                  </FormControl>
                  {savingFontSize && <Typography variant="caption" color="text.secondary">در حال ذخیره اندازه متن...</Typography>}
                  <Button type="submit" variant="contained" startIcon={<SaveIcon />} disabled={savingPrefs}>
                    {savingPrefs ? 'در حال ذخیره...' : 'ذخیره تنظیمات دسترسی‌پذیری'}
                  </Button>
                </Stack>
              </Box>
            </CardContent>
          </Card>
        </>
      )}

      <DoctorAddressDialog
        open={addressDialogOpen}
        onClose={() => setAddressDialogOpen(false)}
      />
    </Stack>
  );
}

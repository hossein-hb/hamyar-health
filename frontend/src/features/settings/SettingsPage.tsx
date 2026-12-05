import React, { useEffect, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  FormControlLabel,
  Stack,
  Switch,
  TextField,
  Typography
} from '@mui/material';
import { Save as SaveIcon } from '@mui/icons-material';
import { userService } from '../../services/userService';
import { ErrorState, LoadingState } from '../../components/common/StateFeedback';

interface SettingsPageProps {
  elderlyMode: boolean;
  onToggleElderlyMode: () => void;
}

export default function SettingsPage({ elderlyMode, onToggleElderlyMode }: SettingsPageProps) {
  const [fullName, setFullName] = useState('');
  const [phone, setPhone] = useState('');
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const profile = await userService.getProfile();
        if (active) {
          setFullName(profile.fullName || '');
          setPhone(profile.phone || '');
        }
      } catch (err: unknown) {
        if (active) setError(err instanceof Error ? err.message : 'خطا در دریافت اطلاعات حساب.');
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, []);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setError('');
    setSuccess('');
    try {
      await userService.updateProfile({ fullName: fullName.trim(), phone: phone.trim() || undefined });
      setSuccess('اطلاعات حساب کاربری با موفقیت به‌روزرسانی شد.');
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'خطا در ذخیره تغییرات.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <Stack spacing={3} sx={{ maxWidth: 640 }}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
          تنظیمات حساب کاربری
        </Typography>
        <Typography variant="body2" color="text.secondary">
          مدیریت مشخصات فردی و تنظیمات نمایش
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
              <Box component="form" onSubmit={handleSave}>
                <Stack spacing={2.5}>
                  <Typography variant="h6" sx={{ fontWeight: 700 }}>مشخصات فردی</Typography>
                  <TextField
                    label="نام و نام خانوادگی"
                    value={fullName}
                    onChange={(e) => setFullName(e.target.value)}
                    required
                  />
                  <TextField
                    label="شماره تماس"
                    value={phone}
                    onChange={(e) => setPhone(e.target.value)}
                  />
                  <Button type="submit" variant="contained" startIcon={<SaveIcon />} disabled={saving}>
                    {saving ? 'در حال ذخیره...' : 'ذخیره تغییرات'}
                  </Button>
                </Stack>
              </Box>
            </CardContent>
          </Card>

          <Card>
            <CardContent>
              <Typography variant="h6" sx={{ fontWeight: 700 }} gutterBottom>
                دسترسی‌پذیری
              </Typography>
              <FormControlLabel
                control={<Switch checked={elderlyMode} onChange={onToggleElderlyMode} />}
                label="حالت نمایش ساده و درشت (مناسب سالمندان)"
              />
            </CardContent>
          </Card>
        </>
      )}
    </Stack>
  );
}

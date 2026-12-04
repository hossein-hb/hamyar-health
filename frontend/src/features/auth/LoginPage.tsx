import React, { useState } from 'react';
import { Alert, Box, Button, Card, CardContent, Divider, IconButton, InputAdornment, Link, Stack, TextField, Typography } from '@mui/material';
import { Visibility, VisibilityOff, Login as LoginIcon, FavoriteRounded } from '@mui/icons-material';
import { authService } from '../../services/authService';
import { extractErrorMessage, extractFieldErrors } from '../../utils/errorUtils';
import HealthIllustration from './components/HealthIllustration';

interface LoginPageProps {
  onNavigate: (screenId: string, params?: Record<string, unknown>) => void;
  onRoleChange?: (role: 'patient' | 'doctor' | 'admin') => void;
}

export default function LoginPage({ onNavigate, onRoleChange }: LoginPageProps) {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [isLoading, setIsLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');
    setFieldErrors({});
    if (!email.trim() || !password) {
      setErrorMsg('لطفاً ایمیل و رمز عبور خود را وارد کنید.');
      return;
    }
    setIsLoading(true);
    try {
      const response = await authService.login(email.trim(), password);
      const userRole = response.user?.role;
      if (userRole === 'DOCTOR') {
        onRoleChange?.('doctor');
        onNavigate('doctor-dashboard');
      } else if (userRole === 'ADMIN') {
        onRoleChange?.('admin');
        onNavigate('admin-dashboard');
      } else {
        onRoleChange?.('patient');
        onNavigate('patient-dashboard');
      }
    } catch (err: unknown) {
      setErrorMsg(extractErrorMessage(err, 'ورود با خطا مواجه شد.'));
      setFieldErrors(extractFieldErrors(err));
    } finally {
      setIsLoading(false);
    }
  };

  return <Box dir="rtl" sx={{ width: '100%', maxWidth: 1040, mx: 'auto', py: { xs: 1, sm: 3 } }}>
    <Card sx={{ overflow: 'hidden', borderRadius: { xs: 4, sm: 6 }, borderColor: 'rgba(15,118,110,.13)', boxShadow: '0 24px 70px rgba(15,23,42,.09)' }}>
      <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: '1fr 0.92fr' }, minHeight: { md: 590 } }}>
        <Box sx={{ display: 'flex', alignItems: 'center', p: { xs: 2.5, sm: 5, md: 6 } }}>
          <CardContent sx={{ p: 0, width: '100%', maxWidth: 440, mx: 'auto' }}>
            <Stack spacing={{ xs: 2.5, sm: 3 }}>
              <Box sx={{ textAlign: 'right' }}>
                <Stack direction="row" spacing={1.25} sx={{ mb: 3, alignItems: 'center' }}>
                  <Box sx={{ display: 'grid', placeItems: 'center', width: 42, height: 42, bgcolor: 'primary.main', color: 'primary.contrastText', borderRadius: 3 }}><FavoriteRounded fontSize="small" /></Box>
                  <Typography variant="subtitle1" sx={{ fontWeight: 800 }}>همیار سلامت</Typography>
                </Stack>
                <Typography variant="h4" sx={{ fontWeight: 800, mb: 1 }}>خوش آمدید</Typography>
                <Typography variant="body2" color="text.secondary">برای مدیریت نوبت‌های پزشکی، نوبت‌های پزشکی و پرونده سلامت وارد شوید.</Typography>
              </Box>
              {errorMsg && <Alert severity="error" role="alert" sx={{ textAlign: 'right', '& .MuiAlert-icon': { mr: 0, ml: 1 } }}>{errorMsg}</Alert>}
              <Box component="form" onSubmit={handleSubmit} noValidate>
                <Stack spacing={2}>
                  <TextField label="ایمیل یا نام کاربری" type="text" value={email} onChange={(e) => { setEmail(e.target.value); if (fieldErrors.email) setFieldErrors((p) => ({ ...p, email: '' })); }} required autoComplete="username" error={Boolean(fieldErrors.email)} helperText={fieldErrors.email} slotProps={{ htmlInput: { dir: 'auto' } }} />
                  <TextField label="رمز عبور" type={showPassword ? 'text' : 'password'} value={password} onChange={(e) => { setPassword(e.target.value); if (fieldErrors.password) setFieldErrors((p) => ({ ...p, password: '' })); }} required autoComplete="current-password" error={Boolean(fieldErrors.password)} helperText={fieldErrors.password} slotProps={{ input: { endAdornment: <InputAdornment position="end" sx={{ mr: 0, ml: 0.5 }}><IconButton aria-label={showPassword ? 'پنهان کردن رمز عبور' : 'نمایش رمز عبور'} onClick={() => setShowPassword((v) => !v)} edge="end">{showPassword ? <VisibilityOff /> : <Visibility />}</IconButton></InputAdornment> } }} />
                  <Box sx={{ textAlign: 'left', mt: -0.5 }}><Link component="button" type="button" variant="body2" onClick={() => onNavigate('reset-password')} underline="hover">رمز عبور خود را فراموش کرده‌اید؟</Link></Box>
                  <Button type="submit" variant="contained" size="large" fullWidth disabled={isLoading} endIcon={<LoginIcon />} sx={{ mt: 0.5, minHeight: 52, gap: 1, borderRadius: 3 }}>{isLoading ? 'در حال ورود…' : 'ورود به حساب'}</Button>
                </Stack>
              </Box>
              <Divider />
              <Stack direction="row" spacing={0.75} sx={{ justifyContent: 'center', flexWrap: 'wrap' }}><Typography variant="body2" color="text.secondary">حساب کاربری ندارید؟</Typography><Link component="button" type="button" variant="body2" sx={{ fontWeight: 800 }} onClick={() => onNavigate('register')} underline="hover">ثبت‌نام در همیار</Link></Stack>
            </Stack>
          </CardContent>
        </Box>
        <Box sx={{ display: { xs: 'none', md: 'flex' }, flexDirection: 'column', alignItems: 'center', justifyContent: 'center', px: 4, py: 5, bgcolor: '#F0FAF8', borderRight: '1px solid', borderColor: 'divider' }}>
          <HealthIllustration />
          <Typography variant="h5" sx={{ fontWeight: 800, textAlign: 'center', mt: 1 }}>سلامتی، همراه شما</Typography>
          <Typography variant="body2" color="text.secondary" sx={{ textAlign: 'center', maxWidth: 300, mt: 1 }}>نوبت‌های پزشکی و خدمات سلامت را در یک فضای امن و ساده مدیریت کنید.</Typography>
        </Box>
      </Box>
    </Card>
  </Box>;
}

import React, { useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Divider,
  IconButton,
  InputAdornment,
  Link,
  Stack,
  TextField,
  Typography
} from '@mui/material';
import {
  Email as EmailIcon,
  Lock as LockIcon,
  Visibility,
  VisibilityOff,
  Login as LoginIcon
} from '@mui/icons-material';
import { authService } from '../../services/authService';

interface LoginPageProps {
  onNavigate: (screenId: string, params?: Record<string, unknown>) => void;
  onRoleChange?: (role: 'patient' | 'doctor') => void;
}

export default function LoginPage({ onNavigate, onRoleChange }: LoginPageProps) {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [isLoading, setIsLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');

    if (!email.trim() || !password) {
      setErrorMsg('لطفاً ایمیل و رمز عبور خود را وارد کنید.');
      return;
    }

    setIsLoading(true);
    try {
      const response = await authService.login({ email: email.trim(), password });
      const userRole = response.user.role === 'DOCTOR' ? 'doctor' : 'patient';
      if (onRoleChange) onRoleChange(userRole);
      onNavigate(userRole === 'doctor' ? 'doctor-dashboard' : 'patient-dashboard');
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : 'ورود با خطا مواجه شد.';
      setErrorMsg(message);
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <Box sx={{ maxWidth: 460, mx: 'auto', py: { xs: 2, sm: 4 } }}>
      <Card>
        <CardContent sx={{ p: { xs: 3, sm: 4 } }}>
          <Stack spacing={3}>
            <Box sx={{ textAlign: 'center' }}>
              <Typography variant="h4" color="primary.main" sx={{ fontWeight: 800 }} gutterBottom>
                ورود به همیار سلامت
              </Typography>
              <Typography variant="body2" color="text.secondary">
                برای مدیریت یادآورها، نوبت‌های پزشکی و پرونده سلامت وارد شوید.
              </Typography>
            </Box>

            {errorMsg && <Alert severity="error">{errorMsg}</Alert>}

            <Box component="form" onSubmit={handleSubmit} noValidate>
              <Stack spacing={2.5}>
                <TextField
                  label="ایمیل"
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="example@domain.com"
                  required
                  autoComplete="email"
                  slotProps={{
                    input: {
                      startAdornment: (
                        <InputAdornment position="start">
                          <EmailIcon color="action" />
                        </InputAdornment>
                      )
                    }
                  }}
                />

                <TextField
                  label="رمز عبور"
                  type={showPassword ? 'text' : 'password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  required
                  autoComplete="current-password"
                  slotProps={{
                    input: {
                      startAdornment: (
                        <InputAdornment position="start">
                          <LockIcon color="action" />
                        </InputAdornment>
                      ),
                      endAdornment: (
                        <InputAdornment position="end">
                          <IconButton
                            aria-label={showPassword ? 'پنهان کردن رمز عبور' : 'نمایش رمز عبور'}
                            onClick={() => setShowPassword((prev) => !prev)}
                            edge="end"
                          >
                            {showPassword ? <VisibilityOff /> : <Visibility />}
                          </IconButton>
                        </InputAdornment>
                      )
                    }
                  }}
                />

                <Box sx={{ display: 'flex', justifyContent: 'flex-end' }}>
                  <Link
                    component="button"
                    type="button"
                    variant="body2"
                    onClick={() => onNavigate('reset-password')}
                    underline="hover"
                  >
                    رمز عبور خود را فراموش کرده‌اید؟
                  </Link>
                </Box>

                <Button
                  type="submit"
                  variant="contained"
                  size="large"
                  fullWidth
                  disabled={isLoading}
                  startIcon={<LoginIcon />}
                >
                  {isLoading ? 'در حال ورود...' : 'ورود به حساب'}
                </Button>
              </Stack>
            </Box>

            <Divider />

            <Stack direction="row" justifyContent="center" spacing={1}>
              <Typography variant="body2" color="text.secondary">
                حساب کاربری ندارید؟
              </Typography>
              <Link
                component="button"
                type="button"
                variant="body2"
                sx={{ fontWeight: 700 }}
                onClick={() => onNavigate('register')}
                underline="hover"
              >
                ثبت‌نام در همیار
              </Link>
            </Stack>
          </Stack>
        </CardContent>
      </Card>
    </Box>
  );
}

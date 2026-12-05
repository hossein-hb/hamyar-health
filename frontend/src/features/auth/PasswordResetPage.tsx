import React, { useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Divider,
  InputAdornment,
  Link,
  Stack,
  Step,
  StepLabel,
  Stepper,
  TextField,
  Typography
} from '@mui/material';
import { ArrowBackRounded, LockResetRounded, MarkEmailReadRounded } from '@mui/icons-material';
import { authService } from '../../services/authService';
import { extractErrorMessage } from '../../utils/errorUtils';

interface PasswordResetPageProps {
  onNavigate: (screenId: string, params?: Record<string, unknown>) => void;
}

const STEPS = ['درخواست کد', 'تأیید کد', 'رمز عبور جدید'];

export default function PasswordResetPage({ onNavigate }: PasswordResetPageProps) {
  const [step, setStep] = useState(0);
  const [email, setEmail] = useState('');
  const [otpCode, setOtpCode] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [isLoading, setIsLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [successMsg, setSuccessMsg] = useState('');

  const [resetToken, setResetToken] = useState('');

  const handleSendOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');
    if (!email.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      setErrorMsg('لطفاً یک نشانی ایمیل معتبر وارد کنید.');
      return;
    }
    setIsLoading(true);
    try {
      await authService.sendOtp(email.trim(), 'PASSWORD_RESET');
      setStep(1);
    } catch (err: unknown) {
      setErrorMsg(extractErrorMessage(err, 'خطا در ارسال کد بازیابی.'));
    } finally {
      setIsLoading(false);
    }
  };

  const handleVerifyOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');
    if (!otpCode.trim() || otpCode.trim().length < 4) {
      setErrorMsg('لطفاً کد تأیید ارسال‌شده را وارد کنید.');
      return;
    }
    setIsLoading(true);
    try {
      const res = await authService.verifyOtp(email.trim(), otpCode.trim(), 'PASSWORD_RESET');
      setResetToken(res.token || '');
      setStep(2);
    } catch (err: unknown) {
      setErrorMsg(extractErrorMessage(err, 'کد تأیید نامعتبر است.'));
    } finally {
      setIsLoading(false);
    }
  };

  const handleResetPassword = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');
    if (!newPassword || newPassword.length < 8) {
      setErrorMsg('رمز عبور جدید باید حداقل ۸ کاراکتر باشد.');
      return;
    }
    setIsLoading(true);
    try {
      await authService.resetPassword({ email: email.trim(), token: resetToken, newPassword });
      setSuccessMsg('رمز عبور شما با موفقیت تغییر یافت. اکنون می‌توانید وارد شوید.');
    } catch (err: unknown) {
      setErrorMsg(extractErrorMessage(err, 'خطا در تغییر رمز عبور.'));
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <Box dir="rtl" sx={{
      minHeight: '100%', display: 'grid', placeItems: 'center', px: { xs: 2, sm: 3 },
      py: { xs: 3, sm: 6 },
      background: 'radial-gradient(ellipse at 50% 0%, rgba(15,118,110,.08), transparent 58%)'
    }}>
      <Card sx={{
        width: '100%', maxWidth: 680, overflow: 'hidden', borderRadius: { xs: 4, sm: 5 },
        border: '1px solid', borderColor: 'rgba(15,118,110,.13)',
        boxShadow: '0 24px 70px rgba(15,23,42,.08)'
      }}>
        <CardContent sx={{ p: { xs: 3, sm: 5 } }}>
          <Stack spacing={{ xs: 3, sm: 3.5 }}>
            <Box>
              <Stack direction="row" spacing={1.25} sx={{ alignItems: 'center', mb: 3 }}>
                <Box sx={{ display: 'grid', placeItems: 'center', width: 44, height: 44,
                  borderRadius: 3, color: 'primary.main', bgcolor: 'rgba(15,118,110,.1)' }}>
                  <LockResetRounded />
                </Box>
                <Box>
                  <Typography variant="subtitle1" sx={{ fontWeight: 800, lineHeight: 1.3 }}>همیار سلامت</Typography>
                  <Typography variant="caption" color="text.secondary">بازیابی امن حساب کاربری</Typography>
                </Box>
              </Stack>
              <Typography variant="h4" sx={{ fontWeight: 850, letterSpacing: '-.03em', mb: 1 }}>
                بازیابی رمز عبور
              </Typography>
              <Typography variant="body1" color="text.secondary" sx={{ lineHeight: 1.9 }}>
                کد یک‌بارمصرف را به ایمیل‌تان می‌فرستیم تا بتوانید رمز تازه‌ای انتخاب کنید.
              </Typography>
            </Box>

            <Box sx={{ px: { xs: 0, sm: 1 } }}>
            <Stepper activeStep={step} alternativeLabel sx={{
              '& .MuiStepLabel-label': { mt: 1, fontSize: '.82rem', lineHeight: 1.6 },
              '& .MuiStepIcon-root.Mui-active': { color: 'primary.main' },
              '& .MuiStepIcon-root.Mui-completed': { color: 'primary.main' },
              '& .MuiStepConnector-line': { borderColor: 'divider' }
            }}>
              {STEPS.map((label) => (
                <Step key={label}>
                  <StepLabel>{label}</StepLabel>
                </Step>
              ))}
            </Stepper>
            </Box>

            {errorMsg && <Alert severity="error" role="alert" sx={{ borderRadius: 3, alignItems: 'flex-start',
              '& .MuiAlert-message': { lineHeight: 1.8 } }}>
              <Typography component="span" sx={{ fontWeight: 700 }}>ارسال درخواست انجام نشد</Typography>
              <Box component="span" sx={{ display: 'block' }}>{errorMsg}</Box>
            </Alert>}
            {successMsg && (
              <Alert
                severity="success"
                action={
                  <Button color="inherit" size="small" onClick={() => onNavigate('login')}>
                    ورود
                  </Button>
                }
              >
                {successMsg}
              </Alert>
            )}

            {step === 0 && (
              <Box component="form" onSubmit={handleSendOtp} noValidate>
                <Stack spacing={2.5}>
                  <TextField
                    label="نشانی ایمیل"
                    type="email"
                    value={email}
                    onChange={(e) => { setEmail(e.target.value); setErrorMsg(''); }}
                    required
                    autoComplete="email"
                    placeholder="name@example.com"
                    slotProps={{ htmlInput: { dir: 'auto' }, input: { startAdornment: (
                      <InputAdornment position="start"><MarkEmailReadRounded color="action" fontSize="small" /></InputAdornment>
                    ) } }}
                    sx={{ '& .MuiOutlinedInput-root': { borderRadius: 3, minHeight: 58 } }}
                  />
                  <Button type="submit" variant="contained" size="large" disabled={isLoading}
                    endIcon={<ArrowBackRounded />} sx={{ minHeight: 56, borderRadius: 3, fontWeight: 750 }}>
                    {isLoading ? 'در حال ارسال…' : 'ارسال کد بازیابی'}
                  </Button>
                </Stack>
              </Box>
            )}

            {step === 1 && (
              <Box component="form" onSubmit={handleVerifyOtp} noValidate>
                <Stack spacing={2.5}>
                  <TextField
                    label="کد تأیید"
                    value={otpCode}
                    onChange={(e) => setOtpCode(e.target.value)}
                    required
                  />
                  <Stack direction="row" spacing={1.5}>
                    <Button variant="outlined" onClick={() => setStep(0)} fullWidth>
                      بازگشت
                    </Button>
                    <Button type="submit" variant="contained" disabled={isLoading} fullWidth>
                      {isLoading ? 'در حال بررسی...' : 'تأیید کد'}
                    </Button>
                  </Stack>
                </Stack>
              </Box>
            )}

            {step === 2 && !successMsg && (
              <Box component="form" onSubmit={handleResetPassword} noValidate>
                <Stack spacing={2.5}>
                  <TextField
                    label="رمز عبور جدید"
                    type="password"
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                    required
                  />
                  <Button type="submit" variant="contained" size="large" disabled={isLoading}>
                    {isLoading ? 'در حال ذخیره...' : 'ذخیره رمز عبور جدید'}
                  </Button>
                </Stack>
              </Box>
            )}

            <Divider sx={{ borderColor: 'rgba(15,23,42,.08)' }} />

            <Stack direction="row" sx={{ justifyContent: 'center' }}>
              <Link
                component="button"
                type="button"
                variant="body2"
                onClick={() => onNavigate('login')}
                underline="hover"
                sx={{ fontWeight: 650, color: 'primary.main' }}
              >
                بازگشت به صفحه ورود
              </Link>
            </Stack>
          </Stack>
        </CardContent>
      </Card>
    </Box>
  );
}

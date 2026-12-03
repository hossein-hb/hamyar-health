import React, { useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Divider,
  Link,
  Stack,
  Step,
  StepLabel,
  Stepper,
  TextField,
  Typography
} from '@mui/material';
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
    <Box sx={{ maxWidth: 500, mx: 'auto', py: { xs: 2, sm: 4 } }}>
      <Card>
        <CardContent sx={{ p: { xs: 3, sm: 4 } }}>
          <Stack spacing={3}>
            <Box sx={{ textAlign: 'center' }}>
              <Typography variant="h4" color="primary.main" sx={{ fontWeight: 800 }} gutterBottom>
                بازیابی رمز عبور
              </Typography>
              <Typography variant="body2" color="text.secondary">
                تغییر رمز عبور با کد یک‌بارمصرف ایمیل
              </Typography>
            </Box>

            <Stepper activeStep={step} alternativeLabel>
              {STEPS.map((label) => (
                <Step key={label}>
                  <StepLabel>{label}</StepLabel>
                </Step>
              ))}
            </Stepper>

            {errorMsg && <Alert severity="error">{errorMsg}</Alert>}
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
                    onChange={(e) => setEmail(e.target.value)}
                    required
                  />
                  <Button type="submit" variant="contained" size="large" disabled={isLoading}>
                    {isLoading ? 'در حال ارسال...' : 'ارسال کد بازیابی'}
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

            <Divider />

            <Stack direction="row" sx={{ justifyContent: 'center' }}>
              <Link
                component="button"
                type="button"
                variant="body2"
                onClick={() => onNavigate('login')}
                underline="hover"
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

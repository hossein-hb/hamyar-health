import React, { useCallback, useEffect, useState } from 'react';
import { IconButton, InputAdornment } from '@mui/material';
import { Visibility, VisibilityOff } from '@mui/icons-material';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Divider,
  FormControl,
  FormControlLabel,
  FormLabel,
  Link,
  MenuItem,
  Radio,
  RadioGroup,
  Stack,
  Step,
  StepLabel,
  Stepper,
  TextField,
  Typography
} from '@mui/material';
import { authService } from '../../services/authService';
import { appointmentService, Specialty } from '../../services/appointmentService';
import { UserRole } from '../../types/auth';
import { extractErrorMessage, extractFieldErrors } from '../../utils/errorUtils';
import {
  EMAIL_HELPER_TEXT,
  MEDICAL_LICENSE_HELPER_TEXT,
  NATIONAL_ID_HELPER_TEXT,
  PHONE_HELPER_TEXT,
  isValidEmail,
  isValidIranPhone,
  isValidMedicalLicense,
  isValidNationalId
} from '../../utils/validation';
import { normalizeDigits } from '../../utils/text';
import HealthIllustration from './components/HealthIllustration';

interface RegisterPageProps {
  onNavigate: (screenId: string, params?: Record<string, unknown>) => void;
  onRoleChange?: (role: 'patient' | 'doctor') => void;
}

const STEPS = ['وارد کردن ایمیل', 'تأیید کد یک‌بارمصرف', 'تکمیل اطلاعات کاربری'];

export default function RegisterPage({ onNavigate, onRoleChange }: RegisterPageProps) {
  const [step, setStep] = useState(0);
  const [email, setEmail] = useState('');
  const [otpCode, setOtpCode] = useState('');
  const [fullName, setFullName] = useState('');
  const [phone, setPhone] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [role, setRole] = useState<UserRole>('PATIENT');
  const [medicalLicense, setMedicalLicense] = useState('');
  const [specialties, setSpecialties] = useState<Specialty[]>([]);
  const [specialtyName, setSpecialtyName] = useState('');
  const [specialtiesLoading, setSpecialtiesLoading] = useState(false);
  const [specialtiesError, setSpecialtiesError] = useState('');
  const [isLoading, setIsLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [successMsg, setSuccessMsg] = useState('');

  const [signupToken, setSignupToken] = useState('');
  const [nationalId, setNationalId] = useState('');

  const loadSpecialties = useCallback(async () => {
    setSpecialtiesLoading(true);
    setSpecialtiesError('');
    try {
      const availableSpecialties = await appointmentService.getSpecialties();
      setSpecialties(availableSpecialties);
      setSpecialtyName((current) =>
        availableSpecialties.some((specialty) => specialty.name === current) ? current : ''
      );
    } catch (err: unknown) {
      setSpecialties([]);
      setSpecialtyName('');
      setSpecialtiesError(extractErrorMessage(err, 'دریافت فهرست تخصص‌ها ناموفق بود.'));
    } finally {
      setSpecialtiesLoading(false);
    }
  }, []);

  useEffect(() => {
    if (role === 'DOCTOR') void loadSpecialties();
  }, [role, loadSpecialties]);

  const handleSendOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');
    setFieldErrors({});
    if (!email.trim() || !isValidEmail(email)) {
      setErrorMsg('لطفاً یک نشانی ایمیل معتبر وارد کنید.');
      setFieldErrors({ email: 'نشانی ایمیل معتبر نیست. نمونه صحیح: name@example.com' });
      return;
    }
    setIsLoading(true);
    try {
      await authService.sendOtp(email.trim(), 'REGISTRATION');
      setStep(1);
    } catch (err: unknown) {
      setErrorMsg(extractErrorMessage(err, 'خطا در ارسال کد تأیید.'));
      setFieldErrors(extractFieldErrors(err));
    } finally {
      setIsLoading(false);
    }
  };

  const handleVerifyOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');
    setFieldErrors({});
    if (!otpCode.trim() || otpCode.trim().length < 4) {
      setErrorMsg('لطفاً کد تأیید ارسال‌شده به ایمیل را وارد کنید.');
      setFieldErrors({ code: 'کد ۶ رقمی را وارد کنید.' });
      return;
    }
    setIsLoading(true);
    try {
      const res = await authService.verifyOtp(email.trim(), otpCode.trim(), 'REGISTRATION');
      setSignupToken(res.token || '');
      setStep(2);
    } catch (err: unknown) {
      setErrorMsg(extractErrorMessage(err, 'کد تأیید نامعتبر یا منقضی است.'));
      setFieldErrors(extractFieldErrors(err));
    } finally {
      setIsLoading(false);
    }
  };

  const handleCompleteRegistration = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');
    setFieldErrors({});

    const nextFieldErrors: Record<string, string> = {};
    if (!fullName.trim()) nextFieldErrors.fullName = 'نام و نام خانوادگی الزامی است.';
    if (!isValidNationalId(nationalId)) {
      nextFieldErrors.nationalId = 'کد ملی باید دقیقاً ۱۰ رقم باشد.';
    }
    if (phone.trim() && !isValidIranPhone(phone)) {
      nextFieldErrors.phone = `شماره تماس باید ۱۱ رقم و با ۰ شروع شود؛ مانند ۰۹۱۲۳۴۵۶۷۸۹`;
    }
    if (!password || password.length < 8) {
      nextFieldErrors.password = 'رمز عبور باید حداقل ۸ کاراکتر باشد.';
    }
    if (role === 'DOCTOR' && !medicalLicense.trim()) {
      nextFieldErrors.licenseNumber = 'شماره نظام پزشکی برای ثبت‌نام پزشک الزامی است.';
    } else if (role === 'DOCTOR' && !isValidMedicalLicense(medicalLicense)) {
      nextFieldErrors.licenseNumber = 'شماره نظام پزشکی معتبر نیست؛ حداقل ۴ رقم وارد کنید (مانند ۱۲۳۴۵۶).';
    }
    const selectedSpecialty = specialties.find((specialty) => specialty.name === specialtyName);
    if (role === 'DOCTOR' && !selectedSpecialty) {
      nextFieldErrors.specialtyName = specialties.length
        ? 'لطفاً تخصص پزشکی را انتخاب کنید.'
        : 'تا زمان بارگذاری فهرست تخصص‌ها، ثبت‌نام پزشک امکان‌پذیر نیست.';
    }

    if (Object.keys(nextFieldErrors).length > 0) {
      setFieldErrors(nextFieldErrors);
      setErrorMsg('لطفاً موارد مشخص‌شده در فرم را اصلاح کنید.');
      return;
    }

    const backendRole: UserRole = role === 'DOCTOR' ? 'DOCTOR' : 'PATIENT';

    setIsLoading(true);
    try {
      const res = await authService.register({
        email: email.trim(),
        password,
        fullName: fullName.trim(),
        phone: normalizeDigits(phone).trim() || undefined,
        nationalId: normalizeDigits(nationalId).trim(),
        signupToken,
        role: backendRole,
        medicalLicense: backendRole === 'DOCTOR' ? normalizeDigits(medicalLicense.trim()) : undefined,
        specialtyId: backendRole === 'DOCTOR' ? selectedSpecialty?.id : undefined
      });
      if (backendRole === 'DOCTOR' || res.pendingVerification) {
        setSuccessMsg(
          res.message || 'ثبت‌نام پزشک با موفقیت انجام شد. حساب شما پس از تأیید مدیر فعال خواهد شد.'
        );
        return;
      }

      onRoleChange?.('patient');
      onNavigate('patient-dashboard');
    } catch (err: unknown) {
      setErrorMsg(extractErrorMessage(err, 'خطا در تکمیل ثبت‌نام.'));
      setFieldErrors(extractFieldErrors(err));
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <Box dir="rtl" sx={{ width: '100%', maxWidth: 1040, mx: 'auto', py: { xs: 1, sm: 3 } }}>
      <Card sx={{ overflow: 'hidden', borderRadius: { xs: 4, sm: 6 }, borderColor: 'rgba(15,118,110,.13)', boxShadow: '0 24px 70px rgba(15,23,42,.09)' }}>
        <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: '1fr 0.92fr' }, minHeight: { md: 620 } }}>
        <Box sx={{ display: 'flex', alignItems: 'center', p: { xs: 2.5, sm: 5, md: 6 } }}>
        <CardContent sx={{ p: 0, width: '100%', maxWidth: 480, mx: 'auto' }}>
          <Stack spacing={3}>
            <Box sx={{ textAlign: 'center' }}>
              <Typography variant="h4" color="primary.main" sx={{ fontWeight: 800 }} gutterBottom>
                ایجاد حساب کاربری
              </Typography>
              <Typography variant="body2" color="text.secondary">
                ثبت‌نام امن در ۳ مرحله با تأیید ایمیل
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
                    placeholder="name@example.com"
                    required
                    autoComplete="email"
                    error={Boolean(fieldErrors.email)}
                    helperText={fieldErrors.email || EMAIL_HELPER_TEXT}
                    slotProps={{ htmlInput: { dir: 'auto' } }}
                  />
                  <Button type="submit" variant="contained" size="large" disabled={isLoading}>
                    {isLoading ? 'در حال ارسال...' : 'ارسال کد تأیید'}
                  </Button>
                </Stack>
              </Box>
            )}

            {step === 1 && (
              <Box component="form" onSubmit={handleVerifyOtp} noValidate>
                <Stack spacing={2.5}>
                  <Alert severity="info">
                    کد تأیید به نشانی <strong>{email}</strong> ارسال شد.
                  </Alert>
                  <TextField
                    label="کد تأیید ۶ رقمی"
                    value={otpCode}
                    onChange={(e) => setOtpCode(e.target.value)}
                    placeholder="123456"
                    required
                    autoComplete="one-time-code"
                    slotProps={{ htmlInput: { dir: 'ltr', inputMode: 'numeric', maxLength: 6 } }}
                  />
                  <Stack direction="row" spacing={1.5}>
                    <Button
                      variant="outlined"
                      onClick={() => setStep(0)}
                      disabled={isLoading}
                      fullWidth
                    >
                      ویرایش ایمیل
                    </Button>
                    <Button type="submit" variant="contained" disabled={isLoading} fullWidth>
                      {isLoading ? 'در حال بررسی...' : 'تأیید کد'}
                    </Button>
                  </Stack>
                </Stack>
              </Box>
            )}

            {step === 2 && !successMsg && (
              <Box component="form" onSubmit={handleCompleteRegistration} noValidate>
                <Stack spacing={2.5}>
                  <FormControl>
                    <FormLabel>نوع حساب کاربری</FormLabel>
                    <RadioGroup
                      row
                      value={role}
                      onChange={(e) => setRole(e.target.value as UserRole)}
                    >
                      <FormControlLabel value="PATIENT" control={<Radio />} label="بیمار / کاربر عادی" />
                      <FormControlLabel value="DOCTOR" control={<Radio />} label="پزشک" />
                    </RadioGroup>
                  </FormControl>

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
                    label="کد ملی (۱۰ رقمی)"
                    value={nationalId}
                    onChange={(e) => {
                      setNationalId(e.target.value);
                      if (fieldErrors.nationalId) setFieldErrors((p) => ({ ...p, nationalId: '' }));
                    }}
                    placeholder="0012345678"
                    required
                    error={Boolean(fieldErrors.nationalId)}
                    helperText={fieldErrors.nationalId || NATIONAL_ID_HELPER_TEXT}
                    slotProps={{ htmlInput: { dir: 'ltr', inputMode: 'numeric', maxLength: 10 } }}
                  />
                  <TextField
                    label="شماره تماس (اختیاری)"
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
                  <TextField
                    label="رمز عبور (حداقل ۸ کاراکتر)"
                    type={showPassword ? 'text' : 'password'}
                    value={password}
                    onChange={(e) => {
                      setPassword(e.target.value);
                      if (fieldErrors.password) setFieldErrors((p) => ({ ...p, password: '' }));
                    }}
                    required
                    autoComplete="new-password"
                    error={Boolean(fieldErrors.password)}
                    helperText={fieldErrors.password}
                    slotProps={{ input: { endAdornment: <InputAdornment position="end" sx={{ mr: 0, ml: 0.5 }}><IconButton aria-label={showPassword ? 'پنهان کردن رمز عبور' : 'نمایش رمز عبور'} onClick={() => setShowPassword((visible) => !visible)} edge="end">{showPassword ? <VisibilityOff /> : <Visibility />}</IconButton></InputAdornment> } }}
                  />

                  {role === 'DOCTOR' && (
                    <>
                      <TextField
                        label="شماره نظام پزشکی"
                        value={medicalLicense}
                        onChange={(e) => {
                          setMedicalLicense(e.target.value);
                          if (fieldErrors.licenseNumber) setFieldErrors((p) => ({ ...p, licenseNumber: '' }));
                        }}
                        required
                        placeholder="123456"
                        error={Boolean(fieldErrors.licenseNumber)}
                        helperText={fieldErrors.licenseNumber || MEDICAL_LICENSE_HELPER_TEXT}
                        slotProps={{ htmlInput: { dir: 'ltr', inputMode: 'numeric' } }}
                      />
                      <TextField
                        select
                        label="تخصص پزشکی"
                        value={specialtyName}
                        onChange={(e) => {
                          setSpecialtyName(e.target.value);
                          if (fieldErrors.specialtyName) {
                            setFieldErrors((previous) => ({ ...previous, specialtyName: '' }));
                          }
                        }}
                        required
                        disabled={specialtiesLoading || specialties.length === 0}
                        error={Boolean(fieldErrors.specialtyName || specialtiesError)}
                        helperText={fieldErrors.specialtyName || specialtiesError || (
                          specialtiesLoading
                            ? 'در حال دریافت فهرست تخصص‌ها…'
                            : specialties.length === 0
                              ? 'در حال حاضر تخصصی برای انتخاب در سامانه ثبت نشده است.'
                              : 'تخصص خود را از فهرست انتخاب کنید.'
                        )}
                      >
                        {specialties.map((specialty) => (
                          <MenuItem key={specialty.id} value={specialty.name}>
                            {specialty.name}
                          </MenuItem>
                        ))}
                      </TextField>
                      {!specialtiesLoading && (specialtiesError || specialties.length === 0) && (
                        <Button type="button" variant="text" size="small" onClick={() => void loadSpecialties()}>
                          تلاش دوباره برای دریافت تخصص‌ها
                        </Button>
                      )}
                    </>
                  )}

                  <Button
                    type="submit"
                    variant="contained"
                    size="large"
                    disabled={isLoading || (role === 'DOCTOR' && !specialties.some((specialty) => specialty.name === specialtyName))}
                  >
                    {isLoading ? 'در حال ثبت‌نام...' : 'تکمیل ثبت‌نام'}
                  </Button>
                </Stack>
              </Box>
            )}

            <Divider />

            <Stack direction="row" spacing={1} sx={{ justifyContent: 'center' }}>
              <Typography variant="body2" color="text.secondary">
                قبلاً ثبت‌نام کرده‌اید؟
              </Typography>
              <Link
                component="button"
                type="button"
                variant="body2"
                sx={{ fontWeight: 700 }}
                onClick={() => onNavigate('login')}
                underline="hover"
              >
                ورود به سامانه
              </Link>
            </Stack>
          </Stack>
        </CardContent>
        </Box>
        <Box sx={{ display: { xs: 'none', md: 'flex' }, flexDirection: 'column', alignItems: 'center', justifyContent: 'center', px: 4, py: 5, bgcolor: '#F0FAF8', borderInlineStart: '1px solid', borderColor: 'divider' }}>
          <HealthIllustration />
          <Typography variant="h5" sx={{ fontWeight: 800, textAlign: 'center', mt: 1 }}>همراه سلامت خود باشید</Typography>
          <Typography variant="body2" color="text.secondary" sx={{ textAlign: 'center', maxWidth: 320, mt: 1 }}>با ساخت حساب، خدمات سلامت را در یک فضای امن و ساده دنبال کنید.</Typography>
        </Box>
        </Box>
      </Card>
    </Box>
  );
}

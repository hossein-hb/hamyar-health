import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  FormControlLabel,
  Grid,
  Stack,
  Switch,
  TextField,
  Typography
} from '@mui/material';
import { Payments as PaymentsIcon, Save as SaveIcon } from '@mui/icons-material';
import {
  appointmentService,
  DoctorPricing,
  DoctorPricingUpdateRequest
} from '../../services/appointmentService';
import { ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { formatToman } from '../tickets/ticketLabels';
import { extractErrorMessage, extractFieldErrors } from '../../utils/errorUtils';

type FeeField = 'inPersonFee' | 'virtualFee';

const PERSIAN_DIGITS = '۰۱۲۳۴۵۶۷۸۹';
const ARABIC_DIGITS = '٠١٢٣٤٥٦٧٨٩';

function normalizeDigits(value: string): string {
  return value.replace(/[۰-۹٠-٩]/g, (digit) => {
    const persianIndex = PERSIAN_DIGITS.indexOf(digit);
    if (persianIndex >= 0) return String(persianIndex);
    const arabicIndex = ARABIC_DIGITS.indexOf(digit);
    return arabicIndex >= 0 ? String(arabicIndex) : digit;
  });
}

function hasConfiguredFee(fee: number | null | undefined): fee is number {
  return fee !== null && fee !== undefined;
}

function currencyLabel(currency: string): string {
  return currency === 'IRT' ? 'تومان (IRT)' : currency;
}

function validateFee(rawValue: string, minFee: number, maxFee: number): string | null {
  const normalized = normalizeDigits(rawValue).trim();
  if (!normalized) return 'مبلغ تعرفه را وارد کنید.';
  if (/^[-−]\d+[.,]\d+$/.test(normalized) || /^\d+[.,]\d+$/.test(normalized)) {
    return 'مبلغ تعرفه باید عدد صحیح تومان باشد';
  }
  if (/^[-−]\d+$/.test(normalized)) {
    return 'مبلغ تعرفه باید بزرگ‌تر از صفر باشد.';
  }
  if (!/^\d+$/.test(normalized)) {
    return 'مبلغ تعرفه باید عدد صحیح تومان باشد';
  }
  const value = Number(normalized);
  if (!Number.isSafeInteger(value)) {
    return 'مبلغ تعرفه باید عدد صحیح تومان باشد';
  }
  if (value <= 0) {
    return 'مبلغ تعرفه باید بزرگ‌تر از صفر باشد.';
  }
  if (value < minFee || value > maxFee) {
    return `مبلغ تعرفه باید بین ${minFee} و ${maxFee} تومان باشد`;
  }
  return null;
}

interface FeeEditorProps {
  field: FeeField;
  title: string;
  description: string;
  enabled: boolean;
  onToggle: (checked: boolean) => void;
  value: string;
  onValueChange: (value: string) => void;
  error?: string;
  disabled: boolean;
}

function FeeEditor({
  field,
  title,
  description,
  enabled,
  onToggle,
  value,
  onValueChange,
  error,
  disabled
}: FeeEditorProps) {
  return (
    <Box
      sx={{
        p: { xs: 2, sm: 2.5 },
        borderRadius: 2,
        border: '1px solid',
        borderColor: error ? 'error.main' : 'divider',
        bgcolor: 'background.paper',
        height: '100%'
      }}
    >
      <Stack spacing={1.5}>
        <Box>
          <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
            {title}
          </Typography>
          <Typography variant="body2" color="text.secondary">
            {description}
          </Typography>
        </Box>
        <FormControlLabel
          control={
            <Switch
              id={`pricing-${field}-enabled`}
              checked={enabled}
              onChange={(event) => onToggle(event.target.checked)}
              disabled={disabled}
              slotProps={{ input: { 'aria-label': `امکان رزرو ${title}` } }}
            />
          }
          label={enabled ? 'این نوع ویزیت قابل رزرو است' : 'این نوع ویزیت غیرفعال است و قابل رزرو نیست'}
        />
        <TextField
          id={`pricing-${field}`}
          label={`تعرفه خالص ${title} (تومان)`}
          value={enabled ? value : ''}
          onChange={(event) => onValueChange(event.target.value)}
          disabled={disabled || !enabled}
          error={Boolean(error)}
          helperText={
            error ||
            (enabled
              ? 'مبلغ خالص دریافتی شما به عدد صحیح تومان؛ کارمزد پلتفرم به آن اضافه می‌شود.'
              : 'برای فعال‌سازی، کلید بالا را روشن کنید و مبلغ را وارد کنید.')
          }
          fullWidth
          slotProps={{ htmlInput: { inputMode: 'numeric', dir: 'ltr' } }}
        />
      </Stack>
    </Box>
  );
}

export default function DoctorPricingPage() {
  const [pricing, setPricing] = useState<DoctorPricing | null>(null);
  const [inPersonEnabled, setInPersonEnabled] = useState(false);
  const [virtualEnabled, setVirtualEnabled] = useState(false);
  const [inPersonFeeInput, setInPersonFeeInput] = useState('');
  const [virtualFeeInput, setVirtualFeeInput] = useState('');
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [saving, setSaving] = useState(false);
  const savingRef = useRef(false);
  const [formError, setFormError] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [success, setSuccess] = useState('');

  const applyPricing = useCallback((data: DoctorPricing) => {
    setPricing(data);
    setInPersonEnabled(hasConfiguredFee(data.inPersonFee));
    setVirtualEnabled(hasConfiguredFee(data.virtualFee));
    setInPersonFeeInput(hasConfiguredFee(data.inPersonFee) ? String(data.inPersonFee) : '');
    setVirtualFeeInput(hasConfiguredFee(data.virtualFee) ? String(data.virtualFee) : '');
  }, []);

  const loadPricing = useCallback(async () => {
    setLoading(true);
    setLoadError('');
    try {
      const data = await appointmentService.getDoctorOwnPricing();
      applyPricing(data);
    } catch (err: unknown) {
      setLoadError(extractErrorMessage(err, 'خطا در بارگذاری تعرفه‌ها. لطفاً دوباره تلاش کنید.'));
    } finally {
      setLoading(false);
    }
  }, [applyPricing]);

  useEffect(() => {
    loadPricing();
  }, [loadPricing]);

  const handleInPersonChange = (value: string) => {
    setInPersonFeeInput(value);
    if (fieldErrors.inPersonFee) setFieldErrors((prev) => ({ ...prev, inPersonFee: '' }));
    setFormError('');
    setSuccess('');
  };

  const handleVirtualChange = (value: string) => {
    setVirtualFeeInput(value);
    if (fieldErrors.virtualFee) setFieldErrors((prev) => ({ ...prev, virtualFee: '' }));
    setFormError('');
    setSuccess('');
  };

  const handleInPersonToggle = (checked: boolean) => {
    setInPersonEnabled(checked);
    if (fieldErrors.inPersonFee) setFieldErrors((prev) => ({ ...prev, inPersonFee: '' }));
    setFormError('');
    setSuccess('');
  };

  const handleVirtualToggle = (checked: boolean) => {
    setVirtualEnabled(checked);
    if (fieldErrors.virtualFee) setFieldErrors((prev) => ({ ...prev, virtualFee: '' }));
    setFormError('');
    setSuccess('');
  };

  const handleSubmit = async (event: React.FormEvent) => {
    event.preventDefault();
    if (savingRef.current || !pricing) return;

    const minFee = Number(pricing.minFee);
    const maxFee = Number(pricing.maxFee);
    const nextFieldErrors: Record<string, string> = {};

    if (inPersonEnabled) {
      const inPersonError = validateFee(inPersonFeeInput, minFee, maxFee);
      if (inPersonError) nextFieldErrors.inPersonFee = inPersonError;
    }
    if (virtualEnabled) {
      const virtualError = validateFee(virtualFeeInput, minFee, maxFee);
      if (virtualError) nextFieldErrors.virtualFee = virtualError;
    }

    setFieldErrors(nextFieldErrors);
    setSuccess('');
    if (Object.keys(nextFieldErrors).length > 0) {
      setFormError('لطفاً خطاهای فرم را برطرف کنید.');
      return;
    }

    const payload: DoctorPricingUpdateRequest = {
      inPersonFee: inPersonEnabled ? Number(normalizeDigits(inPersonFeeInput).trim()) : null,
      virtualFee: virtualEnabled ? Number(normalizeDigits(virtualFeeInput).trim()) : null
    };

    savingRef.current = true;
    setSaving(true);
    setFormError('');
    try {
      const updated = await appointmentService.updateDoctorOwnPricing(payload);
      applyPricing(updated);
      setSuccess('تعرفه‌های ویزیت با موفقیت ذخیره شد.');
    } catch (err: unknown) {
      setFormError(extractErrorMessage(err, 'خطا در ذخیره تعرفه‌ها. لطفاً دوباره تلاش کنید.'));
      setFieldErrors(extractFieldErrors(err));
    } finally {
      savingRef.current = false;
      setSaving(false);
    }
  };

  return (
    <Stack spacing={3} sx={{ maxWidth: 960, mx: 'auto' }}>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, flexWrap: 'wrap' }}>
        <PaymentsIcon color="primary" />
        <Box>
          <Typography variant="h4" sx={{ fontWeight: 800 }}>
            تعرفه‌های ویزیت
          </Typography>
          <Typography variant="body2" color="text.secondary">
            مبلغ ویزیت حضوری و مجازی را به تومان تعیین کنید. تعرفه‌های جدید روی نوبت‌های بعدی اعمال می‌شوند.
          </Typography>
        </Box>
      </Box>

      {loading ? (
        <LoadingState />
      ) : loadError && !pricing ? (
        <ErrorState message={loadError} onRetry={loadPricing} />
      ) : pricing ? (
        <>
          <Card>
            <CardContent>
              <Stack
                direction={{ xs: 'column', sm: 'row' }}
                spacing={2}
                sx={{ justifyContent: 'space-between', flexWrap: 'wrap' }}
              >
                <Box>
                  <Typography variant="subtitle2" color="text.secondary">
                    واحد پول
                  </Typography>
                  <Typography variant="body1" data-testid="pricing-currency" sx={{ fontWeight: 700 }}>
                    {currencyLabel(pricing.currency)}
                  </Typography>
                </Box>
                <Box>
                  <Typography variant="subtitle2" color="text.secondary">
                    کمترین تعرفه مجاز
                  </Typography>
                  <Typography variant="body1" data-testid="pricing-min" sx={{ fontWeight: 700 }}>
                    {formatToman(pricing.minFee)}
                  </Typography>
                </Box>
                <Box>
                  <Typography variant="subtitle2" color="text.secondary">
                    بیشترین تعرفه مجاز
                  </Typography>
                  <Typography variant="body1" data-testid="pricing-max" sx={{ fontWeight: 700 }}>
                    {formatToman(pricing.maxFee)}
                  </Typography>
                </Box>
              </Stack>
              <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 1.5 }}>
                تعرفه‌ای که وارد می‌کنید سهم خالص شماست؛ کارمزد پلتفرم روی آن محاسبه و به تعرفه اضافه می‌شود و بیمار مجموع آن را می‌پردازد.
              </Typography>
              <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 1 }}>
                مبلغ هر ویزیت باید عدد صحیح به تومان و بین {formatToman(pricing.minFee)} و{' '}
                {formatToman(pricing.maxFee)} باشد. اگر نوعی ویزیت تعرفه نداشته باشد، در حال حاضر قابل رزرو نیست.
              </Typography>
            </CardContent>
          </Card>

          <Card>
            <CardContent>
              <Typography variant="h6" sx={{ fontWeight: 700, mb: 2 }}>
                تعرفه‌های فعلی
              </Typography>
              <Grid container spacing={2}>
                <Grid size={{ xs: 12, md: 6 }}>
                  <Box sx={{ p: 2, borderRadius: 2, border: '1px solid', borderColor: 'divider' }}>
                    <Typography variant="subtitle2" color="text.secondary" gutterBottom>
                      ویزیت حضوری
                    </Typography>
                    <Typography
                      variant="h6"
                      data-testid="current-in-person-fee"
                      sx={{ fontWeight: 700, mb: 1 }}
                    >
                      {hasConfiguredFee(pricing.inPersonFee)
                        ? formatToman(pricing.inPersonFee)
                        : 'تعرفه‌ای ثبت نشده — غیرقابل رزرو'}
                    </Typography>
                    <Chip
                      size="small"
                      data-testid="in-person-status"
                      label={hasConfiguredFee(pricing.inPersonFee) ? 'فعال برای رزرو' : 'رزرو غیرفعال'}
                      color={hasConfiguredFee(pricing.inPersonFee) ? 'success' : 'default'}
                    />
                  </Box>
                </Grid>
                <Grid size={{ xs: 12, md: 6 }}>
                  <Box sx={{ p: 2, borderRadius: 2, border: '1px solid', borderColor: 'divider' }}>
                    <Typography variant="subtitle2" color="text.secondary" gutterBottom>
                      ویزیت مجازی
                    </Typography>
                    <Typography
                      variant="h6"
                      data-testid="current-virtual-fee"
                      sx={{ fontWeight: 700, mb: 1 }}
                    >
                      {hasConfiguredFee(pricing.virtualFee)
                        ? formatToman(pricing.virtualFee)
                        : 'تعرفه‌ای ثبت نشده — غیرقابل رزرو'}
                    </Typography>
                    <Chip
                      size="small"
                      data-testid="virtual-status"
                      label={hasConfiguredFee(pricing.virtualFee) ? 'فعال برای رزرو' : 'رزرو غیرفعال'}
                      color={hasConfiguredFee(pricing.virtualFee) ? 'success' : 'default'}
                    />
                  </Box>
                </Grid>
              </Grid>
            </CardContent>
          </Card>

          <Card>
            <CardContent>
              <Box component="form" onSubmit={handleSubmit} noValidate>
                <Typography variant="h6" sx={{ fontWeight: 700, mb: 2 }}>
                  ویرایش تعرفه‌ها
                </Typography>
                <Stack spacing={2.5}>
                  {formError && (
                    <Alert severity="error" role="alert">
                      {formError}
                    </Alert>
                  )}
                  {success && (
                    <Alert severity="success" role="status">
                      {success}
                    </Alert>
                  )}
                  <Grid container spacing={2}>
                    <Grid size={{ xs: 12, md: 6 }}>
                      <FeeEditor
                        field="inPersonFee"
                        title="ویزیت حضوری"
                        description="مبلغ مراجعه حضوری به مطب"
                        enabled={inPersonEnabled}
                        onToggle={handleInPersonToggle}
                        value={inPersonFeeInput}
                        onValueChange={handleInPersonChange}
                        error={fieldErrors.inPersonFee}
                        disabled={saving}
                      />
                    </Grid>
                    <Grid size={{ xs: 12, md: 6 }}>
                      <FeeEditor
                        field="virtualFee"
                        title="ویزیت مجازی"
                        description="مبلغ مشاوره آنلاین ویدیویی"
                        enabled={virtualEnabled}
                        onToggle={handleVirtualToggle}
                        value={virtualFeeInput}
                        onValueChange={handleVirtualChange}
                        error={fieldErrors.virtualFee}
                        disabled={saving}
                      />
                    </Grid>
                  </Grid>
                  <Box sx={{ display: 'flex', justifyContent: 'flex-start' }}>
                    <Button
                      type="submit"
                      variant="contained"
                      startIcon={<SaveIcon />}
                      disabled={saving}
                      sx={{ minWidth: 180 }}
                    >
                      {saving ? 'در حال ذخیره...' : 'ذخیره تعرفه‌ها'}
                    </Button>
                  </Box>
                </Stack>
              </Box>
            </CardContent>
          </Card>
        </>
      ) : null}
    </Stack>
  );
}

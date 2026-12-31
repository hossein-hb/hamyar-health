import React, { useCallback, useEffect, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Divider,
  Grid,
  IconButton,
  Stack,
  TextField,
  Tooltip,
  Typography
} from '@mui/material';
import {
  Policy as PolicyIcon,
  Add as AddIcon,
  Delete as DeleteIcon,
  Save as SaveIcon
} from '@mui/icons-material';
import DashboardHero from '../../components/common/DashboardHero';
import { ErrorState, LoadingState } from '../../components/common/StateFeedback';
import {
  CancellationPolicy,
  financialService
} from '../../services/financialService';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatDateTime } from '../tickets/ticketLabels';
import { formatPersianPlainNumber } from '../../utils/text';

interface RuleRow {
  minimumMinutesBefore: string;
  penaltyRate: string;
}

const DEFAULT_RULES: RuleRow[] = [
  { minimumMinutesBefore: '0', penaltyRate: '0' },
  { minimumMinutesBefore: '120', penaltyRate: '10' }
];

function toRuleRows(rules?: Array<{ minimumMinutesBefore: number; penaltyRate: number | string }>): RuleRow[] {
  if (!rules || rules.length === 0) return DEFAULT_RULES;
  return rules.map((rule) => ({
    minimumMinutesBefore: String(rule.minimumMinutesBefore),
    penaltyRate: String(Number(rule.penaltyRate))
  }));
}

function formatPercent(value: number | string | null | undefined): string {
  const parsed = Number(value);
  return Number.isFinite(parsed)
    ? parsed.toLocaleString('fa-IR', { maximumFractionDigits: 2 })
    : '—';
}

function validateRules(rows: RuleRow[], label: string): string | null {
  if (rows.length === 0) return `${label}: حداقل یک قاعده لازم است.`;
  const seen = new Set<number>();
  for (const row of rows) {
    const minutes = Number(row.minimumMinutesBefore);
    const rate = Number(row.penaltyRate);
    if (row.minimumMinutesBefore === '' || !Number.isInteger(minutes) || minutes < 0) {
      return `${label}: دقیقه قبل از نوبت باید عدد صحیح نامنفی باشد.`;
    }
    if (seen.has(minutes)) return `${label}: آستانه ${formatPersianPlainNumber(minutes)} دقیقه تکراری است.`;
    seen.add(minutes);
    if (row.penaltyRate === '' || !Number.isFinite(rate) || rate < 0 || rate > 100) {
      return `${label}: درصد جریمه باید بین ۰ تا ۱۰۰ باشد.`;
    }
  }
  if (!seen.has(0)) return `${label}: قاعده با آستانه ۰ دقیقه (پوشش نهایی) الزامی است.`;
  return null;
}

interface RuleEditorProps {
  title: string;
  description: string;
  rows: RuleRow[];
  onChange: (rows: RuleRow[]) => void;
  disabled: boolean;
}

function RuleEditor({ title, description, rows, onChange, disabled }: RuleEditorProps) {
  const updateRow = (index: number, patch: Partial<RuleRow>) => {
    onChange(rows.map((row, i) => (i === index ? { ...row, ...patch } : row)));
  };
  const removeRow = (index: number) => {
    onChange(rows.filter((_, i) => i !== index));
  };
  const addRow = () => {
    onChange([...rows, { minimumMinutesBefore: '', penaltyRate: '' }]);
  };

  return (
    <Card sx={{ height: '100%' }}>
      <CardContent>
        <Stack spacing={1.5}>
          <Box>
            <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
              {title}
            </Typography>
            <Typography variant="body2" color="text.secondary">
              {description}
            </Typography>
          </Box>
          {rows.map((row, index) => (
            <Stack key={index} direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
              <TextField
                label="حداقل دقیقه قبل از نوبت"
                type="number"
                value={row.minimumMinutesBefore}
                onChange={(event) => updateRow(index, { minimumMinutesBefore: event.target.value })}
                disabled={disabled}
                slotProps={{ htmlInput: { dir: 'ltr', min: 0, step: 1 } }}
              />
              <TextField
                label="درصد جریمه"
                type="number"
                value={row.penaltyRate}
                onChange={(event) => updateRow(index, { penaltyRate: event.target.value })}
                disabled={disabled}
                slotProps={{ htmlInput: { dir: 'ltr', min: 0, max: 100, step: 0.01 } }}
              />
              <Tooltip title="حذف قاعده">
                <span>
                  <IconButton
                    color="error"
                    onClick={() => removeRow(index)}
                    disabled={disabled || rows.length <= 1}
                    aria-label="حذف قاعده"
                  >
                    <DeleteIcon />
                  </IconButton>
                </span>
              </Tooltip>
            </Stack>
          ))}
          <Button
            variant="outlined"
            size="small"
            startIcon={<AddIcon />}
            onClick={addRow}
            disabled={disabled}
            sx={{ alignSelf: 'flex-start' }}
          >
            افزودن قاعده
          </Button>
        </Stack>
      </CardContent>
    </Card>
  );
}

export default function AdminCancellationPolicyPage() {
  const [policy, setPolicy] = useState<CancellationPolicy | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [patientRules, setPatientRules] = useState<RuleRow[]>(DEFAULT_RULES);
  const [doctorRules, setDoctorRules] = useState<RuleRow[]>(DEFAULT_RULES);
  const [hamyarShare, setHamyarShare] = useState('30');
  const [doctorShare, setDoctorShare] = useState('70');
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState('');
  const [successMsg, setSuccessMsg] = useState('');

  const applyPolicy = (data: CancellationPolicy) => {
    setPolicy(data);
    setPatientRules(toRuleRows(data.patientRules));
    setDoctorRules(toRuleRows(data.doctorRules));
    setHamyarShare(String(Number(data.hamyarPenaltyShareRate)));
    setDoctorShare(String(Number(data.doctorPenaltyShareRate)));
  };

  const loadPolicy = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await financialService.getCancellationPolicy();
      if (data && typeof data === 'object' && 'id' in data) {
        applyPolicy(data);
      } else {
        setPolicy(null);
      }
    } catch (err: unknown) {
      if ((err as { status?: number } | null)?.status === 404) {
        setPolicy(null);
      } else {
        setError(extractErrorMessage(err, 'خطا در بارگذاری سیاست لغو و انصراف.'));
      }
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadPolicy();
  }, [loadPolicy]);

  const handleSubmit = async (event: React.FormEvent) => {
    event.preventDefault();
    setFormError('');
    setSuccessMsg('');

    const patientError = validateRules(patientRules, 'قواعد بیمار');
    const doctorError = validateRules(doctorRules, 'قواعد پزشک');
    const hamyar = Number(hamyarShare);
    const doctor = Number(doctorShare);
    if (patientError || doctorError) {
      setFormError(patientError || doctorError || '');
      return;
    }
    if (
      hamyarShare === '' ||
      doctorShare === '' ||
      !Number.isFinite(hamyar) ||
      !Number.isFinite(doctor) ||
      hamyar < 0 ||
      doctor < 0 ||
      Math.abs(hamyar + doctor - 100) > 0.001
    ) {
      setFormError('سهم جریمه همیار و پزشک باید مجموعاً ۱۰۰ درصد باشد.');
      return;
    }

    setSaving(true);
    try {
      const created = await financialService.createCancellationPolicy({
        patientRules: patientRules.map((r) => ({
          minimumMinutesBefore: Number(r.minimumMinutesBefore),
          penaltyRate: r.penaltyRate
        })),
        doctorRules: doctorRules.map((r) => ({
          minimumMinutesBefore: Number(r.minimumMinutesBefore),
          penaltyRate: r.penaltyRate
        })),
        hamyarPenaltyShareRate: hamyarShare,
        doctorPenaltyShareRate: doctorShare
      });
      if (created && typeof created === 'object' && 'id' in created) {
        applyPolicy(created);
      }
      setSuccessMsg('نسخه جدید سیاست لغو و انصراف ثبت و فعال شد.');
    } catch (err: unknown) {
      setFormError(extractErrorMessage(err, 'خطا در ثبت سیاست لغو و انصراف.'));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Stack spacing={3}>
      <DashboardHero
        title="سیاست لغو و انصراف"
        subtitle="تعیین قواعد زمانی و درصد جریمه لغو نوبت برای بیمار و پزشک"
        icon={<PolicyIcon />}
        gradient="linear-gradient(135deg, #9A3412 0%, #D97706 50%, #0F766E 100%)"
      />

      {error && <ErrorState message={error} onRetry={loadPolicy} />}
      {loading ? (
        <LoadingState />
      ) : (
        <>
          <Card>
            <CardContent>
              {policy ? (
                <Stack spacing={2}>
                  <Stack
                    direction="row"
                    spacing={1.5}
                    sx={{ alignItems: 'center', flexWrap: 'wrap', justifyContent: 'space-between' }}
                  >
                    <Typography variant="h6" sx={{ fontWeight: 700 }}>
                      سیاست فعال
                    </Typography>
                    <Chip
                      size="small"
                      color="success"
                      label={`نسخه ${formatPersianPlainNumber(policy.version)}`}
                    />
                  </Stack>
                  <Grid container spacing={2}>
                    <Grid size={{ xs: 12, sm: 4 }}>
                      <Typography variant="caption" color="text.secondary">
                        سهم جریمه همیار
                      </Typography>
                      <Typography variant="h6" sx={{ fontWeight: 700 }}>
                        {formatPercent(policy.hamyarPenaltyShareRate)}٪
                      </Typography>
                    </Grid>
                    <Grid size={{ xs: 12, sm: 4 }}>
                      <Typography variant="caption" color="text.secondary">
                        سهم جریمه پزشک
                      </Typography>
                      <Typography variant="h6" sx={{ fontWeight: 700 }}>
                        {formatPercent(policy.doctorPenaltyShareRate)}٪
                      </Typography>
                    </Grid>
                    <Grid size={{ xs: 12, sm: 4 }}>
                      <Typography variant="caption" color="text.secondary">
                        تاریخ فعال‌سازی
                      </Typography>
                      <Typography variant="body2" sx={{ fontWeight: 600, mt: 0.5 }}>
                        {formatDateTime(policy.createdAt)}
                      </Typography>
                    </Grid>
                  </Grid>
                  <Divider />
                  <Grid container spacing={2}>
                    <Grid size={{ xs: 12, md: 6 }}>
                      <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                        قواعد لغو توسط بیمار
                      </Typography>
                      <Stack spacing={1}>
                        {(policy.patientRules || []).map((rule) => (
                          <Chip
                            key={rule.minimumMinutesBefore}
                            variant="outlined"
                            label={`${formatPersianPlainNumber(rule.minimumMinutesBefore)} دقیقه یا بیشتر قبل: ${formatPercent(
                              rule.penaltyRate
                            )}٪ جریمه`}
                            sx={{ justifyContent: 'flex-start' }}
                          />
                        ))}
                      </Stack>
                    </Grid>
                    <Grid size={{ xs: 12, md: 6 }}>
                      <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                        قواعد لغو توسط پزشک
                      </Typography>
                      <Stack spacing={1}>
                        {(policy.doctorRules || []).map((rule) => (
                          <Chip
                            key={rule.minimumMinutesBefore}
                            variant="outlined"
                            label={`${formatPersianPlainNumber(rule.minimumMinutesBefore)} دقیقه یا بیشتر قبل: ${formatPercent(
                              rule.penaltyRate
                            )}٪ جریمه`}
                            sx={{ justifyContent: 'flex-start' }}
                          />
                        ))}
                      </Stack>
                    </Grid>
                  </Grid>
                </Stack>
              ) : (
                <Alert severity="warning">
                  هنوز سیاست لغو و انصرافی ثبت نشده است. تصمیم‌های لغو وابسته به سیاست تا ثبت نسخه
                  جدید ممکن نیست.
                </Alert>
              )}
            </CardContent>
          </Card>

          <Box component="form" onSubmit={handleSubmit} noValidate>
            <Stack spacing={2}>
              {formError && <Alert severity="error">{formError}</Alert>}
              {successMsg && (
                <Alert severity="success" onClose={() => setSuccessMsg('')}>
                  {successMsg}
                </Alert>
              )}
              <Grid container spacing={2}>
                <Grid size={{ xs: 12, md: 6 }}>
                  <RuleEditor
                    title="قواعد لغو توسط بیمار"
                    description="هر قاعده می‌گوید اگر بیمار حداقل این تعداد دقیقه قبل از نوبت لغو کند، چند درصد جریمه می‌شود."
                    rows={patientRules}
                    onChange={setPatientRules}
                    disabled={saving}
                  />
                </Grid>
                <Grid size={{ xs: 12, md: 6 }}>
                  <RuleEditor
                    title="قواعد لغو توسط پزشک"
                    description="قواعد جریمه برای لغو نوبت از طرف پزشک. قاعده با آستانه ۰ دقیقه الزامی است."
                    rows={doctorRules}
                    onChange={setDoctorRules}
                    disabled={saving}
                  />
                </Grid>
              </Grid>

              <Card>
                <CardContent>
                  <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1.5 }}>
                    تقسیم جریمه لغو پزشک
                  </Typography>
                  <Grid container spacing={2}>
                    <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                      <TextField
                        label="سهم همیار (درصد)"
                        type="number"
                        value={hamyarShare}
                        onChange={(event) => setHamyarShare(event.target.value)}
                        disabled={saving}
                        slotProps={{ htmlInput: { dir: 'ltr', min: 0, max: 100, step: 0.01 } }}
                      />
                    </Grid>
                    <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                      <TextField
                        label="سهم پزشک (درصد)"
                        type="number"
                        value={doctorShare}
                        onChange={(event) => setDoctorShare(event.target.value)}
                        disabled={saving}
                        slotProps={{ htmlInput: { dir: 'ltr', min: 0, max: 100, step: 0.01 } }}
                      />
                    </Grid>
                  </Grid>
                  <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 1 }}>
                    مجموع دو سهم باید ۱۰۰ درصد باشد. تغییر سیاست نسخه جدید می‌سازد و تصمیم‌های قبلی
                    نسخه خود را نگه می‌دارند.
                  </Typography>
                  <Button
                    type="submit"
                    variant="contained"
                    startIcon={<SaveIcon />}
                    disabled={saving}
                    sx={{ mt: 2 }}
                  >
                    {saving ? 'در حال ثبت...' : 'ثبت و فعال‌سازی نسخه جدید'}
                  </Button>
                </CardContent>
              </Card>
            </Stack>
          </Box>
        </>
      )}
    </Stack>
  );
}

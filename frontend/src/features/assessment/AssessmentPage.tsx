import React, { useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  FormControl,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  TextField,
  Typography
} from '@mui/material';
import { MedicalServices as AssessmentIcon } from '@mui/icons-material';
import { assessmentService, AssessmentResponse } from '../../services/assessmentService';
import { ErrorState } from '../../components/common/StateFeedback';

interface AssessmentPageProps {
  onNavigate: (screenId: string) => void;
}

export default function AssessmentPage({ onNavigate }: AssessmentPageProps) {
  const [symptomsText, setSymptomsText] = useState('');
  const [severity, setSeverity] = useState<'MILD' | 'MODERATE' | 'SEVERE'>('MILD');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [result, setResult] = useState<AssessmentResponse | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!symptomsText.trim()) return;
    setLoading(true);
    setError('');
    try {
      const res = await assessmentService.createAssessment({
        symptomsText: symptomsText.trim(),
        severity
      });
      setResult(res);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'خطا در تحلیل علائم.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <Stack spacing={3}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
          ارزیابی اولیه علائم
        </Typography>
        <Typography variant="body2" color="text.secondary">
          پیشنهاد تخصص پزشکی مناسب بر اساس شرح حال شما
        </Typography>
      </Box>

      <Alert severity="warning">
        <strong>سلب مسئولیت پزشکی:</strong> همیار سلامت جایگزین تشخیص پزشک یا خدمات اورژانس نیست. در موارد اورژانسی فوراً با ۱۱۵ تماس بگیرید.
      </Alert>

      {error && <ErrorState message={error} />}

      <Card>
        <CardContent>
          <Box component="form" onSubmit={handleSubmit}>
            <Stack spacing={2.5}>
              <TextField
                label="علائم خود را شرح دهید"
                value={symptomsText}
                onChange={(e) => setSymptomsText(e.target.value)}
                multiline
                rows={4}
                placeholder="مثلاً: از دو روز پیش سردرد خفیف و سرگیجه دارم..."
                required
              />
              <FormControl fullWidth size="small">
                <InputLabel>شدت علائم</InputLabel>
                <Select
                  value={severity}
                  label="شدت علائم"
                  onChange={(e) => setSeverity(e.target.value as 'MILD' | 'MODERATE' | 'SEVERE')}
                >
                  <MenuItem value="MILD">خفیف</MenuItem>
                  <MenuItem value="MODERATE">متوسط</MenuItem>
                  <MenuItem value="SEVERE">شدید</MenuItem>
                </Select>
              </FormControl>
              <Button
                type="submit"
                variant="contained"
                size="large"
                startIcon={<AssessmentIcon />}
                disabled={loading || !symptomsText.trim()}
              >
                {loading ? 'در حال بررسی...' : 'دریافت پیشنهاد تخصص'}
              </Button>
            </Stack>
          </Box>
        </CardContent>
      </Card>

      {result && (
        <Card sx={{ borderColor: 'primary.main' }}>
          <CardContent>
            <Stack spacing={2}>
              <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <Typography variant="h6" sx={{ fontWeight: 700 }}>
                  نتیجه ارزیابی اولیه
                </Typography>
                {result.urgencyLevel && (
                  <Chip
                    label={`اولویت: ${result.urgencyLevel}`}
                    color={result.urgencyLevel === 'EMERGENCY' || result.urgencyLevel === 'HIGH' ? 'error' : 'info'}
                  />
                )}
              </Box>
              {result.recommendedSpecialtyName && (
                <Typography variant="subtitle1" color="primary.main" sx={{ fontWeight: 700 }}>
                  تخصص پیشنهادی: {result.recommendedSpecialtyName}
                </Typography>
              )}
              {result.guidanceText && (
                <Typography variant="body1">{result.guidanceText}</Typography>
              )}
              <Button variant="contained" onClick={() => onNavigate('doctors-list')}>
                جستجو و رزرو نوبت پزشک
              </Button>
            </Stack>
          </CardContent>
        </Card>
      )}
    </Stack>
  );
}

import React, { useEffect, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Rating,
  Stack,
  TextField,
  Typography
} from '@mui/material';
import { MedicalServices as AssessmentIcon } from '@mui/icons-material';
import { assessmentService, AssessmentResponse } from '../../services/assessmentService';
import { ErrorState } from '../../components/common/StateFeedback';
import { extractErrorMessage } from '../../utils/errorUtils';

interface AssessmentPageProps {
  onNavigate: (screenId: string, params?: Record<string, unknown>) => void;
}

const NO_SPECIALTY_MESSAGE =
  'تخصص مشخصی از علائم شما تشخیص داده نشد. لطفاً علائم را کامل‌تر توضیح دهید یا با پزشک عمومی مشورت کنید.';

const NEXT_STEP_LABEL: Record<string, string> = {
  BOOK_APPOINTMENT: 'برای دریافت نوبت، یک پزشک انتخاب کنید.',
  EMERGENCY_CARE: 'این علائم ممکن است اورژانسی باشد؛ همین حالا با اورژانس (۱۱۵) تماس بگیرید.',
  NONE: 'با این حال، مراجعه به پزشک برای تشخیص قطعی توصیه می‌شود.'
};

export default function AssessmentPage({ onNavigate }: AssessmentPageProps) {
  const [symptomsText, setSymptomsText] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [history, setHistory] = useState<AssessmentResponse[]>([]);
  const [selected, setSelected] = useState<AssessmentResponse | null>(null);
  const [result, setResult] = useState<AssessmentResponse | null>(null);
  const [feedbackRating, setFeedbackRating] = useState(0);

  useEffect(() => {
    loadHistory();
  }, []);

  const loadHistory = async () => {
    try {
      const page = await assessmentService.getHistory(0, 20);
      setHistory(page.content);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در بارگذاری تاریخچه.'));
    }
  };

  const handleFeedback = async (id: number) => {
    if (!feedbackRating) {
      setError('برای ثبت بازخورد، یک امتیاز ۱ تا ۵ انتخاب کنید.');
      return;
    }
    try {
      await assessmentService.submitFeedback(id, feedbackRating);
      setFeedbackRating(0);
      await loadHistory();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در ثبت بازخورد. ممکن است ارزیابی قبلاً امتیازدهی شده باشد.'));
    }
  };

  const handleDelete = async (id: number) => {
    try {
      await assessmentService.deleteAssessment(id);
      if (selected?.id === id) setSelected(null);
      await loadHistory();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در حذف ارزیابی.'));
    }
  };

  const handleVoice = async (file: File) => {
    setLoading(true);
    setError('');
    try {
      const res = await assessmentService.createFromAudio(file);
      setSymptomsText(res.assessment.text);
      setResult(res.assessment);
      await loadHistory();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در ارزیابی صوتی. سرویس تبدیل گفتار به نوشتار ممکن است در دسترس نباشد.'));
    } finally {
      setLoading(false);
    }
  };

  const handleSelect = async (id: number) => {
    try {
      const res = await assessmentService.getById(id);
      setSelected(res);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در بارگذاری جزئیات.'));
    }
  };

  const handleBook = async (id: number) => {
    setError('');
    try {
      await assessmentService.bookFromAssessment(id, 'VIRTUAL');
      onNavigate('assistant');
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در شروع رزرو. ارزیابی باید تخصص پیشنهادی داشته باشد.'));
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!symptomsText.trim()) return;
    setLoading(true);
    setError('');
    try {
      const res = await assessmentService.createAssessment({ text: symptomsText.trim() });
      setResult(res);
      await loadHistory();
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در تحلیل علائم.'));
    } finally {
      setLoading(false);
    }
  };

  const renderResult = (assessment: AssessmentResponse) => (
    <Card sx={{ borderColor: 'primary.main' }}>
      <CardContent>
        <Stack spacing={2}>
          <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 1 }}>
            <Typography variant="h6" sx={{ fontWeight: 700 }}>
              نتیجه ارزیابی اولیه
            </Typography>
            {assessment.isEmergency && (
              <Chip label="احتمال اورژانسی" color="error" />
            )}
          </Box>
          {assessment.emergencyMessage && (
            <Alert severity="error">{assessment.emergencyMessage}</Alert>
          )}
          {assessment.suggestedSpecialty?.name ? (
            <Typography
              variant="subtitle1"
              color="primary.main"
              sx={{ fontWeight: 700 }}
              data-testid="suggested-specialty"
            >
              تخصص پیشنهادی: {assessment.suggestedSpecialty.name}
            </Typography>
          ) : (
            !assessment.isEmergency && (
              <Alert severity="warning" data-testid="no-specialty-message">
                {NO_SPECIALTY_MESSAGE}
              </Alert>
            )
          )}
          {assessment.text && (
            <Typography variant="body2" color="text.secondary">{assessment.text}</Typography>
          )}
          {assessment.nextStepSuggestion && NEXT_STEP_LABEL[assessment.nextStepSuggestion] && (
            <Typography variant="body1">{NEXT_STEP_LABEL[assessment.nextStepSuggestion]}</Typography>
          )}
          {assessment.disclaimer && (
            <Alert severity="info">{assessment.disclaimer}</Alert>
          )}
          <Stack direction="row" spacing={1.5} sx={{ flexWrap: 'wrap', gap: 1 }}>
            <Button
              variant="contained"
              onClick={() =>
                onNavigate(
                  'doctors-list',
                  assessment.suggestedSpecialty?.specialtyId
                    ? { specialtyId: assessment.suggestedSpecialty.specialtyId }
                    : {}
                )
              }
            >
              جستجو و رزرو نوبت پزشک
            </Button>
            <Button variant="outlined" onClick={() => onNavigate('assistant')}>
              ادامه با دستیار صوتی
            </Button>
          </Stack>
        </Stack>
      </CardContent>
    </Card>
  );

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
                placeholder="مثلا: از دو روز پیش سردرد خفیف و سرگیجه دارم..."
                required
              />
              <Button
                type="submit"
                variant="contained"
                size="large"
                startIcon={<AssessmentIcon />}
                disabled={loading || !symptomsText.trim()}
              >
                {loading ? 'در حال بررسی...' : 'دریافت پیشنهاد تخصص'}
              </Button>
              <Button
                component="label"
                variant="outlined"
                disabled={loading}
              >
                ارزیابی صوتی
                <input
                  type="file"
                  accept="audio/*"
                  hidden
                  onChange={(e) => { const f = e.target.files?.[0]; if (f) handleVoice(f); }}
                />
              </Button>
              {selected && (
                <Box sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 1, p: 1.5 }}>
                  <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                    جزئیات ارزیابی {selected.id}
                  </Typography>
                  <Typography variant="body2" sx={{ my: 0.5 }}>{selected.text}</Typography>
                  {selected.suggestedSpecialty?.name ? (
                    <Typography variant="body2" color="primary.main" data-testid="selected-specialty">
                      تخصص: {selected.suggestedSpecialty.name}
                    </Typography>
                  ) : (
                    <Typography variant="body2" color="text.secondary" data-testid="selected-no-specialty">
                      تخصص مشخص نشد.
                    </Typography>
                  )}
                  <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center', mt: 1 }}>
                    <Rating
                      value={feedbackRating}
                      onChange={(_, value) => setFeedbackRating(value ?? 0)}
                      size="small"
                      aria-label="امتیاز مفید بودن ارزیابی"
                    />
                    <Button size="small" variant="outlined" onClick={() => handleFeedback(selected.id)}>
                      ثبت بازخورد
                    </Button>
                  </Stack>
                </Box>
              )}
            </Stack>
          </Box>
        </CardContent>
      </Card>

      {result && renderResult(result)}

      <Card>
        <CardContent>
          <Typography variant="h6" gutterBottom>تاریخچه ارزیابی‌ها</Typography>
          {history.length === 0 ? (
            <Typography variant="body2" color="text.secondary">موردی یافت نشد.</Typography>
          ) : (
            <Stack spacing={1}>
              {history.map((a) => (
                <Box key={a.id} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 1, p: 1.5 }}>
                  <Typography variant="subtitle2">
                    {a.suggestedSpecialty?.name || 'تخصص مشخص نشد'}
                    {a.isEmergency ? ' — احتمالا اورژانسی' : ''}
                  </Typography>
                  <Typography variant="body2">{a.text}</Typography>
                  <Stack direction="row" spacing={1} sx={{ mt: 1 }}>
                    <Button size="small" onClick={() => handleSelect(a.id)}>جزئیات</Button>
                    <Button size="small" onClick={() => handleBook(a.id)}>رزرو</Button>
                    <Button size="small" color="error" onClick={() => handleDelete(a.id)}>حذف</Button>
                  </Stack>
                </Box>
              ))}
            </Stack>
          )}
        </CardContent>
      </Card>
    </Stack>
  );
}

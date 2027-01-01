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
import { ErrorState, LoadingState } from '../../components/common/StateFeedback';
import SimplePagination from '../../components/common/SimplePagination';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatDateTime } from '../tickets/ticketLabels';
import { formatPersianPlainNumber } from '../../utils/text';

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
  const [historyLoading, setHistoryLoading] = useState(true);
  const [error, setError] = useState('');
  const [history, setHistory] = useState<AssessmentResponse[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [selected, setSelected] = useState<AssessmentResponse | null>(null);
  const [result, setResult] = useState<AssessmentResponse | null>(null);
  const [feedbackRating, setFeedbackRating] = useState(0);
  const [feedbackSaving, setFeedbackSaving] = useState(false);
  const [feedbackSuccess, setFeedbackSuccess] = useState('');
  const [feedbackError, setFeedbackError] = useState('');

  useEffect(() => {
    void loadHistory(0);
  }, []);

  const loadHistory = async (targetPage: number = page) => {
    setHistoryLoading(true);
    try {
      const result = await assessmentService.getHistory(targetPage, 20);
      setHistory(result?.content || []);
      setTotalPages(result?.totalPages || 0);
      setPage(targetPage);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در بارگذاری تاریخچه.'));
    } finally {
      setHistoryLoading(false);
    }
  };

  const handleSelect = async (id: number) => {
    setError('');
    setFeedbackSuccess('');
    setFeedbackError('');
    setFeedbackRating(0);
    try {
      const res = await assessmentService.getById(id);
      setSelected(res);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در بارگذاری جزئیات.'));
    }
  };

  const handleFeedback = async (id: number) => {
    if (feedbackSaving) return;
    setFeedbackSuccess('');
    setFeedbackError('');
    if (!feedbackRating) {
      setFeedbackError('برای ثبت بازخورد، یک امتیاز ۱ تا ۵ انتخاب کنید.');
      return;
    }
    setFeedbackSaving(true);
    try {
      // Only a resolved response counts as success; a failed request shows an error instead.
      const updated = await assessmentService.submitFeedback(id, feedbackRating);
      const nextRating =
        typeof updated?.usefulnessRating === 'number' && updated.usefulnessRating > 0
          ? updated.usefulnessRating
          : feedbackRating;
      setSelected((current) =>
        current && current.id === id
          ? { ...current, ...(updated ?? {}), usefulnessRating: nextRating }
          : current
      );
      setHistory((current) =>
        current.map((item) =>
          item.id === id ? { ...item, usefulnessRating: nextRating } : item
        )
      );
      setFeedbackRating(0);
      setFeedbackSuccess('بازخورد شما با موفقیت ثبت شد. از اینکه به بهبود همیار کمک کردید سپاسگزاریم.');
      await loadHistory(0);
    } catch (err: unknown) {
      setFeedbackSuccess('');
      const record = err as { status?: unknown; code?: unknown } | null;
      const isDuplicateFeedback = record?.status === 409 && record?.code === 'BIZ-004';
      setFeedbackError(
        isDuplicateFeedback
          ? extractErrorMessage(err, 'برای این ارزیابی قبلاً بازخورد ثبت شده است')
          : extractErrorMessage(err, 'ثبت بازخورد انجام نشد. لطفاً دوباره تلاش کنید.')
      );
    } finally {
      setFeedbackSaving(false);
    }
  };

  const handleDelete = async (id: number) => {
    setError('');
    try {
      await assessmentService.deleteAssessment(id);
      if (selected?.id === id) {
        setSelected(null);
        setFeedbackSuccess('');
        setFeedbackError('');
      }
      await loadHistory(0);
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
      await loadHistory(0);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در ارزیابی صوتی. سرویس تبدیل گفتار به نوشتار ممکن است در دسترس نباشد.'));
    } finally {
      setLoading(false);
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
      await loadHistory(0);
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

  const selectedAlreadyRated =
    selected?.usefulnessRating !== null && selected?.usefulnessRating !== undefined;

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
                <Box
                  data-testid="assessment-details"
                  sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2 }}
                >
                  <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                    جزئیات ارزیابی شماره {formatPersianPlainNumber(selected.id)}
                  </Typography>
                  {selected.createdAt && (
                    <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mb: 0.5 }}>
                      تاریخ ثبت: {formatDateTime(selected.createdAt)}
                    </Typography>
                  )}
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

                  {selectedAlreadyRated ? (
                    <Alert severity="success" sx={{ mt: 1.5 }} data-testid="feedback-recorded">
                      بازخورد شما برای این ارزیابی ثبت شده است (امتیاز{' '}
                      {formatPersianPlainNumber(selected.usefulnessRating ?? 0)} از ۵).
                    </Alert>
                  ) : (
                    <Stack spacing={1.5} sx={{ mt: 1.5 }}>
                      {feedbackError && (
                        <Alert severity="error" role="alert" data-testid="feedback-error">
                          {feedbackError}
                        </Alert>
                      )}
                      {feedbackSuccess && (
                        <Alert severity="success" role="status" data-testid="feedback-success">
                          {feedbackSuccess}
                        </Alert>
                      )}
                      <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
                        <Rating
                          value={feedbackRating}
                          onChange={(_, value) => {
                            setFeedbackRating(value ?? 0);
                            setFeedbackError('');
                          }}
                          size="small"
                          disabled={feedbackSaving}
                          getLabelText={(value) => `امتیاز ${formatPersianPlainNumber(value)}`}
                          aria-label="امتیاز مفید بودن ارزیابی"
                        />
                        <Button
                          size="small"
                          variant="outlined"
                          onClick={() => void handleFeedback(selected.id)}
                          disabled={feedbackSaving}
                        >
                          {feedbackSaving ? 'در حال ثبت...' : 'ثبت بازخورد'}
                        </Button>
                      </Stack>
                    </Stack>
                  )}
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
          {historyLoading ? (
            <LoadingState message="در حال دریافت تاریخچه ارزیابی‌ها..." />
          ) : history.length === 0 ? (
            <Typography variant="body2" color="text.secondary">موردی یافت نشد.</Typography>
          ) : (
            <Stack spacing={1.5}>
              {history.map((a) => (
                <Box
                  key={a.id}
                  sx={{
                    border: '1px solid',
                    borderColor: 'divider',
                    borderRadius: 2,
                    p: 1.5,
                    transition: 'border-color .2s ease'
                  }}
                >
                  <Typography variant="subtitle2">
                    {a.suggestedSpecialty?.name || 'تخصص مشخص نشد'}
                    {a.isEmergency ? ' — احتمالا اورژانسی' : ''}
                  </Typography>
                  {a.createdAt && (
                    <Typography variant="caption" color="text.secondary" sx={{ display: 'block' }}>
                      {formatDateTime(a.createdAt)}
                    </Typography>
                  )}
                  <Typography variant="body2">{a.text}</Typography>
                  {typeof a.usefulnessRating === 'number' && a.usefulnessRating > 0 && (
                    <Rating
                      value={a.usefulnessRating}
                      readOnly
                      size="small"
                      max={5}
                      aria-label={`امتیاز بازخورد ${formatPersianPlainNumber(a.usefulnessRating)} از ۵`}
                      getLabelText={(value) => `امتیاز ${formatPersianPlainNumber(value)}`}
                      sx={{ display: 'block', mt: 0.5 }}
                    />
                  )}
                  <Stack direction="row" spacing={1} sx={{ mt: 1, flexWrap: 'wrap' }}>
                    <Button size="small" onClick={() => void handleSelect(a.id)}>جزئیات</Button>
                    <Button size="small" onClick={() => void handleBook(a.id)}>رزرو</Button>
                    <Button size="small" color="error" onClick={() => void handleDelete(a.id)}>حذف</Button>
                  </Stack>
                </Box>
              ))}
            </Stack>
          )}
          <SimplePagination
            page={page}
            totalPages={totalPages}
            onChange={(nextPage) => void loadHistory(nextPage)}
            disabled={historyLoading}
            ariaLabel="صفحه‌بندی تاریخچه ارزیابی‌ها"
          />
        </CardContent>
      </Card>
    </Stack>
  );
}

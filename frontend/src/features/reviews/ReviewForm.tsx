import React, { useRef, useState } from 'react';
import { Alert, Box, Button, Rating, Stack, TextField, Typography } from '@mui/material';
import { Send as SendIcon } from '@mui/icons-material';
import { appointmentService, type DoctorReview } from '../../services/appointmentService';
import { extractErrorMessage, extractFieldErrors } from '../../utils/errorUtils';

export const REVIEW_COMMENT_MAX_LENGTH = 2000;

interface ReviewFormProps {
  appointmentId: number;
  onSuccess?: (review: DoctorReview) => void;
}

const ratingLabel = (value: number): string => `امتیاز ${value.toLocaleString('fa-IR')}`;

export default function ReviewForm({ appointmentId, onSuccess }: ReviewFormProps) {
  const [rating, setRating] = useState<number | null>(null);
  const [comment, setComment] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [submitError, setSubmitError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [submitted, setSubmitted] = useState(false);
  const [alreadyReviewed, setAlreadyReviewed] = useState(false);
  const submittingRef = useRef(false);
  const submittedRef = useRef(false);

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (submittingRef.current || submittedRef.current) return;

    setSubmitError('');
    const errors: Record<string, string> = {};
    if (rating === null || !Number.isInteger(rating) || rating < 1 || rating > 5) {
      errors.rating = 'انتخاب امتیاز الزامی است.';
    }
    if (comment.length > REVIEW_COMMENT_MAX_LENGTH) {
      errors.comment = 'متن نظر نباید بیشتر از ۲۰۰۰ کاراکتر باشد.';
    }
    setFieldErrors(errors);
    if (Object.keys(errors).length > 0) return;

    submittingRef.current = true;
    setSubmitting(true);
    try {
      const trimmed = comment.trim();
      const created = await appointmentService.createReview(appointmentId, {
        rating: rating as number,
        ...(trimmed ? { comment: trimmed } : {})
      });
      submittedRef.current = true;
      setSubmitted(true);
      onSuccess?.(created);
    } catch (err: unknown) {
      const record = err as { status?: number; code?: string } | null;
      const errorsFromServer = extractFieldErrors(err);
      if (Object.keys(errorsFromServer).length > 0) {
        setFieldErrors(errorsFromServer);
      }

      if (record?.code === 'BIZ-001') {
        submittedRef.current = true;
        setAlreadyReviewed(true);
      } else if (record?.code === 'BIZ-010') {
        setSubmitError('ثبت نظر فقط برای نوبت تکمیل‌شده امکان‌پذیر است.');
      } else if (record?.code === 'RES-001') {
        setSubmitError('این نوبت در دسترس نیست یا متعلق به حساب شما نیست.');
      } else if (record?.code === 'AUTH-002') {
        setSubmitError(
          extractErrorMessage(err, 'نشست کاربری منقضی شده است. لطفاً دوباره وارد شوید.')
        );
      } else if (Object.keys(errorsFromServer).length === 0) {
        setSubmitError(
          extractErrorMessage(err, 'ثبت نظر با خطا مواجه شد. لطفاً دوباره تلاش کنید.')
        );
      }
    } finally {
      submittingRef.current = false;
      setSubmitting(false);
    }
  };

  if (submitted) {
    return (
      <Alert severity="success" role="status" data-testid="review-pending-approval">
        نظر شما با موفقیت ثبت شد و پس از تأیید مدیر در پروفایل پزشک نمایش داده می‌شود.
      </Alert>
    );
  }

  if (alreadyReviewed) {
    return (
      <Alert severity="warning" role="alert" data-testid="review-already-submitted">
        برای این نوبت قبلاً نظر ثبت شده است و امکان ثبت نظر دوباره وجود ندارد.
      </Alert>
    );
  }

  const counter = `${comment.length.toLocaleString('fa-IR', { useGrouping: false })} / ۲۰۰۰`;

  return (
    <Box component="form" onSubmit={handleSubmit} noValidate data-testid="review-form">
      <Stack spacing={2}>
        {submitError && (
          <Alert severity="error" role="alert" onClose={() => setSubmitError('')}>
            {submitError}
          </Alert>
        )}

        <Box>
          <Typography component="div" variant="subtitle2" sx={{ fontWeight: 700, mb: 0.5 }}>
            امتیاز شما *
          </Typography>
          <Rating
            name={`review-rating-${appointmentId}`}
            value={rating}
            onChange={(_, value) => {
              setRating(value);
              setFieldErrors((current) => ({ ...current, rating: '' }));
            }}
            disabled={submitting}
            getLabelText={ratingLabel}
            aria-label="امتیاز شما"
          />
          {fieldErrors.rating && (
            <Typography
              variant="caption"
              color="error"
              data-testid="rating-error"
              sx={{ display: 'block' }}
            >
              {fieldErrors.rating}
            </Typography>
          )}
        </Box>

        <TextField
          label="متن نظر (اختیاری)"
          value={comment}
          onChange={(event) => {
            setComment(event.target.value);
            setFieldErrors((current) => ({ ...current, comment: '' }));
          }}
          multiline
          minRows={3}
          fullWidth
          disabled={submitting}
          error={Boolean(fieldErrors.comment)}
          helperText={
            fieldErrors.comment
              ? `${fieldErrors.comment} (${counter})`
              : `تعداد کاراکتر: ${counter}`
          }
          slotProps={{ htmlInput: { 'data-testid': 'review-comment' } }}
        />

        <Stack
          direction={{ xs: 'column', sm: 'row' }}
          spacing={1.5}
          sx={{ alignItems: { sm: 'center' } }}
        >
          <Button
            type="submit"
            variant="contained"
            startIcon={<SendIcon />}
            disabled={submitting}
          >
            {submitting ? 'در حال ثبت...' : 'ثبت نظر'}
          </Button>
          <Typography variant="caption" color="text.secondary">
            نظر شما بعد از تأیید مدیر به‌صورت عمومی نمایش داده می‌شود.
          </Typography>
        </Stack>
      </Stack>
    </Box>
  );
}

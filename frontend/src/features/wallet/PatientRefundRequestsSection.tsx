import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Divider,
  FormControl,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  TextField,
  Typography
} from '@mui/material';
import {
  AssignmentReturn as RefundIcon,
  Send as SendIcon
} from '@mui/icons-material';
import { refundService, type PatientRefundRequest } from '../../services/refundService';
import type { PaymentResponse } from '../../services/paymentService';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatPersianPlainNumber, normalizeDigits } from '../../utils/text';
import { formatDateTime, formatToman } from '../tickets/ticketLabels';
import {
  OPEN_REFUND_REQUEST_STATUSES,
  refundExecutionModeLabel,
  refundRequestStatusColor,
  refundRequestStatusLabel
} from '../../utils/refundStatus';

function newIdempotencyKey(): string {
  const cryptoApi = typeof globalThis !== 'undefined' ? globalThis.crypto : undefined;
  if (cryptoApi && typeof cryptoApi.randomUUID === 'function') {
    return `refund-${cryptoApi.randomUUID()}`;
  }
  return `refund-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

function validateRefundAmount(rawValue: string): { amount?: number; error?: string } {
  const normalized = normalizeDigits(rawValue).trim();
  if (!normalized) return { error: 'مبلغ درخواست استرداد را وارد کنید.' };
  if (!/^\d+(\.\d{1,2})?$/.test(normalized)) {
    return { error: 'مبلغ باید عددی مثبت و حداکثر با دو رقم اعشار باشد.' };
  }
  const amount = Number(normalized);
  if (!Number.isFinite(amount) || amount <= 0) {
    return { error: 'مبلغ درخواست استرداد باید بیشتر از صفر باشد.' };
  }
  return { amount };
}

export default function PatientRefundRequestsSection() {
  const [payments, setPayments] = useState<PaymentResponse[]>([]);
  const [requests, setRequests] = useState<PatientRefundRequest[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [selectedPaymentId, setSelectedPaymentId] = useState('');
  const [amountInput, setAmountInput] = useState('');
  const [reasonInput, setReasonInput] = useState('');
  const [formError, setFormError] = useState('');
  const [formSuccess, setFormSuccess] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const idempotencyKeyRef = useRef('');
  const submittingRef = useRef(false);
  const mountedRef = useRef(true);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const loadData = useCallback(async () => {
    setLoading(true);
    setLoadError('');
    try {
      const [eligiblePayments, requestsPage] = await Promise.all([
        refundService.listEligiblePayments(),
        refundService.listMyRequests({ page: 0, size: 20 })
      ]);
      if (!mountedRef.current) return;
      setPayments(eligiblePayments);
      setRequests(
        Array.isArray(requestsPage?.content) ? (requestsPage.content as PatientRefundRequest[]) : []
      );
    } catch (error: unknown) {
      if (!mountedRef.current) return;
      setLoadError(extractErrorMessage(error, 'خطا در دریافت اطلاعات درخواست‌های استرداد.'));
    } finally {
      if (mountedRef.current) setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  const openPaymentIds = useMemo(
    () =>
      new Set(
        requests
          .filter((request) => OPEN_REFUND_REQUEST_STATUSES.has(String(request.status)))
          .map((request) => request.paymentId)
      ),
    [requests]
  );

  const availablePayments = useMemo(
    () => payments.filter((payment) => !openPaymentIds.has(payment.id)),
    [payments, openPaymentIds]
  );

  const resetIdempotencyKey = () => {
    idempotencyKeyRef.current = '';
  };

  const handleSubmit = async (event: React.FormEvent) => {
    event.preventDefault();
    if (submittingRef.current) return;
    setFormError('');
    setFormSuccess('');

    const paymentId = Number(selectedPaymentId);
    if (!Number.isSafeInteger(paymentId) || paymentId <= 0) {
      setFormError('پرداخت نوبت موردنظر را انتخاب کنید.');
      return;
    }
    const amountValidation = validateRefundAmount(amountInput);
    if (amountValidation.error || amountValidation.amount === undefined) {
      setFormError(amountValidation.error || 'مبلغ درخواست استرداد نامعتبر است.');
      return;
    }
    const reason = reasonInput.trim();
    if (!reason) {
      setFormError('دلیل درخواست استرداد را بنویسید.');
      return;
    }
    if (reason.length > 500) {
      setFormError('دلیل درخواست استرداد حداکثر ۵۰۰ نویسه است.');
      return;
    }

    if (!idempotencyKeyRef.current) {
      idempotencyKeyRef.current = newIdempotencyKey();
    }
    submittingRef.current = true;
    setSubmitting(true);
    try {
      await refundService.create(
        paymentId,
        { amount: amountValidation.amount, reason },
        idempotencyKeyRef.current
      );
      if (!mountedRef.current) return;
      setFormSuccess('درخواست استرداد ثبت شد و در انتظار بررسی پشتیبانی است.');
      setSelectedPaymentId('');
      setAmountInput('');
      setReasonInput('');
      resetIdempotencyKey();
      await loadData();
    } catch (error: unknown) {
      if (!mountedRef.current) return;
      setFormError(extractErrorMessage(error, 'ثبت درخواست استرداد ناموفق بود.'));
    } finally {
      submittingRef.current = false;
      if (mountedRef.current) setSubmitting(false);
    }
  };

  return (
    <Card data-testid="patient-refund-requests-section">
      <CardContent>
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
          <RefundIcon color="primary" />
          <Typography variant="h6" sx={{ fontWeight: 700 }}>
            درخواست استرداد وجه
          </Typography>
        </Stack>

        {loading ? (
          <LoadingState message="در حال دریافت درخواست‌های استرداد..." />
        ) : loadError ? (
          <ErrorState message={loadError} onRetry={() => void loadData()} />
        ) : (
          <Stack spacing={2.5}>
            {formSuccess && (
              <Alert severity="success" role="status" onClose={() => setFormSuccess('')}>
                {formSuccess}
              </Alert>
            )}
            {formError && (
              <Alert severity="error" role="alert" onClose={() => setFormError('')}>
                {formError}
              </Alert>
            )}

            {availablePayments.length === 0 ? (
              <Alert severity="info">
                پرداخت نوبت تأییدشده‌ای برای ثبت درخواست استرداد جدید موجود نیست. اگر درخواست
                باز دارید، وضعیت آن در فهرست زیر نمایش داده می‌شود.
              </Alert>
            ) : (
              <Box
                component="form"
                onSubmit={handleSubmit}
                noValidate
                sx={{ display: 'flex', flexDirection: 'column', gap: 2 }}
              >
                <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                  ثبت درخواست جدید
                </Typography>
                <FormControl fullWidth size="small">
                  <InputLabel id="refund-payment-label">پرداخت نوبت</InputLabel>
                  <Select
                    labelId="refund-payment-label"
                    label="پرداخت نوبت"
                    value={selectedPaymentId}
                    onChange={(event) => {
                      setSelectedPaymentId(String(event.target.value));
                      setFormError('');
                      setFormSuccess('');
                      resetIdempotencyKey();
                    }}
                    disabled={submitting}
                  >
                    <MenuItem value="">انتخاب پرداخت</MenuItem>
                    {availablePayments.map((payment) => (
                      <MenuItem key={payment.id} value={String(payment.id)}>
                        پرداخت #{formatPersianPlainNumber(payment.id)}
                        {payment.appointmentId
                          ? ` — نوبت #${formatPersianPlainNumber(payment.appointmentId)}`
                          : ''}
                        {` — مبلغ ${formatToman(payment.amount)}`}
                      </MenuItem>
                    ))}
                  </Select>
                </FormControl>
                <TextField
                  label="مبلغ درخواستی (تومان)"
                  value={amountInput}
                  onChange={(event) => {
                    setAmountInput(event.target.value);
                    setFormError('');
                    setFormSuccess('');
                    resetIdempotencyKey();
                  }}
                  disabled={submitting}
                  fullWidth
                  slotProps={{ htmlInput: { inputMode: 'decimal', dir: 'ltr' } }}
                />
                <TextField
                  label="دلیل درخواست استرداد"
                  value={reasonInput}
                  onChange={(event) => {
                    setReasonInput(event.target.value);
                    setFormError('');
                    setFormSuccess('');
                    resetIdempotencyKey();
                  }}
                  disabled={submitting}
                  fullWidth
                  multiline
                  minRows={2}
                  slotProps={{ htmlInput: { maxLength: 500 } }}
                />
                <Box>
                  <Button
                    type="submit"
                    variant="contained"
                    startIcon={<SendIcon />}
                    disabled={submitting}
                  >
                    {submitting ? 'در حال ثبت...' : 'ثبت درخواست استرداد'}
                  </Button>
                </Box>
                <Typography variant="caption" color="text.secondary">
                  مبلغ درخواستی توسط سرور بر اساس مبلغ وصول‌شده و بازپرداخت‌های قبلی بررسی می‌شود.
                  ثبت درخواست به معنی انجام فوری بازپرداخت نیست و پس از تأیید پشتیبانی پردازش
                  می‌شود.
                </Typography>
              </Box>
            )}

            <Divider flexItem />

            <Stack spacing={1}>
              <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                درخواست‌های من
              </Typography>
              {requests.length === 0 ? (
                <EmptyState
                  title="هنوز درخواست استردادی ثبت نشده است"
                  description="پس از ثبت درخواست، وضعیت بررسی و پردازش آن اینجا نمایش داده می‌شود."
                />
              ) : (
                <Stack divider={<Divider flexItem />} spacing={1.5}>
                  {requests.map((request) => (
                    <Box
                      key={request.id}
                      data-testid={`patient-refund-request-${request.id}`}
                      sx={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        alignItems: 'flex-start',
                        gap: 2,
                        flexWrap: 'wrap'
                      }}
                    >
                      <Box>
                        <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                          درخواست #{formatPersianPlainNumber(request.id)} —{' '}
                          {formatToman(request.amount)}
                        </Typography>
                        <Typography variant="caption" color="text.secondary" component="div">
                          پرداخت #{formatPersianPlainNumber(request.paymentId)}
                          {request.appointmentId
                            ? ` — نوبت #${formatPersianPlainNumber(request.appointmentId)}`
                            : ''}
                          {` — ${formatDateTime(request.createdAt)}`}
                        </Typography>
                        <Typography variant="caption" color="text.secondary" component="div">
                          دلیل: {request.reason}
                        </Typography>
                        {request.executionMode && (
                          <Typography variant="caption" color="text.secondary" component="div">
                            روش پردازش: {refundExecutionModeLabel(request.executionMode)}
                          </Typography>
                        )}
                        {request.decisionReason && (
                          <Typography variant="caption" color="text.secondary" component="div">
                            پاسخ پشتیبانی: {request.decisionReason}
                          </Typography>
                        )}
                        {request.statusMessage && (
                          <Typography variant="caption" color="text.secondary" component="div">
                            {request.statusMessage}
                          </Typography>
                        )}
                      </Box>
                      <Chip
                        size="small"
                        label={refundRequestStatusLabel(request.status)}
                        color={refundRequestStatusColor(request.status)}
                      />
                    </Box>
                  ))}
                </Stack>
              )}
            </Stack>
          </Stack>
        )}
      </CardContent>
    </Card>
  );
}

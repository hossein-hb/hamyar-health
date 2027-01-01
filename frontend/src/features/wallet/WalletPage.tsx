import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Divider,
  Stack,
  TextField,
  Typography
} from '@mui/material';
import {
  AccountBalanceWallet as WalletIcon,
  Add as AddIcon,
  ArrowForward as BackIcon,
  ReceiptLong as ReceiptIcon
} from '@mui/icons-material';
import {
  walletService,
  type WalletResponse,
  type WalletTransactionItem
} from '../../services/walletService';
import {
  paymentService,
  type PatientFinancialTransaction
} from '../../services/paymentService';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import SimplePagination from '../../components/common/SimplePagination';
import { extractErrorMessage } from '../../utils/errorUtils';
import {
  formatDateTime,
  formatToman,
  walletTransactionTypeLabel
} from '../tickets/ticketLabels';
import { currencyLabel, paymentStatusLabel } from '../appointments/appointmentLabels';

interface WalletPageProps {
  returnAppointmentId?: number;
  onNavigate?: (screenId: string, params?: Record<string, unknown>) => void;
}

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

function validateTopUpAmount(rawValue: string): { amount?: number; error?: string } {
  const normalized = normalizeDigits(rawValue).trim();
  if (!normalized) return { error: 'مبلغ شارژ را وارد کنید.' };
  if (!/^\d+$/.test(normalized)) return { error: 'مبلغ شارژ باید عدد صحیح تومان باشد.' };
  const amount = Number(normalized);
  if (!Number.isSafeInteger(amount) || amount <= 0) {
    return { error: 'مبلغ شارژ باید بزرگ‌تر از صفر باشد.' };
  }
  return { amount };
}

export default function WalletPage({ returnAppointmentId, onNavigate }: WalletPageProps) {
  const [wallet, setWallet] = useState<WalletResponse | null>(null);
  const [transactions, setTransactions] = useState<WalletTransactionItem[]>([]);
  const [transactionsPage, setTransactionsPage] = useState(0);
  const [transactionsTotalPages, setTransactionsTotalPages] = useState(0);
  const [financialHistory, setFinancialHistory] = useState<PatientFinancialTransaction[]>([]);
  const [historyPage, setHistoryPage] = useState(0);
  const [historyTotalPages, setHistoryTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [amountInput, setAmountInput] = useState('');
  const [toppingUp, setToppingUp] = useState(false);
  const [topUpError, setTopUpError] = useState('');
  const [topUpSuccess, setTopUpSuccess] = useState('');
  const toppingUpRef = useRef(false);
  const mountedRef = useRef(true);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const loadData = useCallback(async (options: { silent?: boolean } = {}): Promise<boolean> => {
    if (!options.silent) {
      setLoading(true);
      setError('');
    }
    try {
      const [walletData, transactionPage, historyResult] = await Promise.all([
        walletService.getWallet(),
        walletService.listTransactions({ page: transactionsPage, size: 20 }),
        paymentService.listPatientTransactions({ page: historyPage, size: 20 }).catch(() => null)
      ]);
      if (!mountedRef.current) return false;
      setWallet(walletData);
      setTransactions(transactionPage?.content || []);
      setTransactionsTotalPages(transactionPage?.totalPages || 0);
      setFinancialHistory(historyResult?.content || []);
      // The service return type narrows the envelope to `content`; the backend sends totalPages.
      setHistoryTotalPages((historyResult as { totalPages?: number } | null)?.totalPages || 0);
      return true;
    } catch (err: unknown) {
      if (!mountedRef.current) return false;
      if (!options.silent) {
        setError(extractErrorMessage(err, 'خطا در دریافت اطلاعات کیف پول.'));
      }
      return false;
    } finally {
      if (!options.silent && mountedRef.current) setLoading(false);
    }
  }, [transactionsPage, historyPage]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  const handleTopUp = async (event: React.FormEvent) => {
    event.preventDefault();
    if (toppingUpRef.current) return;
    setTopUpError('');
    setTopUpSuccess('');
    const validation = validateTopUpAmount(amountInput);
    if (validation.error || validation.amount === undefined) {
      setTopUpError(validation.error || 'مبلغ شارژ نامعتبر است.');
      return;
    }

    toppingUpRef.current = true;
    setToppingUp(true);
    try {
      const initiated = await walletService.topUp(validation.amount);
      if (!initiated?.gatewayUrl || !initiated?.paymentId) {
        throw new Error('نشانی تکمیل شارژ از سرور دریافت نشد.');
      }
      await walletService.completeTopUp(initiated);
      const refreshed = await loadData({ silent: true });
      if (!mountedRef.current) return;
      if (!refreshed) {
        throw new Error('اطلاعات کیف پول پس از شارژ به‌روزرسانی نشد. لطفاً دوباره تلاش کنید.');
      }
      setTopUpSuccess('کیف پول با موفقیت شارژ شد.');
      setAmountInput('');
    } catch (err: unknown) {
      if (!mountedRef.current) return;
      setTopUpError(extractErrorMessage(err, 'خطا در شارژ کیف پول.'));
    } finally {
      toppingUpRef.current = false;
      if (mountedRef.current) setToppingUp(false);
    }
  };

  const goBackToAppointment = () => {
    if (!returnAppointmentId) return;
    onNavigate?.('appointment-detail', { id: returnAppointmentId });
  };

  return (
    <Stack spacing={3} sx={{ width: '100%' }}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
          کیف پول من
        </Typography>
        <Typography variant="body2" color="text.secondary">
          مشاهده موجودی، شارژ کیف پول و تراکنش‌های اخیر
        </Typography>
      </Box>

      {returnAppointmentId && (
        <Alert
          severity="info"
          action={
            <Button
              color="inherit"
              size="small"
              startIcon={<BackIcon />}
              onClick={goBackToAppointment}
            >
              بازگشت به نوبت
            </Button>
          }
        >
          پس از شارژ کیف پول می‌توانید به نوبت شماره {returnAppointmentId.toLocaleString('fa-IR')}{' '}
          بازگردید و پرداخت را کامل کنید.
        </Alert>
      )}

      {loading ? (
        <LoadingState message="در حال دریافت اطلاعات کیف پول..." />
      ) : error && !wallet ? (
        <ErrorState message={error} onRetry={() => void loadData()} />
      ) : wallet ? (
        <>
          <Card>
            <CardContent>
              <Stack
                direction={{ xs: 'column', sm: 'row' }}
                spacing={2}
                sx={{ alignItems: { sm: 'center' }, justifyContent: 'space-between' }}
              >
                <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
                  <WalletIcon color="primary" fontSize="large" />
                  <Box>
                    <Typography variant="subtitle2" color="text.secondary">
                      موجودی فعلی کیف پول
                    </Typography>
                    <Typography variant="h5" data-testid="wallet-balance" sx={{ fontWeight: 800 }}>
                      {formatToman(wallet.balance)}
                    </Typography>
                    {wallet.currency && (
                      <Typography variant="caption" color="text.secondary">
                        واحد پول: {currencyLabel(wallet.currency)}
                      </Typography>
                    )}
                  </Box>
                </Stack>
              </Stack>
            </CardContent>
          </Card>

          <Card>
            <CardContent>
              <Box
                component="form"
                onSubmit={handleTopUp}
                noValidate
                sx={{ display: 'flex', flexDirection: 'column', gap: 2 }}
              >
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                  <AddIcon color="primary" />
                  <Typography variant="h6" sx={{ fontWeight: 700 }}>
                    شارژ کیف پول
                  </Typography>
                </Stack>
                {topUpError && (
                  <Alert severity="error" role="alert" onClose={() => setTopUpError('')}>
                    {topUpError}
                  </Alert>
                )}
                {topUpSuccess && (
                  <Alert severity="success" role="status" onClose={() => setTopUpSuccess('')}>
                    {topUpSuccess}
                  </Alert>
                )}
                <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
                  <TextField
                    label="مبلغ شارژ (تومان)"
                    value={amountInput}
                    onChange={(event) => {
                      setAmountInput(event.target.value);
                      setTopUpError('');
                      setTopUpSuccess('');
                    }}
                    disabled={toppingUp}
                    fullWidth
                    slotProps={{ htmlInput: { inputMode: 'numeric', dir: 'ltr' } }}
                  />
                  <Button
                    type="submit"
                    variant="contained"
                    disabled={toppingUp}
                    sx={{ minWidth: 160 }}
                  >
                    {toppingUp ? 'در حال شارژ...' : 'شارژ کیف پول'}
                  </Button>
                </Stack>
                <Typography variant="caption" color="text.secondary">
                  مبلغ را به عدد صحیح تومان وارد کنید. موجودی پس از تأیید تراکنش توسط سرور
                  به‌روزرسانی می‌شود.
                </Typography>
              </Box>
            </CardContent>
          </Card>

          <Card>
            <CardContent>
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
                <ReceiptIcon color="primary" />
                <Typography variant="h6" sx={{ fontWeight: 700 }}>
                  تراکنش‌های نوبت و بازپرداخت
                </Typography>
              </Stack>
              {financialHistory.length === 0 ? (
                <EmptyState title="تراکنش نوبت یا بازپرداختی ثبت نشده است" />
              ) : (
                <Stack divider={<Divider flexItem />} spacing={1.5}>
                  {financialHistory.map((entry) => {
                    const isRefund = entry.entryType === 'APPOINTMENT_REFUND';
                    const refundSucceeded = entry.status === 'SUCCEEDED';
                    const refundPending =
                      entry.status === 'PENDING' || entry.status === 'PROCESSING';
                    return (
                      <Box
                        key={`${entry.entryType}-${entry.id}`}
                        data-testid={`financial-entry-${entry.entryType}-${entry.id}`}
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
                            {isRefund ? 'بازپرداخت لغو نوبت' : 'پرداخت نوبت'} —{' '}
                            {formatToman(entry.amount)}
                            {isRefund && refundPending ? ' (در انتظار تکمیل)' : ''}
                          </Typography>
                          <Typography variant="caption" color="text.secondary" component="div">
                            {isRefund
                              ? refundSucceeded
                                ? 'وضعیت بازپرداخت: تکمیل‌شده'
                                : entry.status === 'FAILED' || entry.status === 'EXHAUSTED'
                                ? 'وضعیت بازپرداخت: ناموفق'
                                : 'وضعیت بازپرداخت: در انتظار پردازش'
                              : `وضعیت پرداخت: ${paymentStatusLabel(entry.status)}`}
                            {isRefund && entry.refundDestination
                              ? ` — مقصد بازپرداخت: ${
                                  entry.refundDestination === 'WALLET'
                                    ? 'کیف پول'
                                    : 'درگاه بانکی'
                                }`
                              : ''}
                          </Typography>
                          {isRefund && entry.cancellationPenaltyAmount !== null &&
                            entry.cancellationPenaltyAmount !== undefined && (
                              <Typography variant="caption" color="text.secondary" component="div">
                                جریمه لغو (نگه‌داشته‌شده): {formatToman(entry.cancellationPenaltyAmount)}
                                {' — '}
                                مبلغ بازپرداخت: {formatToman(entry.amount)}
                              </Typography>
                            )}
                          {!isRefund && entry.doctorAllocationAmount !== null &&
                            entry.doctorAllocationAmount !== undefined && (
                              <Typography variant="caption" color="text.secondary" component="div">
                                سهم خالص پزشک: {formatToman(entry.doctorAllocationAmount)} — کارمزد پلتفرم:{' '}
                                {formatToman(entry.hamyarCommissionAmount)}
                              </Typography>
                            )}
                          {entry.statusMessage && (
                            <Typography variant="caption" color="text.secondary" component="div">
                              {entry.statusMessage}
                            </Typography>
                          )}
                          <Typography variant="caption" color="text.secondary" component="div">
                            {formatDateTime(entry.createdAt)}
                          </Typography>
                        </Box>
                      </Box>
                    );
                  })}
                </Stack>
              )}
              <SimplePagination
                page={historyPage}
                totalPages={historyTotalPages}
                onChange={setHistoryPage}
                disabled={loading}
                ariaLabel="صفحه‌بندی تراکنش‌های نوبت و بازپرداخت"
              />
            </CardContent>
          </Card>

          <Card>
            <CardContent>
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
                <ReceiptIcon color="primary" />
                <Typography variant="h6" sx={{ fontWeight: 700 }}>
                  تراکنش‌های اخیر کیف پول
                </Typography>
              </Stack>
              {transactions.length === 0 ? (
                <EmptyState title="تراکنشی ثبت نشده است" />
              ) : (
                <Stack divider={<Divider flexItem />} spacing={1.5}>
                  {transactions.map((transaction) => (
                    <Box
                      key={transaction.id}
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
                          {walletTransactionTypeLabel(transaction.type)} —{' '}
                          {formatToman(transaction.amount)}
                        </Typography>
                        <Typography variant="caption" color="text.secondary" component="div">
                          {formatDateTime(transaction.createdAt)} — موجودی پس از تراکنش:{' '}
                          {formatToman(transaction.balanceAfter)}
                        </Typography>
                        {transaction.description && (
                          <Typography variant="caption" color="text.secondary" component="div">
                            {transaction.description}
                          </Typography>
                        )}
                      </Box>
                    </Box>
                  ))}
                </Stack>
              )}
              <SimplePagination
                page={transactionsPage}
                totalPages={transactionsTotalPages}
                onChange={setTransactionsPage}
                disabled={loading}
                ariaLabel="صفحه‌بندی تراکنش‌های کیف پول"
              />
            </CardContent>
          </Card>
        </>
      ) : null}
    </Stack>
  );
}

import React, { useCallback, useEffect, useState } from 'react';
import {
  Box,
  Card,
  CardContent,
  Chip,
  Divider,
  Grid,
  Stack,
  Typography
} from '@mui/material';
import {
  AccountBalanceWallet as WalletIcon,
  ReceiptLong as ReceiptIcon,
  WarningAmber as DebtIcon
} from '@mui/icons-material';
import DashboardHero from '../../components/common/DashboardHero';
import SimplePagination from '../../components/common/SimplePagination';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import {
  doctorWalletService,
  type DoctorWallet,
  type DoctorWalletTransaction
} from '../../services/doctorWalletService';
import { extractErrorMessage } from '../../utils/errorUtils';
import {
  doctorTransactionTypeLabel,
  formatDateTime,
  formatToman
} from '../tickets/ticketLabels';

const PAGE_SIZE = 20;

const DIRECTION_LABELS: Record<string, string> = {
  CREDIT: 'افزایش موجودی',
  DEBIT: 'کاهش موجودی',
  DEBT_INCREASE: 'افزایش بدهی',
  DEBT_DECREASE: 'کاهش بدهی'
};

const REFERENCE_LABELS: Record<string, string> = {
  PAYMENT: 'پرداخت',
  APPOINTMENT: 'نوبت',
  REFUND: 'بازپرداخت',
  WITHDRAWAL: 'برداشت',
  CANCELLATION: 'لغو نوبت'
};

function directionColor(direction: string): 'success' | 'error' | 'warning' | 'default' {
  if (direction === 'CREDIT') return 'success';
  if (direction === 'DEBIT') return 'error';
  if (direction === 'DEBT_INCREASE') return 'warning';
  return 'default';
}

function statusLabel(status?: string | null): string {
  if (!status) return '—';
  if (status === 'COMPLETED') return 'تکمیل‌شده';
  return status;
}

function referenceText(entry: DoctorWalletTransaction): string {
  if (!entry.referenceType) return '—';
  const label = REFERENCE_LABELS[entry.referenceType] || entry.referenceType;
  return entry.referenceId ? `${label} #${entry.referenceId}` : label;
}

export default function DoctorWalletPage() {
  const [wallet, setWallet] = useState<DoctorWallet | null>(null);
  const [transactions, setTransactions] = useState<DoctorWalletTransaction[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [walletData, transactionPage] = await Promise.all([
        doctorWalletService.getWallet(),
        doctorWalletService.listTransactions({ page, size: PAGE_SIZE })
      ]);
      setWallet(walletData || null);
      setTransactions(Array.isArray(transactionPage?.content) ? transactionPage.content : []);
      setTotalPages(transactionPage?.totalPages ?? 0);
      setTotalElements(transactionPage?.totalElements ?? 0);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در دریافت اطلاعات کیف پول پزشک.'));
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  return (
    <Stack spacing={3} sx={{ width: '100%' }}>
      <DashboardHero
        title="کیف پول پزشک"
        subtitle="مشاهده موجودی و تاریخچه تراکنش‌های کیف پول اختصاصی شما"
        icon={<WalletIcon />}
        gradient="linear-gradient(135deg, #115E59 0%, #0F766E 50%, #1D4ED8 100%)"
      />

      {loading && !wallet ? (
        <LoadingState message="در حال دریافت اطلاعات کیف پول پزشک..." />
      ) : error && !wallet ? (
        <ErrorState message={error} onRetry={loadData} />
      ) : wallet ? (
        <>
          <Grid container spacing={2}>
            <Grid size={{ xs: 12, md: 6 }}>
              <Card
                sx={{
                  height: '100%',
                  background: 'linear-gradient(135deg, rgba(15,118,110,.08), rgba(29,78,216,.06))'
                }}
              >
                <CardContent>
                  <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
                    <WalletIcon color="primary" fontSize="large" />
                    <Box>
                      <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                        موجودی فعلی کیف پول
                      </Typography>
                      <Typography
                        variant="h4"
                        data-testid="doctor-wallet-balance"
                        sx={{ fontWeight: 800 }}
                      >
                        {formatToman(wallet.balance)}
                      </Typography>
                      <Typography variant="caption" color="text.secondary">
                        واحد پول: {wallet.currency === 'IRT' ? 'تومان (IRT)' : wallet.currency}
                      </Typography>
                    </Box>
                  </Stack>
                </CardContent>
              </Card>
            </Grid>
            <Grid size={{ xs: 12, md: 6 }}>
              <Card sx={{ height: '100%' }}>
                <CardContent>
                  <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
                    <DebtIcon color="warning" fontSize="large" />
                    <Box>
                      <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                        بدهی مالی ثبت‌شده
                      </Typography>
                      <Typography
                        variant="h4"
                        data-testid="doctor-wallet-debt"
                        sx={{ fontWeight: 800 }}
                      >
                        {formatToman(wallet.outstandingDebt)}
                      </Typography>
                      <Typography variant="caption" color="text.secondary">
                        بدهی از موجودی کیف پول جدا نگه داشته می‌شود.
                      </Typography>
                    </Box>
                  </Stack>
                </CardContent>
              </Card>
            </Grid>
          </Grid>

          <Card>
            <CardContent>
              <Stack
                direction="row"
                sx={{ alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: 1 }}
              >
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                  <ReceiptIcon color="primary" />
                  <Typography variant="h6" sx={{ fontWeight: 700 }}>
                    تاریخچه تراکنش‌های کیف پول
                  </Typography>
                </Stack>
                <Chip
                  size="small"
                  variant="outlined"
                  color="primary"
                  label={`${totalElements.toLocaleString('fa-IR')} تراکنش`}
                />
              </Stack>
              <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 1 }}>
                موجودی فقط توسط مسیرهای مالی تأییدشده سرور تغییر می‌کند. تراکنش‌های ثبت‌شده در این
                دفتر نهایی و غیرقابل‌ویرایش هستند.
              </Typography>

              {error && (
                <Box sx={{ mt: 2 }}>
                  <ErrorState message={error} onRetry={loadData} />
                </Box>
              )}

              {loading ? (
                <LoadingState />
              ) : transactions.length === 0 ? (
                <Box sx={{ mt: 2 }}>
                  <EmptyState title="تراکنشی در کیف پول شما ثبت نشده است" />
                </Box>
              ) : (
                <Stack divider={<Divider flexItem />} spacing={1.5} sx={{ mt: 2 }}>
                  {transactions.map((entry) => (
                    <Box
                      key={entry.id}
                      data-testid={`doctor-wallet-transaction-${entry.id}`}
                      sx={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        alignItems: 'flex-start',
                        gap: 2,
                        flexWrap: 'wrap',
                        py: 0.5
                      }}
                    >
                      <Box sx={{ minWidth: 0 }}>
                        <Stack
                          direction="row"
                          spacing={1}
                          sx={{ alignItems: 'center', flexWrap: 'wrap', gap: 0.5 }}
                        >
                          <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                            {doctorTransactionTypeLabel(entry.transactionType)} —{' '}
                            {formatToman(entry.amount)}
                          </Typography>
                          <Chip
                            size="small"
                            color={directionColor(entry.direction)}
                            label={DIRECTION_LABELS[entry.direction] || entry.direction}
                          />
                          <Chip
                            size="small"
                            variant="outlined"
                            label={statusLabel(entry.status)}
                          />
                        </Stack>
                        <Typography variant="caption" color="text.secondary" component="div">
                          موجودی پس از تراکنش: {formatToman(entry.balanceAfter)} — بدهی پس از
                          تراکنش: {formatToman(entry.outstandingDebtAfter)}
                        </Typography>
                        <Typography variant="caption" color="text.secondary" component="div">
                          {formatDateTime(entry.createdAt)}
                          {entry.referenceType ? ` — مرجع: ${referenceText(entry)}` : ''}
                        </Typography>
                      </Box>
                    </Box>
                  ))}
                </Stack>
              )}

              <SimplePagination
                page={page}
                totalPages={totalPages}
                onChange={setPage}
                disabled={loading}
                ariaLabel="صفحه‌بندی تراکنش‌های کیف پول پزشک"
              />
            </CardContent>
          </Card>
        </>
      ) : null}
    </Stack>
  );
}

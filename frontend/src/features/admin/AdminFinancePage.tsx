import React, { useCallback, useEffect, useState } from 'react';
import {
  Box,
  Card,
  CardContent,
  Chip,
  Grid,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography
} from '@mui/material';
import {
  AccountBalance as FinanceIcon,
  ArrowUpward as CreditIcon,
  ArrowDownward as DebitIcon,
  Savings as BalanceIcon
} from '@mui/icons-material';
import DashboardHero from '../../components/common/DashboardHero';
import SimplePagination from '../../components/common/SimplePagination';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import {
  DoctorLedgerEntry,
  financialService,
  PlatformFinancialSummary
} from '../../services/financialService';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatDateTime, formatToman } from '../tickets/ticketLabels';
import { formatPersianPlainNumber } from '../../utils/text';

const PAGE_SIZE = 10;

const TRANSACTION_LABELS: Record<string, string> = {
  APPOINTMENT_COMMISSION: 'کارمزد نوبت',
  CANCELLATION_PENALTY: 'جریمه لغو نوبت',
  DOCTOR_CANCELLATION_PENALTY: 'جریمه لغو پزشک',
  REFUND_REVERSAL: 'برگشت بازپرداخت',
  COMMISSION_REVERSAL: 'برگشت کارمزد',
  APPOINTMENT_EARNING: 'درآمد نوبت',
  CANCELLATION_COMPENSATION: 'غرامت لغو نوبت',
  DEBT_CREATED: 'ثبت بدهی',
  DEBT_REPAID: 'بازپرداخت بدهی',
  EARNING_REVERSAL: 'برگشت درآمد',
  WITHDRAWAL: 'برداشت'
};

const REFERENCE_LABELS: Record<string, string> = {
  PAYMENT: 'پرداخت',
  APPOINTMENT: 'نوبت',
  REFUND: 'بازپرداخت',
  WITHDRAWAL: 'برداشت',
  CANCELLATION: 'لغو نوبت'
};

function transactionLabel(type?: string | null): string {
  if (!type) return '—';
  return TRANSACTION_LABELS[type.toUpperCase()] || type;
}

function referenceLabel(type?: string | null): string {
  if (!type) return '—';
  return REFERENCE_LABELS[type.toUpperCase()] || type;
}

function executionModeLabel(mode?: string | null): string {
  if (!mode) return '';
  if (mode.toUpperCase() === 'SIMULATED') return 'حالت شبیه‌سازی‌شده';
  return mode;
}

function isCredit(entry: DoctorLedgerEntry): boolean {
  return Number(entry.amount) >= 0;
}

export default function AdminFinancePage() {
  const [summary, setSummary] = useState<PlatformFinancialSummary | null>(null);
  const [summaryError, setSummaryError] = useState('');
  const [entries, setEntries] = useState<DoctorLedgerEntry[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadSummary = useCallback(async () => {
    setSummaryError('');
    try {
      const data = await financialService.getPlatformSummary();
      setSummary(data || null);
    } catch (err: unknown) {
      setSummaryError(extractErrorMessage(err, 'خطا در بارگذاری خلاصه مالی پلتفرم.'));
    }
  }, []);

  const loadLedger = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await financialService.listPlatformLedger({ page, size: PAGE_SIZE });
      setEntries(Array.isArray(res?.content) ? res.content : []);
      setTotalPages(res?.totalPages ?? 0);
      setTotalElements(res?.totalElements ?? 0);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در بارگذاری دفتر مالی پلتفرم.'));
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    loadSummary();
  }, [loadSummary]);

  useEffect(() => {
    loadLedger();
  }, [loadLedger]);

  const creditCount = entries.filter(isCredit).length;
  const debitCount = entries.length - creditCount;

  return (
    <Stack spacing={3}>
      <DashboardHero
        title="مالی پلتفرم"
        subtitle="مشاهده موجودی حسابداری شبیه‌سازی‌شده سامانه و دفتر تراکنش‌های آن"
        icon={<FinanceIcon />}
        gradient="linear-gradient(135deg, #115E59 0%, #0F766E 50%, #D97706 100%)"
      />

      {summaryError && <ErrorState message={summaryError} onRetry={loadSummary} />}

      <Grid container spacing={2}>
        <Grid size={{ xs: 12, md: 4 }}>
          <Card
            sx={{
              height: '100%',
              background: 'linear-gradient(135deg, rgba(15,118,110,.08), rgba(29,78,216,.06))'
            }}
          >
            <CardContent>
              <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
                <BalanceIcon color="primary" fontSize="large" />
                <Box>
                  <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                    موجودی حساب پلتفرم
                  </Typography>
                  <Typography variant="h4" sx={{ fontWeight: 800 }}>
                    {summary ? formatToman(summary.balance) : '—'}
                  </Typography>
                </Box>
              </Stack>
              {summary?.executionMode && (
                <Chip
                  size="small"
                  label={executionModeLabel(summary.executionMode)}
                  color="info"
                  sx={{ mt: 1.5 }}
                />
              )}
            </CardContent>
          </Card>
        </Grid>
        <Grid size={{ xs: 6, md: 4 }}>
          <Card sx={{ height: '100%' }}>
            <CardContent sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
              <CreditIcon color="success" />
              <Box>
                <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                  تراکنش‌های افزایشی این صفحه
                </Typography>
                <Typography variant="h5" sx={{ fontWeight: 800 }}>
                  {formatPersianPlainNumber(creditCount)}
                </Typography>
              </Box>
            </CardContent>
          </Card>
        </Grid>
        <Grid size={{ xs: 6, md: 4 }}>
          <Card sx={{ height: '100%' }}>
            <CardContent sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
              <DebitIcon color="error" />
              <Box>
                <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                  تراکنش‌های کاهشی این صفحه
                </Typography>
                <Typography variant="h5" sx={{ fontWeight: 800 }}>
                  {formatPersianPlainNumber(debitCount)}
                </Typography>
              </Box>
            </CardContent>
          </Card>
        </Grid>
      </Grid>

      <Card>
        <CardContent>
          <Stack spacing={2}>
            <Stack
              direction="row"
              sx={{ alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: 1 }}
            >
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                دفتر تراکنش‌های پلتفرم
              </Typography>
              <Chip
                size="small"
                label={`${formatPersianPlainNumber(totalElements)} تراکنش`}
                color="primary"
                variant="outlined"
              />
            </Stack>

            {error && <ErrorState message={error} onRetry={loadLedger} />}
            {loading ? (
              <LoadingState />
            ) : entries.length === 0 ? (
              <EmptyState title="تراکنشی در دفتر پلتفرم ثبت نشده است" />
            ) : (
              <>
                <TableContainer>
                  <Table size="small" aria-label="دفتر مالی پلتفرم">
                    <TableHead>
                      <TableRow>
                        <TableCell>شناسه</TableCell>
                        <TableCell>نوع تراکنش</TableCell>
                        <TableCell>مبلغ</TableCell>
                        <TableCell>موجودی پس از تراکنش</TableCell>
                        <TableCell>مرجع</TableCell>
                        <TableCell>تاریخ</TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {entries.map((entry) => {
                        const credit = isCredit(entry);
                        return (
                          <TableRow key={entry.id} hover>
                            <TableCell>#{formatPersianPlainNumber(entry.id)}</TableCell>
                            <TableCell>
                              <Chip
                                size="small"
                                variant="outlined"
                                color={credit ? 'success' : 'error'}
                                label={transactionLabel(entry.transactionType)}
                              />
                            </TableCell>
                            <TableCell
                              sx={{ fontWeight: 700, color: credit ? 'success.dark' : 'error.dark' }}
                            >
                              {formatToman(entry.amount)}
                            </TableCell>
                            <TableCell>{formatToman(entry.balanceAfter)}</TableCell>
                            <TableCell>
                              {entry.referenceType
                                ? `${referenceLabel(entry.referenceType)}${
                                    entry.referenceId ? ` #${formatPersianPlainNumber(entry.referenceId)}` : ''
                                  }`
                                : '—'}
                            </TableCell>
                            <TableCell>{formatDateTime(entry.createdAt)}</TableCell>
                          </TableRow>
                        );
                      })}
                    </TableBody>
                  </Table>
                </TableContainer>
                <SimplePagination
                  page={page}
                  totalPages={totalPages}
                  onChange={setPage}
                  disabled={loading}
                  ariaLabel="صفحه‌بندی دفتر مالی پلتفرم"
                />
              </>
            )}
          </Stack>
        </CardContent>
      </Card>
    </Stack>
  );
}

import React, { useCallback, useEffect, useState } from 'react';
import {
  Box,
  Button,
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
  ArrowDownward as DebitIcon,
  ArrowUpward as CreditIcon,
  FilterAltOff as ClearFilterIcon,
  Payments as IncomingIcon,
  Savings as BalanceIcon,
  TrendingUp as RevenueIcon,
  Undo as RefundIcon
} from '@mui/icons-material';
import DashboardHero from '../../components/common/DashboardHero';
import JalaliDatePicker from '../../components/common/JalaliDatePicker';
import SimplePagination from '../../components/common/SimplePagination';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import {
  DoctorLedgerEntry,
  financialService,
  PlatformFinanceRangeParams,
  PlatformFinancialSummary
} from '../../services/financialService';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatDateTime, formatToman } from '../tickets/ticketLabels';
import { formatPersianPlainNumber } from '../../utils/text';
import { addDaysToDateKey, todayDateKey } from '../../utils/jalali';

const PAGE_SIZE = 10;
const TEHRAN_OFFSET = '+03:30';
const REVERSAL_TYPES = new Set(['REFUND_REVERSAL', 'COMMISSION_REVERSAL']);

interface FinanceFilters {
  from: string;
  to: string;
  page: number;
}

const DEFAULT_FILTERS: FinanceFilters = {
  from: '',
  to: '',
  page: 0
};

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

/** Platform ledger rows store positive amounts; reversal types reduce revenue and balance. */
function isCredit(entry: DoctorLedgerEntry): boolean {
  return !REVERSAL_TYPES.has(String(entry.transactionType || '').toUpperCase());
}

function signedAmount(entry: DoctorLedgerEntry): number | string {
  const value = Number(entry.amount);
  if (!Number.isFinite(value)) return entry.amount;
  return isCredit(entry) ? Math.abs(value) : -Math.abs(value);
}

/** Start of a Tehran calendar day as an ISO UTC instant. */
function dayStartIso(dayKey: string): string | undefined {
  if (!dayKey) return undefined;
  const date = new Date(`${dayKey}T00:00:00${TEHRAN_OFFSET}`);
  return Number.isNaN(date.getTime()) ? undefined : date.toISOString();
}

/** Start of the next Tehran calendar day: the exclusive upper bound of `dayKey`. */
function dayEndExclusiveIso(dayKey: string): string | undefined {
  if (!dayKey) return undefined;
  const date = new Date(`${dayKey}T00:00:00${TEHRAN_OFFSET}`);
  if (Number.isNaN(date.getTime())) return undefined;
  return new Date(date.getTime() + 24 * 60 * 60 * 1000).toISOString();
}

function rangeParams(filters: Pick<FinanceFilters, 'from' | 'to'>): PlatformFinanceRangeParams {
  const params: PlatformFinanceRangeParams = {};
  const from = dayStartIso(filters.from);
  if (from) params.from = from;
  const to = dayEndExclusiveIso(filters.to);
  if (to) params.to = to;
  return params;
}

export default function AdminFinancePage() {
  const [filters, setFilters] = useState<FinanceFilters>(DEFAULT_FILTERS);
  const [summary, setSummary] = useState<PlatformFinancialSummary | null>(null);
  const [summaryLoading, setSummaryLoading] = useState(true);
  const [summaryError, setSummaryError] = useState('');
  const [entries, setEntries] = useState<DoctorLedgerEntry[]>([]);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadSummary = useCallback(async () => {
    setSummaryLoading(true);
    setSummaryError('');
    try {
      const data = await financialService.getPlatformSummary(
        rangeParams({ from: filters.from, to: filters.to })
      );
      setSummary(data && !Array.isArray(data) ? data : null);
    } catch (err: unknown) {
      setSummaryError(extractErrorMessage(err, 'خطا در بارگذاری خلاصه مالی پلتفرم.'));
    } finally {
      setSummaryLoading(false);
    }
  }, [filters.from, filters.to]);

  const loadLedger = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await financialService.listPlatformLedger({
        ...rangeParams({ from: filters.from, to: filters.to }),
        page: filters.page,
        size: PAGE_SIZE
      });
      setEntries(Array.isArray(res?.content) ? res.content : []);
      setTotalPages(res?.totalPages ?? 0);
      setTotalElements(res?.totalElements ?? 0);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در بارگذاری دفتر مالی پلتفرم.'));
    } finally {
      setLoading(false);
    }
  }, [filters]);

  useEffect(() => {
    loadSummary();
  }, [loadSummary]);

  useEffect(() => {
    loadLedger();
  }, [loadLedger]);

  const updateFilters = (patch: Partial<FinanceFilters>) => {
    setFilters((previous) => ({
      ...previous,
      ...patch,
      page: patch.page !== undefined ? patch.page : 0
    }));
  };

  const applyPeriod = (days: number | null) => {
    if (days === null) {
      updateFilters({ from: '', to: '', page: 0 });
      return;
    }
    const today = todayDateKey();
    updateFilters({
      from: addDaysToDateKey(today, -(days - 1)),
      to: today,
      page: 0
    });
  };

  const hasActiveRange = Boolean(filters.from || filters.to);
  const creditCount = entries.filter(isCredit).length;
  const debitCount = entries.length - creditCount;

  return (
    <Stack spacing={3}>
      <DashboardHero
        title="مالی پلتفرم"
        subtitle="مشاهده موجودی حسابداری شبیه‌سازی‌شده سامانه، درآمد خالص و شاخص‌های مالی بازه زمانی"
        icon={<FinanceIcon />}
        gradient="linear-gradient(135deg, #115E59 0%, #0F766E 50%, #D97706 100%)"
      />

      <Card>
        <CardContent>
          <Stack spacing={2}>
            <Typography variant="h6" sx={{ fontWeight: 700 }}>
              بازه زمانی شاخص‌ها و دفتر مالی
            </Typography>
            <Grid container spacing={2} sx={{ alignItems: 'center' }}>
              <Grid size={{ xs: 12, sm: 6, md: 3 }}>
                <JalaliDatePicker
                  label="از تاریخ"
                  value={filters.from}
                  onChange={(nextDate) => updateFilters({ from: nextDate, page: 0 })}
                  data-testid="admin-finance-from"
                />
              </Grid>
              <Grid size={{ xs: 12, sm: 6, md: 3 }}>
                <JalaliDatePicker
                  label="تا تاریخ"
                  value={filters.to}
                  onChange={(nextDate) => updateFilters({ to: nextDate, page: 0 })}
                  data-testid="admin-finance-to"
                />
              </Grid>
              <Grid size={{ xs: 12, md: 6 }}>
                <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap', gap: 1 }}>
                  <Button
                    size="small"
                    variant={hasActiveRange ? 'outlined' : 'contained'}
                    onClick={() => applyPeriod(null)}
                    startIcon={<ClearFilterIcon />}
                  >
                    همه زمان‌ها
                  </Button>
                  <Button size="small" variant="outlined" onClick={() => applyPeriod(7)}>
                    ۷ روز اخیر
                  </Button>
                  <Button size="small" variant="outlined" onClick={() => applyPeriod(30)}>
                    ۳۰ روز اخیر
                  </Button>
                </Stack>
              </Grid>
            </Grid>
            <Typography variant="caption" color="text.secondary">
              بازه انتخابی روی پرداخت‌های موفق، بازپرداخت‌ها، درآمد خالص و دفتر مالی اعمال می‌شود.
              موجودی فعلی حساب پلتفرم مستقل از بازه زمانی است.
            </Typography>
          </Stack>
        </CardContent>
      </Card>

      {summaryLoading ? (
        <LoadingState message="در حال دریافت شاخص‌های مالی..." />
      ) : summaryError ? (
        <ErrorState message={summaryError} onRetry={loadSummary} />
      ) : summary ? (
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, sm: 6, md: 3 }}>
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
                      موجودی فعلی حساب پلتفرم
                    </Typography>
                    <Typography
                      variant="h5"
                      sx={{ fontWeight: 800 }}
                      data-testid="platform-current-balance"
                    >
                      {formatToman(summary.balance)}
                    </Typography>
                  </Box>
                </Stack>
                <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 1.5 }}>
                  از حساب ثبت‌شده پلتفرم؛ مستقل از بازه زمانی
                </Typography>
                {summary.executionMode && (
                  <Chip
                    size="small"
                    label={executionModeLabel(summary.executionMode)}
                    color="info"
                    sx={{ mt: 1 }}
                  />
                )}
              </CardContent>
            </Card>
          </Grid>

          <Grid size={{ xs: 12, sm: 6, md: 3 }}>
            <Card sx={{ height: '100%' }}>
              <CardContent>
                <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
                  <IncomingIcon color="success" fontSize="large" />
                  <Box>
                    <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                      مجموع پرداخت‌های موفق
                    </Typography>
                    <Typography
                      variant="h5"
                      sx={{ fontWeight: 800 }}
                      data-testid="platform-successful-payments"
                    >
                      {formatToman(summary.successfulIncomingPayments)}
                    </Typography>
                  </Box>
                </Stack>
                <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 1.5 }}>
                  پرداخت‌های موفق نوبت در بازه، پیش از بازپرداخت
                </Typography>
              </CardContent>
            </Card>
          </Grid>

          <Grid size={{ xs: 12, sm: 6, md: 3 }}>
            <Card sx={{ height: '100%' }}>
              <CardContent>
                <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
                  <RefundIcon color="warning" fontSize="large" />
                  <Box>
                    <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                      بازپرداخت‌ها
                    </Typography>
                    <Typography
                      variant="h5"
                      sx={{ fontWeight: 800 }}
                      data-testid="platform-total-refunds"
                    >
                      {formatToman(summary.totalRefunds)}
                    </Typography>
                  </Box>
                </Stack>
                <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 1.5 }}>
                  بازپرداخت‌های تکمیل‌شده در بازه
                </Typography>
              </CardContent>
            </Card>
          </Grid>

          <Grid size={{ xs: 12, sm: 6, md: 3 }}>
            <Card sx={{ height: '100%' }}>
              <CardContent>
                <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
                  <RevenueIcon color="primary" fontSize="large" />
                  <Box>
                    <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                      درآمد خالص پلتفرم
                    </Typography>
                    <Typography
                      variant="h5"
                      sx={{ fontWeight: 800 }}
                      data-testid="platform-net-revenue"
                    >
                      {formatToman(summary.netPlatformRevenue)}
                    </Typography>
                  </Box>
                </Stack>
                <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 1.5 }}>
                  کارمزد و جریمه‌ها منهای برگشت‌ها در بازه
                </Typography>
              </CardContent>
            </Card>
          </Grid>
        </Grid>
      ) : null}

      <Grid container spacing={2}>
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

            {error && !loading ? (
              <ErrorState message={error} onRetry={loadLedger} />
            ) : loading ? (
              <LoadingState />
            ) : entries.length === 0 ? (
              <EmptyState
                title={
                  hasActiveRange
                    ? 'تراکنشی در این بازه ثبت نشده است'
                    : 'تراکنشی در دفتر پلتفرم ثبت نشده است'
                }
                description={
                  hasActiveRange
                    ? 'بازه زمانی را تغییر دهید یا همه زمان‌ها را انتخاب کنید.'
                    : undefined
                }
              />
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
                              sx={{
                                fontWeight: 700,
                                color: credit ? 'success.dark' : 'error.dark'
                              }}
                            >
                              {formatToman(signedAmount(entry))}
                            </TableCell>
                            <TableCell>{formatToman(entry.balanceAfter)}</TableCell>
                            <TableCell>
                              {entry.referenceType
                                ? `${referenceLabel(entry.referenceType)}${
                                    entry.referenceId
                                      ? ` #${formatPersianPlainNumber(entry.referenceId)}`
                                      : ''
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
                  page={filters.page}
                  totalPages={totalPages}
                  onChange={(nextPage) => updateFilters({ page: nextPage })}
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

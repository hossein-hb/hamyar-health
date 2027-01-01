import React, { useEffect, useState } from 'react';
import {
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  FormControl,
  Grid,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
  useMediaQuery,
  useTheme
} from '@mui/material';
import {
  FilterAltOff as ClearFilterIcon,
  ReceiptLong as TransactionsIcon,
  Search as SearchIcon
} from '@mui/icons-material';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import JalaliDatePicker from '../../components/common/JalaliDatePicker';
import SimplePagination from '../../components/common/SimplePagination';
import {
  adminService,
  type AdminTransactionItem,
  type AdminTransactionListParams,
  type AdminTransactionPurpose,
  type AdminTransactionStatus
} from '../../services/adminService';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatPersianPlainNumber, normalizeDigits } from '../../utils/text';
import { formatDateTime, formatToman } from '../tickets/ticketLabels';

const PAGE_SIZE = 10;
const DEBOUNCE_MS = 400;
const TEHRAN_OFFSET = '+03:30';

const PURPOSE_OPTIONS: AdminTransactionPurpose[] = ['APPOINTMENT', 'WALLET_TOP_UP'];
const STATUS_OPTIONS: AdminTransactionStatus[] = [
  'PENDING',
  'APPROVED',
  'REJECTED',
  'CANCELED',
  'EXPIRED',
  'PARTIALLY_REFUNDED',
  'REFUNDED'
];

const PURPOSE_LABELS: Record<string, string> = {
  APPOINTMENT: 'پرداخت نوبت',
  WALLET_TOP_UP: 'شارژ کیف پول'
};

const STATUS_LABELS: Record<string, string> = {
  PENDING: 'در انتظار',
  APPROVED: 'تأییدشده',
  REJECTED: 'ردشده',
  CANCELED: 'لغوشده',
  EXPIRED: 'منقضی',
  PARTIALLY_REFUNDED: 'بازپرداخت جزئی',
  REFUNDED: 'بازپرداخت‌شده'
};

const STATUS_COLORS: Record<string, 'warning' | 'success' | 'error' | 'default' | 'info'> = {
  PENDING: 'warning',
  APPROVED: 'success',
  REJECTED: 'error',
  CANCELED: 'default',
  EXPIRED: 'default',
  PARTIALLY_REFUNDED: 'info',
  REFUNDED: 'info'
};

interface AdminTransactionFilters {
  purpose: '' | AdminTransactionPurpose;
  status: '' | AdminTransactionStatus;
  from: string;
  to: string;
  userId: string;
  doctorId: string;
  appointmentId: string;
  q: string;
  page: number;
}

const DEFAULT_FILTERS: AdminTransactionFilters = {
  purpose: '',
  status: '',
  from: '',
  to: '',
  userId: '',
  doctorId: '',
  appointmentId: '',
  q: '',
  page: 0
};

const isPurpose = (value: unknown): value is AdminTransactionPurpose =>
  PURPOSE_OPTIONS.includes(value as AdminTransactionPurpose);

const isStatus = (value: unknown): value is AdminTransactionStatus =>
  STATUS_OPTIONS.includes(value as AdminTransactionStatus);

const isDayKey = (value: unknown): value is string =>
  typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value);

const digitsOnly = (value: string): string =>
  normalizeDigits(value).replace(/[^0-9]/g, '');

function purposeLabel(purpose?: string | null): string {
  if (!purpose) return '—';
  return PURPOSE_LABELS[purpose] || purpose;
}

function statusLabel(status?: string | null): string {
  if (!status) return '—';
  return STATUS_LABELS[status] || status;
}

/** Reads initial filters from navigation params first and the URL query string second. */
function readInitialFilters(provided?: Record<string, unknown>): AdminTransactionFilters {
  const search =
    typeof window !== 'undefined' && window.location.search
      ? new URLSearchParams(window.location.search)
      : null;
  const pick = (key: string): unknown => {
    if (provided && provided[key] !== undefined && provided[key] !== null && provided[key] !== '') {
      return provided[key];
    }
    const fromQuery = search?.get(key);
    return fromQuery === null || fromQuery === undefined ? undefined : fromQuery;
  };

  const purpose = pick('purpose');
  const status = pick('status');
  const from = pick('from');
  const to = pick('to');
  const userId = pick('userId');
  const doctorId = pick('doctorId');
  const appointmentId = pick('appointmentId');
  const q = pick('q');
  const rawPage = Number(pick('page'));
  const page = Number.isSafeInteger(rawPage) && rawPage >= 0 ? rawPage : 0;

  return {
    purpose: isPurpose(purpose) ? purpose : '',
    status: isStatus(status) ? status : '',
    from: isDayKey(from) ? from : '',
    to: isDayKey(to) ? to : '',
    userId: typeof userId === 'string' || typeof userId === 'number' ? digitsOnly(String(userId)) : '',
    doctorId:
      typeof doctorId === 'string' || typeof doctorId === 'number' ? digitsOnly(String(doctorId)) : '',
    appointmentId:
      typeof appointmentId === 'string' || typeof appointmentId === 'number'
        ? digitsOnly(String(appointmentId))
        : '',
    q: typeof q === 'string' ? q : '',
    page
  };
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

function toPositiveId(value: string): number | undefined {
  const trimmed = value.trim();
  if (!trimmed) return undefined;
  const parsed = Number(trimmed);
  return Number.isSafeInteger(parsed) && parsed > 0 ? parsed : undefined;
}

function filtersToQueryParams(filters: AdminTransactionFilters): AdminTransactionListParams {
  const params: AdminTransactionListParams = { page: filters.page, size: PAGE_SIZE };
  if (filters.purpose) params.purpose = filters.purpose;
  if (filters.status) params.status = filters.status;
  const from = dayStartIso(filters.from);
  if (from) params.from = from;
  const to = dayEndExclusiveIso(filters.to);
  if (to) params.to = to;
  const userId = toPositiveId(filters.userId);
  if (userId !== undefined) params.userId = userId;
  const doctorId = toPositiveId(filters.doctorId);
  if (doctorId !== undefined) params.doctorId = doctorId;
  const appointmentId = toPositiveId(filters.appointmentId);
  if (appointmentId !== undefined) params.appointmentId = appointmentId;
  if (filters.q.trim()) params.q = filters.q.trim();
  return params;
}

function filtersToQueryString(filters: AdminTransactionFilters): string {
  const query = new URLSearchParams();
  if (filters.purpose) query.set('purpose', filters.purpose);
  if (filters.status) query.set('status', filters.status);
  if (filters.from) query.set('from', filters.from);
  if (filters.to) query.set('to', filters.to);
  if (filters.userId.trim()) query.set('userId', filters.userId.trim());
  if (filters.doctorId.trim()) query.set('doctorId', filters.doctorId.trim());
  if (filters.appointmentId.trim()) query.set('appointmentId', filters.appointmentId.trim());
  if (filters.q.trim()) query.set('q', filters.q.trim());
  if (filters.page > 0) query.set('page', String(filters.page));
  return query.toString();
}

interface AdminTransactionsPageProps {
  initialParams?: Record<string, unknown>;
  onNavigate?: (screenId: string, params?: Record<string, unknown>) => void;
}

export default function AdminTransactionsPage({ initialParams }: AdminTransactionsPageProps) {
  const [filters, setFilters] = useState<AdminTransactionFilters>(() =>
    readInitialFilters(initialParams)
  );
  const [searchInput, setSearchInput] = useState(filters.q);
  const [userIdInput, setUserIdInput] = useState(filters.userId);
  const [doctorIdInput, setDoctorIdInput] = useState(filters.doctorId);
  const [appointmentIdInput, setAppointmentIdInput] = useState(filters.appointmentId);
  const [transactions, setTransactions] = useState<AdminTransactionItem[]>([]);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  const theme = useTheme();
  const isDesktop = useMediaQuery(theme.breakpoints.up('md'));

  // Sync current filters to the URL so refresh and back keep the list state.
  useEffect(() => {
    if (typeof window === 'undefined') return;
    if (window.location.pathname !== '/admin/transactions') return;
    const qs = filtersToQueryString(filters);
    const next = `/admin/transactions${qs ? `?${qs}` : ''}`;
    if (`${window.location.pathname}${window.location.search}` !== next) {
      window.history.replaceState(
        { ...(window.history.state || {}), screenId: 'admin-transactions' },
        '',
        next
      );
    }
  }, [filters]);

  // Debounce search and numeric id inputs before they become active filters.
  useEffect(() => {
    const timer = setTimeout(() => {
      const nextQ = searchInput.trim();
      const nextUserId = userIdInput.trim();
      const nextDoctorId = doctorIdInput.trim();
      const nextAppointmentId = appointmentIdInput.trim();
      setFilters((previous) => {
        if (
          previous.q === nextQ &&
          previous.userId === nextUserId &&
          previous.doctorId === nextDoctorId &&
          previous.appointmentId === nextAppointmentId
        ) {
          return previous;
        }
        return {
          ...previous,
          q: nextQ,
          userId: nextUserId,
          doctorId: nextDoctorId,
          appointmentId: nextAppointmentId,
          page: 0
        };
      });
    }, DEBOUNCE_MS);
    return () => clearTimeout(timer);
  }, [searchInput, userIdInput, doctorIdInput, appointmentIdInput]);

  useEffect(() => {
    let alive = true;
    setLoading(true);
    setError('');
    adminService
      .listTransactions(filtersToQueryParams(filters))
      .then((res) => {
        if (!alive) return;
        setTransactions(Array.isArray(res?.content) ? res.content : []);
        setTotalPages(res?.totalPages ?? 0);
        setTotalElements(res?.totalElements ?? 0);
      })
      .catch((err: unknown) => {
        if (!alive) return;
        setError(extractErrorMessage(err, 'خطا در دریافت لیست تراکنش‌ها.'));
      })
      .finally(() => {
        if (alive) setLoading(false);
      });
    return () => {
      alive = false;
    };
  }, [filters, reloadKey]);

  const updateFilters = (patch: Partial<AdminTransactionFilters>) => {
    setFilters((previous) => ({
      ...previous,
      ...patch,
      page: patch.page !== undefined ? patch.page : 0
    }));
  };

  const handleClearFilters = () => {
    setSearchInput('');
    setUserIdInput('');
    setDoctorIdInput('');
    setAppointmentIdInput('');
    setFilters({ ...DEFAULT_FILTERS });
  };

  const hasActiveFilters = Boolean(
    filters.purpose ||
      filters.status ||
      filters.from ||
      filters.to ||
      filters.userId.trim() ||
      filters.doctorId.trim() ||
      filters.appointmentId.trim() ||
      filters.q.trim()
  );

  const renderUser = (transaction: AdminTransactionItem) => (
    <Stack spacing={0.25}>
      <Typography variant="body2">{transaction.userName || '—'}</Typography>
      {transaction.userId && (
        <Typography variant="caption" color="text.secondary">
          شناسه کاربر: #{formatPersianPlainNumber(transaction.userId)}
        </Typography>
      )}
    </Stack>
  );

  const renderDoctor = (transaction: AdminTransactionItem) => (
    <Stack spacing={0.25}>
      <Typography variant="body2">{transaction.doctorName || '—'}</Typography>
      {transaction.doctorId && (
        <Typography variant="caption" color="text.secondary">
          شناسه پزشک: #{formatPersianPlainNumber(transaction.doctorId)}
        </Typography>
      )}
    </Stack>
  );

  return (
    <Stack spacing={3}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
          مدیریت تراکنش‌ها
        </Typography>
        <Typography variant="body2" color="text.secondary">
          مشاهده، جست‌وجو و فیلتر همه تراکنش‌های مالی سامانه
        </Typography>
      </Box>

      <Card>
        <CardContent>
          <Stack spacing={2}>
            <TextField
              label="جست‌وجو در شناسه، نام کاربر، پزشک یا مرجع درگاه"
              value={searchInput}
              onChange={(event) => setSearchInput(event.target.value)}
              size="small"
              fullWidth
              slotProps={{
                input: {
                  startAdornment: (
                    <SearchIcon fontSize="small" sx={{ ml: 1, color: 'text.secondary' }} />
                  )
                }
              }}
            />

            <Grid container spacing={2}>
              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <FormControl fullWidth size="small">
                  <InputLabel id="admin-transactions-purpose-label">نوع تراکنش</InputLabel>
                  <Select
                    labelId="admin-transactions-purpose-label"
                    label="نوع تراکنش"
                    value={filters.purpose}
                    onChange={(event) =>
                      updateFilters({
                        purpose: isPurpose(event.target.value) ? event.target.value : '',
                        page: 0
                      })
                    }
                  >
                    <MenuItem value="">همه نوع‌ها</MenuItem>
                    {PURPOSE_OPTIONS.map((value) => (
                      <MenuItem key={value} value={value}>
                        {PURPOSE_LABELS[value]}
                      </MenuItem>
                    ))}
                  </Select>
                </FormControl>
              </Grid>

              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <FormControl fullWidth size="small">
                  <InputLabel id="admin-transactions-status-label">وضعیت</InputLabel>
                  <Select
                    labelId="admin-transactions-status-label"
                    label="وضعیت"
                    value={filters.status}
                    onChange={(event) =>
                      updateFilters({
                        status: isStatus(event.target.value) ? event.target.value : '',
                        page: 0
                      })
                    }
                  >
                    <MenuItem value="">همه وضعیت‌ها</MenuItem>
                    {STATUS_OPTIONS.map((value) => (
                      <MenuItem key={value} value={value}>
                        {STATUS_LABELS[value]}
                      </MenuItem>
                    ))}
                  </Select>
                </FormControl>
              </Grid>

              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <JalaliDatePicker
                  label="از تاریخ"
                  value={filters.from}
                  onChange={(nextDate) => updateFilters({ from: nextDate, page: 0 })}
                  data-testid="admin-transactions-from"
                />
              </Grid>

              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <JalaliDatePicker
                  label="تا تاریخ"
                  value={filters.to}
                  onChange={(nextDate) => updateFilters({ to: nextDate, page: 0 })}
                  data-testid="admin-transactions-to"
                />
              </Grid>

              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <TextField
                  label="شناسه کاربر"
                  value={userIdInput}
                  onChange={(event) => setUserIdInput(digitsOnly(event.target.value))}
                  size="small"
                  fullWidth
                  slotProps={{ htmlInput: { inputMode: 'numeric', dir: 'ltr' } }}
                />
              </Grid>

              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <TextField
                  label="شناسه پزشک"
                  value={doctorIdInput}
                  onChange={(event) => setDoctorIdInput(digitsOnly(event.target.value))}
                  size="small"
                  fullWidth
                  slotProps={{ htmlInput: { inputMode: 'numeric', dir: 'ltr' } }}
                />
              </Grid>

              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <TextField
                  label="شناسه نوبت"
                  value={appointmentIdInput}
                  onChange={(event) => setAppointmentIdInput(digitsOnly(event.target.value))}
                  size="small"
                  fullWidth
                  slotProps={{ htmlInput: { inputMode: 'numeric', dir: 'ltr' } }}
                />
              </Grid>
            </Grid>

            {hasActiveFilters && (
              <Box>
                <Button
                  variant="text"
                  startIcon={<ClearFilterIcon />}
                  onClick={handleClearFilters}
                >
                  پاک‌کردن فیلترها
                </Button>
              </Box>
            )}
          </Stack>
        </CardContent>
      </Card>

      {error && !loading ? (
        <ErrorState message={error} onRetry={() => setReloadKey((value) => value + 1)} />
      ) : loading ? (
        <LoadingState message="در حال دریافت تراکنش‌ها..." />
      ) : transactions.length === 0 ? (
        <EmptyState
          title={hasActiveFilters ? 'تراکنشی با این فیلترها یافت نشد' : 'تراکنشی ثبت نشده است'}
          description={
            hasActiveFilters
              ? 'فیلترها را تغییر دهید یا فیلترها را پاک کنید.'
              : 'تراکنش‌های مالی جدید اینجا نمایش داده می‌شوند.'
          }
          actionLabel={hasActiveFilters ? 'پاک‌کردن فیلترها' : undefined}
          onAction={hasActiveFilters ? handleClearFilters : undefined}
        />
      ) : (
        <>
          <Typography variant="caption" color="text.secondary">
            {totalElements.toLocaleString('fa-IR')} تراکنش یافت شد
          </Typography>

          {isDesktop ? (
            <TableContainer component={Card}>
              <Table aria-label="جدول تراکنش‌ها">
                <TableHead>
                  <TableRow>
                    <TableCell>شناسه</TableCell>
                    <TableCell>نوع تراکنش</TableCell>
                    <TableCell>مبلغ</TableCell>
                    <TableCell>وضعیت</TableCell>
                    <TableCell>کاربر</TableCell>
                    <TableCell>پزشک</TableCell>
                    <TableCell>نوبت</TableCell>
                    <TableCell>تاریخ ثبت</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {transactions.map((transaction) => (
                    <TableRow key={transaction.id} hover>
                      <TableCell>
                        <Stack spacing={0.25}>
                          <Typography variant="body2" sx={{ fontWeight: 700 }}>
                            #{formatPersianPlainNumber(transaction.id)}
                          </Typography>
                          {transaction.gatewayReference && (
                            <Typography variant="caption" color="text.secondary">
                              {transaction.gatewayReference}
                            </Typography>
                          )}
                        </Stack>
                      </TableCell>
                      <TableCell>
                        <Stack spacing={0.25}>
                          <Typography variant="body2">
                            {purposeLabel(transaction.purpose)}
                          </Typography>
                          {transaction.description && (
                            <Typography variant="caption" color="text.secondary">
                              {transaction.description}
                            </Typography>
                          )}
                        </Stack>
                      </TableCell>
                      <TableCell sx={{ fontWeight: 700 }}>
                        {formatToman(transaction.amount)}
                      </TableCell>
                      <TableCell>
                        <Chip
                          size="small"
                          label={statusLabel(transaction.status)}
                          color={STATUS_COLORS[transaction.status] ?? 'default'}
                        />
                      </TableCell>
                      <TableCell>{renderUser(transaction)}</TableCell>
                      <TableCell>{renderDoctor(transaction)}</TableCell>
                      <TableCell>
                        {transaction.appointmentId
                          ? `#${formatPersianPlainNumber(transaction.appointmentId)}`
                          : '—'}
                      </TableCell>
                      <TableCell>{formatDateTime(transaction.createdAt)}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableContainer>
          ) : (
            <Stack spacing={2}>
              {transactions.map((transaction) => (
                <Card key={transaction.id}>
                  <CardContent>
                    <Stack spacing={1.25}>
                      <Box
                        sx={{
                          display: 'flex',
                          justifyContent: 'space-between',
                          alignItems: 'center',
                          gap: 1,
                          flexWrap: 'wrap'
                        }}
                      >
                        <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                          <TransactionsIcon color="primary" fontSize="small" />
                          <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 700 }}>
                            تراکنش #{formatPersianPlainNumber(transaction.id)}
                          </Typography>
                        </Stack>
                        <Chip
                          size="small"
                          label={statusLabel(transaction.status)}
                          color={STATUS_COLORS[transaction.status] ?? 'default'}
                        />
                      </Box>
                      <Typography variant="h6" sx={{ fontWeight: 800 }}>
                        {formatToman(transaction.amount)}
                      </Typography>
                      <Stack spacing={0.5}>
                        <Typography variant="body2">
                          نوع تراکنش: {purposeLabel(transaction.purpose)}
                        </Typography>
                        <Typography variant="body2">
                          کاربر: {transaction.userName || '—'}
                          {transaction.userId
                            ? ` (شناسه #${formatPersianPlainNumber(transaction.userId)})`
                            : ''}
                        </Typography>
                        <Typography variant="body2">
                          پزشک: {transaction.doctorName || '—'}
                          {transaction.doctorId
                            ? ` (شناسه #${formatPersianPlainNumber(transaction.doctorId)})`
                            : ''}
                        </Typography>
                        <Typography variant="body2">
                          نوبت:{' '}
                          {transaction.appointmentId
                            ? `#${formatPersianPlainNumber(transaction.appointmentId)}`
                            : '—'}
                        </Typography>
                        {transaction.gatewayReference && (
                          <Typography variant="caption" color="text.secondary">
                            مرجع درگاه: {transaction.gatewayReference}
                          </Typography>
                        )}
                        {transaction.description && (
                          <Typography variant="caption" color="text.secondary">
                            توضیح: {transaction.description}
                          </Typography>
                        )}
                        <Typography variant="caption" color="text.secondary">
                          تاریخ ثبت: {formatDateTime(transaction.createdAt)}
                        </Typography>
                      </Stack>
                    </Stack>
                  </CardContent>
                </Card>
              ))}
            </Stack>
          )}

          <SimplePagination
            page={filters.page}
            totalPages={totalPages}
            onChange={(nextPage) => updateFilters({ page: nextPage })}
            disabled={loading}
            ariaLabel="صفحه‌بندی تراکنش‌ها"
          />
        </>
      )}
    </Stack>
  );
}

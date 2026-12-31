import React, { useEffect, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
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
import { FilterAltOff as ClearFilterIcon } from '@mui/icons-material';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import JalaliDatePicker from '../../components/common/JalaliDatePicker';
import SimplePagination from '../../components/common/SimplePagination';
import { adminService, type AdminAppointmentListParams } from '../../services/adminService';
import type { AppointmentStatus, AppointmentSummary } from '../../services/appointmentService';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatPersianPlainNumber, normalizeDigits } from '../../utils/text';
import { formatDateTime, formatToman } from '../tickets/ticketLabels';
import {
  appointmentSessionTypeLabel,
  appointmentStatusColor,
  appointmentStatusLabel,
  formatAppointmentDate,
  formatAppointmentTime
} from '../appointments/appointmentLabels';

const PAGE_SIZE = 10;
const ID_DEBOUNCE_MS = 400;
const TEHRAN_OFFSET = '+03:30';

const STATUS_OPTIONS: AppointmentStatus[] = [
  'PENDING',
  'PENDING_PAYMENT',
  'CONFIRMED',
  'COMPLETED',
  'CANCELLED',
  'EXPIRED'
];

const CANCELLABLE_STATUSES: AppointmentStatus[] = ['PENDING', 'PENDING_PAYMENT', 'CONFIRMED'];

interface AdminAppointmentFilters {
  status: '' | AppointmentStatus;
  from: string;
  to: string;
  patientId: string;
  doctorId: string;
  page: number;
}

const DEFAULT_FILTERS: AdminAppointmentFilters = {
  status: '',
  from: '',
  to: '',
  patientId: '',
  doctorId: '',
  page: 0
};

const isAppointmentStatus = (value: unknown): value is AppointmentStatus =>
  STATUS_OPTIONS.includes(value as AppointmentStatus);

const isDayKey = (value: unknown): value is string =>
  typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value);

const digitsOnly = (value: string): string =>
  normalizeDigits(value).replace(/[^0-9]/g, '');

/** Reads initial filters from navigation params first and the URL query string second. */
function readInitialFilters(provided?: Record<string, unknown>): AdminAppointmentFilters {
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

  const status = pick('status');
  const from = pick('from');
  const to = pick('to');
  const patientId = pick('patientId');
  const doctorId = pick('doctorId');
  const rawPage = Number(pick('page'));
  const page = Number.isSafeInteger(rawPage) && rawPage >= 0 ? rawPage : 0;

  return {
    status: isAppointmentStatus(status) ? status : '',
    from: isDayKey(from) ? from : '',
    to: isDayKey(to) ? to : '',
    patientId: typeof patientId === 'string' ? digitsOnly(patientId) : '',
    doctorId: typeof doctorId === 'string' ? digitsOnly(doctorId) : '',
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

function filtersToQueryParams(filters: AdminAppointmentFilters): AdminAppointmentListParams {
  const params: AdminAppointmentListParams = { page: filters.page, size: PAGE_SIZE };
  if (filters.status) params.status = [filters.status];
  const from = dayStartIso(filters.from);
  if (from) params.from = from;
  const to = dayEndExclusiveIso(filters.to);
  if (to) params.to = to;
  const patientId = toPositiveId(filters.patientId);
  if (patientId !== undefined) params.patientId = patientId;
  const doctorId = toPositiveId(filters.doctorId);
  if (doctorId !== undefined) params.doctorId = doctorId;
  return params;
}

function filtersToQueryString(filters: AdminAppointmentFilters): string {
  const query = new URLSearchParams();
  if (filters.status) query.set('status', filters.status);
  if (filters.from) query.set('from', filters.from);
  if (filters.to) query.set('to', filters.to);
  if (filters.patientId.trim()) query.set('patientId', filters.patientId.trim());
  if (filters.doctorId.trim()) query.set('doctorId', filters.doctorId.trim());
  if (filters.page > 0) query.set('page', String(filters.page));
  return query.toString();
}

interface AdminAppointmentsPageProps {
  initialParams?: Record<string, unknown>;
  onNavigate?: (screenId: string, params?: Record<string, unknown>) => void;
}

export default function AdminAppointmentsPage({ initialParams }: AdminAppointmentsPageProps) {
  const [filters, setFilters] = useState<AdminAppointmentFilters>(() =>
    readInitialFilters(initialParams)
  );
  const [patientIdInput, setPatientIdInput] = useState(filters.patientId);
  const [doctorIdInput, setDoctorIdInput] = useState(filters.doctorId);
  const [list, setList] = useState<AppointmentSummary[]>([]);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [actionError, setActionError] = useState('');
  const [successMessage, setSuccessMessage] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [actionLoading, setActionLoading] = useState<number | null>(null);
  const [confirmDialog, setConfirmDialog] = useState<{
    type: 'cancel' | 'exemption';
    appointment: AppointmentSummary;
  } | null>(null);
  const [reasonInput, setReasonInput] = useState('');

  const theme = useTheme();
  const isDesktop = useMediaQuery(theme.breakpoints.up('md'));

  // Sync the current filters to the URL query string so refresh and back keep the list state.
  useEffect(() => {
    if (typeof window === 'undefined') return;
    if (window.location.pathname !== '/admin/appointments') return;
    const qs = filtersToQueryString(filters);
    const next = `/admin/appointments${qs ? `?${qs}` : ''}`;
    if (`${window.location.pathname}${window.location.search}` !== next) {
      window.history.replaceState(
        { ...(window.history.state || {}), screenId: 'admin-appointments' },
        '',
        next
      );
    }
  }, [filters]);

  // Debounce the numeric id inputs before they become active filters.
  useEffect(() => {
    const timer = setTimeout(() => {
      const next = patientIdInput.trim();
      setFilters((previous) =>
        previous.patientId === next ? previous : { ...previous, patientId: next, page: 0 }
      );
    }, ID_DEBOUNCE_MS);
    return () => clearTimeout(timer);
  }, [patientIdInput]);

  useEffect(() => {
    const timer = setTimeout(() => {
      const next = doctorIdInput.trim();
      setFilters((previous) =>
        previous.doctorId === next ? previous : { ...previous, doctorId: next, page: 0 }
      );
    }, ID_DEBOUNCE_MS);
    return () => clearTimeout(timer);
  }, [doctorIdInput]);

  useEffect(() => {
    let alive = true;
    setLoading(true);
    setError('');
    adminService
      .listAppointments(filtersToQueryParams(filters))
      .then((res) => {
        if (!alive) return;
        setList(res?.content || []);
        setTotalPages(res?.totalPages || 0);
        setTotalElements(res?.totalElements || 0);
      })
      .catch((err: unknown) => {
        if (!alive) return;
        setError(extractErrorMessage(err, 'خطا در دریافت لیست نوبت‌ها.'));
      })
      .finally(() => {
        if (alive) setLoading(false);
      });
    return () => {
      alive = false;
    };
  }, [filters, reloadKey]);

  const updateFilters = (patch: Partial<AdminAppointmentFilters>) => {
    setFilters((previous) => ({
      ...previous,
      ...patch,
      page: patch.page !== undefined ? patch.page : 0
    }));
  };

  const handleClearFilters = () => {
    setPatientIdInput('');
    setDoctorIdInput('');
    setFilters({ ...DEFAULT_FILTERS });
  };

  const hasActiveFilters = Boolean(
    filters.status ||
      filters.from ||
      filters.to ||
      filters.patientId.trim() ||
      filters.doctorId.trim()
  );

  const openConfirm = (
    type: 'cancel' | 'exemption',
    appointment: AppointmentSummary
  ) => {
    setActionError('');
    setSuccessMessage('');
    setReasonInput('');
    setConfirmDialog({ type, appointment });
  };

  const closeConfirm = () => {
    if (actionLoading !== null) return;
    setConfirmDialog(null);
    setReasonInput('');
  };

  const handleConfirmAction = async () => {
    if (!confirmDialog || actionLoading !== null) return;
    const { type, appointment } = confirmDialog;
    const reason = reasonInput.trim();
    if (type === 'exemption' && !reason) return;
    setActionLoading(appointment.id);
    setActionError('');
    setSuccessMessage('');
    try {
      if (type === 'cancel') {
        await adminService.cancelAppointmentAsAdmin(appointment.id, reason || undefined);
        setSuccessMessage('نوبت با موفقیت لغو شد.');
      } else {
        await adminService.approveEmergencyExemption(appointment.id, reason);
        setSuccessMessage('معافیت لغو اضطراری با موفقیت ثبت شد.');
      }
      setConfirmDialog(null);
      setReasonInput('');
      setReloadKey((value) => value + 1);
    } catch (err: unknown) {
      setConfirmDialog(null);
      setReasonInput('');
      setActionError(
        extractErrorMessage(
          err,
          type === 'cancel' ? 'خطا در لغو نوبت.' : 'خطا در ثبت معافیت اضطراری.'
        )
      );
    } finally {
      setActionLoading(null);
    }
  };

  const renderActions = (appointment: AppointmentSummary) => {
    if (CANCELLABLE_STATUSES.includes(appointment.status)) {
      return (
        <Button
          variant="outlined"
          color="error"
          size="small"
          disabled={actionLoading !== null}
          onClick={() => openConfirm('cancel', appointment)}
        >
          {actionLoading === appointment.id ? 'در حال ثبت...' : 'لغو نوبت'}
        </Button>
      );
    }
    if (appointment.status === 'CANCELLED') {
      return (
        <Button
          variant="outlined"
          color="warning"
          size="small"
          disabled={actionLoading !== null}
          onClick={() => openConfirm('exemption', appointment)}
        >
          {actionLoading === appointment.id ? 'در حال ثبت...' : 'معافیت اضطراری'}
        </Button>
      );
    }
    return null;
  };

  const renderDoctor = (appointment: AppointmentSummary) => (
    <Stack spacing={0.25}>
      <Typography variant="body2">
        {appointment.doctor?.name || appointment.doctorName || '—'}
      </Typography>
      <Typography variant="caption" color="text.secondary">
        {appointment.doctor?.specialty?.name || appointment.specialtyName || '—'}
      </Typography>
    </Stack>
  );

  const renderPatient = (appointment: AppointmentSummary) =>
    appointment.patient?.name || appointment.patientName || '—';

  const renderPaymentDeadline = (appointment: AppointmentSummary) =>
    appointment.status === 'PENDING_PAYMENT' && appointment.paymentExpiresAt ? (
      <Typography variant="caption" color="warning.main" sx={{ display: 'block', mt: 0.5 }}>
        مهلت پرداخت: {formatDateTime(appointment.paymentExpiresAt)}
      </Typography>
    ) : null;

  return (
    <Stack spacing={3}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
          مدیریت نوبت‌ها
        </Typography>
        <Typography variant="body2" color="text.secondary">
          مشاهده، لغو و بررسی معافیت لغو اضطراری همه نوبت‌ها
        </Typography>
      </Box>

      <Card>
        <CardContent>
          <Stack spacing={2}>
            <Grid container spacing={2}>
              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <FormControl fullWidth size="small">
                  <InputLabel id="admin-appointment-status-label">وضعیت</InputLabel>
                  <Select
                    labelId="admin-appointment-status-label"
                    label="وضعیت"
                    value={filters.status}
                    onChange={(event) =>
                      updateFilters({
                        status: isAppointmentStatus(event.target.value)
                          ? event.target.value
                          : '',
                        page: 0
                      })
                    }
                  >
                    <MenuItem value="">همه وضعیت‌ها</MenuItem>
                    {STATUS_OPTIONS.map((status) => (
                      <MenuItem key={status} value={status}>
                        {appointmentStatusLabel(status)}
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
                  data-testid="admin-appointments-from"
                />
              </Grid>

              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <JalaliDatePicker
                  label="تا تاریخ"
                  value={filters.to}
                  onChange={(nextDate) => updateFilters({ to: nextDate, page: 0 })}
                  data-testid="admin-appointments-to"
                />
              </Grid>

              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <TextField
                  label="شناسه بیمار"
                  value={patientIdInput}
                  onChange={(event) => setPatientIdInput(digitsOnly(event.target.value))}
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

      {successMessage && (
        <Alert severity="success" role="status" onClose={() => setSuccessMessage('')}>
          {successMessage}
        </Alert>
      )}
      {actionError && (
        <Alert severity="error" role="alert" onClose={() => setActionError('')}>
          {actionError}
        </Alert>
      )}

      {error && !loading ? (
        <ErrorState message={error} onRetry={() => setReloadKey((value) => value + 1)} />
      ) : loading ? (
        <LoadingState message="در حال دریافت نوبت‌ها..." />
      ) : list.length === 0 ? (
        <EmptyState
          title={hasActiveFilters ? 'نوبتی با این فیلترها یافت نشد' : 'نوبتی ثبت نشده است'}
          description={
            hasActiveFilters
              ? 'فیلترها را تغییر دهید یا فیلترها را پاک کنید.'
              : 'نوبت‌های جدید بیماران و پزشکان اینجا نمایش داده می‌شوند.'
          }
          actionLabel={hasActiveFilters ? 'پاک‌کردن فیلترها' : undefined}
          onAction={hasActiveFilters ? handleClearFilters : undefined}
        />
      ) : (
        <>
          <Typography variant="caption" color="text.secondary">
            {totalElements.toLocaleString('fa-IR')} نوبت یافت شد
          </Typography>

          {isDesktop ? (
            <TableContainer component={Card}>
              <Table aria-label="جدول نوبت‌ها">
                <TableHead>
                  <TableRow>
                    <TableCell>شناسه</TableCell>
                    <TableCell>وضعیت</TableCell>
                    <TableCell>پزشک</TableCell>
                    <TableCell>بیمار</TableCell>
                    <TableCell>تاریخ و ساعت</TableCell>
                    <TableCell>نوع ویزیت</TableCell>
                    <TableCell>مبلغ</TableCell>
                    <TableCell>عملیات</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {list.map((appointment) => (
                    <TableRow key={appointment.id} hover>
                      <TableCell>
                        #{formatPersianPlainNumber(appointment.id)}
                      </TableCell>
                      <TableCell>
                        <Chip
                          label={appointmentStatusLabel(appointment.status)}
                          color={appointmentStatusColor(appointment.status)}
                          size="small"
                        />
                        {renderPaymentDeadline(appointment)}
                      </TableCell>
                      <TableCell>{renderDoctor(appointment)}</TableCell>
                      <TableCell>{renderPatient(appointment)}</TableCell>
                      <TableCell>
                        <Stack spacing={0.25}>
                          <Typography variant="body2">
                            {formatAppointmentDate(appointment.startAt)}
                          </Typography>
                          <Typography variant="caption" color="text.secondary">
                            {formatAppointmentTime(appointment.startAt)}
                          </Typography>
                        </Stack>
                      </TableCell>
                      <TableCell>
                        {appointmentSessionTypeLabel(appointment.sessionType)}
                      </TableCell>
                      <TableCell>{formatToman(appointment.priceAmount)}</TableCell>
                      <TableCell>{renderActions(appointment)}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableContainer>
          ) : (
            <Stack spacing={2}>
              {list.map((appointment) => (
                <Card key={appointment.id}>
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
                        <Typography
                          variant="caption"
                          color="text.secondary"
                          sx={{ fontWeight: 700 }}
                        >
                          نوبت #{formatPersianPlainNumber(appointment.id)}
                        </Typography>
                        <Chip
                          label={appointmentStatusLabel(appointment.status)}
                          color={appointmentStatusColor(appointment.status)}
                          size="small"
                        />
                      </Box>
                      {renderPaymentDeadline(appointment)}
                      <Stack spacing={0.5}>
                        <Typography variant="body2">
                          پزشک: {appointment.doctor?.name || appointment.doctorName || '—'}
                          {appointment.doctor?.specialty?.name || appointment.specialtyName
                            ? ` (${appointment.doctor?.specialty?.name || appointment.specialtyName})`
                            : ''}
                        </Typography>
                        <Typography variant="body2" color="text.secondary">
                          بیمار: {renderPatient(appointment)}
                        </Typography>
                        <Typography variant="body2" color="text.secondary">
                          تاریخ: {formatAppointmentDate(appointment.startAt)}
                        </Typography>
                        <Typography variant="body2" color="text.secondary">
                          ساعت: {formatAppointmentTime(appointment.startAt)}
                        </Typography>
                        <Typography variant="body2" color="text.secondary">
                          نوع ویزیت: {appointmentSessionTypeLabel(appointment.sessionType)}
                        </Typography>
                        <Typography variant="body2" color="text.secondary">
                          مبلغ: {formatToman(appointment.priceAmount)}
                        </Typography>
                      </Stack>
                      {renderActions(appointment)}
                    </Stack>
                  </CardContent>
                </Card>
              ))}
            </Stack>
          )}

          <SimplePagination
            page={filters.page}
            totalPages={totalPages}
            onChange={(p) => updateFilters({ page: p })}
            disabled={loading}
            ariaLabel="صفحه‌بندی نوبت‌های ادمین"
          />
        </>
      )}

      <Dialog
        open={confirmDialog !== null}
        onClose={closeConfirm}
        maxWidth="xs"
        fullWidth
      >
        <DialogTitle>
          {confirmDialog?.type === 'exemption' ? 'معافیت لغو اضطراری' : 'لغو نوبت'}
        </DialogTitle>
        <DialogContent>
          {confirmDialog && (
            <Stack spacing={2} sx={{ mt: 1 }}>
              <Typography variant="body2" color="text.secondary">
                {confirmDialog.type === 'exemption'
                  ? 'با ثبت معافیت اضطراری، جریمه لغو پزشک بخشیده می‌شود. دلیل الزامی است.'
                  : 'آیا از لغو این نوبت مطمئن هستید؟'}
              </Typography>
              <Typography variant="body2">
                نوبت #{formatPersianPlainNumber(confirmDialog.appointment.id)} —{' '}
                {renderPatient(confirmDialog.appointment)}
              </Typography>
              <TextField
                label={
                  confirmDialog.type === 'exemption'
                    ? 'دلیل معافیت اضطراری'
                    : 'دلیل لغو (اختیاری)'
                }
                value={reasonInput}
                onChange={(event) => setReasonInput(event.target.value)}
                multiline
                rows={3}
                fullWidth
                required={confirmDialog.type === 'exemption'}
                disabled={actionLoading !== null}
              />
            </Stack>
          )}
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button onClick={closeConfirm} disabled={actionLoading !== null}>
            انصراف
          </Button>
          <Button
            variant="contained"
            color={confirmDialog?.type === 'exemption' ? 'warning' : 'error'}
            onClick={() => void handleConfirmAction()}
            disabled={
              actionLoading !== null ||
              (confirmDialog?.type === 'exemption' && !reasonInput.trim())
            }
          >
            {actionLoading !== null
              ? 'در حال ثبت...'
              : confirmDialog?.type === 'exemption'
              ? 'تأیید معافیت'
              : 'تأیید لغو'}
          </Button>
        </DialogActions>
      </Dialog>
    </Stack>
  );
}

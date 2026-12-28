import React, { useCallback, useEffect, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardActionArea,
  CardContent,
  FormControl,
  FormHelperText,
  Grid,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  TextField,
  Typography
} from '@mui/material';
import {
  AccountBalanceWallet as WalletIcon,
  EventAvailable as AppointmentIcon,
  HelpOutlined as OtherIcon,
  ArrowForward as BackIcon
} from '@mui/icons-material';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import {
  ticketService,
  toTicketError,
  type CreateTicketRequest,
  type TicketCategory,
  type TicketMetaResponse
} from '../../services/ticketService';
import { walletService, type WalletTransactionItem } from '../../services/walletService';
import { financialService, type DoctorLedgerEntry } from '../../services/financialService';
import {
  appointmentService,
  type AppointmentSummary
} from '../../services/appointmentService';
import {
  TICKET_CATEGORY_DESCRIPTIONS,
  TICKET_CATEGORY_TITLES,
  formatDateTime,
  formatToman,
  sessionTypeLabel,
  walletTransactionTypeLabel,
  doctorTransactionTypeLabel
} from './ticketLabels';

interface TicketNewPageProps {
  role: 'PATIENT' | 'DOCTOR';
  initialParams?: Record<string, unknown>;
  onNavigate: (screenId: string, params?: Record<string, unknown>) => void;
}

const CATEGORY_ICONS: Record<TicketCategory, React.ReactNode> = {
  WALLET_TRANSACTION: <WalletIcon sx={{ fontSize: 44 }} color="primary" />,
  APPOINTMENT_SESSION: <AppointmentIcon sx={{ fontSize: 44 }} color="secondary" />,
  OTHER: <OtherIcon sx={{ fontSize: 44 }} color="warning" />
};

const CATEGORY_ORDER: TicketCategory[] = [
  'WALLET_TRANSACTION',
  'APPOINTMENT_SESSION',
  'OTHER'
];

const REFS_PAGE_SIZE = 20;

interface ReferencePagerProps {
  page: number;
  totalPages: number;
  disabled: boolean;
  onChange: (nextPage: number) => void;
}

function ReferencePager({ page, totalPages, disabled, onChange }: ReferencePagerProps) {
  if (totalPages <= 1) return null;
  return (
    <Stack
      direction="row"
      spacing={1}
      sx={{ alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap' }}
    >
      <Button
        size="small"
        variant="outlined"
        disabled={disabled || page === 0}
        onClick={() => onChange(Math.max(0, page - 1))}
      >
        صفحه قبلی
      </Button>
      <Typography variant="caption" color="text.secondary">
        صفحه {(page + 1).toLocaleString('fa-IR')} از {totalPages.toLocaleString('fa-IR')}
      </Typography>
      <Button
        size="small"
        variant="outlined"
        disabled={disabled || page >= totalPages - 1}
        onClick={() => onChange(page + 1)}
      >
        صفحه بعدی
      </Button>
    </Stack>
  );
}

const isCategory = (value: unknown): value is TicketCategory =>
  value === 'WALLET_TRANSACTION' || value === 'APPOINTMENT_SESSION' || value === 'OTHER';

const parsePositiveId = (value: unknown): string => {
  if (value === null || value === undefined || value === '') return '';
  const number = Number(value);
  return Number.isSafeInteger(number) && number > 0 ? String(number) : '';
};

interface TicketInitialParams {
  category: TicketCategory | '';
  appointmentId: string;
  walletTransactionId: string;
  doctorFinancialTransactionId: string;
}

/** Reads prefill values from navigation state and the query string. */
function readInitialParams(provided?: Record<string, unknown>): TicketInitialParams {
  const search =
    typeof window !== 'undefined' && window.location.search
      ? new URLSearchParams(window.location.search)
      : null;
  const state =
    typeof window !== 'undefined' && window.history.state && typeof window.history.state === 'object'
      ? (window.history.state as Record<string, unknown>)
      : {};
  const pick = (key: string): unknown => {
    if (provided && provided[key] !== undefined && provided[key] !== null) return provided[key];
    const fromQuery = search?.get(key);
    if (fromQuery !== null && fromQuery !== undefined) return fromQuery;
    return state[key];
  };

  const rawCategory = pick('category');
  const category = isCategory(rawCategory) ? rawCategory : '';
  const appointmentId = parsePositiveId(pick('appointmentId'));
  return {
    category: category || (appointmentId ? 'APPOINTMENT_SESSION' : ''),
    appointmentId,
    walletTransactionId: parsePositiveId(pick('walletTransactionId')),
    doctorFinancialTransactionId: parsePositiveId(pick('doctorFinancialTransactionId'))
  };
}

function appointmentOptionLabel(appointment: AppointmentSummary, role: 'PATIENT' | 'DOCTOR'): string {
  const date = new Date(appointment.startAt);
  const datePart = Number.isNaN(date.getTime())
    ? '—'
    : date.toLocaleDateString('fa-IR-u-ca-persian', {
        year: 'numeric',
        month: 'long',
        day: 'numeric',
        timeZone: 'Asia/Tehran'
      });
  const timePart = Number.isNaN(date.getTime())
    ? '—'
    : date.toLocaleTimeString('fa-IR-u-ca-persian', {
        hour: '2-digit',
        minute: '2-digit',
        timeZone: 'Asia/Tehran'
      });
  const otherParty =
    role === 'PATIENT'
      ? appointment.doctor?.name || appointment.doctorName || 'پزشک'
      : appointment.patient?.name || appointment.patientName || 'بیمار';
  return `نوبت #${appointment.id.toLocaleString('fa-IR')} — ${datePart}، ساعت ${timePart} — ${sessionTypeLabel(
    appointment.sessionType
  )} — ${otherParty}`;
}

export default function TicketNewPage({ role, initialParams, onNavigate }: TicketNewPageProps) {
  const [initial] = useState<TicketInitialParams>(() => readInitialParams(initialParams));
  const [step, setStep] = useState<'category' | 'form'>(initial.category ? 'form' : 'category');
  const [category, setCategory] = useState<TicketCategory | ''>(initial.category);

  const [meta, setMeta] = useState<TicketMetaResponse | null>(null);
  const [metaLoading, setMetaLoading] = useState(true);
  const [metaError, setMetaError] = useState('');
  const [metaReloadKey, setMetaReloadKey] = useState(0);

  const [issueType, setIssueType] = useState('');
  const [subject, setSubject] = useState('');
  const [description, setDescription] = useState('');
  const [walletTransactionId, setWalletTransactionId] = useState(initial.walletTransactionId);
  const [doctorFinancialTransactionId, setDoctorFinancialTransactionId] = useState(
    initial.doctorFinancialTransactionId
  );
  const [appointmentId, setAppointmentId] = useState(initial.appointmentId);

  const [walletTransactions, setWalletTransactions] = useState<WalletTransactionItem[]>([]);
  const [ledgerEntries, setLedgerEntries] = useState<DoctorLedgerEntry[]>([]);
  const [appointments, setAppointments] = useState<AppointmentSummary[]>([]);
  const [refsLoading, setRefsLoading] = useState(false);
  const [refsError, setRefsError] = useState('');
  const [refsPage, setRefsPage] = useState(0);
  const [refsTotalPages, setRefsTotalPages] = useState(0);

  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    let alive = true;
    setMetaLoading(true);
    setMetaError('');
    ticketService
      .getMeta()
      .then((res) => {
        if (!alive) return;
        setMeta(res);
        if (initial.category && !res?.categories?.some((item) => item.category === initial.category)) {
          setCategory('');
          setStep('category');
        }
      })
      .catch((err: unknown) => {
        if (!alive) return;
        setMetaError(toTicketError(err, 'خطا در دریافت دسته‌های تیکت.').message);
      })
      .finally(() => {
        if (alive) setMetaLoading(false);
      });
    return () => {
      alive = false;
    };
  }, [metaReloadKey, initial.category]);

  const loadReferences = useCallback(async () => {
    if (category !== 'WALLET_TRANSACTION' && category !== 'APPOINTMENT_SESSION') {
      setWalletTransactions([]);
      setLedgerEntries([]);
      setAppointments([]);
      setRefsTotalPages(0);
      setRefsError('');
      return;
    }
    setRefsLoading(true);
    setRefsError('');
    try {
      if (category === 'WALLET_TRANSACTION') {
        if (role === 'PATIENT') {
          const res = await walletService.listTransactions({
            page: refsPage,
            size: REFS_PAGE_SIZE
          });
          setWalletTransactions(res?.content || []);
          setLedgerEntries([]);
          setRefsTotalPages(res?.totalPages || 0);
        } else {
          const res = await financialService.listDoctorLedger({
            page: refsPage,
            size: REFS_PAGE_SIZE
          });
          setLedgerEntries(res?.content || []);
          setWalletTransactions([]);
          setRefsTotalPages(res?.totalPages || 0);
        }
      } else {
        const res =
          role === 'PATIENT'
            ? await appointmentService.listMyAppointments({
                page: refsPage,
                size: REFS_PAGE_SIZE
              })
            : await appointmentService.getDoctorOwnAppointments({
                page: refsPage,
                size: REFS_PAGE_SIZE
              });
        setAppointments(res?.content || []);
        setRefsTotalPages(res?.totalPages || 0);
      }
    } catch (err: unknown) {
      setRefsError(toTicketError(err, 'خطا در دریافت اطلاعات مرتبط.').message);
    } finally {
      setRefsLoading(false);
    }
  }, [category, role, refsPage]);

  useEffect(() => {
    loadReferences();
  }, [loadReferences]);

  const selectedCategoryMeta = meta?.categories?.find((item) => item.category === category) || null;
  const issueOptions = selectedCategoryMeta?.issueTypes || [];

  const clearFieldError = (field: string) => {
    setFieldErrors((previous) => (previous[field] ? { ...previous, [field]: '' } : previous));
  };

  const chooseCategory = (next: TicketCategory) => {
    if (submitting) return;
    setCategory(next);
    setIssueType('');
    setWalletTransactionId('');
    setDoctorFinancialTransactionId('');
    setAppointmentId('');
    setRefsPage(0);
    setRefsTotalPages(0);
    setFieldErrors({});
    setFormError('');
    setStep('form');
  };

  const handleSubmit = async (event: React.FormEvent) => {
    event.preventDefault();
    if (submitting) return;

    const errors: Record<string, string> = {};
    if (!category) {
      errors.category = 'دسته تیکت را انتخاب کنید.';
    } else {
      if (!issueOptions.some((option) => option.issueType === issueType)) {
        errors.issueType = issueType
          ? 'نوع مشکل با دسته انتخاب‌شده سازگار نیست.'
          : 'نوع مشکل را انتخاب کنید.';
      }
    }

    const trimmedSubject = subject.trim();
    const trimmedDescription = description.trim();
    if (!trimmedSubject) {
      errors.subject = 'عنوان تیکت الزامی است.';
    } else if (trimmedSubject.length > 150) {
      errors.subject = 'عنوان تیکت حداکثر ۱۵۰ کاراکتر است.';
    }
    if (!trimmedDescription) {
      errors.description = 'شرح مشکل الزامی است.';
    } else if (trimmedDescription.length < 10) {
      errors.description = 'شرح مشکل باید حداقل ۱۰ کاراکتر باشد.';
    } else if (trimmedDescription.length > 2000) {
      errors.description = 'شرح مشکل حداکثر ۲۰۰۰ کاراکتر است.';
    }
    if (category === 'APPOINTMENT_SESSION' && !appointmentId) {
      errors.appointmentId = 'نوبت مرتبط را انتخاب کنید.';
    }

    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      setFormError('لطفاً خطاهای فرم را برطرف کنید.');
      return;
    }

    const payload: CreateTicketRequest = {
      category: category as TicketCategory,
      issueType: issueType as CreateTicketRequest['issueType'],
      subject: trimmedSubject,
      description: trimmedDescription
    };
    if (category === 'WALLET_TRANSACTION') {
      if (role === 'PATIENT' && walletTransactionId) {
        payload.walletTransactionId = Number(walletTransactionId);
      }
      if (role === 'DOCTOR' && doctorFinancialTransactionId) {
        payload.doctorFinancialTransactionId = Number(doctorFinancialTransactionId);
      }
    } else if (category === 'APPOINTMENT_SESSION') {
      payload.appointmentId = Number(appointmentId);
    }

    setSubmitting(true);
    setFormError('');
    setFieldErrors({});
    try {
      const created = await ticketService.create(payload);
      onNavigate('ticket-detail', {
        id: created.id,
        successMessage: 'تیکت شما با موفقیت ثبت شد.'
      });
    } catch (err: unknown) {
      const info = toTicketError(err, 'خطا در ثبت تیکت.');
      setFormError(info.message);
      setFieldErrors(info.fieldErrors);
    } finally {
      setSubmitting(false);
    }
  };

  if (metaLoading) {
    return <LoadingState message="در حال دریافت اطلاعات فرم تیکت..." />;
  }

  if (metaError) {
    return (
      <Stack spacing={2}>
        <ErrorState message={metaError} onRetry={() => setMetaReloadKey((value) => value + 1)} />
        <Button variant="outlined" onClick={() => onNavigate('tickets-list')}>
          بازگشت به تیکت‌های من
        </Button>
      </Stack>
    );
  }

  if (!meta?.categories?.length) {
    return (
      <EmptyState
        title="امکان ثبت تیکت وجود ندارد"
        description="در حال حاضر دسته‌ای برای ثبت تیکت در دسترس نیست."
        actionLabel="بازگشت به تیکت‌های من"
        onAction={() => onNavigate('tickets-list')}
      />
    );
  }

  return (
    <Stack spacing={3}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
          ثبت تیکت جدید
        </Typography>
        <Typography variant="body2" color="text.secondary">
          {step === 'category'
            ? 'مرحله ۱ از ۲: موضوع تیکت را انتخاب کنید'
            : 'مرحله ۲ از ۲: جزئیات مشکل را وارد کنید'}
        </Typography>
      </Box>

      {step === 'category' ? (
        <Grid container spacing={2.5}>
          {CATEGORY_ORDER.filter((item) => meta.categories.some((c) => c.category === item)).map(
            (item) => (
              <Grid key={item} size={{ xs: 12, md: 4 }}>
                <Card sx={{ height: '100%' }}>
                  <CardActionArea
                    onClick={() => chooseCategory(item)}
                    aria-label={`انتخاب دسته ${TICKET_CATEGORY_TITLES[item]}`}
                    sx={{ height: '100%', p: 1.5, borderRadius: 3 }}
                  >
                    <CardContent>
                      <Stack spacing={2} sx={{ alignItems: 'center', textAlign: 'center', py: 1 }}>
                        {CATEGORY_ICONS[item]}
                        <Typography variant="h6" sx={{ fontWeight: 800 }}>
                          {TICKET_CATEGORY_TITLES[item]}
                        </Typography>
                        <Typography variant="body2" color="text.secondary">
                          {TICKET_CATEGORY_DESCRIPTIONS[item]}
                        </Typography>
                      </Stack>
                    </CardContent>
                  </CardActionArea>
                </Card>
              </Grid>
            )
          )}
          <Grid size={12}>
            <Button variant="outlined" onClick={() => onNavigate('tickets-list')}>
              بازگشت به تیکت‌های من
            </Button>
          </Grid>
        </Grid>
      ) : (
        <Box component="form" onSubmit={handleSubmit} noValidate>
          <Stack spacing={3}>
            <Card>
              <CardContent>
                <Stack
                  direction={{ xs: 'column', sm: 'row' }}
                  spacing={1.5}
                  sx={{ justifyContent: 'space-between', alignItems: { xs: 'flex-start', sm: 'center' } }}
                >
                  <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
                    {category ? CATEGORY_ICONS[category] : null}
                    <Box>
                      <Typography variant="caption" color="text.secondary">
                        دسته انتخاب‌شده
                      </Typography>
                      <Typography variant="h6" sx={{ fontWeight: 700 }}>
                        {category ? TICKET_CATEGORY_TITLES[category] : '—'}
                      </Typography>
                    </Box>
                  </Stack>
                  <Button
                    variant="text"
                    startIcon={<BackIcon />}
                    onClick={() => setStep('category')}
                    disabled={submitting}
                  >
                    تغییر دسته
                  </Button>
                </Stack>
              </CardContent>
            </Card>

            {formError && (
              <Alert severity="error" role="alert">
                {formError}
              </Alert>
            )}

            <Card>
              <CardContent>
                <Stack spacing={2.5}>
                  <FormControl fullWidth error={Boolean(fieldErrors.issueType)}>
                    <InputLabel id="ticket-issue-type-label">نوع مشکل</InputLabel>
                    <Select
                      labelId="ticket-issue-type-label"
                      id="ticket-issue-type"
                      label="نوع مشکل"
                      value={issueType}
                      onChange={(e) => {
                        setIssueType(e.target.value);
                        clearFieldError('issueType');
                      }}
                      disabled={submitting}
                    >
                      {issueOptions.map((option) => (
                        <MenuItem key={option.issueType} value={option.issueType}>
                          {option.label}
                        </MenuItem>
                      ))}
                    </Select>
                    <FormHelperText>
                      {fieldErrors.issueType ||
                        (issueOptions.length === 0
                          ? 'برای این دسته نوع مشکلی تعریف نشده است.'
                          : 'نوع مشکل را از فهرست انتخاب کنید.')}
                    </FormHelperText>
                  </FormControl>

                  <TextField
                    label="عنوان تیکت"
                    value={subject}
                    onChange={(e) => {
                      setSubject(e.target.value);
                      clearFieldError('subject');
                    }}
                    required
                    disabled={submitting}
                    error={Boolean(fieldErrors.subject)}
                    helperText={
                      fieldErrors.subject ||
                      `${subject.length.toLocaleString('fa-IR')} از ۱۵۰ کاراکتر`
                    }
                    slotProps={{ htmlInput: { maxLength: 150 } }}
                  />

                  <TextField
                    label="شرح مشکل"
                    value={description}
                    onChange={(e) => {
                      setDescription(e.target.value);
                      clearFieldError('description');
                    }}
                    required
                    multiline
                    minRows={4}
                    disabled={submitting}
                    error={Boolean(fieldErrors.description)}
                    helperText={
                      fieldErrors.description ||
                      `حداقل ۱۰ و حداکثر ۲۰۰۰ کاراکتر — ${description.length.toLocaleString(
                        'fa-IR'
                      )} از ۲۰۰۰`
                    }
                    slotProps={{ htmlInput: { maxLength: 2000 } }}
                  />
                </Stack>
              </CardContent>
            </Card>

            {category === 'WALLET_TRANSACTION' && (
              <Card>
                <CardContent>
                  <Stack spacing={2}>
                    <Typography variant="h6" sx={{ fontWeight: 700 }}>
                      تراکنش مرتبط (اختیاری)
                    </Typography>
                    <Typography variant="body2" color="text.secondary">
                      {role === 'PATIENT'
                        ? 'اگر مشکل مربوط به یک تراکنش کیف پول است، آن تراکنش را انتخاب کنید.'
                        : 'اگر مشکل مربوط به یک تراکنش مالی است، آن تراکنش را انتخاب کنید.'}
                    </Typography>

                    {refsError && (
                      <Alert
                        severity="warning"
                        action={
                          <Button color="inherit" size="small" onClick={loadReferences}>
                            تلاش مجدد
                          </Button>
                        }
                      >
                        {refsError}
                      </Alert>
                    )}

                    {role === 'PATIENT' ? (
                      <FormControl fullWidth error={Boolean(fieldErrors.walletTransactionId)}>
                        <InputLabel id="wallet-transaction-label">تراکنش کیف پول</InputLabel>
                        <Select
                          labelId="wallet-transaction-label"
                          id="wallet-transaction-select"
                          label="تراکنش کیف پول"
                          value={walletTransactionId}
                          onChange={(e) => {
                            setWalletTransactionId(e.target.value);
                            clearFieldError('walletTransactionId');
                          }}
                          disabled={submitting || refsLoading}
                        >
                          <MenuItem value="">بدون ارجاع به تراکنش</MenuItem>
                          {walletTransactionId &&
                            !walletTransactions.some(
                              (transaction) => String(transaction.id) === walletTransactionId
                            ) && (
                              <MenuItem value={walletTransactionId}>
                                {`تراکنش انتخاب‌شده #${Number(walletTransactionId).toLocaleString('fa-IR')}`}
                              </MenuItem>
                            )}
                          {walletTransactions.map((transaction) => (
                            <MenuItem key={transaction.id} value={String(transaction.id)}>
                              {`تراکنش #${transaction.id.toLocaleString('fa-IR')} — ${walletTransactionTypeLabel(
                                transaction.type
                              )} — ${formatToman(transaction.amount)}${
                                transaction.description ? ` — ${transaction.description}` : ''
                              } — ${formatDateTime(transaction.createdAt)}`}
                            </MenuItem>
                          ))}
                        </Select>
                        <FormHelperText>
                          {fieldErrors.walletTransactionId ||
                            (refsLoading
                              ? 'در حال دریافت تراکنش‌های کیف پول...'
                              : walletTransactions.length === 0
                              ? 'تراکنشی برای انتخاب وجود ندارد؛ می‌توانید بدون ارجاع تیکت را ثبت کنید.'
                              : 'انتخاب تراکنش اختیاری است.')}
                        </FormHelperText>
                        <ReferencePager
                          page={refsPage}
                          totalPages={refsTotalPages}
                          disabled={refsLoading}
                          onChange={setRefsPage}
                        />
                      </FormControl>
                    ) : (
                      <FormControl fullWidth error={Boolean(fieldErrors.doctorFinancialTransactionId)}>
                        <InputLabel id="doctor-transaction-label">تراکنش مالی پزشک</InputLabel>
                        <Select
                          labelId="doctor-transaction-label"
                          id="doctor-transaction-select"
                          label="تراکنش مالی پزشک"
                          value={doctorFinancialTransactionId}
                          onChange={(e) => {
                            setDoctorFinancialTransactionId(e.target.value);
                            clearFieldError('doctorFinancialTransactionId');
                          }}
                          disabled={submitting || refsLoading}
                        >
                          <MenuItem value="">بدون ارجاع به تراکنش</MenuItem>
                          {doctorFinancialTransactionId &&
                            !ledgerEntries.some(
                              (entry) => String(entry.id) === doctorFinancialTransactionId
                            ) && (
                              <MenuItem value={doctorFinancialTransactionId}>
                                {`تراکنش مالی انتخاب‌شده #${Number(
                                  doctorFinancialTransactionId
                                ).toLocaleString('fa-IR')}`}
                              </MenuItem>
                            )}
                          {ledgerEntries.map((entry) => (
                            <MenuItem key={entry.id} value={String(entry.id)}>
                              {`تراکنش مالی #${entry.id.toLocaleString('fa-IR')} — ${doctorTransactionTypeLabel(
                                entry.transactionType
                              )} — ${formatToman(entry.amount)}${
                                entry.referenceType ? ` — ${entry.referenceType}` : ''
                              } — ${formatDateTime(entry.createdAt)}`}
                            </MenuItem>
                          ))}
                        </Select>
                        <FormHelperText>
                          {fieldErrors.doctorFinancialTransactionId ||
                            (refsLoading
                              ? 'در حال دریافت تراکنش‌های مالی...'
                              : ledgerEntries.length === 0
                              ? 'تراکنش مالی برای انتخاب وجود ندارد؛ می‌توانید بدون ارجاع تیکت را ثبت کنید.'
                              : 'انتخاب تراکنش اختیاری است.')}
                        </FormHelperText>
                        <ReferencePager
                          page={refsPage}
                          totalPages={refsTotalPages}
                          disabled={refsLoading}
                          onChange={setRefsPage}
                        />
                      </FormControl>
                    )}
                  </Stack>
                </CardContent>
              </Card>
            )}

            {category === 'APPOINTMENT_SESSION' && (
              <Card>
                <CardContent>
                  <Stack spacing={2}>
                    <Typography variant="h6" sx={{ fontWeight: 700 }}>
                      نوبت مرتبط
                    </Typography>
                    <Typography variant="body2" color="text.secondary">
                      {role === 'PATIENT'
                        ? 'نوبت موردنظر را از نوبت‌های خودتان انتخاب کنید.'
                        : 'نوبت موردنظر را از نوبت‌های خودتان انتخاب کنید.'}
                    </Typography>

                    {refsError && (
                      <Alert
                        severity="warning"
                        action={
                          <Button color="inherit" size="small" onClick={loadReferences}>
                            تلاش مجدد
                          </Button>
                        }
                      >
                        {refsError}
                      </Alert>
                    )}

                    <FormControl fullWidth error={Boolean(fieldErrors.appointmentId)}>
                      <InputLabel id="ticket-appointment-label">نوبت مرتبط</InputLabel>
                      <Select
                        labelId="ticket-appointment-label"
                        id="ticket-appointment-select"
                        label="نوبت مرتبط"
                        value={appointmentId}
                        onChange={(e) => {
                          setAppointmentId(e.target.value);
                          clearFieldError('appointmentId');
                        }}
                        disabled={submitting || refsLoading}
                      >
                        {appointmentId &&
                          !appointments.some(
                            (appointment) => String(appointment.id) === appointmentId
                          ) && (
                            <MenuItem value={appointmentId}>
                              {`نوبت انتخاب‌شده #${Number(appointmentId).toLocaleString('fa-IR')}`}
                            </MenuItem>
                          )}
                        {appointments.map((appointment) => (
                          <MenuItem key={appointment.id} value={String(appointment.id)}>
                            {appointmentOptionLabel(appointment, role)}
                          </MenuItem>
                        ))}
                      </Select>
                      <FormHelperText>
                        {fieldErrors.appointmentId ||
                          (refsLoading
                            ? 'در حال دریافت نوبت‌ها...'
                            : appointments.length === 0
                            ? 'نوبتی برای انتخاب وجود ندارد.'
                            : 'انتخاب نوبت برای این دسته الزامی است.')}
                      </FormHelperText>
                      <ReferencePager
                        page={refsPage}
                        totalPages={refsTotalPages}
                        disabled={refsLoading}
                        onChange={setRefsPage}
                      />
                    </FormControl>
                  </Stack>
                </CardContent>
              </Card>
            )}

            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5} sx={{ justifyContent: 'flex-end' }}>
              <Button
                variant="outlined"
                onClick={() => onNavigate('tickets-list')}
                disabled={submitting}
              >
                انصراف
              </Button>
              <Button type="submit" variant="contained" size="large" disabled={submitting}>
                {submitting ? 'در حال ثبت...' : 'ثبت تیکت'}
              </Button>
            </Stack>
          </Stack>
        </Box>
      )}
    </Stack>
  );
}

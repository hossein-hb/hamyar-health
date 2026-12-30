import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Link,
  Stack,
  TextField,
  Typography
} from '@mui/material';
import {
  ContentCopy as CopyIcon,
  LinkOff as LinkOffIcon,
  OpenInNew as OpenInNewIcon,
  Send as SendIcon,
  VideoCall as VideoCallIcon
} from '@mui/icons-material';
import {
  appointmentService,
  type AppointmentStatus,
  type FallbackLinkInfo
} from '../../services/appointmentService';
import type { UserRole } from '../../types/auth';
import { ErrorState } from '../../components/common/StateFeedback';
import { extractErrorMessage, extractFieldErrors } from '../../utils/errorUtils';
import { formatDateTime } from '../tickets/ticketLabels';

interface FallbackLinkSectionProps {
  appointmentId: number;
  role?: UserRole;
  status: AppointmentStatus;
  endAt: string;
}

/**
 * The backend answers `404 RES-001` for three different cases: an unknown appointment, an
 * appointment without a virtual session, and an appointment without a stored link. Only the last
 * one carries this message, so only that one is read as "no link registered".
 */
const NO_LINK_MESSAGE = 'لینک جایگزین برای این نوبت ثبت نشده است';
/** Deadline feedback shown when the browser clock is already at or past the appointment end. */
const DEADLINE_MESSAGE = 'مهلت ثبت لینک جایگزین این نوبت گذشته است';
/** Largest delay a single timer accepts; longer waits are re-armed in steps. */
const MAX_TIMER_DELAY = 2_147_000_000;
/** The only host this frontend opens; the backend stays the authoritative validator. */
const MEET_HOSTNAME = 'meet.google.com';
/** Statuses in which the backend lets the doctor store a link. */
const SUBMITTABLE_STATUSES: AppointmentStatus[] = ['PENDING', 'CONFIRMED'];

function errorRecord(err: unknown): { status?: number; code?: string; message?: string } {
  if (!err || typeof err !== 'object') return {};
  return err as { status?: number; code?: string; message?: string };
}

function isNoLinkError(err: unknown): boolean {
  const record = errorRecord(err);
  return (
    record.status === 404 &&
    record.code === 'RES-001' &&
    typeof record.message === 'string' &&
    record.message.trim() === NO_LINK_MESSAGE
  );
}

function isCode(err: unknown, status: number, code: string): boolean {
  const record = errorRecord(err);
  return record.status === status && record.code === code;
}

/**
 * Only a plain Google Meet HTTPS URL may be opened or copied. The check is defense in depth:
 * the backend remains the authoritative validator. The stored URL is returned unchanged.
 */
function safeHttpsUrl(raw?: string | null): string | null {
  if (!raw) return null;
  if (!/^https:\/\//i.test(raw)) return null;
  if (raw.includes('?') || raw.includes('#')) return null;
  // `URL` drops the default port and hides userinfo in different fields, so read the raw authority.
  const authority = raw.slice('https://'.length).split(/[\/?#\\]/)[0] ?? '';
  if (authority.includes(':') || authority.includes('@')) return null;
  let parsed: URL;
  try {
    parsed = new URL(raw);
  } catch {
    return null;
  }
  if (parsed.protocol !== 'https:') return null;
  if (parsed.hostname.toLowerCase() !== MEET_HOSTNAME) return null;
  if (parsed.username || parsed.password || parsed.port) return null;
  if (parsed.search || parsed.hash) return null;
  return raw;
}

function isExpiredAt(expiresAt: string, nowMs: number): boolean {
  const expiresMs = Date.parse(expiresAt);
  if (!Number.isFinite(expiresMs)) return true;
  return nowMs >= expiresMs;
}

/**
 * Reports whether the appointment end time is still ahead, using one independent timer. The
 * timer targets the absolute deadline, re-arms in steps when the wait is longer than one timer
 * can carry, and reads the clock in the callback so a late callback still reads as ended. An
 * invalid deadline always reads as ended. `refresh` re-reads the clock on demand, e.g. right
 * before a submission.
 */
function useEndTimeReached(
  appointmentKey: number,
  endAt: string
): { beforeEnd: boolean; refresh: () => void } {
  const endKey = `${appointmentKey}|${endAt}`;
  const [clock, setClock] = useState<{ key: string; nowMs: number }>(() => ({
    key: endKey,
    nowMs: Date.now()
  }));
  const [step, setStep] = useState(0);
  const endAtMs = Date.parse(endAt);
  const nowMs = clock.key === endKey ? clock.nowMs : Date.now();

  const refresh = useCallback(() => {
    setClock({ key: endKey, nowMs: Date.now() });
    setStep((current) => current + 1);
  }, [endKey]);

  // Refresh the clock and drop the old timer when the appointment or its end time changes.
  useEffect(() => {
    setClock({ key: endKey, nowMs: Date.now() });
    setStep(0);
  }, [endKey]);

  useEffect(() => {
    if (!Number.isFinite(endAtMs)) return;
    const remaining = endAtMs - Date.now();
    if (remaining <= 0) return;
    const timer = window.setTimeout(() => {
      refresh();
    }, Math.min(remaining, MAX_TIMER_DELAY));
    return () => window.clearTimeout(timer);
  }, [endKey, endAtMs, step, refresh]);

  const beforeEnd = Number.isFinite(endAtMs) && nowMs < endAtMs;
  return { beforeEnd, refresh };
}

/**
 * All appointment-scoped state carries the id of the appointment that owns it. State of another
 * appointment is never shown, even on the render that happens before the reset effect runs.
 */
interface FallbackLinkState {
  appointmentId: number;
  link: FallbackLinkInfo | null;
  noLink: boolean;
  loading: boolean;
  loadError: string;
  draftUrl: string;
  fieldError: string;
  submitError: string;
  reloadError: string;
  reloadFailed: boolean;
  submitting: boolean;
  feedback: string;
  copyFeedback: string;
  copyFailed: boolean;
}

function emptyLinkState(appointmentId: number): FallbackLinkState {
  return {
    appointmentId,
    link: null,
    noLink: false,
    loading: true,
    loadError: '',
    draftUrl: '',
    fieldError: '',
    submitError: '',
    reloadError: '',
    reloadFailed: false,
    submitting: false,
    feedback: '',
    copyFeedback: '',
    copyFailed: false
  };
}

export default function FallbackLinkSection({
  appointmentId,
  role,
  status,
  endAt
}: FallbackLinkSectionProps) {
  const [stored, setState] = useState<FallbackLinkState>(() => emptyLinkState(appointmentId));
  const [nowMs, setNowMs] = useState(() => Date.now());
  const [timerStep, setTimerStep] = useState(0);
  const mountedRef = useRef(true);
  const requestRef = useRef(0);
  const submitRef = useRef(0);
  const submittingRef = useRef(false);
  const appointmentIdRef = useRef(appointmentId);
  // Updated during render so no async response can see an older appointment id.
  appointmentIdRef.current = appointmentId;

  const { beforeEnd, refresh: refreshEndTime } = useEndTimeReached(appointmentId, endAt);
  // Only state owned by the appointment being rendered may reach the UI.
  const state = stored.appointmentId === appointmentId ? stored : emptyLinkState(appointmentId);
  const {
    link,
    noLink,
    loading,
    loadError,
    draftUrl,
    fieldError,
    submitError,
    reloadError,
    reloadFailed,
    submitting,
    feedback,
    copyFeedback,
    copyFailed
  } = state;

  const applyFor = useCallback(
    (targetAppointmentId: number, patch: Partial<Omit<FallbackLinkState, 'appointmentId'>>) => {
      setState((previous) =>
        previous.appointmentId === targetAppointmentId ? { ...previous, ...patch } : previous
      );
    },
    []
  );

  const isDoctor = role === 'DOCTOR';
  const expired = link ? isExpiredAt(link.expiresAt, nowMs) : false;
  const safeUrl = link && !expired ? safeHttpsUrl(link.url) : null;
  // No form while the current link state is unknown after a failed conflict reload.
  const canSubmit =
    isDoctor &&
    SUBMITTABLE_STATUSES.includes(status) &&
    beforeEnd &&
    !reloadFailed &&
    (!link || expired);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const load = useCallback(async () => {
    const targetAppointmentId = appointmentId;
    const requestId = ++requestRef.current;
    const isCurrent = () =>
      mountedRef.current &&
      requestId === requestRef.current &&
      targetAppointmentId === appointmentIdRef.current;
    applyFor(targetAppointmentId, {
      loading: true,
      loadError: '',
      noLink: false,
      reloadFailed: false
    });
    try {
      const data = await appointmentService.getFallbackLink(targetAppointmentId);
      if (!isCurrent()) return;
      applyFor(targetAppointmentId, { link: data, reloadFailed: false });
      setNowMs(Date.now());
    } catch (err: unknown) {
      if (!isCurrent()) return;
      if (isNoLinkError(err)) {
        applyFor(targetAppointmentId, { link: null, noLink: true });
      } else {
        applyFor(targetAppointmentId, {
          link: null,
          loadError: extractErrorMessage(err, 'خطا در دریافت لینک جایگزین.')
        });
      }
    } finally {
      if (isCurrent()) applyFor(targetAppointmentId, { loading: false });
    }
  }, [appointmentId, applyFor]);

  useEffect(() => {
    setState(emptyLinkState(appointmentId));
    // Invalidate any pending submission of the previous appointment.
    submitRef.current += 1;
    submittingRef.current = false;
    void load();
  }, [appointmentId, load]);

  // Mark the link expired exactly when expiresAt is reached, without polling.
  useEffect(() => {
    if (!link) return;
    const expiresMs = Date.parse(link.expiresAt);
    if (!Number.isFinite(expiresMs)) return;
    const remaining = expiresMs - Date.now();
    if (remaining <= 0) return;
    const timer = window.setTimeout(() => {
      if (!mountedRef.current) return;
      // Uses the absolute server timestamp: a late callback is still read as expired.
      setNowMs(Date.now());
      // Re-arm so a wait longer than one timer can carry reaches the exact boundary.
      setTimerStep((step) => step + 1);
    }, Math.min(remaining, MAX_TIMER_DELAY));
    return () => window.clearTimeout(timer);
  }, [link, timerStep]);

  /**
   * Reloads the stored link after a 409 so the shown value matches the server. The previous
   * state is cleared first: after a conflict the UI must not claim that no link exists, and
   * must not keep a stale link.
   */
  const reloadAfterConflict = useCallback(async () => {
    const targetAppointmentId = appointmentId;
    const requestId = ++requestRef.current;
    const isCurrent = () =>
      mountedRef.current &&
      requestId === requestRef.current &&
      targetAppointmentId === appointmentIdRef.current;
    applyFor(targetAppointmentId, { reloadError: '', noLink: false, link: null, reloadFailed: false });
    try {
      const data = await appointmentService.getFallbackLink(targetAppointmentId);
      if (!isCurrent()) return;
      applyFor(targetAppointmentId, { link: data, noLink: false, reloadFailed: false });
      setNowMs(Date.now());
    } catch (err: unknown) {
      if (!isCurrent()) return;
      applyFor(targetAppointmentId, {
        link: null,
        noLink: false,
        reloadFailed: true,
        reloadError: extractErrorMessage(err, 'دریافت لینک فعلی ناموفق بود. لطفاً دوباره تلاش کنید.')
      });
    }
  }, [appointmentId, applyFor]);

  const handleSubmit = async (event: React.FormEvent) => {
    event.preventDefault();
    const targetAppointmentId = appointmentId;
    if (submittingRef.current) return;
    applyFor(targetAppointmentId, {
      fieldError: '',
      submitError: '',
      reloadError: '',
      feedback: ''
    });
    const value = draftUrl.trim();
    if (!value) {
      applyFor(targetAppointmentId, { fieldError: 'آدرس لینک الزامی است.' });
      return;
    }
    if (!safeHttpsUrl(value)) {
      applyFor(targetAppointmentId, { fieldError: 'یک آدرس HTTPS معتبر وارد کنید.' });
      return;
    }
    // Read the clock right before the request: a delayed or throttled timer must not allow a
    // submission after the deadline, and an invalid deadline never permits one.
    const endAtMs = Date.parse(endAt);
    if (!Number.isFinite(endAtMs) || Date.now() >= endAtMs) {
      refreshEndTime();
      applyFor(targetAppointmentId, { submitError: DEADLINE_MESSAGE });
      return;
    }
    submittingRef.current = true;
    applyFor(targetAppointmentId, { submitting: true });
    const submitId = ++submitRef.current;
    const isCurrent = () =>
      mountedRef.current &&
      submitId === submitRef.current &&
      targetAppointmentId === appointmentIdRef.current;
    try {
      const saved = await appointmentService.submitFallbackLink(targetAppointmentId, {
        url: value
      });
      if (!isCurrent()) return;
      applyFor(targetAppointmentId, {
        link: saved,
        noLink: false,
        reloadFailed: false,
        draftUrl: '',
        feedback: 'لینک جلسه جایگزین ثبت شد.'
      });
      setNowMs(Date.now());
    } catch (err: unknown) {
      if (!isCurrent()) return;
      if (isCode(err, 422, 'VAL-010')) {
        applyFor(targetAppointmentId, {
          fieldError: extractFieldErrors(err).url ?? extractErrorMessage(err, 'آدرس لینک معتبر نیست.')
        });
      } else if (isCode(err, 422, 'BIZ-010')) {
        applyFor(targetAppointmentId, {
          submitError: extractErrorMessage(err, 'امکان ثبت لینک برای این نوبت وجود ندارد.')
        });
      } else if (isCode(err, 409, 'BIZ-004')) {
        applyFor(targetAppointmentId, {
          submitError: extractErrorMessage(
            err,
            'لینک جایگزین معتبری برای این نوبت وجود دارد و قابل تغییر نیست.'
          )
        });
        await reloadAfterConflict();
      } else {
        applyFor(targetAppointmentId, {
          submitError: extractErrorMessage(err, 'ثبت لینک جایگزین ناموفق بود. دوباره تلاش کنید.')
        });
      }
    } finally {
      // A stale finally must not clear the submitting state of a newer request.
      if (isCurrent()) {
        submittingRef.current = false;
        applyFor(targetAppointmentId, { submitting: false });
      }
    }
  };

  const handleCopy = async () => {
    const targetAppointmentId = appointmentId;
    applyFor(targetAppointmentId, { copyFeedback: '', copyFailed: false });
    if (!safeUrl) return;
    const clipboard = typeof navigator !== 'undefined' ? navigator.clipboard : undefined;
    if (!clipboard || typeof clipboard.writeText !== 'function') {
      applyFor(targetAppointmentId, {
        copyFailed: true,
        copyFeedback: 'کپی کردن در این مرورگر پشتیبانی نمی‌شود.'
      });
      return;
    }
    try {
      await clipboard.writeText(link?.url ?? safeUrl);
      if (!mountedRef.current || appointmentIdRef.current !== targetAppointmentId) return;
      applyFor(targetAppointmentId, { copyFeedback: 'لینک کپی شد.' });
    } catch {
      if (!mountedRef.current || appointmentIdRef.current !== targetAppointmentId) return;
      applyFor(targetAppointmentId, {
        copyFailed: true,
        copyFeedback: 'کپی لینک ناموفق بود. لینک را دستی انتخاب کنید.'
      });
    }
  };

  return (
    <Card data-testid="fallback-link-card">
      <CardContent>
        <Stack spacing={2}>
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
            <VideoCallIcon color="primary" />
            <Typography variant="h6" sx={{ fontWeight: 700 }}>
              لینک جلسه جایگزین
            </Typography>
          </Stack>

          <Typography variant="body2" color="text.secondary">
            این لینک گوگل‌میت مشترک بین پزشک و بیمار است و تا زمان مشخص‌شده اعتبار دارد.
          </Typography>

          {loading && (
            <Typography variant="body2" color="text.secondary" role="status" data-testid="fallback-link-loading">
              در حال دریافت لینک جایگزین...
            </Typography>
          )}

          {!loading && loadError && (
            <Box data-testid="fallback-link-error">
              <ErrorState message={loadError} onRetry={() => void load()} />
            </Box>
          )}

          {!loading && !loadError && feedback && (
            <Alert severity="success" role="status" onClose={() => applyFor(appointmentId, { feedback: '' })}>
              {feedback}
            </Alert>
          )}

          {!loading && !loadError && link && (
            <Box data-testid="fallback-link-current">
              <Stack spacing={1.5}>
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
                  {!expired && safeUrl ? (
                    <Link
                      href={safeUrl}
                      target="_blank"
                      rel="noopener noreferrer"
                      dir="ltr"
                      underline="hover"
                      data-testid="fallback-link-url"
                      sx={{ wordBreak: 'break-all', fontWeight: 600, textAlign: 'start' }}
                    >
                      {link.url}
                    </Link>
                  ) : (
                    <Typography
                      variant="body1"
                      data-testid="fallback-link-url"
                      sx={{ wordBreak: 'break-all' }}
                    >
                      {link.url}
                    </Typography>
                  )}
                  {expired && (
                    <Typography variant="caption" color="error" data-testid="fallback-link-expired">
                      منقضی شده
                    </Typography>
                  )}
                </Stack>
                <Typography variant="caption" color="text.secondary">
                  {expired ? 'پایان اعتبار: ' : 'معتبر تا: '}
                  {formatDateTime(link.expiresAt)}
                </Typography>

                {expired && (
                  <Alert severity="warning" data-testid="fallback-link-expired-notice">
                    اعتبار این لینک به پایان رسیده است. کپی و باز کردن لینک غیرفعال شد.
                  </Alert>
                )}

                {copyFeedback && (
                  <Alert
                    severity={copyFailed ? 'warning' : 'success'}
                    role="status"
                    onClose={() => applyFor(appointmentId, { copyFeedback: '' })}
                  >
                    {copyFeedback}
                  </Alert>
                )}

                {!expired && !safeUrl && (
                  <Alert severity="warning" data-testid="fallback-link-unsafe">
                    این لینک معتبر نیست و باز نمی‌شود.
                  </Alert>
                )}

                <Stack direction="row" spacing={1.5} sx={{ flexWrap: 'wrap' }}>
                  <Button
                    variant="outlined"
                    size="small"
                    startIcon={<CopyIcon />}
                    onClick={() => void handleCopy()}
                    disabled={expired || !safeUrl}
                    data-testid="fallback-link-copy"
                  >
                    کپی لینک
                  </Button>
                  <Button
                    variant="contained"
                    size="small"
                    component={expired || !safeUrl ? 'button' : 'a'}
                    href={expired || !safeUrl ? undefined : safeUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    startIcon={<OpenInNewIcon />}
                    disabled={expired || !safeUrl}
                    data-testid="fallback-link-open"
                  >
                    باز کردن جلسه
                  </Button>
                </Stack>
              </Stack>
            </Box>
          )}

          {!loading && !loadError && !link && noLink && (
            <Stack spacing={1.5}>
              <Typography variant="body2" color="text.secondary" data-testid="fallback-link-empty">
                {isDoctor
                  ? 'هنوز لینک جایگزینی برای این نوبت ثبت نشده است.'
                  : 'لینک جلسه جایگزینی برای این نوبت ثبت نشده است.'}
              </Typography>
              {!isDoctor && (
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center', color: 'text.secondary' }}>
                  <LinkOffIcon fontSize="small" />
                  <Typography variant="caption">
                    در صورت نیاز، پزشک می‌تواند لینک جلسه را ثبت کند.
                  </Typography>
                </Stack>
              )}
            </Stack>
          )}

          {!loading && !loadError && !link && !noLink && (
            <Alert severity="warning" data-testid="fallback-link-unavailable">
              وضعیت لینک جایگزین قابل تشخیص نیست. صفحه را دوباره بارگذاری کنید.
            </Alert>
          )}

          {!loading && !loadError && submitError && (
            <Alert severity="error" role="alert" data-testid="fallback-link-submit-error">
              {submitError}
            </Alert>
          )}

          {!loading && !loadError && reloadError && (
            <Alert severity="warning" role="alert" data-testid="fallback-link-reload-error">
              {reloadError}
            </Alert>
          )}

          {!loading && !loadError && canSubmit && (
            <Box
              component="form"
              onSubmit={(event) => void handleSubmit(event)}
              data-testid="fallback-link-form"
              sx={{ pt: 1 }}
            >
              <Stack spacing={1.5}>
                <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                  {link ? 'ثبت لینک جدید' : 'ثبت لینک جلسه جایگزین'}
                </Typography>
                <TextField
                  label="آدرس لینک گوگل‌میت"
                  value={draftUrl}
                  onChange={(event) => {
                    const nextDraftUrl = event.target.value;
                    applyFor(appointmentId, {
                      draftUrl: nextDraftUrl,
                      fieldError: '',
                      submitError: ''
                    });
                  }}
                  placeholder="https://meet.google.com/abc-defg-hij"
                  size="small"
                  fullWidth
                  error={Boolean(fieldError)}
                  helperText={fieldError || 'نمونه: https://meet.google.com/abc-defg-hij'}
                  disabled={submitting}
                  slotProps={{
                    htmlInput: {
                      'aria-label': 'آدرس لینک گوگل‌میت',
                      'data-testid': 'fallback-link-input',
                      dir: 'ltr'
                    }
                  }}
                />
                <Box>
                  <Button
                    type="submit"
                    variant="contained"
                    startIcon={<SendIcon />}
                    disabled={submitting}
                    data-testid="fallback-link-submit"
                  >
                    {submitting ? 'در حال ثبت...' : 'ثبت لینک'}
                  </Button>
                </Box>
              </Stack>
            </Box>
          )}
        </Stack>
      </CardContent>
    </Card>
  );
}

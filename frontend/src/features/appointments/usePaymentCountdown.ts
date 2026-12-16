import { useEffect, useRef, useState } from 'react';

export interface PaymentCountdownState {
  /** Whether the backend deadline was a valid ISO date. */
  valid: boolean;
  /** Seconds left, or null when the deadline is missing/invalid. */
  remainingSeconds: number | null;
  /** True when a valid deadline has been reached. */
  expired: boolean;
}

/**
 * Derives the remaining time from the absolute server deadline on every tick and on tab focus.
 * The browser clock is only a display aid; the backend remains authoritative about payment.
 */
export function usePaymentCountdown(
  deadline: string | null | undefined,
  onExpire?: () => void
): PaymentCountdownState {
  const deadlineMs = deadline ? Date.parse(deadline) : Number.NaN;
  const valid = Number.isFinite(deadlineMs);
  const [now, setNow] = useState(() => Date.now());
  const onExpireRef = useRef(onExpire);
  onExpireRef.current = onExpire;
  const expiryNotifiedRef = useRef(false);

  useEffect(() => {
    expiryNotifiedRef.current = false;
    setNow(Date.now());
    if (!valid) return;

    if (deadlineMs <= Date.now()) return;

    const tick = () => setNow(Date.now());
    const timer = window.setInterval(() => {
      const current = Date.now();
      setNow(current);
      if (current >= deadlineMs) window.clearInterval(timer);
    }, 1000);
    const handleVisibility = () => tick();
    const handleFocus = () => tick();
    document.addEventListener('visibilitychange', handleVisibility);
    window.addEventListener('focus', handleFocus);
    return () => {
      window.clearInterval(timer);
      document.removeEventListener('visibilitychange', handleVisibility);
      window.removeEventListener('focus', handleFocus);
    };
  }, [deadlineMs, valid]);

  const remainingSeconds = valid
    ? Math.max(0, Math.ceil((deadlineMs - now) / 1000))
    : null;
  const expired = valid && remainingSeconds !== null && remainingSeconds <= 0;

  useEffect(() => {
    if (expired && valid && !expiryNotifiedRef.current) {
      expiryNotifiedRef.current = true;
      onExpireRef.current?.();
    }
  }, [expired, valid]);

  return { valid, remainingSeconds, expired };
}

export function isDeadlinePassed(deadline?: string | null): boolean {
  if (!deadline) return false;
  const deadlineMs = Date.parse(deadline);
  if (!Number.isFinite(deadlineMs)) return false;
  return deadlineMs <= Date.now();
}

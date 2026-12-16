import React from 'react';
import { act, cleanup, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { formatCountdown } from './appointmentLabels';
import { usePaymentCountdown } from './usePaymentCountdown';

function Harness({
  deadline,
  onExpire
}: {
  deadline: string | null;
  onExpire?: () => void;
}) {
  const countdown = usePaymentCountdown(deadline, onExpire);
  return (
    <div>
      <span data-testid="valid">{String(countdown.valid)}</span>
      <span data-testid="remaining">{formatCountdown(countdown.remainingSeconds)}</span>
      <span data-testid="expired">{String(countdown.expired)}</span>
    </div>
  );
}

describe('usePaymentCountdown', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-16T10:00:00.000Z'));
  });

  afterEach(() => {
    cleanup();
    vi.useRealTimers();
  });

  it('derives remaining time from the absolute paymentExpiresAt deadline', () => {
    render(<Harness deadline="2026-12-16T10:01:05.000Z" />);

    expect(screen.getByTestId('remaining').textContent).toBe('۰۱:۰۵');

    act(() => {
      vi.advanceTimersByTime(2000);
    });

    expect(screen.getByTestId('remaining').textContent).toBe('۰۱:۰۳');
  });

  it('does not reset the deadline after a page remount', () => {
    const deadline = '2026-12-16T10:15:00.000Z';
    const first = render(<Harness deadline={deadline} />);
    expect(screen.getByTestId('remaining').textContent).toBe('۱۵:۰۰');

    act(() => {
      vi.advanceTimersByTime(5 * 60 * 1000);
    });
    expect(screen.getByTestId('remaining').textContent).toBe('۱۰:۰۰');
    first.unmount();

    render(<Harness deadline={deadline} />);
    expect(screen.getByTestId('remaining').textContent).toBe('۱۰:۰۰');
  });

  it('reaches zero, marks expired and calls onExpire exactly once', () => {
    const onExpire = vi.fn();
    render(<Harness deadline="2026-12-16T10:00:03.000Z" onExpire={onExpire} />);

    act(() => {
      vi.advanceTimersByTime(3000);
    });

    expect(screen.getByTestId('remaining').textContent).toBe('۰۰:۰۰');
    expect(screen.getByTestId('expired').textContent).toBe('true');
    expect(onExpire).toHaveBeenCalledTimes(1);

    act(() => {
      vi.advanceTimersByTime(5000);
    });
    expect(onExpire).toHaveBeenCalledTimes(1);
  });

  it('handles missing and invalid deadlines safely', () => {
    const { rerender } = render(<Harness deadline={null} />);
    expect(screen.getByTestId('valid').textContent).toBe('false');
    expect(screen.getByTestId('remaining').textContent).toBe('۰۰:۰۰');
    expect(screen.getByTestId('expired').textContent).toBe('false');

    rerender(<Harness deadline="not-a-date" />);
    expect(screen.getByTestId('valid').textContent).toBe('false');
    expect(screen.getByTestId('expired').textContent).toBe('false');
  });

  it('cleans up its interval on unmount and does not duplicate intervals on rerender', () => {
    const clearSpy = vi.spyOn(window, 'clearInterval');
    const deadline = '2026-12-16T10:10:00.000Z';
    const { rerender, unmount } = render(<Harness deadline={deadline} />);

    expect(vi.getTimerCount()).toBe(1);

    rerender(<Harness deadline={deadline} />);
    expect(vi.getTimerCount()).toBe(1);

    unmount();
    expect(vi.getTimerCount()).toBe(0);
    expect(clearSpy).toHaveBeenCalled();
    clearSpy.mockRestore();
  });
});

import { useLayoutEffect } from 'react';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import FallbackLinkSection from './FallbackLinkSection';
import { appointmentService } from '../../services/appointmentService';

vi.mock('../../services/appointmentService', () => ({
  appointmentService: {
    getFallbackLink: vi.fn(),
    submitFallbackLink: vi.fn()
  }
}));

const mockedService = vi.mocked(appointmentService);

const NO_LINK_ERROR = {
  status: 404,
  code: 'RES-001',
  message: 'لینک جایگزین برای این نوبت ثبت نشده است'
};

const endAt = '2099-01-10T09:30:00.000Z';
const storedLink = {
  appointmentId: 501,
  url: 'https://meet.google.com/abc-defg-hij',
  expiresAt: '2099-01-10T09:40:00.000Z'
};

const baseProps = {
  appointmentId: 501,
  role: 'DOCTOR' as const,
  status: 'CONFIRMED' as const,
  endAt
};

/** Settles the mocked promise chain while fake timers keep `waitFor` from polling. */
const flushMicrotasks = async () => {
  await act(async () => {
    await Promise.resolve();
    await Promise.resolve();
    await Promise.resolve();
  });
};

const withClipboard = (writeText: (value: string) => Promise<void>) => {
  Object.defineProperty(navigator, 'clipboard', {
    value: { writeText },
    configurable: true,
    writable: true
  });
};

const endBoundary = '2099-01-10T09:30:00.000Z';
const linkB = {
  appointmentId: 502,
  url: 'https://meet.google.com/bbb-cccc-ddd',
  expiresAt: '2099-01-10T09:40:00.000Z'
};

function deferred<T>() {
  let resolve: (value: T) => void = () => undefined;
  let reject: (reason?: unknown) => void = () => undefined;
  const promise = new Promise<T>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

type IdentitySnapshot = {
  url: string | null;
  current: boolean;
  copy: boolean;
  open: boolean;
  empty: boolean;
  error: boolean;
  form: boolean;
  loading: boolean;
  success: boolean;
  expiry: boolean;
};

/**
 * Reads the DOM in the layout phase: after the commit and before the component passive effects.
 * That is exactly the render window in which old appointment state must not appear.
 */
function IdentityProbe({ seen }: { seen: IdentitySnapshot[] }) {
  useLayoutEffect(() => {
    const bodyText = document.body.textContent ?? '';
    const has = (testId: string) => Boolean(document.querySelector(`[data-testid="${testId}"]`));
    seen.push({
      url: document.querySelector('[data-testid="fallback-link-url"]')?.textContent ?? null,
      current: has('fallback-link-current'),
      copy: has('fallback-link-copy'),
      open: has('fallback-link-open'),
      empty: has('fallback-link-empty'),
      error: has('fallback-link-error'),
      form: has('fallback-link-form'),
      loading: has('fallback-link-loading'),
      success: bodyText.includes('لینک جلسه جایگزین ثبت شد.'),
      expiry: bodyText.includes('معتبر تا') || bodyText.includes('پایان اعتبار')
    });
  });
  return null;
}

describe('FallbackLinkSection', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockedService.getFallbackLink.mockResolvedValue(storedLink);
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
    vi.useRealTimers();
    // @ts-expect-error the test environment has no clipboard by default
    delete navigator.clipboard;
  });

  describe('initial load', () => {
    it('shows a loading state until GET resolves', async () => {
      let resolveLink: (value: typeof storedLink) => void = () => undefined;
      mockedService.getFallbackLink.mockReturnValue(
        new Promise<typeof storedLink>((resolve) => {
          resolveLink = resolve;
        })
      );

      render(<FallbackLinkSection {...baseProps} />);

      expect(screen.getByTestId('fallback-link-loading')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-empty')).toBeNull();

      await act(async () => {
        resolveLink(storedLink);
      });

      expect(await screen.findByTestId('fallback-link-url')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-loading')).toBeNull();
    });

    it('displays the link returned by GET', async () => {
      render(<FallbackLinkSection {...baseProps} />);

      expect((await screen.findByTestId('fallback-link-url')).textContent).toBe(storedLink.url);
      expect(mockedService.getFallbackLink).toHaveBeenCalledWith(501);
    });

    it('reads a no-link 404 as "no link registered"', async () => {
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);

      render(<FallbackLinkSection {...baseProps} role="PATIENT" />);

      expect(await screen.findByTestId('fallback-link-empty')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-error')).toBeNull();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
    });

    it('does not treat another 404 as "no link"', async () => {
      mockedService.getFallbackLink.mockRejectedValue({
        status: 404,
        code: 'RES-001',
        message: 'جلسه این نوبت یافت نشد'
      });

      render(<FallbackLinkSection {...baseProps} />);

      expect(await screen.findByTestId('fallback-link-error')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-empty')).toBeNull();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
    });

    it('shows a network error and retries on demand', async () => {
      mockedService.getFallbackLink
        .mockRejectedValueOnce({ status: 0, code: 'NET-001', message: 'ارتباط با سرور برقرار نشد.' })
        .mockResolvedValueOnce(storedLink);

      render(<FallbackLinkSection {...baseProps} />);

      expect(await screen.findByTestId('fallback-link-error')).toBeDefined();
      expect(screen.getByText('ارتباط با سرور برقرار نشد.')).toBeDefined();

      fireEvent.click(screen.getByRole('button', { name: 'تلاش مجدد' }));

      expect(await screen.findByTestId('fallback-link-url')).toBeDefined();
      expect(mockedService.getFallbackLink).toHaveBeenCalledTimes(2);
    });
  });

  describe('doctor', () => {
    it('shows the submission form when no link exists', async () => {
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);

      render(<FallbackLinkSection {...baseProps} />);

      expect(await screen.findByTestId('fallback-link-form')).toBeDefined();
      expect(screen.getByLabelText('آدرس لینک گوگل‌میت')).toBeDefined();
    });

    it('submits a link and displays the server response', async () => {
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);
      mockedService.submitFallbackLink.mockResolvedValue(storedLink);

      render(<FallbackLinkSection {...baseProps} />);

      await screen.findByTestId('fallback-link-form');
      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: storedLink.url }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));

      await waitFor(() => {
        expect(mockedService.submitFallbackLink).toHaveBeenCalledWith(501, { url: storedLink.url });
      });
      expect((await screen.findByTestId('fallback-link-url')).textContent).toBe(storedLink.url);
      expect(screen.getByText('لینک جلسه جایگزین ثبت شد.')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
    });

    it('rejects an empty and a non-HTTPS value without calling the backend', async () => {
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);

      render(<FallbackLinkSection {...baseProps} />);
      await screen.findByTestId('fallback-link-form');

      fireEvent.click(screen.getByTestId('fallback-link-submit'));
      expect(await screen.findByText('آدرس لینک الزامی است.')).toBeDefined();

      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: 'meet.google.com/abc' }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));
      expect(await screen.findByText('یک آدرس HTTPS معتبر وارد کنید.')).toBeDefined();
      expect(mockedService.submitFallbackLink).not.toHaveBeenCalled();
    });

    it('rejects an HTTPS URL that is not a Google Meet link', async () => {
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);

      render(<FallbackLinkSection {...baseProps} />);
      await screen.findByTestId('fallback-link-form');
      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: 'https://evil.example/abc-defg-hij' }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));

      expect(await screen.findByText('یک آدرس HTTPS معتبر وارد کنید.')).toBeDefined();
      expect(mockedService.submitFallbackLink).not.toHaveBeenCalled();
    });

    it('offers no replacement form while a valid link exists', async () => {
      render(<FallbackLinkSection {...baseProps} />);

      await screen.findByTestId('fallback-link-url');
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(screen.queryByTestId('fallback-link-input')).toBeNull();
    });

    it('is read-only for a completed appointment', async () => {
      render(<FallbackLinkSection {...baseProps} status="COMPLETED" />);

      expect(await screen.findByTestId('fallback-link-url')).toBeDefined();
      expect(screen.getByTestId('fallback-link-open')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
    });

    it('refuses submission at the appointment end time', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date(endAt));
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);

      render(<FallbackLinkSection {...baseProps} />);
      await flushMicrotasks();

      expect(screen.getByTestId('fallback-link-empty')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
    });

    it('prevents a duplicate submission while a request is pending', async () => {
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);
      let resolveSubmit: (value: typeof storedLink) => void = () => undefined;
      mockedService.submitFallbackLink.mockReturnValue(
        new Promise<typeof storedLink>((resolve) => {
          resolveSubmit = resolve;
        })
      );

      render(<FallbackLinkSection {...baseProps} />);
      await screen.findByTestId('fallback-link-form');
      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: storedLink.url }
      });

      const submit = screen.getByTestId('fallback-link-submit');
      fireEvent.click(submit);
      fireEvent.click(submit);
      fireEvent.submit(submit.closest('form') as HTMLFormElement);

      expect(await screen.findByText('در حال ثبت...')).toBeDefined();
      expect(mockedService.submitFallbackLink).toHaveBeenCalledTimes(1);

      await act(async () => {
        resolveSubmit(storedLink);
      });
      expect(await screen.findByTestId('fallback-link-url')).toBeDefined();
    });
  });

  describe('patient', () => {
    it('shows the shared link without any submission form', async () => {
      render(<FallbackLinkSection {...baseProps} role="PATIENT" />);

      expect((await screen.findByTestId('fallback-link-url')).textContent).toBe(storedLink.url);
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(screen.getByTestId('fallback-link-copy')).toBeDefined();
      expect(screen.getByTestId('fallback-link-open')).toBeDefined();
    });

    it('shows the no-link message for a patient and never a form', async () => {
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);

      render(<FallbackLinkSection {...baseProps} role="PATIENT" />);

      expect(await screen.findByTestId('fallback-link-empty')).toBeDefined();
      expect(
        screen.getByText('لینک جلسه جایگزینی برای این نوبت ثبت نشده است.')
      ).toBeDefined();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
    });
  });

  describe('expiration', () => {
    it('keeps copy and open available before expiry', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:39:59.000Z'));

      render(<FallbackLinkSection {...baseProps} role="PATIENT" />);
      await flushMicrotasks();

      expect(screen.getByTestId('fallback-link-url')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-expired')).toBeNull();
      expect((screen.getByTestId('fallback-link-open') as HTMLAnchorElement).getAttribute('href')).toBe(
        storedLink.url
      );
    });

    it('disables the actions at the exact expiry boundary and updates without a reload', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:39:58.000Z'));

      render(<FallbackLinkSection {...baseProps} role="PATIENT" />);
      await flushMicrotasks();
      expect(screen.queryByTestId('fallback-link-expired')).toBeNull();

      await act(async () => {
        vi.setSystemTime(new Date(storedLink.expiresAt));
        vi.advanceTimersByTime(3_000);
      });

      expect(screen.getByTestId('fallback-link-expired')).toBeDefined();
      expect(screen.getByTestId('fallback-link-expired-notice')).toBeDefined();
      expect((screen.getByTestId('fallback-link-copy') as HTMLButtonElement).disabled).toBe(true);
      expect((screen.getByTestId('fallback-link-open') as HTMLButtonElement).disabled).toBe(true);
      expect(screen.getByTestId('fallback-link-url').textContent).toBe(storedLink.url);
    });

    it('does not refresh or extend an expired link', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:39:58.000Z'));

      render(<FallbackLinkSection {...baseProps} role="PATIENT" />);
      await flushMicrotasks();

      await act(async () => {
        vi.setSystemTime(new Date('2099-01-10T12:00:00.000Z'));
        vi.advanceTimersByTime(3_000);
      });

      expect(screen.getByTestId('fallback-link-expired')).toBeDefined();
      expect(screen.getByTestId('fallback-link-open').getAttribute('href')).toBeNull();
      expect((screen.getByTestId('fallback-link-copy') as HTMLButtonElement).disabled).toBe(true);
      expect(mockedService.getFallbackLink).toHaveBeenCalledTimes(1);
    });

    it('keeps actions enabled one instant before expiry', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:39:59.999Z'));

      render(<FallbackLinkSection {...baseProps} role="PATIENT" />);
      await flushMicrotasks();

      expect(screen.queryByTestId('fallback-link-expired')).toBeNull();
      expect((screen.getByTestId('fallback-link-copy') as HTMLButtonElement).disabled).toBe(false);
      const open = screen.getByTestId('fallback-link-open') as HTMLAnchorElement;
      expect(open.getAttribute('href')).toBe(storedLink.url);
      expect(open.getAttribute('aria-disabled')).not.toBe('true');
    });

    it('expires exactly at the boundary when the timer fires with no added delay', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:39:59.999Z'));

      render(<FallbackLinkSection {...baseProps} role="PATIENT" />);
      await flushMicrotasks();
      expect(screen.queryByTestId('fallback-link-expired')).toBeNull();

      await act(async () => {
        vi.advanceTimersByTime(1);
      });

      expect(screen.getByTestId('fallback-link-expired')).toBeDefined();
      expect(screen.getByTestId('fallback-link-expired-notice')).toBeDefined();
      expect((screen.getByTestId('fallback-link-copy') as HTMLButtonElement).disabled).toBe(true);
      expect((screen.getByTestId('fallback-link-open') as HTMLButtonElement).disabled).toBe(true);
      expect(screen.getByTestId('fallback-link-open').getAttribute('href')).toBeNull();
      expect(mockedService.getFallbackLink).toHaveBeenCalledTimes(1);
    });

    it('treats one instant after expiry as expired on load', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:40:00.001Z'));

      render(<FallbackLinkSection {...baseProps} role="PATIENT" />);
      await flushMicrotasks();

      expect(screen.getByTestId('fallback-link-expired')).toBeDefined();
      expect((screen.getByTestId('fallback-link-copy') as HTMLButtonElement).disabled).toBe(true);
      expect((screen.getByTestId('fallback-link-open') as HTMLButtonElement).disabled).toBe(true);
      expect(mockedService.getFallbackLink).toHaveBeenCalledTimes(1);
    });

    it('clears the expiry timer on unmount', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:39:58.000Z'));
      const clearSpy = vi.spyOn(window, 'clearTimeout');

      const { unmount } = render(<FallbackLinkSection {...baseProps} role="PATIENT" />);
      await flushMicrotasks();

      unmount();
      expect(clearSpy).toHaveBeenCalled();
    });

    it('arms a new exact timer when the link is replaced', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:39:59.999Z'));
      mockedService.getFallbackLink.mockResolvedValue({
        ...storedLink,
        expiresAt: '2099-01-10T09:40:00.000Z'
      });
      const replaced = {
        ...storedLink,
        url: 'https://meet.google.com/xyz-1234-abc',
        expiresAt: '2099-01-10T09:50:00.000Z'
      };
      mockedService.submitFallbackLink.mockResolvedValue(replaced);
      const clearSpy = vi.spyOn(window, 'clearTimeout');

      render(<FallbackLinkSection {...baseProps} endAt="2099-01-10T10:30:00.000Z" />);
      await flushMicrotasks();

      await act(async () => {
        vi.advanceTimersByTime(1);
      });
      expect(screen.getByTestId('fallback-link-expired')).toBeDefined();

      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: replaced.url }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));
      await flushMicrotasks();

      expect(screen.getByTestId('fallback-link-url').textContent).toBe(replaced.url);
      expect(screen.queryByTestId('fallback-link-expired')).toBeNull();
      expect(clearSpy).toHaveBeenCalled();

      await act(async () => {
        vi.advanceTimersByTime(599_999);
      });
      expect(screen.queryByTestId('fallback-link-expired')).toBeNull();

      await act(async () => {
        vi.advanceTimersByTime(1);
      });
      expect(screen.getByTestId('fallback-link-expired')).toBeDefined();
    });

    it('lets the doctor submit again only after an expired link, before the end time', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:39:58.000Z'));
      mockedService.getFallbackLink.mockResolvedValue({
        ...storedLink,
        expiresAt: '2099-01-10T09:40:00.000Z'
      });

      render(<FallbackLinkSection {...baseProps} endAt="2099-01-10T09:45:00.000Z" />);
      await flushMicrotasks();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();

      await act(async () => {
        vi.setSystemTime(new Date('2099-01-10T09:41:00.000Z'));
        vi.advanceTimersByTime(3_000);
      });

      expect(screen.getByTestId('fallback-link-expired')).toBeDefined();
      expect(screen.getByTestId('fallback-link-form')).toBeDefined();
    });
  });

  describe('appointment end time', () => {
    it('keeps the form visible before the end time', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:29:58.000Z'));
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);

      render(<FallbackLinkSection {...baseProps} endAt={endBoundary} />);
      await flushMicrotasks();

      expect(screen.getByTestId('fallback-link-form')).toBeDefined();
    });

    it('hides the form exactly at the end time without a reload', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:29:59.000Z'));
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);

      render(<FallbackLinkSection {...baseProps} endAt={endBoundary} />);
      await flushMicrotasks();
      expect(screen.getByTestId('fallback-link-form')).toBeDefined();

      await act(async () => {
        vi.advanceTimersByTime(1_000);
      });

      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(screen.getByTestId('fallback-link-empty')).toBeDefined();
      expect(mockedService.getFallbackLink).toHaveBeenCalledTimes(1);
    });

    it('keeps the form unavailable after the end time when no link exists', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:29:58.000Z'));
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);

      render(<FallbackLinkSection {...baseProps} endAt={endBoundary} />);
      await flushMicrotasks();

      await act(async () => {
        vi.advanceTimersByTime(120_000);
      });
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();

      await act(async () => {
        vi.advanceTimersByTime(600_000);
      });
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
    });

    it('handles a late timer callback as ended', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:29:50.000Z'));
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);

      render(<FallbackLinkSection {...baseProps} endAt={endBoundary} />);
      await flushMicrotasks();
      expect(screen.getByTestId('fallback-link-form')).toBeDefined();

      await act(async () => {
        vi.setSystemTime(new Date('2099-01-10T09:45:00.000Z'));
        vi.advanceTimersByTime(10_000);
      });

      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
    });

    it('works when an expired fallback link exists', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:29:30.000Z'));
      mockedService.getFallbackLink.mockResolvedValue({
        ...storedLink,
        expiresAt: '2099-01-10T09:29:00.000Z'
      });

      render(<FallbackLinkSection {...baseProps} endAt={endBoundary} />);
      await flushMicrotasks();
      expect(screen.getByTestId('fallback-link-expired')).toBeDefined();
      expect(screen.getByTestId('fallback-link-form')).toBeDefined();

      await act(async () => {
        vi.advanceTimersByTime(30_000);
      });

      expect(screen.getByTestId('fallback-link-expired')).toBeDefined();
      expect(screen.getByTestId('fallback-link-url').textContent).toBe(storedLink.url);
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
    });

    it('replaces the end-time timer when endAt changes', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:29:00.000Z'));
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);
      const clearSpy = vi.spyOn(window, 'clearTimeout');

      const { rerender } = render(<FallbackLinkSection {...baseProps} endAt={endBoundary} />);
      await flushMicrotasks();

      rerender(<FallbackLinkSection {...baseProps} endAt="2099-01-10T10:30:00.000Z" />);
      await flushMicrotasks();
      expect(clearSpy).toHaveBeenCalled();

      // The old deadline passed, but the arm was already replaced.
      await act(async () => {
        vi.advanceTimersByTime(60_000);
      });
      expect(screen.getByTestId('fallback-link-form')).toBeDefined();

      await act(async () => {
        vi.advanceTimersByTime(3_600_000);
      });
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
    });

    it('cleans up the end-time timer when appointmentId changes', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:29:00.000Z'));
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);
      const clearSpy = vi.spyOn(window, 'clearTimeout');

      const { rerender } = render(<FallbackLinkSection {...baseProps} endAt={endBoundary} />);
      await flushMicrotasks();
      expect(screen.getByTestId('fallback-link-form')).toBeDefined();

      rerender(
        <FallbackLinkSection {...baseProps} appointmentId={502} endAt="2099-01-10T10:30:00.000Z" />
      );
      await flushMicrotasks();

      expect(clearSpy).toHaveBeenCalled();
      expect(mockedService.getFallbackLink).toHaveBeenLastCalledWith(502);

      await act(async () => {
        vi.advanceTimersByTime(60_000);
      });
      expect(screen.getByTestId('fallback-link-form')).toBeDefined();

      await act(async () => {
        vi.advanceTimersByTime(3_600_000);
      });
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
    });

    it('clears the end-time timer on unmount', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:29:50.000Z'));
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);

      const { unmount } = render(<FallbackLinkSection {...baseProps} endAt={endBoundary} />);
      await flushMicrotasks();
      expect(vi.getTimerCount()).toBe(1);

      unmount();
      expect(vi.getTimerCount()).toBe(0);
    });

    it('never enables submission with an invalid endAt', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:29:00.000Z'));
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);

      render(<FallbackLinkSection {...baseProps} endAt="not-a-date" />);
      await flushMicrotasks();

      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(vi.getTimerCount()).toBe(0);
      expect(mockedService.submitFallbackLink).not.toHaveBeenCalled();
      expect(screen.queryByText('مهلت ثبت لینک جایگزین این نوبت گذشته است')).toBeNull();
    });

    it('refuses submission at the exact end time when the scheduled timer did not run', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:29:59.000Z'));
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);

      render(<FallbackLinkSection {...baseProps} endAt={endBoundary} />);
      await flushMicrotasks();
      expect(screen.getByTestId('fallback-link-form')).toBeDefined();

      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: storedLink.url }
      });
      // Move the system clock to the deadline without executing the timer callback.
      vi.setSystemTime(new Date(endBoundary));
      fireEvent.click(screen.getByTestId('fallback-link-submit'));
      await flushMicrotasks();

      expect(mockedService.submitFallbackLink).not.toHaveBeenCalled();
      expect(screen.getByText('مهلت ثبت لینک جایگزین این نوبت گذشته است')).toBeDefined();
      expect(screen.getByTestId('fallback-link-submit-error')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(screen.getByTestId('fallback-link-empty')).toBeDefined();
    });

    it('refuses submission one instant after the end time when the scheduled timer did not run', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T09:29:59.000Z'));
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);

      render(<FallbackLinkSection {...baseProps} endAt={endBoundary} />);
      await flushMicrotasks();
      expect(screen.getByTestId('fallback-link-form')).toBeDefined();

      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: storedLink.url }
      });
      vi.setSystemTime(new Date('2099-01-10T09:30:00.001Z'));
      fireEvent.click(screen.getByTestId('fallback-link-submit'));
      await flushMicrotasks();

      expect(mockedService.submitFallbackLink).not.toHaveBeenCalled();
      expect(screen.getByText('مهلت ثبت لینک جایگزین این نوبت گذشته است')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
    });

    it('re-arms a long end-time delay without enabling submission after the deadline', async () => {
      const maxDelay = 2_147_000_000;
      const start = new Date('2099-01-10T09:00:00.000Z');
      const longEndAt = new Date(start.getTime() + maxDelay + 60_000).toISOString();
      vi.useFakeTimers();
      vi.setSystemTime(start);
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);

      render(<FallbackLinkSection {...baseProps} endAt={longEndAt} />);
      await flushMicrotasks();
      expect(screen.getByTestId('fallback-link-form')).toBeDefined();

      await act(async () => {
        vi.advanceTimersByTime(maxDelay);
      });
      expect(screen.getByTestId('fallback-link-form')).toBeDefined();

      await act(async () => {
        vi.advanceTimersByTime(60_000);
      });
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();

      await act(async () => {
        vi.advanceTimersByTime(60_000);
      });
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
    });
  });

  describe('submission errors', () => {
    it('reloads the current link after a 409 conflict', async () => {
      mockedService.getFallbackLink
        .mockRejectedValueOnce(NO_LINK_ERROR)
        .mockResolvedValueOnce(storedLink);
      mockedService.submitFallbackLink.mockRejectedValue({
        status: 409,
        code: 'BIZ-004',
        message: 'لینک جایگزین معتبری برای این نوبت وجود دارد'
      });

      render(<FallbackLinkSection {...baseProps} />);
      await screen.findByTestId('fallback-link-form');
      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: storedLink.url }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));

      expect(await screen.findByTestId('fallback-link-submit-error')).toBeDefined();
      expect(
        screen.getByText('لینک جایگزین معتبری برای این نوبت وجود دارد')
      ).toBeDefined();
      await waitFor(() => {
        expect(mockedService.getFallbackLink).toHaveBeenCalledTimes(2);
      });
      expect((await screen.findByTestId('fallback-link-url')).textContent).toBe(storedLink.url);
      expect(screen.queryByTestId('fallback-link-empty')).toBeNull();
    });

    it('shows no false no-link state, no form, and no link when the reload after 409 fails', async () => {
      mockedService.getFallbackLink
        .mockRejectedValueOnce(NO_LINK_ERROR)
        .mockRejectedValueOnce({ status: 500, message: 'خطای سرور' });
      mockedService.submitFallbackLink.mockRejectedValue({
        status: 409,
        code: 'BIZ-004',
        message: 'لینک جایگزین معتبری برای این نوبت وجود دارد'
      });

      render(<FallbackLinkSection {...baseProps} />);
      await screen.findByTestId('fallback-link-form');
      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: storedLink.url }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));

      expect(await screen.findByTestId('fallback-link-reload-error')).toBeDefined();
      expect(mockedService.getFallbackLink).toHaveBeenCalledTimes(2);
      // Both the conflict and the reload error stay visible.
      expect(screen.getByTestId('fallback-link-submit-error')).toBeDefined();
      expect(screen.getByText('لینک جایگزین معتبری برای این نوبت وجود دارد')).toBeDefined();
      expect(screen.getByText('خطای سرور')).toBeDefined();
      // The unknown state is explicit: no no-link claim, no form, no stale or invented link.
      expect(screen.getByTestId('fallback-link-unavailable')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-empty')).toBeNull();
      expect(screen.queryByText('هنوز لینک جایگزینی برای این نوبت ثبت نشده است.')).toBeNull();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(screen.queryByTestId('fallback-link-current')).toBeNull();
      expect(screen.queryByTestId('fallback-link-url')).toBeNull();
    });

    it('drops a stale expired link when the reload after 409 fails', async () => {
      const expiredLink = { ...storedLink, expiresAt: '2020-01-01T00:00:00.000Z' };
      mockedService.getFallbackLink
        .mockResolvedValueOnce(expiredLink)
        .mockRejectedValueOnce({ status: 500, message: 'خطای سرور' });
      mockedService.submitFallbackLink.mockRejectedValue({
        status: 409,
        code: 'BIZ-004',
        message: 'لینک جایگزین معتبری برای این نوبت وجود دارد'
      });

      render(<FallbackLinkSection {...baseProps} endAt="2099-01-10T10:30:00.000Z" />);
      await screen.findByTestId('fallback-link-url');
      expect(await screen.findByTestId('fallback-link-form')).toBeDefined();

      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: 'https://meet.google.com/xyz-1234-abc' }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));

      expect(await screen.findByTestId('fallback-link-reload-error')).toBeDefined();
      expect(screen.getByTestId('fallback-link-submit-error')).toBeDefined();
      expect(screen.getByText('لینک جایگزین معتبری برای این نوبت وجود دارد')).toBeDefined();
      expect(screen.getByText('خطای سرور')).toBeDefined();
      expect(screen.getByTestId('fallback-link-unavailable')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-current')).toBeNull();
      expect(screen.queryByTestId('fallback-link-url')).toBeNull();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(screen.queryByTestId('fallback-link-empty')).toBeNull();
    });

    it('shows the field error of 422 VAL-010', async () => {
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);
      mockedService.submitFallbackLink.mockRejectedValue({
        status: 422,
        code: 'VAL-010',
        message: 'اطلاعات واردشده معتبر نیست',
        fieldErrors: [{ field: 'url', message: 'فرمت لینک گوگل‌میت معتبر نیست' }]
      });

      render(<FallbackLinkSection {...baseProps} />);
      await screen.findByTestId('fallback-link-form');
      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: storedLink.url }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));

      expect(await screen.findByText('فرمت لینک گوگل‌میت معتبر نیست')).toBeDefined();
      expect(screen.getByTestId('fallback-link-form')).toBeDefined();
    });

    it('shows the eligibility error of 422 BIZ-010', async () => {
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);
      mockedService.submitFallbackLink.mockRejectedValue({
        status: 422,
        code: 'BIZ-010',
        message: 'مهلت ثبت لینک جایگزین این نوبت گذشته است'
      });

      render(<FallbackLinkSection {...baseProps} />);
      await screen.findByTestId('fallback-link-form');
      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: storedLink.url }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));

      expect(await screen.findByTestId('fallback-link-submit-error')).toBeDefined();
      expect(screen.getByText('مهلت ثبت لینک جایگزین این نوبت گذشته است')).toBeDefined();
    });
  });

  describe('stale async responses', () => {
    it('ignores a GET response for the previous appointment', async () => {
      const pendingA = deferred<typeof storedLink>();
      mockedService.getFallbackLink.mockImplementation((id) =>
        id === 501 ? pendingA.promise : Promise.resolve(linkB)
      );

      const { rerender } = render(<FallbackLinkSection {...baseProps} />);
      rerender(<FallbackLinkSection {...baseProps} appointmentId={502} />);
      await flushMicrotasks();
      expect(screen.getByTestId('fallback-link-url').textContent).toBe(linkB.url);

      await act(async () => {
        pendingA.resolve(storedLink);
      });

      expect(screen.getByTestId('fallback-link-url').textContent).toBe(linkB.url);
      expect(screen.queryByText(storedLink.url)).toBeNull();
      expect(mockedService.getFallbackLink).toHaveBeenNthCalledWith(1, 501);
      expect(mockedService.getFallbackLink).toHaveBeenNthCalledWith(2, 502);
    });

    it('ignores a GET error for the previous appointment', async () => {
      const pendingA = deferred<typeof storedLink>();
      mockedService.getFallbackLink.mockImplementation((id) =>
        id === 501 ? pendingA.promise : Promise.resolve(linkB)
      );

      const { rerender } = render(<FallbackLinkSection {...baseProps} />);
      rerender(<FallbackLinkSection {...baseProps} appointmentId={502} />);
      await flushMicrotasks();
      expect(screen.getByTestId('fallback-link-url').textContent).toBe(linkB.url);

      await act(async () => {
        pendingA.reject({ status: 500, message: 'خطای سرور' });
      });

      expect(screen.queryByTestId('fallback-link-error')).toBeNull();
      expect(screen.queryByText('خطای سرور')).toBeNull();
      expect(screen.getByTestId('fallback-link-url').textContent).toBe(linkB.url);
    });

    it('ignores a PUT success for the previous appointment', async () => {
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);
      const pendingSubmit = deferred<typeof storedLink>();
      mockedService.submitFallbackLink.mockReturnValue(pendingSubmit.promise);

      const { rerender } = render(<FallbackLinkSection {...baseProps} />);
      expect(await screen.findByTestId('fallback-link-form')).toBeDefined();
      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: storedLink.url }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));
      expect(await screen.findByText('در حال ثبت...')).toBeDefined();

      rerender(<FallbackLinkSection {...baseProps} appointmentId={502} />);
      expect(await screen.findByTestId('fallback-link-form')).toBeDefined();

      await act(async () => {
        pendingSubmit.resolve(storedLink);
      });

      expect(screen.queryByText('لینک جلسه جایگزین ثبت شد.')).toBeNull();
      expect(screen.queryByText(storedLink.url)).toBeNull();
      expect(screen.getByTestId('fallback-link-form')).toBeDefined();
      expect((screen.getByTestId('fallback-link-submit') as HTMLButtonElement).disabled).toBe(false);
    });

    it('ignores a PUT error for the previous appointment', async () => {
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);
      const pendingSubmit = deferred<typeof storedLink>();
      mockedService.submitFallbackLink.mockReturnValue(pendingSubmit.promise);

      const { rerender } = render(<FallbackLinkSection {...baseProps} />);
      await screen.findByTestId('fallback-link-form');
      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: storedLink.url }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));
      expect(await screen.findByText('در حال ثبت...')).toBeDefined();

      rerender(<FallbackLinkSection {...baseProps} appointmentId={502} />);
      await screen.findByTestId('fallback-link-form');

      await act(async () => {
        pendingSubmit.reject({
          status: 422,
          code: 'BIZ-010',
          message: 'امکان ثبت لینک برای این نوبت وجود ندارد.'
        });
      });

      expect(screen.queryByTestId('fallback-link-submit-error')).toBeNull();
      expect(screen.queryByText('امکان ثبت لینک برای این نوبت وجود ندارد.')).toBeNull();
      expect(screen.getByTestId('fallback-link-form')).toBeDefined();
    });

    it('keeps the submitting state of a newer request when a stale PUT settles', async () => {
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);
      const firstSubmit = deferred<typeof storedLink>();
      const secondSubmit = deferred<typeof storedLink>();
      mockedService.submitFallbackLink
        .mockReturnValueOnce(firstSubmit.promise)
        .mockReturnValueOnce(secondSubmit.promise);

      const { rerender } = render(<FallbackLinkSection {...baseProps} />);
      await screen.findByTestId('fallback-link-form');
      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: storedLink.url }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));
      expect(await screen.findByText('در حال ثبت...')).toBeDefined();

      rerender(<FallbackLinkSection {...baseProps} appointmentId={502} />);
      await screen.findByTestId('fallback-link-form');
      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: linkB.url }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));
      expect(await screen.findByText('در حال ثبت...')).toBeDefined();
      expect(mockedService.submitFallbackLink).toHaveBeenCalledTimes(2);
      expect(mockedService.submitFallbackLink).toHaveBeenLastCalledWith(502, { url: linkB.url });

      await act(async () => {
        firstSubmit.resolve(storedLink);
      });

      // The newer B request is still pending: the stale finally must not release it.
      expect(screen.getByText('در حال ثبت...')).toBeDefined();
      expect((screen.getByTestId('fallback-link-submit') as HTMLButtonElement).disabled).toBe(true);
      expect(screen.queryByText('لینک جلسه جایگزین ثبت شد.')).toBeNull();

      await act(async () => {
        secondSubmit.resolve(linkB);
      });

      expect(screen.getByTestId('fallback-link-url').textContent).toBe(linkB.url);
      expect(screen.getByText('لینک جلسه جایگزین ثبت شد.')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
    });

    it('ignores a 409 follow-up GET for the previous appointment', async () => {
      const pendingReload = deferred<typeof storedLink>();
      let callsFor501 = 0;
      mockedService.getFallbackLink.mockImplementation((id) => {
        if (id === 502) return Promise.resolve(linkB);
        callsFor501 += 1;
        if (callsFor501 === 1) return Promise.reject(NO_LINK_ERROR);
        return pendingReload.promise;
      });
      mockedService.submitFallbackLink.mockRejectedValue({
        status: 409,
        code: 'BIZ-004',
        message: 'لینک جایگزین معتبری برای این نوبت وجود دارد'
      });

      const { rerender } = render(<FallbackLinkSection {...baseProps} />);
      await screen.findByTestId('fallback-link-form');
      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: storedLink.url }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));

      expect(await screen.findByTestId('fallback-link-submit-error')).toBeDefined();
      await waitFor(() => {
        expect(mockedService.getFallbackLink).toHaveBeenCalledTimes(2);
      });

      rerender(<FallbackLinkSection {...baseProps} appointmentId={502} />);
      expect((await screen.findByTestId('fallback-link-url')).textContent).toBe(linkB.url);

      await act(async () => {
        pendingReload.resolve(storedLink);
      });

      expect(screen.getByTestId('fallback-link-url').textContent).toBe(linkB.url);
      expect(screen.queryByText(storedLink.url)).toBeNull();
      expect(screen.queryByTestId('fallback-link-submit-error')).toBeNull();
    });

    it('does not update state after unmount while a request is pending', async () => {
      const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);
      const pendingGet = deferred<typeof storedLink>();
      mockedService.getFallbackLink.mockReturnValue(pendingGet.promise);

      const first = render(<FallbackLinkSection {...baseProps} />);
      first.unmount();

      await act(async () => {
        pendingGet.resolve(storedLink);
      });
      expect(errorSpy).not.toHaveBeenCalled();

      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);
      const pendingSubmit = deferred<typeof storedLink>();
      mockedService.submitFallbackLink.mockReturnValue(pendingSubmit.promise);
      const second = render(<FallbackLinkSection {...baseProps} />);
      await screen.findByTestId('fallback-link-form');
      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: storedLink.url }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));
      expect(await screen.findByText('در حال ثبت...')).toBeDefined();
      second.unmount();

      await act(async () => {
        pendingSubmit.reject({ status: 500, message: 'خطای سرور' });
      });
      expect(errorSpy).not.toHaveBeenCalled();
    });

    it('keeps responding normally for the current appointment after a switch', async () => {
      mockedService.getFallbackLink.mockRejectedValue(NO_LINK_ERROR);
      mockedService.submitFallbackLink.mockResolvedValue(linkB);

      const { rerender } = render(<FallbackLinkSection {...baseProps} />);
      await screen.findByTestId('fallback-link-form');
      rerender(<FallbackLinkSection {...baseProps} appointmentId={502} />);
      await screen.findByTestId('fallback-link-form');

      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: linkB.url }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));

      expect((await screen.findByTestId('fallback-link-url')).textContent).toBe(linkB.url);
      expect(mockedService.submitFallbackLink).toHaveBeenCalledWith(502, { url: linkB.url });
      expect(screen.getByText('لینک جلسه جایگزین ثبت شد.')).toBeDefined();
    });
  });

  describe('appointment identity isolation', () => {
    it('shows no data of appointment A while appointment B is still loading', async () => {
      const seen: IdentitySnapshot[] = [];
      const pendingB = deferred<typeof storedLink>();
      mockedService.getFallbackLink.mockImplementation((id) =>
        id === 501 ? Promise.resolve(storedLink) : pendingB.promise
      );

      const { rerender } = render(
        <>
          <FallbackLinkSection {...baseProps} />
          <IdentityProbe seen={seen} />
        </>
      );
      await flushMicrotasks();
      expect(screen.getByTestId('fallback-link-url').textContent).toBe(storedLink.url);
      expect(screen.getByText(/معتبر تا/)).toBeDefined();

      seen.length = 0;
      rerender(
        <>
          <FallbackLinkSection {...baseProps} appointmentId={502} />
          <IdentityProbe seen={seen} />
        </>
      );

      // The first render for B runs before the reset effect: it must already be neutral.
      expect(seen[0]).toEqual({
        url: null,
        current: false,
        copy: false,
        open: false,
        empty: false,
        error: false,
        form: false,
        loading: true,
        success: false,
        expiry: false
      });
      expect(screen.getByTestId('fallback-link-loading')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-url')).toBeNull();
      expect(screen.queryByTestId('fallback-link-current')).toBeNull();
      expect(screen.queryByTestId('fallback-link-copy')).toBeNull();
      expect(screen.queryByTestId('fallback-link-open')).toBeNull();
      expect(screen.queryByTestId('fallback-link-empty')).toBeNull();
      expect(screen.queryByTestId('fallback-link-error')).toBeNull();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(screen.queryByText(storedLink.url)).toBeNull();
      expect(screen.queryByText(/معتبر تا/)).toBeNull();

      await act(async () => {
        pendingB.resolve(linkB);
      });

      expect(screen.getByTestId('fallback-link-url').textContent).toBe(linkB.url);
      expect(screen.queryByText(storedLink.url)).toBeNull();
      expect(screen.queryByTestId('fallback-link-loading')).toBeNull();
      expect(screen.getByTestId('fallback-link-copy')).toBeDefined();
      expect(screen.getByTestId('fallback-link-open')).toBeDefined();
      expect(screen.getByText(/معتبر تا/)).toBeDefined();
    });

    it('shows no error of appointment A while appointment B is still loading', async () => {
      const seen: IdentitySnapshot[] = [];
      const pendingB = deferred<typeof storedLink>();
      mockedService.getFallbackLink.mockImplementation((id) =>
        id === 501 ? Promise.reject({ status: 500, message: 'خطای سرور' }) : pendingB.promise
      );

      const { rerender } = render(
        <>
          <FallbackLinkSection {...baseProps} />
          <IdentityProbe seen={seen} />
        </>
      );
      await flushMicrotasks();
      expect(screen.getByTestId('fallback-link-error')).toBeDefined();
      expect(screen.getByText('خطای سرور')).toBeDefined();

      seen.length = 0;
      rerender(
        <>
          <FallbackLinkSection {...baseProps} appointmentId={502} />
          <IdentityProbe seen={seen} />
        </>
      );

      expect(seen[0].error).toBe(false);
      expect(seen[0].loading).toBe(true);
      expect(screen.queryByTestId('fallback-link-error')).toBeNull();
      expect(screen.queryByText('خطای سرور')).toBeNull();
      expect(screen.getByTestId('fallback-link-loading')).toBeDefined();

      await act(async () => {
        pendingB.resolve(linkB);
      });

      expect(screen.getByTestId('fallback-link-url').textContent).toBe(linkB.url);
      expect(screen.queryByTestId('fallback-link-error')).toBeNull();
    });

    it('shows no no-link state, draft or form of appointment A during the switch', async () => {
      const seen: IdentitySnapshot[] = [];
      const pendingB = deferred<typeof storedLink>();
      mockedService.getFallbackLink.mockImplementation((id) =>
        id === 501 ? Promise.reject(NO_LINK_ERROR) : pendingB.promise
      );

      const { rerender } = render(
        <>
          <FallbackLinkSection {...baseProps} />
          <IdentityProbe seen={seen} />
        </>
      );
      await flushMicrotasks();
      expect(screen.getByTestId('fallback-link-empty')).toBeDefined();
      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: storedLink.url }
      });
      expect(screen.queryByDisplayValue(storedLink.url)).not.toBeNull();

      seen.length = 0;
      rerender(
        <>
          <FallbackLinkSection {...baseProps} appointmentId={502} />
          <IdentityProbe seen={seen} />
        </>
      );

      expect(seen[0].empty).toBe(false);
      expect(seen[0].form).toBe(false);
      expect(seen[0].loading).toBe(true);
      expect(screen.queryByTestId('fallback-link-empty')).toBeNull();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(screen.queryByDisplayValue(storedLink.url)).toBeNull();
      expect(screen.getByTestId('fallback-link-loading')).toBeDefined();

      await act(async () => {
        pendingB.resolve(linkB);
      });

      expect(screen.getByTestId('fallback-link-url').textContent).toBe(linkB.url);
    });

    it('shows no success feedback of appointment A while appointment B is still loading', async () => {
      const seen: IdentitySnapshot[] = [];
      const pendingB = deferred<typeof storedLink>();
      mockedService.getFallbackLink.mockImplementation((id) =>
        id === 501 ? Promise.reject(NO_LINK_ERROR) : pendingB.promise
      );
      mockedService.submitFallbackLink.mockResolvedValue(storedLink);

      const { rerender } = render(
        <>
          <FallbackLinkSection {...baseProps} />
          <IdentityProbe seen={seen} />
        </>
      );
      await flushMicrotasks();
      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: storedLink.url }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));
      await flushMicrotasks();
      expect(screen.getByText('لینک جلسه جایگزین ثبت شد.')).toBeDefined();

      seen.length = 0;
      rerender(
        <>
          <FallbackLinkSection {...baseProps} appointmentId={502} />
          <IdentityProbe seen={seen} />
        </>
      );

      expect(seen[0].success).toBe(false);
      expect(seen[0].url).toBeNull();
      expect(seen[0].loading).toBe(true);
      expect(screen.queryByText('لینک جلسه جایگزین ثبت شد.')).toBeNull();
      expect(screen.queryByTestId('fallback-link-url')).toBeNull();
      expect(screen.getByTestId('fallback-link-loading')).toBeDefined();

      await act(async () => {
        pendingB.resolve(linkB);
      });

      expect(screen.getByTestId('fallback-link-url').textContent).toBe(linkB.url);
    });
  });

  describe('clipboard and external link', () => {
    it('confirms a successful copy', async () => {
      const writeText = vi.fn(async () => undefined);
      withClipboard(writeText);

      render(<FallbackLinkSection {...baseProps} role="PATIENT" />);
      await screen.findByTestId('fallback-link-url');

      fireEvent.click(screen.getByTestId('fallback-link-copy'));

      expect(await screen.findByText('لینک کپی شد.')).toBeDefined();
      expect(writeText).toHaveBeenCalledWith(storedLink.url);
    });

    it('reports a clipboard failure', async () => {
      withClipboard(vi.fn(async () => Promise.reject(new Error('denied'))));

      render(<FallbackLinkSection {...baseProps} role="PATIENT" />);
      await screen.findByTestId('fallback-link-url');

      fireEvent.click(screen.getByTestId('fallback-link-copy'));

      expect(
        await screen.findByText('کپی لینک ناموفق بود. لینک را دستی انتخاب کنید.')
      ).toBeDefined();
    });

    it('opens the link safely in a new tab', async () => {
      render(<FallbackLinkSection {...baseProps} role="PATIENT" />);
      await screen.findByTestId('fallback-link-url');

      const open = screen.getByTestId('fallback-link-open');
      expect(open.getAttribute('href')).toBe(storedLink.url);
      expect(open.getAttribute('target')).toBe('_blank');
      expect(open.getAttribute('rel')).toContain('noopener');
      expect(open.getAttribute('rel')).toContain('noreferrer');
    });

    it('never offers to open a non-HTTPS link', async () => {
      mockedService.getFallbackLink.mockResolvedValue({
        ...storedLink,
        url: 'javascript:alert(1)'
      });
      withClipboard(vi.fn(async () => undefined));

      render(<FallbackLinkSection {...baseProps} role="PATIENT" />);
      await screen.findByTestId('fallback-link-url');

      expect(screen.getByTestId('fallback-link-unsafe')).toBeDefined();
      expect((screen.getByTestId('fallback-link-open') as HTMLButtonElement).disabled).toBe(true);
      expect(screen.getByTestId('fallback-link-open').getAttribute('href')).toBeNull();
      expect((screen.getByTestId('fallback-link-copy') as HTMLButtonElement).disabled).toBe(true);
    });

    it.each([
      'http://meet.google.com/abc-defg-hij',
      'https://evil.example/abc-defg-hij',
      'https://meet.google.com.evil.example/abc-defg-hij',
      'https://sub.meet.google.com/abc-defg-hij',
      'https://user@meet.google.com/abc-defg-hij',
      'https://meet.google.com:443/abc-defg-hij',
      'https://meet.google.com/abc-defg-hij?foo=bar',
      'https://meet.google.com/abc-defg-hij#frag'
    ])('never opens or copies the rejected URL %s', async (url) => {
      mockedService.getFallbackLink.mockResolvedValue({ ...storedLink, url });
      const writeText = vi.fn(async () => undefined);
      withClipboard(writeText);

      render(<FallbackLinkSection {...baseProps} role="PATIENT" />);
      await screen.findByTestId('fallback-link-url');

      expect(screen.getByTestId('fallback-link-unsafe')).toBeDefined();
      expect(screen.getByTestId('fallback-link-url').textContent).toBe(url);
      const copy = screen.getByTestId('fallback-link-copy') as HTMLButtonElement;
      const open = screen.getByTestId('fallback-link-open') as HTMLButtonElement;
      expect(copy.disabled).toBe(true);
      expect(open.disabled).toBe(true);
      expect(open.getAttribute('href')).toBeNull();
      fireEvent.click(copy);
      expect(writeText).not.toHaveBeenCalled();
    });

    it('accepts a Google Meet URL with a different hostname casing', async () => {
      mockedService.getFallbackLink.mockResolvedValue({
        ...storedLink,
        url: 'https://Meet.Google.com/abc-defg-hij'
      });

      render(<FallbackLinkSection {...baseProps} role="PATIENT" />);
      await screen.findByTestId('fallback-link-url');

      expect(
        (screen.getByTestId('fallback-link-open') as HTMLAnchorElement).getAttribute('href')
      ).toBe('https://Meet.Google.com/abc-defg-hij');
      expect(screen.queryByTestId('fallback-link-unsafe')).toBeNull();
    });

    it('cannot open or copy an expired link', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2099-01-10T10:00:00.000Z'));

      render(<FallbackLinkSection {...baseProps} role="PATIENT" />);
      await flushMicrotasks();

      expect(screen.getByTestId('fallback-link-expired')).toBeDefined();
      expect((screen.getByTestId('fallback-link-open') as HTMLButtonElement).disabled).toBe(true);
      expect(screen.getByTestId('fallback-link-open').getAttribute('href')).toBeNull();
      expect((screen.getByTestId('fallback-link-copy') as HTMLButtonElement).disabled).toBe(true);
    });
  });
});

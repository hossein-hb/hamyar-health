import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import DoctorPricingPage from './DoctorPricingPage';
import { apiRequest } from '../../services/apiClient';
import { formatToman } from '../tickets/ticketLabels';

vi.mock('../../services/apiClient', () => ({ apiRequest: vi.fn() }));

const mockedApiRequest = vi.mocked(apiRequest);

const basePricing = {
  doctorId: 12,
  inPersonFee: 500000 as number | null,
  virtualFee: 400000 as number | null,
  currency: 'IRT',
  minFee: 10000,
  maxFee: 10000000
};

const networkError = {
  status: 0,
  code: 'NET-001',
  message: 'ارتباط با سرور برقرار نشد. اتصال اینترنت یا وضعیت سرور را بررسی کنید.'
};

function deferred<T>() {
  let resolve!: (value: T) => void;
  let reject!: (reason?: unknown) => void;
  const promise = new Promise<T>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

function mockPricingBackend(initial: typeof basePricing = basePricing) {
  mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string; body?: unknown }) => {
    if (url === '/doctors/me/pricing' && options?.method === 'PUT') {
      return { ...initial, ...(options.body as Record<string, unknown>) } as never;
    }
    if (url === '/doctors/me/pricing') {
      return { ...initial } as never;
    }
    return {} as never;
  });
}

async function renderLoaded() {
  render(<DoctorPricingPage />);
  await screen.findByTestId('current-in-person-fee');
}

const inPersonInput = () =>
  screen.getByLabelText('تعرفه خالص ویزیت حضوری (تومان)') as HTMLInputElement;
const virtualInput = () =>
  screen.getByLabelText('تعرفه خالص ویزیت مجازی (تومان)') as HTMLInputElement;
const inPersonSwitch = () => screen.getByRole('switch', { name: 'امکان رزرو ویزیت حضوری' });
const virtualSwitch = () => screen.getByRole('switch', { name: 'امکان رزرو ویزیت مجازی' });
const saveButton = () => screen.getByRole('button', { name: /ذخیره تعرفه‌ها|در حال ذخیره/ });

describe('DoctorPricingPage', () => {
  beforeEach(() => {
    mockedApiRequest.mockReset();
    mockPricingBackend();
  });

  afterEach(cleanup);

  it('loads existing doctor pricing and shows a loading state first', async () => {
    const pending = deferred<typeof basePricing>();
    mockedApiRequest.mockReturnValueOnce(pending.promise as never);

    render(<DoctorPricingPage />);

    expect(screen.getByText('در حال بارگذاری اطلاعات...')).toBeDefined();
    expect(mockedApiRequest).toHaveBeenCalledWith('/doctors/me/pricing');

    pending.resolve(basePricing);
    expect(await screen.findByTestId('current-in-person-fee')).toBeDefined();
  });

  it('displays both appointment types, current fees, currency and allowed range', async () => {
    await renderLoaded();

    expect(screen.getAllByText('ویزیت حضوری').length).toBeGreaterThan(0);
    expect(screen.getAllByText('ویزیت مجازی').length).toBeGreaterThan(0);
    expect(screen.getByTestId('current-in-person-fee').textContent).toBe(formatToman(500000));
    expect(screen.getByTestId('current-virtual-fee').textContent).toBe(formatToman(400000));
    expect(screen.getByTestId('pricing-currency').textContent).toContain('IRT');
    expect(screen.getByTestId('pricing-min').textContent).toBe(formatToman(10000));
    expect(screen.getByTestId('pricing-max').textContent).toBe(formatToman(10000000));
    expect(inPersonInput().value).toBe('500000');
    expect(virtualInput().value).toBe('400000');
  });

  it('shows a session type without a configured fee as unavailable', async () => {
    mockPricingBackend({ ...basePricing, inPersonFee: null });
    await renderLoaded();

    expect(screen.getByTestId('current-in-person-fee').textContent).toContain('غیرقابل رزرو');
    expect(screen.getByTestId('in-person-status').textContent).toBe('رزرو غیرفعال');
    expect((inPersonSwitch() as HTMLInputElement).checked).toBe(false);
    expect(inPersonInput().disabled).toBe(true);
  });

  it('updates the in-person fee and refreshes the displayed value', async () => {
    await renderLoaded();

    fireEvent.change(inPersonInput(), { target: { value: '650000' } });
    fireEvent.click(saveButton());

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/doctors/me/pricing', {
        method: 'PUT',
        body: { inPersonFee: 650000, virtualFee: 400000 }
      });
    });
    expect(await screen.findByText('تعرفه‌های ویزیت با موفقیت ذخیره شد.')).toBeDefined();
    expect(screen.getByTestId('current-in-person-fee').textContent).toBe(formatToman(650000));
  });

  it('updates the virtual fee', async () => {
    await renderLoaded();

    fireEvent.change(virtualInput(), { target: { value: '350000' } });
    fireEvent.click(saveButton());

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/doctors/me/pricing', {
        method: 'PUT',
        body: { inPersonFee: 500000, virtualFee: 350000 }
      });
    });
  });

  it('updates both fees together', async () => {
    await renderLoaded();

    fireEvent.change(inPersonInput(), { target: { value: '750000' } });
    fireEvent.change(virtualInput(), { target: { value: '300000' } });
    fireEvent.click(saveButton());

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/doctors/me/pricing', {
        method: 'PUT',
        body: { inPersonFee: 750000, virtualFee: 300000 }
      });
    });
    expect(screen.getByTestId('current-virtual-fee').textContent).toBe(formatToman(300000));
  });

  it('disables a session type by sending null instead of zero or an empty string', async () => {
    await renderLoaded();

    fireEvent.click(virtualSwitch());
    expect(virtualInput().disabled).toBe(true);
    fireEvent.click(saveButton());

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/doctors/me/pricing', {
        method: 'PUT',
        body: { inPersonFee: 500000, virtualFee: null }
      });
    });
    expect(screen.getByTestId('current-virtual-fee').textContent).toContain('غیرقابل رزرو');
    expect(screen.getByTestId('virtual-status').textContent).toBe('رزرو غیرفعال');
  });

  it('handles an empty fee explicitly when the session type is enabled', async () => {
    await renderLoaded();

    fireEvent.change(inPersonInput(), { target: { value: '   ' } });
    fireEvent.click(saveButton());

    expect(await screen.findByText('مبلغ تعرفه را وارد کنید.')).toBeDefined();
    expect(mockedApiRequest).toHaveBeenCalledTimes(1);
  });

  it('validates the minimum fee from the API response and accepts the minimum boundary', async () => {
    await renderLoaded();

    fireEvent.change(inPersonInput(), { target: { value: '9999' } });
    fireEvent.click(saveButton());

    expect(await screen.findByText('مبلغ تعرفه باید بین 10000 و 10000000 تومان باشد')).toBeDefined();
    expect(mockedApiRequest).toHaveBeenCalledTimes(1);

    fireEvent.change(inPersonInput(), { target: { value: '10000' } });
    fireEvent.click(saveButton());

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/doctors/me/pricing', {
        method: 'PUT',
        body: { inPersonFee: 10000, virtualFee: 400000 }
      });
    });
  });

  it('validates the maximum fee from the API response and accepts the maximum boundary', async () => {
    await renderLoaded();

    fireEvent.change(inPersonInput(), { target: { value: '10000001' } });
    fireEvent.click(saveButton());

    expect(await screen.findByText('مبلغ تعرفه باید بین 10000 و 10000000 تومان باشد')).toBeDefined();
    expect(mockedApiRequest).toHaveBeenCalledTimes(1);

    fireEvent.change(inPersonInput(), { target: { value: '10000000' } });
    fireEvent.click(saveButton());

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/doctors/me/pricing', {
        method: 'PUT',
        body: { inPersonFee: 10000000, virtualFee: 400000 }
      });
    });
  });

  it('rejects zero and negative values', async () => {
    await renderLoaded();

    fireEvent.change(inPersonInput(), { target: { value: '0' } });
    fireEvent.click(saveButton());
    expect(await screen.findByText('مبلغ تعرفه باید بزرگ‌تر از صفر باشد.')).toBeDefined();
    expect(mockedApiRequest).toHaveBeenCalledTimes(1);

    fireEvent.change(inPersonInput(), { target: { value: '-250000' } });
    fireEvent.click(saveButton());
    expect(await screen.findByText('مبلغ تعرفه باید بزرگ‌تر از صفر باشد.')).toBeDefined();
    expect(mockedApiRequest).toHaveBeenCalledTimes(1);
  });

  it('rejects decimal values', async () => {
    await renderLoaded();

    fireEvent.change(virtualInput(), { target: { value: '120000.5' } });
    fireEvent.click(saveButton());

    expect(await screen.findByText('مبلغ تعرفه باید عدد صحیح تومان باشد')).toBeDefined();
    expect(mockedApiRequest).toHaveBeenCalledTimes(1);
  });

  it('displays backend VAL-010 field validation errors', async () => {
    await renderLoaded();
    mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string }) => {
      if (url === '/doctors/me/pricing' && options?.method === 'PUT') {
        return Promise.reject({
          status: 422,
          code: 'VAL-010',
          message: 'اطلاعات ارسالی معتبر نیست',
          fieldErrors: [
            { field: 'inPersonFee', message: 'مبلغ تعرفه باید بین 10000 و 10000000 تومان باشد' }
          ]
        });
      }
      return basePricing as never;
    });

    fireEvent.change(inPersonInput(), { target: { value: '650000' } });
    fireEvent.click(saveButton());

    expect(await screen.findByText('اطلاعات ارسالی معتبر نیست')).toBeDefined();
    expect(screen.getByText('مبلغ تعرفه باید بین 10000 و 10000000 تومان باشد')).toBeDefined();
    expect(screen.queryByText('تعرفه‌های ویزیت با موفقیت ذخیره شد.')).toBeNull();
  });

  it('shows a network error when loading fails and retries successfully', async () => {
    mockedApiRequest.mockRejectedValueOnce(networkError);

    render(<DoctorPricingPage />);

    expect(await screen.findByText(networkError.message)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: /تلاش مجدد/ }));

    expect(await screen.findByTestId('current-in-person-fee')).toBeDefined();
  });

  it('shows a network error when saving fails', async () => {
    await renderLoaded();
    mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string }) => {
      if (url === '/doctors/me/pricing' && options?.method === 'PUT') {
        return Promise.reject(networkError);
      }
      return basePricing as never;
    });

    fireEvent.change(inPersonInput(), { target: { value: '650000' } });
    fireEvent.click(saveButton());

    expect(await screen.findByText(networkError.message)).toBeDefined();
    expect(screen.getByTestId('current-in-person-fee').textContent).toBe(formatToman(500000));
  });

  it('shows saving state and prevents duplicate submissions', async () => {
    await renderLoaded();
    const pending = deferred<typeof basePricing>();
    mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string }) => {
      if (url === '/doctors/me/pricing' && options?.method === 'PUT') return pending.promise as never;
      return basePricing as never;
    });

    fireEvent.change(inPersonInput(), { target: { value: '650000' } });
    fireEvent.click(saveButton());

    await waitFor(() => {
      const button = saveButton() as HTMLButtonElement;
      expect(button.textContent).toContain('در حال ذخیره...');
      expect(button.disabled).toBe(true);
    });
    expect(inPersonInput().disabled).toBe(true);
    expect(virtualInput().disabled).toBe(true);

    fireEvent.click(saveButton());
    fireEvent.submit(saveButton().closest('form')!);

    await waitFor(() => {
      const putCalls = mockedApiRequest.mock.calls.filter(
        ([url, options]) => url === '/doctors/me/pricing' && (options as { method?: string })?.method === 'PUT'
      );
      expect(putCalls).toHaveLength(1);
    });

    pending.resolve({ ...basePricing, inPersonFee: 650000 });
    expect(await screen.findByText('تعرفه‌های ویزیت با موفقیت ذخیره شد.')).toBeDefined();
    await waitFor(() => {
      const button = screen.getByRole('button', { name: 'ذخیره تعرفه‌ها' }) as HTMLButtonElement;
      expect(button.disabled).toBe(false);
    });
  });
});

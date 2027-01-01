import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import RemindersPage from './RemindersPage';
import { apiRequest } from '../../services/apiClient';

vi.mock('../../services/apiClient', () => ({ apiRequest: vi.fn() }));

const mockedApiRequest = vi.mocked(apiRequest);

const reminder = {
  id: 11,
  title: 'یادآوری نوبت دکتر مریم احمدی',
  remindAt: '2026-11-20T09:00:00Z',
  appointmentStartAt: '2026-11-20T11:00:00Z',
  leadTimeMinutes: 80,
  leadTimeCustomized: true,
  active: true,
  remindBeforeHours: 1,
  remindBeforeMinutes: 20,
  status: 'CONFIRMED'
};

async function openEditDialog() {
  render(<RemindersPage />);
  fireEvent.click(await screen.findByLabelText('ویرایش'));
}

describe('RemindersPage reminder settings', () => {
  beforeEach(() => {
    mockedApiRequest.mockReset();
    mockedApiRequest.mockResolvedValue({ content: [reminder] } as never);
  });

  it('shows the stored settings and saves the switch with the hours and minutes', async () => {
    await openEditDialog();

    const hours = await screen.findByLabelText(/ساعت پیش از نوبت/);
    const minutes = screen.getByLabelText(/دقیقه پیش از نوبت/);
    expect((hours as HTMLInputElement).value).toBe('1');
    expect((minutes as HTMLInputElement).value).toBe('20');

    fireEvent.change(hours, { target: { value: '2' } });
    fireEvent.change(minutes, { target: { value: '45' } });
    fireEvent.click(screen.getByRole('button', { name: 'ذخیره' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/reminders/11/lead-time', {
        method: 'PATCH',
        body: { active: true, hours: 2, minutes: 45 }
      });
    });
  });

  it('sends the reminder switched off when the switch is turned off', async () => {
    await openEditDialog();

    fireEvent.click(await screen.findByLabelText('یادآوری فعال باشد'));
    fireEvent.click(screen.getByRole('button', { name: 'ذخیره' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/reminders/11/lead-time', {
        method: 'PATCH',
        body: { active: false, hours: 1, minutes: 20 }
      });
    });
  });

  it('disables the time inputs while the reminder is off', async () => {
    await openEditDialog();

    fireEvent.click(await screen.findByLabelText('یادآوری فعال باشد'));

    expect((screen.getByLabelText(/ساعت پیش از نوبت/) as HTMLInputElement).disabled).toBe(true);
    expect((screen.getByLabelText(/دقیقه پیش از نوبت/) as HTMLInputElement).disabled).toBe(true);
  });

  it('never sends PUT /reminders/{id}, which the backend does not map', async () => {
    await openEditDialog();
    fireEvent.click(screen.getByRole('button', { name: 'ذخیره' }));

    await waitFor(() => expect(mockedApiRequest).toHaveBeenCalled());
    expect(mockedApiRequest).not.toHaveBeenCalledWith('/reminders/11', expect.anything());
  });

  it('rejects a minute above 59 before calling the API', async () => {
    await openEditDialog();

    fireEvent.change(await screen.findByLabelText(/دقیقه پیش از نوبت/), {
      target: { value: '60' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ذخیره' }));

    expect(await screen.findByText('لطفاً خطاهای فرم را برطرف کنید.')).toBeDefined();
    expect(mockedApiRequest).not.toHaveBeenCalledWith('/reminders/11/lead-time', expect.anything());
  });

  it('turns the reminder off from the switch on its card, keeping the stored offset', async () => {
    render(<RemindersPage />);

    fireEvent.click(await screen.findByLabelText(`وضعیت یادآوری «${reminder.title}»`));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/reminders/11/lead-time', {
        method: 'PATCH',
        body: { active: false, hours: 1, minutes: 20 }
      });
    });
  });

  it('no longer offers the snooze and complete actions on a card', async () => {
    render(<RemindersPage />);
    await screen.findByText(reminder.title);

    expect(screen.queryByLabelText('تعویق')).toBeNull();
    expect(screen.queryByLabelText('تکمیل')).toBeNull();
  });
});

describe('RemindersPage pagination and backend filters', () => {
  const pageResponse = (page: number, content = [reminder]) => ({
    content,
    totalElements: 25,
    totalPages: 2,
    page,
    size: 20
  });

  const urlPage = (url: string): number => Number(/[?&]page=(\d+)/.exec(url)?.[1] ?? -1);

  beforeEach(() => {
    mockedApiRequest.mockReset();
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url.startsWith('/reminders?')) {
        const page = urlPage(url);
        return pageResponse(page, [
          page === 0 ? reminder : { ...reminder, id: 12, title: 'یادآوری صفحه دوم' }
        ]) as never;
      }
      throw new Error(`unexpected request ${url}`);
    });
  });

  it('renders the pager when totalPages > 1 and requests the selected page', async () => {
    render(<RemindersPage />);

    expect(await screen.findByRole('navigation', { name: 'صفحه‌بندی یادآورها' })).toBeTruthy();
    expect(screen.getByText(/صفحه ۱ از ۲/)).toBeTruthy();
    expect(mockedApiRequest).toHaveBeenCalledWith('/reminders?page=0&size=20&sort=remindAt,asc');

    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));

    await waitFor(() => expect(screen.getByText('یادآوری صفحه دوم')).toBeTruthy());
    expect(mockedApiRequest).toHaveBeenCalledWith('/reminders?page=1&size=20&sort=remindAt,asc');
  });

  it('resets to page 0 on tab change and sends the matching status filter', async () => {
    render(<RemindersPage />);
    await screen.findByRole('navigation', { name: 'صفحه‌بندی یادآورها' });

    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));
    await screen.findByText('یادآوری صفحه دوم');

    fireEvent.click(screen.getByRole('tab', { name: 'فعال' }));
    await waitFor(() =>
      expect(mockedApiRequest).toHaveBeenCalledWith(
        '/reminders?page=0&size=20&sort=remindAt,asc&status=CONFIRMED'
      )
    );

    fireEvent.click(screen.getByRole('tab', { name: 'تکمیل‌شده' }));
    await waitFor(() =>
      expect(mockedApiRequest).toHaveBeenCalledWith(
        '/reminders?page=0&size=20&sort=remindAt,asc&status=COMPLETED'
      )
    );

    fireEvent.click(screen.getByRole('tab', { name: /همه/ }));
    await waitFor(() => {
      const lastUrl = mockedApiRequest.mock.calls
        .map(([url]) => String(url))
        .filter((url) => url.startsWith('/reminders?'))
        .pop();
      expect(lastUrl).toBe('/reminders?page=0&size=20&sort=remindAt,asc');
    });
  });

  it('keeps the current page on the quiet focus reload', async () => {
    render(<RemindersPage />);
    await screen.findByRole('navigation', { name: 'صفحه‌بندی یادآورها' });

    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));
    await screen.findByText('یادآوری صفحه دوم');

    const callsToPageOne = () =>
      mockedApiRequest.mock.calls
        .map(([url]) => String(url))
        .filter((url) => url === '/reminders?page=1&size=20&sort=remindAt,asc').length;
    const before = callsToPageOne();

    fireEvent(window, new Event('focus'));

    await waitFor(() => expect(callsToPageOne()).toBeGreaterThan(before));
    expect(mockedApiRequest).not.toHaveBeenLastCalledWith(
      '/reminders?page=0&size=20&sort=remindAt,asc'
    );
  });

  it('shows the count only on the ALL tab', async () => {
    render(<RemindersPage />);

    expect(await screen.findByRole('tab', { name: 'همه (۲۵)' })).toBeTruthy();

    fireEvent.click(screen.getByRole('tab', { name: 'فعال' }));
    await waitFor(() => expect(screen.getByRole('tab', { name: 'همه' })).toBeTruthy());

    expect(screen.queryByRole('tab', { name: /همه \(/ })).toBeNull();
    expect(screen.getByRole('tab', { name: 'فعال' })).toBeTruthy();
    expect(screen.getByRole('tab', { name: 'تکمیل‌شده' })).toBeTruthy();
  });
});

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


  it('paginates reminders and resets to the first page when the tab changes', async () => {
    const many = Array.from({ length: 7 }, (_, index) => ({
      ...reminder,
      id: 100 + index,
      title: `یادآور ${index + 1}`,
      remindAt: `2027-01-${String(index + 1).padStart(2, '0')}T07:00:00Z`,
      appointmentStartAt: `2027-01-${String(index + 1).padStart(2, '0')}T09:00:00Z`
    }));
    mockedApiRequest.mockResolvedValue({ content: many } as never);

    render(<RemindersPage />);
    expect(await screen.findByText('صفحه ۱ از ۲')).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: 'صفحه بعد' }));
    expect(await screen.findByText('صفحه ۲ از ۲')).toBeDefined();

    fireEvent.click(screen.getByRole('tab', { name: 'فعال' }));
    await waitFor(() => {
      expect(screen.getByText('صفحه ۱ از ۲')).toBeDefined();
    });
  });

});

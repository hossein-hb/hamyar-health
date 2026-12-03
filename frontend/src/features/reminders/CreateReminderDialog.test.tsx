import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import CreateReminderDialog from './CreateReminderDialog';
import { ApiError } from '../../services/apiClient';
import * as apiClient from '../../services/apiClient';

describe('CreateReminderDialog', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('preserves entered values and shows backend validation error on failure', async () => {
    vi.spyOn(apiClient, 'apiRequest').mockRejectedValueOnce(
      new ApiError('زمان یادآور باید در آینده باشد.', 422, 'BIZ-010', [
        { field: 'remindAt', message: 'لطفاً زمانی در آینده انتخاب کنید.' }
      ])
    );

    const onCreated = vi.fn();
    const onClose = vi.fn();

    render(<CreateReminderDialog open={true} onClose={onClose} onCreated={onCreated} />);

    const titleInput = screen.getByLabelText(/عنوان یادآور/) as HTMLInputElement;
    fireEvent.change(titleInput, { target: { value: 'مصرف قرص فشار خون' } });

    fireEvent.click(screen.getByRole('button', { name: 'ثبت یادآور' }));

    await waitFor(() => {
      expect(screen.getByRole('alert').textContent).toContain('زمان یادآور باید در آینده باشد.');
    });

    expect(titleInput.value).toBe('مصرف قرص فشار خون');
    expect(onCreated).not.toHaveBeenCalled();
    expect(onClose).not.toHaveBeenCalled();
  });

  it('submits valid reminder to /reminders and calls onCreated and onClose', async () => {
    const spy = vi.spyOn(apiClient, 'apiRequest').mockResolvedValueOnce({ id: 99 });
    const onCreated = vi.fn();
    const onClose = vi.fn();

    render(<CreateReminderDialog open={true} onClose={onClose} onCreated={onCreated} />);

    fireEvent.change(screen.getByLabelText(/عنوان یادآور/), {
      target: { value: 'ناشتا بودن قبل از آزمایش' }
    });

    fireEvent.click(screen.getByRole('button', { name: 'ثبت یادآور' }));

    await waitFor(() => {
      expect(spy).toHaveBeenCalledTimes(1);
    });

    expect(spy).toHaveBeenCalledWith(
      '/reminders',
      expect.objectContaining({
        method: 'POST',
        body: expect.objectContaining({
          title: 'ناشتا بودن قبل از آزمایش',
          type: 'PREPARATION'
        })
      })
    );
    expect(onCreated).toHaveBeenCalledTimes(1);
    expect(onClose).toHaveBeenCalledTimes(1);
  });
});

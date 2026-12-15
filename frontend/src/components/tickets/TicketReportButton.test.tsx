import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen, fireEvent, cleanup } from '@testing-library/react';
import TicketReportButton from './TicketReportButton';

describe('TicketReportButton', () => {
  afterEach(cleanup);

  it('opens the new ticket form with the appointment category and id', () => {
    const onNavigate = vi.fn();
    render(<TicketReportButton onNavigate={onNavigate} appointmentId={501} />);

    fireEvent.click(screen.getByRole('button', { name: 'گزارش مشکل نوبت #501' }));

    expect(onNavigate).toHaveBeenCalledWith('ticket-new', {
      category: 'APPOINTMENT_SESSION',
      appointmentId: 501
    });
  });

  it('renders nothing without a navigation handler', () => {
    render(<TicketReportButton appointmentId={501} />);
    expect(screen.queryByRole('button')).toBeNull();
  });
});

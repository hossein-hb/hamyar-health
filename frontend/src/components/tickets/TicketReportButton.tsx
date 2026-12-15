import React from 'react';
import { Button } from '@mui/material';
import { ConfirmationNumber as TicketIcon } from '@mui/icons-material';

interface TicketReportButtonProps {
  onNavigate?: (screenId: string, params?: Record<string, unknown>) => void;
  appointmentId: number;
  disabled?: boolean;
}

/** Opens the new-ticket form prefilled with the appointment the user reports a problem about. */
export default function TicketReportButton({
  onNavigate,
  appointmentId,
  disabled
}: TicketReportButtonProps) {
  if (!onNavigate) return null;
  return (
    <Button
      size="small"
      variant="text"
      startIcon={<TicketIcon />}
      disabled={disabled}
      aria-label={`گزارش مشکل نوبت #${appointmentId}`}
      onClick={() =>
        onNavigate('ticket-new', { category: 'APPOINTMENT_SESSION', appointmentId })
      }
    >
      گزارش مشکل
    </Button>
  );
}

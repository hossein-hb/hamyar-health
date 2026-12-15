import React from 'react';
import { Chip } from '@mui/material';
import type { TicketStatus } from '../../services/ticketService';

export const TICKET_STATUS_META: Record<
  TicketStatus,
  { label: string; color: 'info' | 'warning' | 'success' | 'error' }
> = {
  OPEN: { label: 'باز', color: 'info' },
  IN_REVIEW: { label: 'در حال بررسی', color: 'warning' },
  RESOLVED: { label: 'حل‌شده', color: 'success' },
  REJECTED: { label: 'رد‌شده', color: 'error' }
};

export function TicketStatusChip({
  status,
  size = 'small'
}: {
  status: TicketStatus;
  size?: 'small' | 'medium';
}) {
  const meta = TICKET_STATUS_META[status] ?? { label: status, color: 'info' as const };
  return <Chip label={meta.label} color={meta.color} size={size} />;
}

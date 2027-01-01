import React from 'react';
import { Button, Stack, Typography } from '@mui/material';
import { ChevronLeft, ChevronRight } from '@mui/icons-material';
import { formatPersianPlainNumber } from '../../utils/text';

interface SimplePaginationProps {
  page: number;
  totalPages: number;
  onChange: (page: number) => void;
  disabled?: boolean;
  ariaLabel?: string;
  prevLabel?: string;
  nextLabel?: string;
}

/**
 * RTL pager with Persian digits: previous is on the right, next is on the left.
 * `page` is zero-based.
 */
export default function SimplePagination({
  page,
  totalPages,
  onChange,
  disabled = false,
  ariaLabel = 'صفحه‌بندی',
  prevLabel = 'صفحه قبل',
  nextLabel = 'صفحه بعد'
}: SimplePaginationProps) {
  if (totalPages <= 1) return null;
  const current = Math.min(Math.max(page, 0), totalPages - 1);
  return (
    <Stack
      direction="row"
      spacing={1.5}
      role="navigation"
      aria-label={ariaLabel}
      sx={{ alignItems: 'center', justifyContent: 'center', flexWrap: 'wrap', pt: 1 }}
    >
      <Button
        size="small"
        variant="outlined"
        startIcon={<ChevronRight />}
        disabled={disabled || current === 0}
        onClick={() => onChange(current - 1)}
      >
        {prevLabel}
      </Button>
      <Typography variant="body2" color="text.secondary" aria-live="polite">
        صفحه {formatPersianPlainNumber(current + 1)} از {formatPersianPlainNumber(totalPages)}
      </Typography>
      <Button
        size="small"
        variant="outlined"
        endIcon={<ChevronLeft />}
        disabled={disabled || current >= totalPages - 1}
        onClick={() => onChange(current + 1)}
      >
        {nextLabel}
      </Button>
    </Stack>
  );
}

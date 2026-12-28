import React, { useCallback, useEffect, useState } from 'react';
import {
  Box,
  Button,
  Card,
  CardContent,
  FormControl,
  Grid,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  Typography
} from '@mui/material';
import {
  Add as AddIcon,
  ConfirmationNumber as TicketIcon
} from '@mui/icons-material';
import SimplePagination from '../../components/common/SimplePagination';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { TicketStatusChip } from '../../components/tickets/TicketStatusChip';
import {
  ticketService,
  toTicketError,
  type TicketCategory,
  type TicketMetaResponse,
  type TicketStatus,
  type TicketSummaryResponse
} from '../../services/ticketService';
import {
  formatDateTime,
  issueTypeLabel,
  ticketCategoryTitle
} from './ticketLabels';

const PAGE_SIZE = 10;

interface TicketListPageProps {
  onNavigate: (screenId: string, params?: Record<string, unknown>) => void;
}

export default function TicketListPage({ onNavigate }: TicketListPageProps) {
  const [tickets, setTickets] = useState<TicketSummaryResponse[]>([]);
  const [meta, setMeta] = useState<TicketMetaResponse | null>(null);
  const [statusFilter, setStatusFilter] = useState<'' | TicketStatus>('');
  const [categoryFilter, setCategoryFilter] = useState<'' | TicketCategory>('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    let alive = true;
    ticketService
      .getMeta()
      .then((res) => {
        if (alive) setMeta(res);
      })
      .catch(() => {
        if (alive) setMeta(null);
      });
    return () => {
      alive = false;
    };
  }, []);

  const loadTickets = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await ticketService.list({
        page,
        size: PAGE_SIZE,
        status: statusFilter || undefined,
        category: categoryFilter || undefined
      });
      const content = res?.content || [];
      const nextTotalPages = res?.totalPages || 0;
      setTotalPages(nextTotalPages);
      setTotalElements(res?.totalElements || 0);
      if (page > 0 && (content.length === 0 || page >= nextTotalPages)) {
        setPage(Math.max(0, Math.min(page - 1, Math.max(0, nextTotalPages - 1))));
        return;
      }
      setTickets(content);
    } catch (err: unknown) {
      setError(toTicketError(err, 'خطا در دریافت لیست تیکت‌ها.').message);
    } finally {
      setLoading(false);
    }
  }, [page, statusFilter, categoryFilter]);

  useEffect(() => {
    loadTickets();
  }, [loadTickets]);

  const hasFilters = Boolean(statusFilter || categoryFilter);

  const clearFilters = () => {
    setStatusFilter('');
    setCategoryFilter('');
    setPage(0);
  };

  const handleStatusChange = (value: string) => {
    setStatusFilter(value as '' | TicketStatus);
    setPage(0);
  };

  const handleCategoryChange = (value: string) => {
    setCategoryFilter(value as '' | TicketCategory);
    setPage(0);
  };

  return (
    <Stack spacing={3}>
      <Box
        sx={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: { xs: 'stretch', sm: 'center' },
          flexDirection: { xs: 'column', sm: 'row' },
          gap: 2
        }}
      >
        <Box>
          <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
            تیکت‌های من
          </Typography>
          <Typography variant="body2" color="text.secondary">
            پیگیری درخواست‌ها و پاسخ‌های پشتیبانی همیار
          </Typography>
        </Box>
        <Button
          variant="contained"
          size="large"
          startIcon={<AddIcon />}
          onClick={() => onNavigate('ticket-new')}
          sx={{ flexShrink: 0 }}
        >
          ثبت تیکت جدید
        </Button>
      </Box>

      <Card>
        <CardContent>
          <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
            <FormControl fullWidth size="small">
              <InputLabel id="ticket-status-filter-label">وضعیت</InputLabel>
              <Select
                labelId="ticket-status-filter-label"
                id="ticket-status-filter"
                label="وضعیت"
                value={statusFilter}
                onChange={(e) => handleStatusChange(e.target.value)}
                disabled={loading}
              >
                <MenuItem value="">همه وضعیت‌ها</MenuItem>
                <MenuItem value="OPEN">باز</MenuItem>
                <MenuItem value="IN_REVIEW">در حال بررسی</MenuItem>
                <MenuItem value="RESOLVED">حل‌شده</MenuItem>
                <MenuItem value="REJECTED">رد‌شده</MenuItem>
              </Select>
            </FormControl>
            <FormControl fullWidth size="small">
              <InputLabel id="ticket-category-filter-label">دسته</InputLabel>
              <Select
                labelId="ticket-category-filter-label"
                id="ticket-category-filter"
                label="دسته"
                value={categoryFilter}
                onChange={(e) => handleCategoryChange(e.target.value)}
                disabled={loading}
              >
                <MenuItem value="">همه دسته‌ها</MenuItem>
                <MenuItem value="WALLET_TRANSACTION">کیف پول و تراکنش‌ها</MenuItem>
                <MenuItem value="APPOINTMENT_SESSION">جلسه‌های پزشک و بیمار</MenuItem>
                <MenuItem value="OTHER">سایر مشکلات</MenuItem>
              </Select>
            </FormControl>
          </Stack>
        </CardContent>
      </Card>

      {error && <ErrorState message={error} onRetry={loadTickets} />}

      {loading ? (
        <LoadingState message="در حال دریافت تیکت‌ها..." />
      ) : tickets.length === 0 ? (
        <EmptyState
          title={hasFilters ? 'تیکتی با این فیلترها یافت نشد' : 'هنوز تیکتی ثبت نکرده‌اید'}
          description={
            hasFilters
              ? 'فیلترهای وضعیت یا دسته را تغییر دهید تا تیکت‌های بیشتری نمایش داده شوند.'
              : 'اگر مشکلی در تراکنش، نوبت یا جلسه دارید، تیکت جدیدی ثبت کنید تا پشتیبانی آن را بررسی کند.'
          }
          actionLabel={hasFilters ? 'حذف فیلترها' : 'ثبت تیکت جدید'}
          onAction={hasFilters ? clearFilters : () => onNavigate('ticket-new')}
        />
      ) : (
        <>
          <Typography variant="caption" color="text.secondary">
            {totalElements.toLocaleString('fa-IR')} تیکت یافت شد
          </Typography>
          <Grid container spacing={2}>
            {tickets.map((ticket) => (
              <Grid key={ticket.id} size={{ xs: 12, md: 6 }}>
                <Card sx={{ height: '100%' }}>
                  <CardContent>
                    <Stack spacing={1.5}>
                      <Box
                        sx={{
                          display: 'flex',
                          justifyContent: 'space-between',
                          alignItems: 'center',
                          gap: 1,
                          flexWrap: 'wrap'
                        }}
                      >
                        <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                          <TicketIcon color="primary" fontSize="small" />
                          <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 700 }}>
                            شماره تیکت: #{ticket.id.toLocaleString('fa-IR')}
                          </Typography>
                        </Stack>
                        <TicketStatusChip status={ticket.status} />
                      </Box>

                      <Typography variant="h6" sx={{ fontWeight: 700 }}>
                        {ticket.subject}
                      </Typography>

                      <Stack spacing={0.5}>
                        <Typography variant="body2" color="text.secondary">
                          دسته: {ticketCategoryTitle(ticket.category)}
                        </Typography>
                        <Typography variant="body2" color="text.secondary">
                          نوع مشکل: {issueTypeLabel(meta, ticket.issueType)}
                        </Typography>
                      </Stack>

                      <Stack spacing={0.5} sx={{ color: 'text.secondary' }}>
                        <Typography variant="caption">
                          تاریخ ثبت: {formatDateTime(ticket.createdAt)}
                        </Typography>
                        <Typography variant="caption">
                          آخرین به‌روزرسانی: {formatDateTime(ticket.updatedAt)}
                        </Typography>
                        <Typography variant="caption">
                          تعداد پیام‌ها: {ticket.messageCount.toLocaleString('fa-IR')}
                        </Typography>
                      </Stack>

                      <Button
                        variant="outlined"
                        onClick={() => onNavigate('ticket-detail', { id: ticket.id })}
                        aria-label={`مشاهده جزئیات تیکت ${ticket.subject}`}
                      >
                        مشاهده جزئیات
                      </Button>
                    </Stack>
                  </CardContent>
                </Card>
              </Grid>
            ))}
          </Grid>

          <SimplePagination
            page={page}
            totalPages={totalPages}
            onChange={setPage}
            disabled={loading}
            ariaLabel="صفحه‌بندی تیکت‌ها"
          />
        </>
      )}
    </Stack>
  );
}

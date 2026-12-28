import React, { useCallback, useEffect, useState } from 'react';
import {
  Alert,
  Avatar,
  Box,
  Button,
  Card,
  Chip,
  Divider,
  List,
  ListItem,
  ListItemButton,
  ListItemIcon,
  ListItemText,
  Stack,
  Tab,
  Tabs,
  Typography
} from '@mui/material';
import {
  ConfirmationNumber as TicketIcon,
  EventAvailable as BookedIcon,
  EventBusy as CancelledIcon,
  Notifications as NotificationsIcon,
  NotificationsActive as ReminderIcon,
  VerifiedUser as VerifiedIcon,
  Block as RejectedIcon,
  Info as InfoIcon,
  DoneAll as DoneAllIcon,
  ErrorOutlined as ExpiredIcon
} from '@mui/icons-material';
import SimplePagination from '../../components/common/SimplePagination';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import {
  notificationService,
  type NotificationItem
} from '../../services/notificationService';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatDateTime } from '../tickets/ticketLabels';

interface NotificationsPageProps {
  onNavigate: (screenId: string, params?: Record<string, unknown>) => void;
}

type NotificationColor = 'primary' | 'success' | 'warning' | 'error' | 'info' | 'default';

const NOTIFICATION_TYPE_META: Record<
  string,
  { label: string; color: NotificationColor; icon: React.ReactNode }
> = {
  TICKET_UPDATED: { label: 'به‌روزرسانی تیکت', color: 'primary', icon: <TicketIcon /> },
  APPOINTMENT_BOOKED: { label: 'نوبت جدید', color: 'success', icon: <BookedIcon /> },
  APPOINTMENT_RESCHEDULED: { label: 'تغییر زمان نوبت', color: 'warning', icon: <BookedIcon /> },
  APPOINTMENT_CANCELLED: { label: 'لغو نوبت', color: 'error', icon: <CancelledIcon /> },
  APPOINTMENT_COMPLETED: { label: 'پایان نوبت', color: 'info', icon: <BookedIcon /> },
  APPOINTMENT_PAYMENT_EXPIRED: { label: 'پایان مهلت پرداخت', color: 'error', icon: <ExpiredIcon /> },
  REMINDER_DUE: { label: 'یادآوری', color: 'warning', icon: <ReminderIcon /> },
  DOCTOR_VERIFIED: { label: 'تأیید پزشک', color: 'success', icon: <VerifiedIcon /> },
  DOCTOR_REJECTED: { label: 'رد درخواست پزشک', color: 'error', icon: <RejectedIcon /> },
  TEST: { label: 'اعلان آزمایشی', color: 'default', icon: <InfoIcon /> }
};

const PAGE_SIZE = 20;

export default function NotificationsPage({ onNavigate }: NotificationsPageProps) {
  const [tab, setTab] = useState<'ALL' | 'UNREAD'>('ALL');
  const [items, setItems] = useState<NotificationItem[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [markingAll, setMarkingAll] = useState(false);
  const [actionError, setActionError] = useState('');

  const loadNotifications = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await notificationService.list({
        unreadOnly: tab === 'UNREAD',
        page,
        size: PAGE_SIZE
      });
      const content = res?.content || [];
      const nextTotalPages = res?.totalPages || 0;
      setTotalPages(nextTotalPages);
      if (page > 0 && (content.length === 0 || page >= nextTotalPages)) {
        setPage(Math.max(0, Math.min(page - 1, Math.max(0, nextTotalPages - 1))));
        return;
      }
      setItems(content);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در دریافت اعلان‌ها.'));
    } finally {
      setLoading(false);
    }
  }, [tab, page]);

  useEffect(() => {
    loadNotifications();
  }, [loadNotifications]);

  const handleTabChange = (_event: React.SyntheticEvent, value: 'ALL' | 'UNREAD') => {
    setTab(value);
    setPage(0);
  };

  const handleOpen = async (item: NotificationItem) => {
    setActionError('');
    if (!item.isRead) {
      try {
        await notificationService.markRead(item.id);
        setItems((previous) =>
          previous.map((entry) => (entry.id === item.id ? { ...entry, isRead: true } : entry))
        );
        window.dispatchEvent(new Event('hamyar:notifications-changed'));
      } catch {
        // A failed read receipt must not block opening the referenced item.
      }
    }
    if (item.type === 'TICKET_UPDATED' && item.entityType === 'TICKET' && item.entityId) {
      onNavigate('ticket-detail', { id: item.entityId });
    } else if (item.entityType === 'APPOINTMENT' && item.entityId) {
      onNavigate('appointment-detail', { id: item.entityId });
    }
  };

  const handleMarkAll = async () => {
    if (markingAll) return;
    setMarkingAll(true);
    setActionError('');
    try {
      await notificationService.markAllRead();
      window.dispatchEvent(new Event('hamyar:notifications-changed'));
      if (page === 0) {
        await loadNotifications();
      } else {
        setPage(0);
      }
    } catch (err: unknown) {
      setActionError(extractErrorMessage(err, 'خطا در خواندن همه اعلان‌ها.'));
    } finally {
      setMarkingAll(false);
    }
  };

  const hasUnread = items.some((item) => !item.isRead);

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
            اعلان‌ها
          </Typography>
          <Typography variant="body2" color="text.secondary">
            به‌روزرسانی نوبت‌ها، یادآورها و تیکت‌های پشتیبانی
          </Typography>
        </Box>
        {hasUnread && (
          <Button
            variant="outlined"
            startIcon={<DoneAllIcon />}
            onClick={handleMarkAll}
            disabled={markingAll}
          >
            {markingAll ? 'در حال انجام...' : 'خواندن همه'}
          </Button>
        )}
      </Box>

      <Tabs value={tab} onChange={handleTabChange}>
        <Tab value="ALL" label="همه اعلان‌ها" />
        <Tab value="UNREAD" label="خوانده‌نشده‌ها" />
      </Tabs>

      {actionError && (
        <Alert severity="error" onClose={() => setActionError('')}>
          {actionError}
        </Alert>
      )}
      {error && <ErrorState message={error} onRetry={loadNotifications} />}

      {loading ? (
        <LoadingState message="در حال دریافت اعلان‌ها..." />
      ) : items.length === 0 ? (
        <EmptyState
          title={tab === 'UNREAD' ? 'اعلان خوانده‌نشده‌ای وجود ندارد' : 'اعلانی وجود ندارد'}
          description="اعلان‌های مربوط به نوبت‌ها، یادآورها و تیکت‌های پشتیبانی اینجا نمایش داده می‌شوند."
        />
      ) : (
        <>
          <Card>
            <List disablePadding>
              {items.map((item, index) => {
                const meta = NOTIFICATION_TYPE_META[item.type] || {
                  label: 'اعلان',
                  color: 'default' as NotificationColor,
                  icon: <NotificationsIcon />
                };
                const opensTicket =
                  item.type === 'TICKET_UPDATED' &&
                  item.entityType === 'TICKET' &&
                  Boolean(item.entityId);
                const opensAppointment =
                  item.entityType === 'APPOINTMENT' && Boolean(item.entityId);
                return (
                  <Box key={item.id}>
                    {index > 0 && <Divider component="li" />}
                    <ListItem disablePadding>
                      <ListItemButton
                        onClick={() => handleOpen(item)}
                        sx={{
                          py: 2,
                          alignItems: 'flex-start',
                          bgcolor: item.isRead ? 'transparent' : 'rgba(15, 118, 110, 0.05)'
                        }}
                        aria-label={`اعلان ${item.title}`}
                      >
                        <ListItemIcon sx={{ minWidth: 48 }}>
                          <Avatar sx={{ bgcolor: 'primary.light', color: 'primary.contrastText' }}>
                            {meta.icon}
                          </Avatar>
                        </ListItemIcon>
                        <ListItemText
                          primary={
                            <Stack
                              direction="row"
                              spacing={1}
                              sx={{ alignItems: 'center', flexWrap: 'wrap', gap: 0.5 }}
                            >
                              <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                                {item.title}
                              </Typography>
                              <Chip size="small" label={meta.label} color={meta.color} />
                              {!item.isRead && (
                                <Chip size="small" label="خوانده‌نشده" color="warning" variant="outlined" />
                              )}
                            </Stack>
                          }
                          secondary={
                            <Stack spacing={0.5} sx={{ mt: 0.75 }}>
                              <Typography variant="body2" color="text.primary">
                                {item.body}
                              </Typography>
                              <Typography variant="caption" color="text.secondary">
                                {formatDateTime(item.createdAt)}
                              </Typography>
                              {opensTicket && (
                                <Typography variant="caption" color="primary.main" sx={{ fontWeight: 600 }}>
                                  برای مشاهده جزئیات تیکت کلیک کنید.
                                </Typography>
                              )}
                              {!opensTicket && opensAppointment && (
                                <Typography variant="caption" color="primary.main" sx={{ fontWeight: 600 }}>
                                  برای مشاهده جزئیات نوبت کلیک کنید.
                                </Typography>
                              )}
                            </Stack>
                          }
                          slotProps={{ secondary: { component: 'div' } }}
                        />
                      </ListItemButton>
                    </ListItem>
                  </Box>
                );
              })}
            </List>
          </Card>

          <SimplePagination
            page={page}
            totalPages={totalPages}
            onChange={setPage}
            disabled={loading}
            ariaLabel="صفحه‌بندی اعلان‌ها"
          />
        </>
      )}
    </Stack>
  );
}

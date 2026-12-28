import React, { useEffect, useMemo, useState } from 'react';
import {
  Box,
  Button,
  Card,
  CardContent,
  Checkbox,
  FormControl,
  FormControlLabel,
  Grid,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
  useMediaQuery,
  useTheme
} from '@mui/material';
import {
  ConfirmationNumber as TicketIcon,
  FilterAltOff as ClearFilterIcon,
  Search as SearchIcon
} from '@mui/icons-material';
import SimplePagination from '../../components/common/SimplePagination';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { TicketStatusChip } from '../../components/tickets/TicketStatusChip';
import {
  adminTicketService,
  type AdminTicketListParams,
  type AdminTicketSort,
  type AdminTicketStats,
  type AdminTicketSummary
} from '../../services/adminTicketService';
import type {
  TicketCategory,
  TicketIssueType,
  TicketPriority,
  TicketStatus
} from '../../services/ticketService';
import { extractErrorMessage } from '../../utils/errorUtils';
import {
  ALL_TICKET_ISSUE_TYPES,
  TICKET_CATEGORY_ISSUES,
  formatDateTime,
  issueTypeTitle,
  ticketCategoryTitle,
  ticketPriorityLabel,
  ticketRoleLabel
} from '../tickets/ticketLabels';

const PAGE_SIZE = 10;
const SEARCH_DEBOUNCE_MS = 400;

const STATUS_OPTIONS: TicketStatus[] = ['OPEN', 'IN_REVIEW', 'RESOLVED', 'REJECTED'];
const CATEGORY_OPTIONS: TicketCategory[] = [
  'WALLET_TRANSACTION',
  'APPOINTMENT_SESSION',
  'OTHER'
];
const PRIORITY_OPTIONS: TicketPriority[] = ['LOW', 'MEDIUM', 'HIGH'];

interface AdminTicketFilters {
  status: '' | TicketStatus;
  category: '' | TicketCategory;
  issueType: '' | TicketIssueType;
  userRole: '' | 'PATIENT' | 'DOCTOR';
  priority: '' | TicketPriority;
  assignedToMe: boolean;
  unassigned: boolean;
  q: string;
  sort: AdminTicketSort;
  page: number;
}

const DEFAULT_FILTERS: AdminTicketFilters = {
  status: '',
  category: '',
  issueType: '',
  userRole: '',
  priority: '',
  assignedToMe: false,
  unassigned: false,
  q: '',
  sort: 'newest',
  page: 0
};

const isStatus = (value: unknown): value is TicketStatus =>
  STATUS_OPTIONS.includes(value as TicketStatus);
const isCategory = (value: unknown): value is TicketCategory =>
  CATEGORY_OPTIONS.includes(value as TicketCategory);
const isPriority = (value: unknown): value is TicketPriority =>
  PRIORITY_OPTIONS.includes(value as TicketPriority);
const isIssueType = (value: unknown): value is TicketIssueType =>
  ALL_TICKET_ISSUE_TYPES.includes(value as TicketIssueType);

function toBoolean(value: unknown): boolean {
  return value === true || value === 'true' || value === 1 || value === '1';
}

/** Reads initial filters from navigation params first and the URL query string second. */
function readInitialFilters(provided?: Record<string, unknown>): AdminTicketFilters {
  const search =
    typeof window !== 'undefined' && window.location.search
      ? new URLSearchParams(window.location.search)
      : null;
  const pick = (key: string): unknown => {
    if (provided && provided[key] !== undefined && provided[key] !== null && provided[key] !== '') {
      return provided[key];
    }
    const fromQuery = search?.get(key);
    return fromQuery === null || fromQuery === undefined ? undefined : fromQuery;
  };

  const status = pick('status');
  const category = pick('category');
  const issueType = pick('issueType');
  const userRole = pick('userRole');
  const priority = pick('priority');
  const assignedToMe = toBoolean(pick('assignedToMe'));
  const unassigned = assignedToMe ? false : toBoolean(pick('unassigned'));
  const q = typeof pick('q') === 'string' ? String(pick('q')) : '';
  const sort = pick('sort') === 'oldest' ? 'oldest' : 'newest';
  const rawPage = Number(pick('page'));
  const page = Number.isSafeInteger(rawPage) && rawPage >= 0 ? rawPage : 0;

  return {
    status: isStatus(status) ? status : '',
    category: isCategory(category) ? category : '',
    issueType: isIssueType(issueType) ? issueType : '',
    userRole: userRole === 'PATIENT' || userRole === 'DOCTOR' ? userRole : '',
    priority: isPriority(priority) ? priority : '',
    assignedToMe,
    unassigned,
    q,
    sort,
    page
  };
}

function filtersToQueryParams(filters: AdminTicketFilters): AdminTicketListParams {
  const params: AdminTicketListParams = { page: filters.page, size: PAGE_SIZE };
  if (filters.status) params.status = filters.status;
  if (filters.category) params.category = filters.category;
  if (filters.issueType) params.issueType = filters.issueType;
  if (filters.userRole) params.userRole = filters.userRole;
  if (filters.priority) params.priority = filters.priority;
  if (filters.assignedToMe) params.assignedToMe = true;
  if (filters.unassigned) params.unassigned = true;
  if (filters.q.trim()) params.q = filters.q.trim();
  params.sort = filters.sort;
  return params;
}

function filtersToQueryString(filters: AdminTicketFilters): string {
  const query = new URLSearchParams();
  if (filters.status) query.set('status', filters.status);
  if (filters.category) query.set('category', filters.category);
  if (filters.issueType) query.set('issueType', filters.issueType);
  if (filters.userRole) query.set('userRole', filters.userRole);
  if (filters.priority) query.set('priority', filters.priority);
  if (filters.assignedToMe) query.set('assignedToMe', 'true');
  if (filters.unassigned) query.set('unassigned', 'true');
  if (filters.q.trim()) query.set('q', filters.q.trim());
  if (filters.sort !== 'newest') query.set('sort', filters.sort);
  if (filters.page > 0) query.set('page', String(filters.page));
  return query.toString();
}

interface AdminTicketListPageProps {
  initialParams?: Record<string, unknown>;
  onNavigate: (screenId: string, params?: Record<string, unknown>) => void;
}

const STAT_CARDS: Array<{ key: keyof AdminTicketStats; label: string }> = [
  { key: 'total', label: 'کل تیکت‌ها' },
  { key: 'open', label: 'باز' },
  { key: 'inReview', label: 'در حال بررسی' },
  { key: 'resolved', label: 'حل‌شده' },
  { key: 'rejected', label: 'رد‌شده' },
  { key: 'unassigned', label: 'بدون مسئول' }
];

export default function AdminTicketListPage({
  initialParams,
  onNavigate
}: AdminTicketListPageProps) {
  const [filters, setFilters] = useState<AdminTicketFilters>(() =>
    readInitialFilters(initialParams)
  );
  const [searchInput, setSearchInput] = useState(filters.q);
  const [tickets, setTickets] = useState<AdminTicketSummary[]>([]);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [stats, setStats] = useState<AdminTicketStats | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [statsReloadKey, setStatsReloadKey] = useState(0);

  const theme = useTheme();
  const isDesktop = useMediaQuery(theme.breakpoints.up('md'));

  // Sync the current filters to the URL query string so refresh and back keep the list state.
  useEffect(() => {
    if (typeof window === 'undefined') return;
    if (window.location.pathname !== '/admin/tickets') return;
    const qs = filtersToQueryString(filters);
    const next = `/admin/tickets${qs ? `?${qs}` : ''}`;
    if (`${window.location.pathname}${window.location.search}` !== next) {
      window.history.replaceState(
        { ...(window.history.state || {}), screenId: 'admin-tickets' },
        '',
        next
      );
    }
  }, [filters]);

  // Debounce free-text search before it becomes an active filter.
  useEffect(() => {
    const timer = setTimeout(() => {
      const next = searchInput.trim();
      setFilters((previous) =>
        previous.q === next ? previous : { ...previous, q: next, page: 0 }
      );
    }, SEARCH_DEBOUNCE_MS);
    return () => clearTimeout(timer);
  }, [searchInput]);

  useEffect(() => {
    let alive = true;
    setLoading(true);
    setError('');
    adminTicketService
      .list(filtersToQueryParams(filters))
      .then((res) => {
        if (!alive) return;
        const content = res?.content || [];
        const nextTotalPages = res?.totalPages || 0;
        setTotalPages(nextTotalPages);
        setTotalElements(res?.totalElements || 0);
        if (filters.page > 0 && (content.length === 0 || filters.page >= nextTotalPages)) {
          updateFilters({
            page: Math.max(0, Math.min(filters.page - 1, Math.max(0, nextTotalPages - 1)))
          });
          return;
        }
        setTickets(content);
      })
      .catch((err: unknown) => {
        if (!alive) return;
        setError(extractErrorMessage(err, 'خطا در دریافت لیست تیکت‌ها.'));
      })
      .finally(() => {
        if (alive) setLoading(false);
      });
    return () => {
      alive = false;
    };
  }, [filters, reloadKey]);

  useEffect(() => {
    let alive = true;
    adminTicketService
      .stats()
      .then((res) => {
        if (alive) setStats(res);
      })
      .catch(() => {
        if (alive) setStats(null);
      });
    return () => {
      alive = false;
    };
  }, [statsReloadKey]);

  const updateFilters = (patch: Partial<AdminTicketFilters>) => {
    setFilters((previous) => ({ ...previous, ...patch }));
  };

  const issueOptions = useMemo(() => {
    if (!filters.category) return ALL_TICKET_ISSUE_TYPES;
    return TICKET_CATEGORY_ISSUES[filters.category] || [];
  }, [filters.category]);

  const handleCategoryChange = (value: string) => {
    const nextCategory = isCategory(value) ? value : '';
    const allowed = nextCategory ? TICKET_CATEGORY_ISSUES[nextCategory] : ALL_TICKET_ISSUE_TYPES;
    const keepIssue = filters.issueType && allowed.includes(filters.issueType);
    updateFilters({
      category: nextCategory,
      issueType: keepIssue ? filters.issueType : '',
      page: 0
    });
  };

  const handleClearFilters = () => {
    setSearchInput('');
    setFilters({ ...DEFAULT_FILTERS });
  };

  const hasActiveFilters = Boolean(
    filters.status ||
      filters.category ||
      filters.issueType ||
      filters.userRole ||
      filters.priority ||
      filters.assignedToMe ||
      filters.unassigned ||
      filters.q.trim()
  );

  const openTicket = (id: number) => {
    onNavigate('admin-ticket-detail', { id, returnQuery: filtersToQueryString(filters) });
  };

  const retire = () => {
    setReloadKey((value) => value + 1);
    setStatsReloadKey((value) => value + 1);
  };

  return (
    <Stack spacing={3}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
          مدیریت تیکت‌های پشتیبانی
        </Typography>
        <Typography variant="body2" color="text.secondary">
          بررسی، پاسخ و تعیین وضعیت تیکت‌های بیماران و پزشکان
        </Typography>
      </Box>

      {stats && (
        <Grid container spacing={2}>
          {STAT_CARDS.map((card) => (
            <Grid key={card.key} size={{ xs: 6, sm: 4, md: 2 }}>
              <Card sx={{ height: '100%' }}>
                <CardContent sx={{ py: 2 }}>
                  <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                    {card.label}
                  </Typography>
                  <Typography variant="h5" sx={{ fontWeight: 800, mt: 0.5 }}>
                    {(stats[card.key] ?? 0).toLocaleString('fa-IR')}
                  </Typography>
                </CardContent>
              </Card>
            </Grid>
          ))}
        </Grid>
      )}

      <Card>
        <CardContent>
          <Stack spacing={2}>
            <TextField
              label="جست‌وجو در عنوان یا شماره تیکت"
              value={searchInput}
              onChange={(event) => setSearchInput(event.target.value)}
              size="small"
              fullWidth
              slotProps={{
                input: {
                  startAdornment: <SearchIcon fontSize="small" sx={{ ml: 1, color: 'text.secondary' }} />
                }
              }}
            />

            <Grid container spacing={2}>
              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <FormControl fullWidth size="small">
                  <InputLabel id="admin-ticket-status-label">وضعیت</InputLabel>
                  <Select
                    labelId="admin-ticket-status-label"
                    label="وضعیت"
                    value={filters.status}
                    onChange={(event) =>
                      updateFilters({
                        status: isStatus(event.target.value) ? event.target.value : '',
                        page: 0
                      })
                    }
                  >
                    <MenuItem value="">همه وضعیت‌ها</MenuItem>
                    <MenuItem value="OPEN">باز</MenuItem>
                    <MenuItem value="IN_REVIEW">در حال بررسی</MenuItem>
                    <MenuItem value="RESOLVED">حل‌شده</MenuItem>
                    <MenuItem value="REJECTED">رد‌شده</MenuItem>
                  </Select>
                </FormControl>
              </Grid>

              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <FormControl fullWidth size="small">
                  <InputLabel id="admin-ticket-category-label">دسته</InputLabel>
                  <Select
                    labelId="admin-ticket-category-label"
                    label="دسته"
                    value={filters.category}
                    onChange={(event) => handleCategoryChange(event.target.value)}
                  >
                    <MenuItem value="">همه دسته‌ها</MenuItem>
                    {CATEGORY_OPTIONS.map((category) => (
                      <MenuItem key={category} value={category}>
                        {ticketCategoryTitle(category)}
                      </MenuItem>
                    ))}
                  </Select>
                </FormControl>
              </Grid>

              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <FormControl fullWidth size="small">
                  <InputLabel id="admin-ticket-issue-type-label">نوع مشکل</InputLabel>
                  <Select
                    labelId="admin-ticket-issue-type-label"
                    label="نوع مشکل"
                    value={filters.issueType}
                    onChange={(event) =>
                      updateFilters({
                        issueType: isIssueType(event.target.value) ? event.target.value : '',
                        page: 0
                      })
                    }
                  >
                    <MenuItem value="">همه نوع‌ها</MenuItem>
                    {issueOptions.map((issueType) => (
                      <MenuItem key={issueType} value={issueType}>
                        {issueTypeTitle(issueType)}
                      </MenuItem>
                    ))}
                  </Select>
                </FormControl>
              </Grid>

              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <FormControl fullWidth size="small">
                  <InputLabel id="admin-ticket-role-label">نقش ثبت‌کننده</InputLabel>
                  <Select
                    labelId="admin-ticket-role-label"
                    label="نقش ثبت‌کننده"
                    value={filters.userRole}
                    onChange={(event) => {
                      const value = event.target.value;
                      updateFilters({
                        userRole: value === 'PATIENT' || value === 'DOCTOR' ? value : '',
                        page: 0
                      });
                    }}
                  >
                    <MenuItem value="">همه نقش‌ها</MenuItem>
                    <MenuItem value="PATIENT">بیمار</MenuItem>
                    <MenuItem value="DOCTOR">پزشک</MenuItem>
                  </Select>
                </FormControl>
              </Grid>

              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <FormControl fullWidth size="small">
                  <InputLabel id="admin-ticket-priority-label">اولویت</InputLabel>
                  <Select
                    labelId="admin-ticket-priority-label"
                    label="اولویت"
                    value={filters.priority}
                    onChange={(event) =>
                      updateFilters({
                        priority: isPriority(event.target.value) ? event.target.value : '',
                        page: 0
                      })
                    }
                  >
                    <MenuItem value="">همه اولویت‌ها</MenuItem>
                    {PRIORITY_OPTIONS.map((priority) => (
                      <MenuItem key={priority} value={priority}>
                        {ticketPriorityLabel(priority)}
                      </MenuItem>
                    ))}
                  </Select>
                </FormControl>
              </Grid>

              <Grid size={{ xs: 12, sm: 6, md: 4 }}>
                <FormControl fullWidth size="small">
                  <InputLabel id="admin-ticket-sort-label">مرتب‌سازی</InputLabel>
                  <Select
                    labelId="admin-ticket-sort-label"
                    label="مرتب‌سازی"
                    value={filters.sort}
                    onChange={(event) =>
                      updateFilters({
                        sort: event.target.value === 'oldest' ? 'oldest' : 'newest',
                        page: 0
                      })
                    }
                  >
                    <MenuItem value="newest">جدیدترین</MenuItem>
                    <MenuItem value="oldest">قدیمی‌ترین</MenuItem>
                  </Select>
                </FormControl>
              </Grid>
            </Grid>

            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5} sx={{ alignItems: { sm: 'center' } }}>
              <FormControlLabel
                control={
                  <Checkbox
                    checked={filters.assignedToMe}
                    onChange={(event) =>
                      updateFilters({
                        assignedToMe: event.target.checked,
                        unassigned: event.target.checked ? false : filters.unassigned,
                        page: 0
                      })
                    }
                  />
                }
                label="فقط تیکت‌های من"
              />
              <FormControlLabel
                control={
                  <Checkbox
                    checked={filters.unassigned}
                    onChange={(event) =>
                      updateFilters({
                        unassigned: event.target.checked,
                        assignedToMe: event.target.checked ? false : filters.assignedToMe,
                        page: 0
                      })
                    }
                  />
                }
                label="بدون مسئول"
              />
              {hasActiveFilters && (
                <Button
                  variant="text"
                  startIcon={<ClearFilterIcon />}
                  onClick={handleClearFilters}
                >
                  حذف فیلترها
                </Button>
              )}
            </Stack>
          </Stack>
        </CardContent>
      </Card>

      {error && !loading ? (
        <ErrorState message={error} onRetry={() => setReloadKey((value) => value + 1)} />
      ) : loading ? (
        <LoadingState message="در حال دریافت تیکت‌ها..." />
      ) : tickets.length === 0 ? (
        <EmptyState
          title={hasActiveFilters ? 'تیکتی با این فیلترها یافت نشد' : 'تیکتی برای بررسی وجود ندارد'}
          description={
            hasActiveFilters
              ? 'فیلترها را تغییر دهید یا جست‌وجو را پاک کنید.'
              : 'تیکت‌های جدید بیماران و پزشکان اینجا نمایش داده می‌شوند.'
          }
          actionLabel={hasActiveFilters ? 'حذف فیلترها' : undefined}
          onAction={hasActiveFilters ? handleClearFilters : undefined}
        />
      ) : (
        <>
          <Typography variant="caption" color="text.secondary">
            {totalElements.toLocaleString('fa-IR')} تیکت یافت شد
          </Typography>

          {isDesktop ? (
            <TableContainer component={Card}>
              <Table aria-label="جدول تیکت‌های پشتیبانی">
                <TableHead>
                  <TableRow>
                    <TableCell>شماره</TableCell>
                    <TableCell>موضوع</TableCell>
                    <TableCell>ثبت‌کننده</TableCell>
                    <TableCell>دسته و نوع مشکل</TableCell>
                    <TableCell>اولویت</TableCell>
                    <TableCell>وضعیت</TableCell>
                    <TableCell>مسئول</TableCell>
                    <TableCell>پیام‌ها</TableCell>
                    <TableCell>تاریخ ثبت</TableCell>
                    <TableCell>عملیات</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {tickets.map((ticket) => (
                    <TableRow key={ticket.id} hover>
                      <TableCell>#{ticket.id.toLocaleString('fa-IR')}</TableCell>
                      <TableCell>{ticket.subject}</TableCell>
                      <TableCell>
                        <Stack spacing={0.25}>
                          <Typography variant="body2">
                            {ticket.requester?.displayName || '—'}
                          </Typography>
                          <Typography variant="caption" color="text.secondary">
                            {ticketRoleLabel(ticket.requester?.role)}
                          </Typography>
                        </Stack>
                      </TableCell>
                      <TableCell>
                        <Stack spacing={0.25}>
                          <Typography variant="body2">
                            {ticketCategoryTitle(ticket.category)}
                          </Typography>
                          <Typography variant="caption" color="text.secondary">
                            {issueTypeTitle(ticket.issueType)}
                          </Typography>
                        </Stack>
                      </TableCell>
                      <TableCell>{ticketPriorityLabel(ticket.priority)}</TableCell>
                      <TableCell>
                        <TicketStatusChip status={ticket.status} />
                      </TableCell>
                      <TableCell>{ticket.assignedTo?.displayName || 'تخصیص نیافته'}</TableCell>
                      <TableCell>{ticket.messageCount.toLocaleString('fa-IR')}</TableCell>
                      <TableCell>{formatDateTime(ticket.createdAt)}</TableCell>
                      <TableCell>
                        <Button
                          variant="outlined"
                          size="small"
                          onClick={() => openTicket(ticket.id)}
                          aria-label={`مشاهده تیکت ${ticket.subject}`}
                        >
                          مشاهده
                        </Button>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableContainer>
          ) : (
            <Stack spacing={2}>
              {tickets.map((ticket) => (
                <Card key={ticket.id}>
                  <CardContent>
                    <Stack spacing={1.25}>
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
                          ثبت‌کننده: {ticket.requester?.displayName || '—'} (
                          {ticketRoleLabel(ticket.requester?.role)})
                        </Typography>
                        <Typography variant="body2" color="text.secondary">
                          دسته: {ticketCategoryTitle(ticket.category)}
                        </Typography>
                        <Typography variant="body2" color="text.secondary">
                          نوع مشکل: {issueTypeTitle(ticket.issueType)}
                        </Typography>
                        <Typography variant="body2" color="text.secondary">
                          اولویت: {ticketPriorityLabel(ticket.priority)}
                        </Typography>
                        <Typography variant="body2" color="text.secondary">
                          مسئول: {ticket.assignedTo?.displayName || 'تخصیص نیافته'}
                        </Typography>
                        <Typography variant="caption" color="text.secondary">
                          تاریخ ثبت: {formatDateTime(ticket.createdAt)}
                        </Typography>
                        <Typography variant="caption" color="text.secondary">
                          تعداد پیام‌ها: {ticket.messageCount.toLocaleString('fa-IR')}
                        </Typography>
                      </Stack>
                      <Button
                        variant="outlined"
                        onClick={() => openTicket(ticket.id)}
                        aria-label={`مشاهده تیکت ${ticket.subject}`}
                      >
                        مشاهده جزئیات
                      </Button>
                    </Stack>
                  </CardContent>
                </Card>
              ))}
            </Stack>
          )}

          <SimplePagination
            page={filters.page}
            totalPages={totalPages}
            onChange={(nextPage) => updateFilters({ page: nextPage })}
            disabled={loading}
            ariaLabel="صفحه‌بندی تیکت‌های پشتیبانی"
          />

          <Box sx={{ display: 'flex', justifyContent: 'flex-end' }}>
            <Button variant="text" onClick={retire}>
              به‌روزرسانی
            </Button>
          </Box>
        </>
      )}
    </Stack>
  );
}

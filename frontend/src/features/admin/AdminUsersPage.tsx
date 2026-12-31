import React, { useCallback, useEffect, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  FormControl,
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
  Tooltip,
  Typography
} from '@mui/material';
import {
  People as UsersIcon,
  Search as SearchIcon,
  PersonOff as DisableIcon,
  HowToReg as EnableIcon
} from '@mui/icons-material';
import DashboardHero from '../../components/common/DashboardHero';
import SimplePagination from '../../components/common/SimplePagination';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { adminService, AdminUserItem } from '../../services/adminService';
import { authService } from '../../services/authService';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatDateTime } from '../tickets/ticketLabels';
import { formatPersianPlainNumber } from '../../utils/text';

const PAGE_SIZE = 10;

const ROLE_LABELS: Record<string, string> = {
  PATIENT: 'بیمار',
  DOCTOR: 'پزشک',
  ADMIN: 'مدیر سامانه',
  ELDERLY: 'سالمند'
};

function roleLabel(role?: string | null): string {
  if (!role) return '—';
  return ROLE_LABELS[role] || role;
}

export default function AdminUsersPage() {
  const currentUser = authService.getCurrentUser();
  const [qInput, setQInput] = useState('');
  const [appliedQ, setAppliedQ] = useState('');
  const [role, setRole] = useState('');
  const [activeFilter, setActiveFilter] = useState('');
  const [page, setPage] = useState(0);
  const [users, setUsers] = useState<AdminUserItem[]>([]);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [busyId, setBusyId] = useState<number | null>(null);
  const [actionError, setActionError] = useState('');

  const loadUsers = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await adminService.listUsers({
        q: appliedQ || undefined,
        role: role || undefined,
        isActive: activeFilter === '' ? undefined : activeFilter === 'true',
        page,
        size: PAGE_SIZE
      });
      setUsers(Array.isArray(res?.content) ? res.content : []);
      setTotalPages(res?.totalPages ?? 0);
      setTotalElements(res?.totalElements ?? 0);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در بارگذاری کاربران.'));
    } finally {
      setLoading(false);
    }
  }, [appliedQ, role, activeFilter, page]);

  useEffect(() => {
    loadUsers();
  }, [loadUsers]);

  const handleSearch = (event: React.FormEvent) => {
    event.preventDefault();
    setPage(0);
    setAppliedQ(qInput.trim());
  };

  const clearFilters = () => {
    setQInput('');
    setAppliedQ('');
    setRole('');
    setActiveFilter('');
    setPage(0);
  };

  const toggleStatus = async (user: AdminUserItem) => {
    setBusyId(user.id);
    setActionError('');
    try {
      await adminService.updateUserStatus(user.id, { isActive: !user.isActive });
      await loadUsers();
    } catch (err: unknown) {
      setActionError(extractErrorMessage(err, 'خطا در تغییر وضعیت حساب کاربر.'));
    } finally {
      setBusyId(null);
    }
  };

  const activeCount = users.filter((u) => u.isActive).length;

  return (
    <Stack spacing={3}>
      <DashboardHero
        title="مدیریت کاربران"
        subtitle="جستجو و بررسی حساب‌های کاربران و فعال یا غیرفعال کردن آن‌ها"
        icon={<UsersIcon />}
        gradient="linear-gradient(135deg, #1E3A8A 0%, #2563EB 50%, #0F766E 100%)"
      >
        <Stack direction="row" spacing={1.5} sx={{ flexWrap: 'wrap' }}>
          <Chip
            label={`${formatPersianPlainNumber(totalElements)} کاربر`}
            sx={{ bgcolor: 'rgba(255,255,255,.18)', color: '#fff', fontWeight: 700 }}
          />
          <Chip
            label={`${formatPersianPlainNumber(activeCount)} فعال در این صفحه`}
            sx={{ bgcolor: 'rgba(255,255,255,.18)', color: '#fff', fontWeight: 700 }}
          />
        </Stack>
      </DashboardHero>

      <Card>
        <CardContent>
          <Stack spacing={2}>
            <Box component="form" onSubmit={handleSearch}>
              <Grid container spacing={2} sx={{ alignItems: 'center' }}>
                <Grid size={{ xs: 12, md: 5 }}>
                  <TextField
                    fullWidth
                    size="small"
                    label="جستجوی کاربر"
                    placeholder="نام، ایمیل، شماره تلفن یا کد ملی"
                    value={qInput}
                    onChange={(event) => setQInput(event.target.value)}
                  />
                </Grid>
                <Grid size={{ xs: 12, sm: 6, md: 2.5 }}>
                  <FormControl fullWidth size="small">
                    <InputLabel id="admin-users-role-label">نقش کاربر</InputLabel>
                    <Select
                      labelId="admin-users-role-label"
                      label="نقش کاربر"
                      value={role}
                      onChange={(event) => {
                        setRole(event.target.value);
                        setPage(0);
                      }}
                    >
                      <MenuItem value="">همه نقش‌ها</MenuItem>
                      <MenuItem value="PATIENT">بیمار</MenuItem>
                      <MenuItem value="DOCTOR">پزشک</MenuItem>
                      <MenuItem value="ADMIN">مدیر سامانه</MenuItem>
                    </Select>
                  </FormControl>
                </Grid>
                <Grid size={{ xs: 12, sm: 6, md: 2.5 }}>
                  <FormControl fullWidth size="small">
                    <InputLabel id="admin-users-status-label">وضعیت حساب</InputLabel>
                    <Select
                      labelId="admin-users-status-label"
                      label="وضعیت حساب"
                      value={activeFilter}
                      onChange={(event) => {
                        setActiveFilter(event.target.value);
                        setPage(0);
                      }}
                    >
                      <MenuItem value="">همه وضعیت‌ها</MenuItem>
                      <MenuItem value="true">فعال</MenuItem>
                      <MenuItem value="false">غیرفعال</MenuItem>
                    </Select>
                  </FormControl>
                </Grid>
                <Grid size={{ xs: 12, md: 2 }}>
                  <Stack direction="row" spacing={1}>
                    <Button
                      type="submit"
                      variant="contained"
                      startIcon={<SearchIcon />}
                      fullWidth
                    >
                      جستجو
                    </Button>
                    <Button variant="outlined" onClick={clearFilters}>
                      پاک کردن
                    </Button>
                  </Stack>
                </Grid>
              </Grid>
            </Box>

            {actionError && (
              <Alert severity="error" onClose={() => setActionError('')}>
                {actionError}
              </Alert>
            )}
            {error && <ErrorState message={error} onRetry={loadUsers} />}
            {loading ? (
              <LoadingState />
            ) : users.length === 0 ? (
              <EmptyState title="کاربری با این مشخصات یافت نشد" />
            ) : (
              <>
                <TableContainer>
                  <Table size="small" aria-label="فهرست کاربران">
                    <TableHead>
                      <TableRow>
                        <TableCell>شناسه</TableCell>
                        <TableCell>نام کامل</TableCell>
                        <TableCell>ایمیل</TableCell>
                        <TableCell>نقش</TableCell>
                        <TableCell>شماره تلفن</TableCell>
                        <TableCell>وضعیت حساب</TableCell>
                        <TableCell>تاریخ عضویت</TableCell>
                        <TableCell>آخرین ورود</TableCell>
                        <TableCell>عملیات</TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {users.map((user) => {
                        const isSelf = currentUser?.id === user.id;
                        return (
                          <TableRow key={user.id} hover>
                            <TableCell>#{formatPersianPlainNumber(user.id)}</TableCell>
                            <TableCell sx={{ fontWeight: 600 }}>{user.fullName || '—'}</TableCell>
                            <TableCell sx={{ direction: 'ltr', textAlign: 'right' }}>
                              {user.email || '—'}
                            </TableCell>
                            <TableCell>
                              <Chip size="small" variant="outlined" label={roleLabel(user.role)} />
                            </TableCell>
                            <TableCell sx={{ direction: 'ltr', textAlign: 'right' }}>
                              {user.phone || '—'}
                            </TableCell>
                            <TableCell>
                              <Chip
                                size="small"
                                label={user.isActive ? 'فعال' : 'غیرفعال'}
                                color={user.isActive ? 'success' : 'error'}
                              />
                            </TableCell>
                            <TableCell>{formatDateTime(user.createdAt)}</TableCell>
                            <TableCell>{formatDateTime(user.lastLoginAt)}</TableCell>
                            <TableCell>
                              <Tooltip
                                title={
                                  isSelf
                                    ? 'نمی‌توانید وضعیت حساب خود را تغییر دهید'
                                    : user.isActive
                                    ? 'غیرفعال کردن حساب'
                                    : 'فعال کردن حساب'
                                }
                              >
                                <span>
                                  <Button
                                    size="small"
                                    variant="outlined"
                                    color={user.isActive ? 'error' : 'success'}
                                    startIcon={user.isActive ? <DisableIcon /> : <EnableIcon />}
                                    disabled={isSelf || busyId === user.id}
                                    onClick={() => toggleStatus(user)}
                                  >
                                    {busyId === user.id
                                      ? 'در حال ثبت...'
                                      : user.isActive
                                      ? 'غیرفعال‌سازی'
                                      : 'فعال‌سازی'}
                                  </Button>
                                </span>
                              </Tooltip>
                            </TableCell>
                          </TableRow>
                        );
                      })}
                    </TableBody>
                  </Table>
                </TableContainer>
                <SimplePagination
                  page={page}
                  totalPages={totalPages}
                  onChange={setPage}
                  disabled={loading}
                  ariaLabel="صفحه‌بندی کاربران"
                />
              </>
            )}
          </Stack>
        </CardContent>
      </Card>
    </Stack>
  );
}

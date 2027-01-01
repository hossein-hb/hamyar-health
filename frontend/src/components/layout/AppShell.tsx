import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  AppBar,
  Badge,
  Box,
  Divider,
  Drawer,
  IconButton,
  List,
  ListItem,
  ListItemButton,
  ListItemIcon,
  ListItemText,
  Toolbar,
  Typography,
  Avatar,
  Menu,
  MenuItem,
  Chip,
  Tooltip,
  useMediaQuery,
  useTheme
} from '@mui/material';
import {
  Menu as MenuIcon,
  Dashboard as DashboardIcon,
  CalendarMonth as ScheduleIcon,
  LocalHospital as DoctorIcon,
  MedicalServices as AssessmentIcon,
  Settings as SettingsIcon,
  AccessibilityNew as AccessibilityIcon,
  Logout as LogoutIcon,
  Login as LoginIcon,
  Person as PersonIcon,
  EventAvailable as AvailabilityIcon,
  Payments as PaymentsIcon,
  ReceiptLong as TransactionsIcon,
  NotificationsActive as ReminderIcon,
  Api as ApiIcon,
  SmartToy as AssistantIcon,
  ConfirmationNumber as TicketIcon,
  Event as EventIcon,
  Notifications as NotificationsIcon,
  AccountBalanceWallet as WalletIcon,
  AdminPanelSettings as AdminPanelIcon,
  HowToReg as VerifyDoctorIcon,
  RateReview as ReviewsIcon,
  MedicalServices as SpecialtiesIcon,
  Percent as CommissionIcon,
  AccountBalance as FinanceIcon,
  Policy as PolicyIcon,
  Science as ScenariosIcon,
  ManageAccounts as UsersIcon,
  Undo as RefundRequestsIcon
} from '@mui/icons-material';
import { User } from '../../types/auth';
import { notificationService } from '../../services/notificationService';
import { formatPersianNumber } from '../../utils/text';

const DRAWER_WIDTH = 272;

export interface NavItem {
  id: string;
  label: string;
  icon: React.ReactNode;
  section?: string;
  roles?: ('PATIENT' | 'ELDERLY' | 'DOCTOR' | 'ADMIN')[];
}

interface AppShellProps {
  activeScreen: string;
  onNavigate: (screenId: string, params?: Record<string, unknown>) => void;
  currentUser: User | null;
  role: 'patient' | 'doctor' | 'admin';
  elderlyMode: boolean;
  onToggleElderlyMode: () => void;
  onLogout: () => void;
  children: React.ReactNode;
}

export function AppShell({
  activeScreen,
  onNavigate,
  currentUser,
  role,
  elderlyMode,
  onToggleElderlyMode,
  onLogout,
  children
}: AppShellProps) {
  const theme = useTheme();
  const isMobile = useMediaQuery(theme.breakpoints.down('md'));
  const [mobileOpen, setMobileOpen] = useState(false);
  const [anchorEl, setAnchorEl] = useState<null | HTMLElement>(null);
  const [unreadCount, setUnreadCount] = useState(0);
  const mainRef = useRef<HTMLElement | null>(null);

  const refreshUnread = useCallback(async () => {
    if (!currentUser) {
      setUnreadCount(0);
      return;
    }
    try {
      const result = await notificationService.list({ unreadOnly: true, page: 0, size: 1 });
      const count =
        typeof result?.totalElements === 'number'
          ? result.totalElements
          : Array.isArray(result?.content)
          ? result.content.length
          : 0;
      setUnreadCount(Math.max(0, count));
    } catch {
      // The badge is a hint only; a failed poll must not disturb the page.
    }
  }, [currentUser?.id]);

  useEffect(() => {
    void refreshUnread();
    const handleRefresh = () => {
      void refreshUnread();
    };
    const timer = window.setInterval(handleRefresh, 60_000);
    window.addEventListener('focus', handleRefresh);
    window.addEventListener('hamyar:notifications-changed', handleRefresh);
    return () => {
      window.clearInterval(timer);
      window.removeEventListener('focus', handleRefresh);
      window.removeEventListener('hamyar:notifications-changed', handleRefresh);
    };
  }, [refreshUnread, activeScreen]);

  // Reveal animation for cards that enter the viewport; disabled for reduced motion.
  useEffect(() => {
    const root = mainRef.current;
    if (!root || typeof IntersectionObserver === 'undefined') return undefined;
    const reduceMotion =
      typeof window.matchMedia === 'function' &&
      window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (reduceMotion) return undefined;

    const observed = new WeakSet<Element>();
    const observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            entry.target.classList.add('reveal-visible');
            observer.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.06, rootMargin: '0px 0px -32px 0px' }
    );

    const scan = () => {
      root.querySelectorAll<HTMLElement>('.MuiCard-root, [data-reveal]').forEach((element, index) => {
        if (observed.has(element) || element.closest('.MuiDialog-root, .MuiPopover-root')) return;
        observed.add(element);
        element.classList.add('reveal-item');
        element.style.setProperty('--reveal-delay', `${Math.min(index % 8, 7) * 40}ms`);
        observer.observe(element);
      });
    };

    scan();
    const mutationObserver = new MutationObserver(scan);
    mutationObserver.observe(root, { childList: true, subtree: true });
    return () => {
      mutationObserver.disconnect();
      observer.disconnect();
    };
  }, [activeScreen]);

  const patientNavItems: NavItem[] = [
    { id: 'patient-dashboard', label: 'داشبورد سلامت', icon: <DashboardIcon /> },
    { id: 'my-schedule', label: 'برنامه روزانه من', icon: <ScheduleIcon /> },
    { id: 'wallet', label: 'کیف پول', icon: <WalletIcon /> },
    { id: 'reminders-list', label: 'یادآورهای من', icon: <ReminderIcon /> },
    { id: 'doctors-list', label: 'جستجو و نوبت‌دهی پزشک', icon: <DoctorIcon /> },
    { id: 'assistant', label: 'دستیار هوشمند نوبت‌دهی', icon: <AssistantIcon /> },
    { id: 'initial-assessment', label: 'ارزیابی اولیه علائم', icon: <AssessmentIcon /> },
    { id: 'tickets-list', label: 'تیکت‌ها', icon: <TicketIcon /> },
    { id: 'notifications', label: 'اعلان‌ها', icon: <NotificationsIcon /> }
  ];

  const doctorNavItems: NavItem[] = [
    { id: 'doctor-dashboard', label: 'میز کار پزشک', icon: <DashboardIcon /> },
    { id: 'doctor-availability', label: 'مدیریت ساعات حضور', icon: <AvailabilityIcon /> },
    { id: 'doctor-pricing', label: 'تعرفه‌های ویزیت', icon: <PaymentsIcon /> },
    { id: 'doctor-wallet', label: 'کیف پول پزشک', icon: <WalletIcon /> },
    { id: 'reminders-list', label: 'یادآورهای من', icon: <ReminderIcon /> },
    { id: 'tickets-list', label: 'تیکت‌ها', icon: <TicketIcon /> },
    { id: 'notifications', label: 'اعلان‌ها', icon: <NotificationsIcon /> }
  ];

  const adminNavItems: NavItem[] = [
    { id: 'admin-dashboard', label: 'نمای کلی مدیریت', icon: <AdminPanelIcon />, section: 'مدیریت سامانه' },
    { id: 'admin-users', label: 'مدیریت کاربران', icon: <UsersIcon /> },
    { id: 'admin-doctors', label: 'تأیید پزشکان', icon: <VerifyDoctorIcon /> },
    { id: 'admin-reviews', label: 'مدیریت نظرات', icon: <ReviewsIcon /> },
    { id: 'admin-specialties', label: 'تخصص‌های پزشکی', icon: <SpecialtiesIcon /> },
    { id: 'admin-commission', label: 'سیاست کارمزد', icon: <CommissionIcon /> },
    { id: 'admin-payments', label: 'پرداخت‌های سامانه', icon: <PaymentsIcon />, section: 'مالی و پشتیبانی' },
    { id: 'admin-transactions', label: 'تراکنش‌های مالی', icon: <TransactionsIcon /> },
    { id: 'admin-refund-requests', label: 'درخواست‌های استرداد', icon: <RefundRequestsIcon /> },
    { id: 'admin-finance', label: 'مالی پلتفرم', icon: <FinanceIcon /> },
    { id: 'admin-cancellation-policy', label: 'سیاست لغو و انصراف', icon: <PolicyIcon /> },
    { id: 'admin-tickets', label: 'تیکت‌های پشتیبانی', icon: <TicketIcon /> },
    { id: 'admin-appointments', label: 'نوبت‌ها', icon: <EventIcon /> },
    { id: 'notifications', label: 'اعلان‌ها', icon: <NotificationsIcon />, section: 'ارتباطات و سامانه' },
    { id: 'admin-scenarios', label: 'سناریوهای ارزیابی', icon: <ScenariosIcon /> }
  ];

  const generalNavItems: NavItem[] = [
    { id: 'settings', label: 'تنظیمات حساب', icon: <SettingsIcon /> },
    { id: 'accessibility-guidelines', label: 'راهنمای دسترسی‌پذیری', icon: <AccessibilityIcon /> },
    { id: 'api-explorer', label: 'فهرست APIها', icon: <ApiIcon /> }
  ];

  const mainNavItems =
    role === 'doctor'
      ? doctorNavItems
      : role === 'admin'
      ? adminNavItems
      : patientNavItems;

  const handleNavClick = (id: string) => {
    onNavigate(id);
    if (isMobile) setMobileOpen(false);
  };

  const bellLabel = unreadCount
    ? `اعلان‌ها، ${formatPersianNumber(unreadCount)} اعلان خوانده‌نشده`
    : 'اعلان‌ها';

  const drawerContent = (
    <Box sx={{ display: 'flex', flexDirection: 'column', height: '100%' }}>
      <Toolbar sx={{ px: 2.5, py: 2, gap: 1.5 }}>
        <Avatar sx={{ bgcolor: 'primary.main', width: 40, height: 40, fontWeight: 700 }}>
          هـ
        </Avatar>
        <Box>
          <Typography variant="h6" color="primary.main" sx={{ fontWeight: 800, lineHeight: 1.2 }}>
            همیار سلامت
          </Typography>
          <Typography variant="caption" color="text.secondary">
            دستیار هوشمند سلامت
          </Typography>
        </Box>
      </Toolbar>
      <Divider />
      <List sx={{ px: 1.5, py: 1.5, flexGrow: 1, overflowY: 'auto' }}>
        {mainNavItems.map((item, index) => {
          const showSection = Boolean(item.section) && item.section !== mainNavItems[index - 1]?.section;
          const selected =
            item.id === 'tickets-list'
              ? ['tickets-list', 'ticket-new', 'ticket-detail'].includes(activeScreen)
              : item.id === 'admin-tickets'
              ? ['admin-tickets', 'admin-ticket-detail'].includes(activeScreen)
              : item.id === 'my-schedule'
              ? ['my-schedule', 'appointment-detail'].includes(activeScreen)
              : item.id === 'doctors-list'
              ? ['doctors-list', 'appointment-booking', 'appointment-summary'].includes(activeScreen)
              : activeScreen === item.id;
          return (
            <React.Fragment key={item.id}>
              {showSection && (
                <ListItem disablePadding sx={{ px: 1, pt: index === 0 ? 0 : 1.5, pb: 0.5 }}>
                  <Typography
                    variant="caption"
                    sx={{ fontWeight: 700, color: 'text.secondary', letterSpacing: 0.2 }}
                  >
                    {item.section}
                  </Typography>
                </ListItem>
              )}
              <ListItem disablePadding sx={{ mb: 0.5 }}>
                <ListItemButton
                  selected={selected}
                  onClick={() => handleNavClick(item.id)}
                  sx={{
                    borderRadius: 2.5,
                    py: elderlyMode ? 1.5 : 1,
                    transition: 'background-color .18s ease, transform .18s ease',
                    '&:hover': { transform: 'translateX(-2px)' },
                    '&.Mui-selected': {
                      bgcolor: 'primary.main',
                      color: 'primary.contrastText',
                      '& .MuiListItemIcon-root': { color: 'primary.contrastText' },
                      '&:hover': { bgcolor: 'primary.dark' }
                    }
                  }}
                >
                  <ListItemIcon sx={{ minWidth: 40, color: selected ? 'inherit' : 'text.secondary' }}>
                    {item.icon}
                  </ListItemIcon>
                  <ListItemText
                    primary={item.label}
                    slotProps={{ primary: { sx: { fontWeight: selected ? 700 : 500 } } }}
                  />
                </ListItemButton>
              </ListItem>
            </React.Fragment>
          );
        })}
      </List>
      <Divider />
      <List sx={{ px: 1.5, py: 1 }}>
        {generalNavItems.map((item) => {
          const selected = activeScreen === item.id;
          return (
            <ListItem key={item.id} disablePadding sx={{ mb: 0.5 }}>
              <ListItemButton
                selected={selected}
                onClick={() => handleNavClick(item.id)}
                sx={{ borderRadius: 2.5, transition: 'background-color .18s ease' }}
              >
                <ListItemIcon sx={{ minWidth: 40 }}>{item.icon}</ListItemIcon>
                <ListItemText primary={item.label} />
              </ListItemButton>
            </ListItem>
          );
        })}
      </List>
    </Box>
  );

  return (
    <Box dir="rtl" sx={{ display: 'flex', minHeight: '100vh', bgcolor: 'background.default' }}>
      <AppBar
        position="fixed"
        color="inherit"
        sx={{
          width: { md: `calc(100% - ${DRAWER_WIDTH}px)` },
          ms: { md: `${DRAWER_WIDTH}px` },
          borderBottom: '1px solid',
          borderColor: 'divider',
          bgcolor: 'background.paper',
          boxShadow: '0 1px 0 rgba(15,23,42,.04)'
        }}
      >
        <Toolbar sx={{ justifyContent: 'space-between', gap: 1 }}>
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
            {isMobile && (
              <IconButton
                color="inherit"
                aria-label="باز کردن منو"
                edge="start"
                onClick={() => setMobileOpen(!mobileOpen)}
              >
                <MenuIcon />
              </IconButton>
            )}
            <Typography variant="subtitle1" sx={{ fontWeight: 700 }} noWrap>
              {role === 'doctor'
                ? 'پنل پزشک'
                : role === 'admin'
                ? 'پنل مدیریت'
                : 'پنل بیمار'}
            </Typography>
          </Box>

          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
            {currentUser && (
              <Tooltip title={bellLabel}>
                <IconButton
                  onClick={() => onNavigate('notifications')}
                  aria-label={bellLabel}
                  size="small"
                  data-testid="notification-bell"
                >
                  <Badge
                    badgeContent={
                      unreadCount > 99 ? '۹۹+' : unreadCount > 0 ? formatPersianNumber(unreadCount) : 0
                    }
                    color="error"
                    overlap="circular"
                    max={99}
                    className={unreadCount > 0 ? 'notification-badge-pulse' : undefined}
                    anchorOrigin={{ vertical: 'top', horizontal: 'left' }}
                    sx={{
                      '& .MuiBadge-badge': {
                        bgcolor: '#DC2626',
                        color: '#FFFFFF',
                        fontWeight: 700,
                        fontSize: '0.68rem'
                      }
                    }}
                  >
                    <NotificationsIcon />
                  </Badge>
                </IconButton>
              </Tooltip>
            )}
            {currentUser ? (
              <>
                <IconButton
                  onClick={(e) => setAnchorEl(e.currentTarget)}
                  aria-label="حساب کاربری"
                  size="small"
                >
                  <Avatar sx={{ width: 34, height: 34, bgcolor: 'secondary.main', fontSize: '0.9rem' }}>
                    {currentUser.fullName?.[0] || <PersonIcon />}
                  </Avatar>
                </IconButton>
                <Menu
                  anchorEl={anchorEl}
                  open={Boolean(anchorEl)}
                  onClose={() => setAnchorEl(null)}
                >
                  <MenuItem disabled>
                    <Typography variant="body2" sx={{ fontWeight: 700 }}>
                      {currentUser.fullName}
                    </Typography>
                  </MenuItem>
                  <Divider />
                  <MenuItem
                    onClick={() => {
                      setAnchorEl(null);
                      onNavigate('settings');
                    }}
                  >
                    <ListItemIcon><SettingsIcon fontSize="small" /></ListItemIcon>
                    تنظیمات حساب
                  </MenuItem>
                  <MenuItem
                    onClick={() => {
                      setAnchorEl(null);
                      onLogout();
                    }}
                  >
                    <ListItemIcon><LogoutIcon fontSize="small" color="error" /></ListItemIcon>
                    خروج از حساب
                  </MenuItem>
                </Menu>
              </>
            ) : (
              <Chip
                icon={<LoginIcon />}
                label="ورود / ثبت‌نام"
                color="primary"
                onClick={() => onNavigate('login')}
                clickable
              />
            )}
          </Box>
        </Toolbar>
      </AppBar>

      <Box component="nav" sx={{ width: { md: DRAWER_WIDTH }, flexShrink: { md: 0 } }}>
        <Drawer
          variant={isMobile ? 'temporary' : 'permanent'}
          open={isMobile ? mobileOpen : true}
          onClose={() => setMobileOpen(false)}
          ModalProps={{ keepMounted: true }}
          sx={{
            '& .MuiDrawer-paper': {
              boxSizing: 'border-box',
              width: DRAWER_WIDTH,
              borderInlineEnd: '1px solid',
              borderColor: 'divider'
            }
          }}
        >
          {drawerContent}
        </Drawer>
      </Box>

      <Box
        component="main"
        ref={mainRef}
        sx={{
          flexGrow: 1,
          minWidth: 0,
          p: { xs: 2, sm: 3, md: 4 },
          width: { md: `calc(100% - ${DRAWER_WIDTH}px)` },
          minHeight: '100vh',
          mt: 8
        }}
      >
        <Box key={activeScreen} className="page-transition" sx={{ width: '100%' }}>
          {children}
        </Box>
      </Box>
    </Box>
  );
}

import React from 'react';
import { Alert, Box, Button, Card, CardContent, Chip, Stack, Typography } from '@mui/material';
import { HourglassEmpty as PendingIcon, Block as RejectedIcon, Refresh as RefreshIcon, Logout as LogoutIcon } from '@mui/icons-material';

interface DoctorPendingVerificationPageProps {
  status?: 'PENDING' | 'REJECTED';
  rejectionReason?: string | null;
  doctorName?: string;
  onRefresh: () => void;
  onLogout: () => void;
}

export default function DoctorPendingVerificationPage({
  status = 'PENDING',
  rejectionReason,
  doctorName,
  onRefresh,
  onLogout
}: DoctorPendingVerificationPageProps) {
  const isRejected = status === 'REJECTED';

  return (
    <Box dir="rtl" sx={{ maxWidth: 620, mx: 'auto', py: { xs: 3, sm: 6 } }}>
      <Card>
        <CardContent sx={{ p: { xs: 3, sm: 4 } }}>
          <Stack spacing={3} sx={{ alignItems: 'center', textAlign: 'center' }}>
            {isRejected ? (
              <RejectedIcon color="error" sx={{ fontSize: 56 }} />
            ) : (
              <PendingIcon color="warning" sx={{ fontSize: 56 }} />
            )}

            <Box>
              <Chip
                label={isRejected ? 'درخواست رد شده' : 'در انتظار تأیید مدیر'}
                color={isRejected ? 'error' : 'warning'}
                sx={{ mb: 1.5 }}
              />
              <Typography variant="h4" sx={{ fontWeight: 800 }} gutterBottom>
                {isRejected
                  ? 'حساب پزشک شما تأیید نشد'
                  : 'حساب پزشک شما در انتظار تأیید است'}
              </Typography>
              <Typography variant="body1" color="text.secondary">
                {doctorName ? `${doctorName} عزیز، ` : ''}
                {isRejected
                  ? 'متأسفانه امکان دسترسی به میز کار پزشک برای این حساب فعال نشده است.'
                  : 'دسترسی به میز کار پزشک، مدیریت ساعات حضور و مشاهده نوبت‌ها تنها پس از تأیید مدیر سامانه فعال می‌شود.'}
              </Typography>
            </Box>

            {isRejected && rejectionReason && (
              <Alert severity="error" sx={{ width: '100%', textAlign: 'right' }}>
                <strong>دلیل رد درخواست:</strong> {rejectionReason}
              </Alert>
            )}

            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5} sx={{ width: '100%', justifyContent: 'center' }}>
              <Button variant="contained" startIcon={<RefreshIcon />} onClick={onRefresh}>
                بررسی مجدد وضعیت تأیید
              </Button>
              <Button variant="outlined" color="inherit" startIcon={<LogoutIcon />} onClick={onLogout}>
                خروج از حساب
              </Button>
            </Stack>
          </Stack>
        </CardContent>
      </Card>
    </Box>
  );
}

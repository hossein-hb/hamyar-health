import React, { useEffect, useRef, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  CircularProgress,
  Stack,
  Typography
} from '@mui/material';
import {
  Close as CloseIcon,
  Refresh as RefreshIcon
} from '@mui/icons-material';
import {
  loadJitsiExternalApi,
  type JitsiMeetExternalApiInstance
} from '../../services/jitsiExternalApi';

export interface JaasMeetingConfig {
  domain: string;
  appId: string;
  roomName: string;
  token: string;
  expiresAt?: string;
}

interface JaasMeetingProps {
  meeting: JaasMeetingConfig;
  onClose: () => void;
}

const INIT_ERROR_MESSAGE =
  'امکان برقراری جلسه ویدیویی وجود ندارد. لطفاً دوباره تلاش کنید.';

export default function JaasMeeting({ meeting, onClose }: JaasMeetingProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const onCloseRef = useRef(onClose);
  const [attempt, setAttempt] = useState(0);
  const [initializing, setInitializing] = useState(true);
  const [initError, setInitError] = useState('');

  useEffect(() => {
    onCloseRef.current = onClose;
  }, [onClose]);

  useEffect(() => {
    let cancelled = false;
    let instance: JitsiMeetExternalApiInstance | null = null;
    let readyToCloseHandler: (() => void) | null = null;

    setInitializing(true);
    setInitError('');

    const parentNode = containerRef.current;
    if (!parentNode) {
      setInitializing(false);
      setInitError(INIT_ERROR_MESSAGE);
      return undefined;
    }

    loadJitsiExternalApi(meeting.domain, meeting.appId)
      .then((JitsiMeetExternalAPI) => {
        if (cancelled) return;
        try {
          const api = new JitsiMeetExternalAPI(meeting.domain, {
            roomName: `${meeting.appId}/${meeting.roomName}`,
            parentNode,
            jwt: meeting.token,
            width: '100%',
            height: '100%',
            onload: () => {
              if (!cancelled) setInitializing(false);
            }
          });
          if (cancelled) {
            api.dispose();
            return;
          }
          instance = api;
          if (typeof api.addListener === 'function') {
            readyToCloseHandler = () => {
              if (!cancelled) onCloseRef.current();
            };
            api.addListener('readyToClose', readyToCloseHandler);
          }
        } catch {
          if (!cancelled) {
            setInitializing(false);
            setInitError(INIT_ERROR_MESSAGE);
          }
        }
      })
      .catch(() => {
        if (!cancelled) {
          setInitializing(false);
          setInitError(INIT_ERROR_MESSAGE);
        }
      });

    return () => {
      cancelled = true;
      if (instance) {
        if (readyToCloseHandler && typeof instance.removeListener === 'function') {
          try {
            instance.removeListener('readyToClose', readyToCloseHandler);
          } catch {
            // The Jitsi instance may already be disposed.
          }
        }
        try {
          instance.dispose();
        } catch {
          // The iframe may already be gone during page unload.
        }
      }
    };
  }, [meeting.domain, meeting.appId, meeting.roomName, meeting.token, attempt]);

  return (
    <Stack spacing={1.5} data-testid="jaas-meeting">
      <Stack
        direction="row"
        spacing={1.5}
        sx={{ alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap' }}
      >
        <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
          جلسه ویدیویی
        </Typography>
        <Button
          variant="outlined"
          color="error"
          size="small"
          startIcon={<CloseIcon />}
          onClick={() => onCloseRef.current()}
          data-testid="leave-meeting-button"
        >
          خروج از جلسه
        </Button>
      </Stack>

      <Box
        sx={{
          position: 'relative',
          width: '100%',
          height: { xs: 420, sm: 520, md: 620 },
          minHeight: 360,
          border: '1px solid',
          borderColor: 'divider',
          borderRadius: 2,
          overflow: 'hidden',
          bgcolor: '#0F172A'
        }}
      >
        <Box
          ref={containerRef}
          data-testid="jaas-meeting-container"
          sx={{ width: '100%', height: '100%' }}
        />

        {initializing && !initError && (
          <Stack
            spacing={1.5}
            sx={{
              position: 'absolute',
              inset: 0,
              alignItems: 'center',
              justifyContent: 'center',
              color: 'common.white',
              bgcolor: 'rgba(15, 23, 42, 0.72)',
              p: 2,
              textAlign: 'center'
            }}
          >
            <CircularProgress color="inherit" size={32} />
            <Typography variant="body2" color="inherit" data-testid="jaas-meeting-loading">
              در حال آماده‌سازی جلسه ویدیویی...
            </Typography>
          </Stack>
        )}

        {initError && (
          <Stack
            spacing={1.5}
            sx={{
              position: 'absolute',
              inset: 0,
              alignItems: 'center',
              justifyContent: 'center',
              bgcolor: 'background.paper',
              p: 2,
              textAlign: 'center'
            }}
          >
            <Alert severity="error" data-testid="jaas-meeting-error">
              {initError}
            </Alert>
            <Button
              variant="contained"
              size="small"
              startIcon={<RefreshIcon />}
              onClick={() => setAttempt((value) => value + 1)}
              data-testid="retry-meeting-button"
            >
              تلاش مجدد
            </Button>
          </Stack>
        )}
      </Box>
    </Stack>
  );
}

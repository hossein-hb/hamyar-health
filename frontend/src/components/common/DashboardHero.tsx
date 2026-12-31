import React from 'react';
import { Box, Stack, Typography } from '@mui/material';

interface DashboardHeroProps {
  title: string;
  subtitle: string;
  icon?: React.ReactNode;
  actions?: React.ReactNode;
  /** CSS gradient used as the banner background. */
  gradient?: string;
  children?: React.ReactNode;
}

const DEFAULT_GRADIENT =
  'linear-gradient(135deg, #0F766E 0%, #115E59 45%, #1D4ED8 100%)';

/**
 * Shared header banner for role dashboards. Keeps one visual language across the
 * patient, doctor and admin areas.
 */
export default function DashboardHero({
  title,
  subtitle,
  icon,
  actions,
  gradient = DEFAULT_GRADIENT,
  children
}: DashboardHeroProps) {
  return (
    <Box
      data-testid="dashboard-hero"
      sx={{
        position: 'relative',
        overflow: 'hidden',
        borderRadius: 4,
        p: { xs: 2.5, sm: 3.5 },
        color: '#FFFFFF',
        background: gradient,
        boxShadow: '0 18px 40px -24px rgba(15, 118, 110, .65)',
        '&::after': {
          content: '""',
          position: 'absolute',
          insetInlineStart: -60,
          top: -70,
          width: 220,
          height: 220,
          borderRadius: '50%',
          background: 'rgba(255,255,255,.10)',
          pointerEvents: 'none'
        },
        '&::before': {
          content: '""',
          position: 'absolute',
          insetInlineEnd: -40,
          bottom: -90,
          width: 240,
          height: 240,
          borderRadius: '50%',
          background: 'rgba(255,255,255,.07)',
          pointerEvents: 'none'
        }
      }}
    >
      <Stack
        direction={{ xs: 'column', sm: 'row' }}
        spacing={2.5}
        sx={{
          position: 'relative',
          zIndex: 1,
          alignItems: { xs: 'stretch', sm: 'center' },
          justifyContent: 'space-between'
        }}
      >
        <Stack direction="row" spacing={2} sx={{ alignItems: 'center', minWidth: 0 }}>
          {icon && (
            <Box
              sx={{
                width: 56,
                height: 56,
                flexShrink: 0,
                borderRadius: 3,
                display: 'grid',
                placeItems: 'center',
                bgcolor: 'rgba(255,255,255,.16)',
                border: '1px solid rgba(255,255,255,.28)',
                '& svg': { fontSize: 30 }
              }}
            >
              {icon}
            </Box>
          )}
          <Box sx={{ minWidth: 0 }}>
            <Typography variant="h4" sx={{ fontWeight: 800, color: 'inherit' }}>
              {title}
            </Typography>
            <Typography variant="body2" sx={{ color: 'rgba(255,255,255,.86)', mt: 0.5 }}>
              {subtitle}
            </Typography>
          </Box>
        </Stack>
        {actions && (
          <Stack direction="row" spacing={1.5} sx={{ flexShrink: 0, flexWrap: 'wrap' }}>
            {actions}
          </Stack>
        )}
      </Stack>
      {children && <Box sx={{ position: 'relative', zIndex: 1, mt: 3 }}>{children}</Box>}
    </Box>
  );
}

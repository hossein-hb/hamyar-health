import React from 'react';
import { Box } from '@mui/material';
import { FavoriteRounded, ShieldRounded, EventAvailableRounded } from '@mui/icons-material';

export default function HealthIllustration() {
  return <Box aria-hidden="true" sx={{ position: 'relative', width: 'min(100%, 360px)', aspectRatio: '1', display: 'grid', placeItems: 'center', mx: 'auto', color: 'primary.main' }}>
    <Box sx={{ position: 'absolute', inset: '7%', borderRadius: '50%', bgcolor: 'rgba(20,184,166,.08)', border: '1px solid rgba(15,118,110,.12)' }} />
    <Box sx={{ position: 'absolute', inset: '19%', borderRadius: '50%', bgcolor: 'rgba(20,184,166,.09)' }} />
    <Box sx={{ position: 'relative', width: 142, height: 142, borderRadius: 7, bgcolor: '#fff', border: '1px solid', borderColor: 'rgba(15,118,110,.16)', boxShadow: '0 18px 48px rgba(15,118,110,.14)', display: 'grid', placeItems: 'center' }}>
      <FavoriteRounded sx={{ fontSize: 68, color: 'primary.main' }} />
      <Box sx={{ position: 'absolute', inset: 12, border: '1px solid', borderColor: 'rgba(15,118,110,.12)', borderRadius: 5 }} />
    </Box>
    <Box sx={{ position: 'absolute', top: '19%', right: '13%', width: 64, height: 64, bgcolor: 'background.paper', borderRadius: 4, display: 'grid', placeItems: 'center', boxShadow: '0 10px 28px rgba(15,23,42,.08)', color: 'secondary.main' }}><EventAvailableRounded sx={{ fontSize: 32 }} /></Box>
    <Box sx={{ position: 'absolute', bottom: '17%', left: '10%', width: 64, height: 64, bgcolor: 'background.paper', borderRadius: 4, display: 'grid', placeItems: 'center', boxShadow: '0 10px 28px rgba(15,23,42,.08)', color: 'success.main' }}><ShieldRounded sx={{ fontSize: 32 }} /></Box>
    <Box sx={{ position: 'absolute', right: '2%', bottom: '26%', width: 13, height: 13, borderRadius: '50%', bgcolor: 'warning.light' }} />
    <Box sx={{ position: 'absolute', left: '18%', top: '11%', width: 9, height: 9, borderRadius: '50%', bgcolor: 'secondary.light' }} />
  </Box>;
}

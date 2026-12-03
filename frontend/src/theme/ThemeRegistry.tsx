import React, { useMemo } from 'react';
import { CacheProvider } from '@emotion/react';
import { ThemeProvider, CssBaseline } from '@mui/material';
import { rtlCache } from './rtlCache';
import { createHamyarTheme } from './theme';

import type { FontSizeOption } from '../services/userService';

interface ThemeRegistryProps {
  children: React.ReactNode;
  elderlyMode?: boolean;
  fontSize?: FontSizeOption;
  highContrast?: boolean;
}

export function ThemeRegistry({
  children,
  elderlyMode = false,
  fontSize = 'MEDIUM',
  highContrast = false
}: ThemeRegistryProps) {
  const theme = useMemo(
    () => createHamyarTheme({ elderlyMode, fontSize, highContrast }),
    [elderlyMode, fontSize, highContrast]
  );

  return (
    <CacheProvider value={rtlCache}>
      <ThemeProvider theme={theme}>
        <CssBaseline />
        <div className={`hamyar-app hamyar-font-${fontSize.toLowerCase()}`}>{children}</div>
      </ThemeProvider>
    </CacheProvider>
  );
}

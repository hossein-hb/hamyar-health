import React, { useMemo } from 'react';
import { CacheProvider } from '@emotion/react';
import { ThemeProvider, CssBaseline } from '@mui/material';
import { rtlCache } from './rtlCache';
import { createHamyarTheme } from './theme';

interface ThemeRegistryProps {
  children: React.ReactNode;
  elderlyMode?: boolean;
}

export function ThemeRegistry({ children, elderlyMode = false }: ThemeRegistryProps) {
  const theme = useMemo(() => createHamyarTheme({ elderlyMode }), [elderlyMode]);

  return (
    <CacheProvider value={rtlCache}>
      <ThemeProvider theme={theme}>
        <CssBaseline />
        {children}
      </ThemeProvider>
    </CacheProvider>
  );
}

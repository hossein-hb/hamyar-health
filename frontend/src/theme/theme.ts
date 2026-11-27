import { createTheme, ThemeOptions } from '@mui/material/styles';

export interface HamyarThemeOptions {
  elderlyMode?: boolean;
}

export function createHamyarTheme({ elderlyMode = false }: HamyarThemeOptions = {}) {
  const baseFontSize = elderlyMode ? 17 : 14;

  const options: ThemeOptions = {
    direction: 'rtl',
    palette: {
      mode: 'light',
      primary: {
        main: '#0F766E',
        light: '#14B8A6',
        dark: '#115E59',
        contrastText: '#FFFFFF'
      },
      secondary: {
        main: '#1D4ED8',
        light: '#3B82F6',
        dark: '#1E40AF',
        contrastText: '#FFFFFF'
      },
      success: {
        main: '#16A34A',
        light: '#22C55E',
        dark: '#15803D'
      },
      warning: {
        main: '#D97706',
        light: '#F59E0B',
        dark: '#B45309'
      },
      error: {
        main: '#DC2626',
        light: '#EF4444',
        dark: '#B91C1C'
      },
      info: {
        main: '#0284C7',
        light: '#38BDF8',
        dark: '#0369A1'
      },
      background: {
        default: '#F8FAFC',
        paper: '#FFFFFF'
      },
      text: {
        primary: '#0F172A',
        secondary: '#475569'
      },
      divider: '#E2E8F0'
    },
    typography: {
      fontFamily: '"Vazirmatn", "Tahoma", "Arial", sans-serif',
      fontSize: baseFontSize,
      h1: {
        fontWeight: 800,
        fontSize: elderlyMode ? '2.25rem' : '1.875rem',
        lineHeight: 1.3
      },
      h2: {
        fontWeight: 700,
        fontSize: elderlyMode ? '1.875rem' : '1.5rem',
        lineHeight: 1.35
      },
      h3: {
        fontWeight: 700,
        fontSize: elderlyMode ? '1.5rem' : '1.25rem',
        lineHeight: 1.4
      },
      h4: {
        fontWeight: 600,
        fontSize: elderlyMode ? '1.25rem' : '1.125rem',
        lineHeight: 1.4
      },
      h5: {
        fontWeight: 600,
        fontSize: elderlyMode ? '1.125rem' : '1rem',
        lineHeight: 1.5
      },
      h6: {
        fontWeight: 600,
        fontSize: elderlyMode ? '1rem' : '0.9375rem',
        lineHeight: 1.5
      },
      body1: {
        fontSize: elderlyMode ? '1.0625rem' : '0.9375rem',
        lineHeight: 1.7
      },
      body2: {
        fontSize: elderlyMode ? '0.9375rem' : '0.84375rem',
        lineHeight: 1.6
      },
      button: {
        fontWeight: 600,
        textTransform: 'none'
      }
    },
    shape: {
      borderRadius: 12
    },
    components: {
      MuiCssBaseline: {
        styleOverrides: {
          body: {
            direction: 'rtl',
            backgroundColor: '#F8FAFC',
            color: '#0F172A'
          }
        }
      },
      MuiButton: {
        defaultProps: {
          disableElevation: true
        },
        styleOverrides: {
          root: {
            borderRadius: 10,
            padding: elderlyMode ? '12px 22px' : '8px 18px',
            minHeight: elderlyMode ? 48 : 40
          }
        }
      },
      MuiIconButton: {
        styleOverrides: {
          root: {
            minWidth: elderlyMode ? 48 : 40,
            minHeight: elderlyMode ? 48 : 40
          }
        }
      },
      MuiCard: {
        defaultProps: {
          elevation: 0
        },
        styleOverrides: {
          root: {
            border: '1px solid #E2E8F0',
            borderRadius: 14
          }
        }
      },
      MuiPaper: {
        defaultProps: {
          elevation: 0
        }
      },
      MuiTextField: {
        defaultProps: {
          variant: 'outlined',
          fullWidth: true,
          size: elderlyMode ? 'medium' : 'small'
        }
      },
      MuiChip: {
        styleOverrides: {
          root: {
            fontWeight: 600,
            borderRadius: 8
          }
        }
      }
    }
  };

  return createTheme(options);
}

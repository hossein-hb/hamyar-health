import { createTheme, ThemeOptions } from '@mui/material/styles';
import type { FontSizeOption } from '../services/userService';

export interface HamyarThemeOptions {
  elderlyMode?: boolean;
  fontSize?: FontSizeOption;
  highContrast?: boolean;
}

const FONT_SCALE: Record<FontSizeOption, number> = {
  SMALL: 0.85,
  MEDIUM: 1,
  LARGE: 1.25
};

function scalePx(basePx: number, scale: number): string {
  return `${Math.round(basePx * scale * 10) / 10}px`;
}

export function createHamyarTheme({
  elderlyMode = false,
  fontSize = 'MEDIUM',
  highContrast = false
}: HamyarThemeOptions = {}) {
  const scale = FONT_SCALE[fontSize] ?? 1;
  const baseFontSize = Math.round(14 * scale);

  const options: ThemeOptions = {
    direction: 'rtl',
    palette: {
      mode: 'light',
      primary: {
        main: highContrast ? '#064E3B' : '#0F766E',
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
        secondary: highContrast ? '#1E293B' : '#475569'
      },
      divider: highContrast ? '#94A3B8' : '#E2E8F0'
    },
    typography: {
      fontFamily: '"Vazirmatn", "Tahoma", "Arial", sans-serif',
      fontSize: baseFontSize,
      h1: {
        fontWeight: 800,
        fontSize: scalePx(30, scale),
        lineHeight: 1.3
      },
      h2: {
        fontWeight: 700,
        fontSize: scalePx(26, scale),
        lineHeight: 1.35
      },
      h3: {
        fontWeight: 700,
        fontSize: scalePx(23, scale),
        lineHeight: 1.4
      },
      h4: {
        fontWeight: 700,
        fontSize: scalePx(21, scale),
        lineHeight: 1.4
      },
      h5: {
        fontWeight: 600,
        fontSize: scalePx(18, scale),
        lineHeight: 1.5
      },
      h6: {
        fontWeight: 600,
        fontSize: scalePx(16, scale),
        lineHeight: 1.5
      },
      subtitle1: {
        fontSize: scalePx(16, scale),
        lineHeight: 1.6
      },
      subtitle2: {
        fontSize: scalePx(14, scale),
        lineHeight: 1.5
      },
      body1: {
        fontSize: scalePx(15, scale),
        lineHeight: 1.7
      },
      body2: {
        fontSize: scalePx(13.5, scale),
        lineHeight: 1.6
      },
      caption: {
        fontSize: scalePx(12, scale),
        lineHeight: 1.5
      },
      button: {
        fontWeight: 600,
        fontSize: scalePx(14, scale),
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
            color: '#0F172A',
            fontSize: scalePx(15, scale)
          },
          '.hamyar-app': {
            '--font-scale': scale,
            '--font-size-xs': scalePx(13, scale),
            '--font-size-sm': scalePx(15, scale),
            '--font-size-base': scalePx(17, scale),
            '--font-size-lg': scalePx(20, scale),
            '--font-size-xl': scalePx(24, scale),
            '--font-size-2xl': scalePx(30, scale)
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
            fontSize: scalePx(14, scale),
            padding: elderlyMode ? '12px 22px' : '8px 18px',
            minHeight: elderlyMode ? 48 : 40,
            transition:
              'background-color 180ms cubic-bezier(0.22, 0.61, 0.36, 1), box-shadow 180ms cubic-bezier(0.22, 0.61, 0.36, 1), transform 150ms cubic-bezier(0.22, 0.61, 0.36, 1), border-color 180ms ease',
            '&:active': { transform: 'scale(0.98)' }
          },
          sizeLarge: {
            fontSize: scalePx(15.5, scale)
          },
          sizeSmall: {
            fontSize: scalePx(13, scale)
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
            border: highContrast ? '1.5px solid #94A3B8' : '1px solid #E2E8F0',
            borderRadius: 14,
            transition:
              'box-shadow 220ms cubic-bezier(0.22, 0.61, 0.36, 1), border-color 220ms ease, transform 220ms cubic-bezier(0.22, 0.61, 0.36, 1)'
          }
        }
      },
      MuiPaper: {
        defaultProps: {
          elevation: 0
        }
      },
      MuiDialog: {
        styleOverrides: {
          paper: {
            borderRadius: 18,
            animation: 'hamyar-dialog-in 220ms cubic-bezier(0.22, 0.61, 0.36, 1)'
          }
        }
      },
      MuiPopover: {
        styleOverrides: {
          paper: {
            animation: 'hamyar-menu-pop 180ms cubic-bezier(0.22, 0.61, 0.36, 1)',
            direction: 'rtl',
            textAlign: 'start'
          }
        }
      },
      MuiMenu: {
        styleOverrides: {
          paper: {
            animation: 'hamyar-menu-pop 180ms cubic-bezier(0.22, 0.61, 0.36, 1)',
            direction: 'rtl',
            textAlign: 'start'
          },
          list: {
            direction: 'rtl',
            textAlign: 'start'
          }
        }
      },
      MuiSelect: {
        styleOverrides: {
          select: {
            direction: 'rtl',
            textAlign: 'start'
          },
          icon: {
            insetInlineEnd: 7,
            insetInlineStart: 'auto'
          }
        }
      },
      MuiNativeSelect: {
        styleOverrides: {
          root: {
            direction: 'rtl',
            textAlign: 'start'
          }
        }
      },
      MuiAutocomplete: {
        styleOverrides: {
          paper: {
            direction: 'rtl',
            textAlign: 'start'
          },
          listbox: {
            direction: 'rtl',
            textAlign: 'start'
          },
          option: {
            direction: 'rtl',
            textAlign: 'start'
          }
        }
      },
      MuiSkeleton: {
        styleOverrides: {
          root: {
            borderRadius: 8
          }
        }
      },
      MuiTextField: {
        defaultProps: {
          variant: 'outlined',
          fullWidth: true,
          size: elderlyMode ? 'medium' : 'small'
        }
      },
      MuiInputBase: {
        styleOverrides: {
          root: {
            fontSize: scalePx(15, scale)
          },
          input: {
            fontSize: scalePx(15, scale)
          }
        }
      },
      MuiInputLabel: {
        styleOverrides: {
          root: {
            fontSize: scalePx(14, scale)
          }
        }
      },
      MuiFormHelperText: {
        styleOverrides: {
          root: {
            fontSize: scalePx(12, scale)
          }
        }
      },
      MuiMenuItem: {
        styleOverrides: {
          root: {
            fontSize: scalePx(14.5, scale),
            direction: 'rtl',
            textAlign: 'start',
            justifyContent: 'flex-start'
          }
        }
      },
      MuiDialogTitle: {
        styleOverrides: {
          root: {
            fontSize: scalePx(18, scale),
            fontWeight: 700
          }
        }
      },
      MuiDialogContent: {
        styleOverrides: {
          root: { fontSize: scalePx(15, scale) }
        }
      },
      MuiDialogActions: {
        styleOverrides: {
          root: { fontSize: scalePx(14, scale) }
        }
      },
      MuiListItemText: {
        styleOverrides: {
          primary: {
            fontSize: scalePx(14.5, scale)
          },
          secondary: {
            fontSize: scalePx(12.5, scale)
          }
        }
      },
      MuiTab: {
        styleOverrides: {
          root: {
            fontSize: scalePx(14, scale)
          }
        }
      },
      MuiAlert: {
        styleOverrides: {
          root: {
            fontSize: scalePx(14, scale)
          }
        }
      },
      MuiChip: {
        styleOverrides: {
          root: {
            fontWeight: 600,
            fontSize: scalePx(13, scale),
            borderRadius: 8
          }
        }
      }
    }
  };

  return createTheme(options);
}

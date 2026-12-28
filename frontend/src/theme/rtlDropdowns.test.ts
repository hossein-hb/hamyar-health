import { describe, it, expect } from 'vitest';
import { createHamyarTheme } from './theme';

describe('shared RTL dropdown defaults', () => {
  const components = createHamyarTheme().components as Record<string, any>;

  it('aligns menus, menu items, selects and popovers for RTL', () => {
    expect(components.MuiMenu.styleOverrides.paper.direction).toBe('rtl');
    expect(components.MuiMenu.styleOverrides.paper.textAlign).toBe('start');
    expect(components.MuiMenuItem.styleOverrides.root.direction).toBe('rtl');
    expect(components.MuiMenuItem.styleOverrides.root.textAlign).toBe('start');
    expect(components.MuiSelect.styleOverrides.select.direction).toBe('rtl');
    expect(components.MuiSelect.styleOverrides.select.textAlign).toBe('start');
    expect(components.MuiPopover.styleOverrides.paper.direction).toBe('rtl');
    expect(components.MuiPopover.styleOverrides.paper.textAlign).toBe('start');
    expect(components.MuiAutocomplete.styleOverrides.option.direction).toBe('rtl');
  });
});

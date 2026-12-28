import React from 'react';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { AppShell } from './AppShell';
import { ThemeRegistry } from '../../theme/ThemeRegistry';
import { notificationService } from '../../services/notificationService';

vi.mock('../../services/notificationService', () => ({
  notificationService: {
    list: vi.fn(),
    markRead: vi.fn(),
    markAllRead: vi.fn()
  }
}));

const mockedService = vi.mocked(notificationService);

const currentUser = {
  id: 10,
  email: 'patient@hamyar.ir',
  fullName: 'سارا محمدی',
  role: 'PATIENT'
};

function renderShell(activeScreen = 'patient-dashboard') {
  return render(
    <ThemeRegistry>
      <AppShell
        activeScreen={activeScreen}
        onNavigate={vi.fn()}
        currentUser={currentUser as never}
        role="patient"
        elderlyMode={false}
        onToggleElderlyMode={vi.fn()}
        onLogout={vi.fn()}
      >
        <div>محتوای آزمایشی</div>
      </AppShell>
    </ThemeRegistry>
  );
}

describe('AppShell notification badge and menu', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => {
    cleanup();
  });

  it('shows the Persian unread count in a visible RTL badge', async () => {
    mockedService.list.mockResolvedValue({
      content: [{ id: 1 }],
      page: 0,
      size: 1,
      totalElements: 3,
      totalPages: 3
    } as never);

    renderShell();

    const bell = await screen.findByTestId('notification-bell');
    await waitFor(() => {
      expect(bell.getAttribute('aria-label')).toBe('اعلان‌ها، ۳ اعلان خوانده‌نشده');
    });
    expect(mockedService.list).toHaveBeenCalledWith({ unreadOnly: true, page: 0, size: 1 });

    const badge = bell.querySelector('.MuiBadge-badge');
    expect(badge?.textContent).toBe('۳');
    expect(badge?.classList.contains('MuiBadge-invisible')).toBe(false);
    expect(badge?.classList.contains('MuiBadge-anchorOriginTopLeftCircular')).toBe(true);
  });

  it('hides the badge when the last unread notification is read', async () => {
    mockedService.list.mockResolvedValue({
      content: [{ id: 1 }],
      page: 0,
      size: 1,
      totalElements: 2,
      totalPages: 2
    } as never);

    renderShell();
    const bell = await screen.findByTestId('notification-bell');
    await waitFor(() => {
      expect(bell.getAttribute('aria-label')).toContain('۲');
    });

    mockedService.list.mockResolvedValue({
      content: [],
      page: 0,
      size: 1,
      totalElements: 0,
      totalPages: 0
    } as never);
    fireEvent(window, new Event('hamyar:notifications-changed'));

    await waitFor(() => {
      expect(bell.getAttribute('aria-label')).toBe('اعلان‌ها');
    });
    expect(bell.querySelector('.MuiBadge-badge')?.classList.contains('MuiBadge-invisible')).toBe(
      true
    );
  });

  it('refreshes the unread count on focus and opens the account menu RTL', async () => {
    mockedService.list.mockResolvedValue({
      content: [{ id: 1 }],
      page: 0,
      size: 1,
      totalElements: 1,
      totalPages: 1
    } as never);

    renderShell();
    const bell = await screen.findByTestId('notification-bell');
    await waitFor(() => expect(bell.getAttribute('aria-label')).toContain('۱'));
    mockedService.list.mockClear();

    fireEvent.focus(window);
    await waitFor(() => expect(mockedService.list).toHaveBeenCalledTimes(1));

    fireEvent.click(screen.getByRole('button', { name: 'حساب کاربری' }));
    const menu = await screen.findByRole('menu');
    expect(menu.closest('.MuiPaper-root')?.getAttribute('dir')).toBe('rtl');
  });
});

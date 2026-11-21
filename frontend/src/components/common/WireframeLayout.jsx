import React from 'react';
import WireframeHeader from './WireframeHeader';
import WireframeSidebar from './WireframeSidebar';
import WireframeMobileNavigation from './WireframeMobileNavigation';

/**
 * Low-Fidelity Wireframe Layout Component
 * Provides responsive shell, sticky reviewer toolbar, sidebar, and mobile nav.
 */
export default function WireframeLayout({
  children,
  activeScreen,
  onNavigate,
  role = 'patient',
  onRoleChange,
  viewportMode = 'desktop', // 'desktop' | 'mobile'
  onToggleViewport,
  screensList = []
}) {
  const isAuthScreen = activeScreen === 'login' || activeScreen === 'register' || activeScreen === 'reset-password';

  return (
    <div>
      {/* Top Reviewer Toolbar */}
      <div className="wf-toolbar" role="region" aria-label="جعبه‌ابزار بررسی وایرفریم">
        <div className="wf-toolbar-title">
          <span>پروژه همیار (Hamyar)</span>
          <span className="wf-toolbar-badge">وایرفریم اسپرینت ۱ (کم‌جزئیات)</span>
        </div>

        <div className="wf-toolbar-controls">
          <label htmlFor="wf-screen-selector" style={{ fontSize: '0.8125rem' }}>
            انتخاب صفحه:
          </label>
          <select
            id="wf-screen-selector"
            className="wf-toolbar-select"
            value={activeScreen}
            onChange={(e) => onNavigate(e.target.value)}
          >
            {screensList.map((screen) => (
              <option key={screen.id} value={screen.id}>
                {screen.category} » {screen.title}
              </option>
            ))}
          </select>

          {/* Role switcher for quick prototype evaluation */}
          <div className="wf-viewport-toggle" role="group" aria-label="تغییر نقش کاربری">
            <button
              type="button"
              className={`wf-viewport-btn ${role === 'patient' ? 'active' : ''}`}
              onClick={() => onRoleChange('patient')}
            >
              نقش: بیمار
            </button>
            <button
              type="button"
              className={`wf-viewport-btn ${role === 'doctor' ? 'active' : ''}`}
              onClick={() => onRoleChange('doctor')}
            >
              نقش: پزشک
            </button>
          </div>

          {/* Desktop / Mobile Preview Mode Toggle */}
          <div className="wf-viewport-toggle" role="group" aria-label="حالت نمایش">
            <button
              type="button"
              className={`wf-viewport-btn ${viewportMode === 'desktop' ? 'active' : ''}`}
              onClick={() => onToggleViewport('desktop')}
            >
              نمایش دسکتاپ
            </button>
            <button
              type="button"
              className={`wf-viewport-btn ${viewportMode === 'mobile' ? 'active' : ''}`}
              onClick={() => onToggleViewport('mobile')}
            >
              شبیه‌ساز موبایل
            </button>
          </div>
        </div>
      </div>

      {/* Main Viewport Container */}
      <div className={`wf-app-viewport mode-${viewportMode}`}>
        <div className="wf-app-shell">
          {!isAuthScreen && (
            <WireframeHeader
              activeRole={role}
              userName={role === 'doctor' ? 'دکتر محمدی (متخصص قلب)' : 'احمد رضایی (۷۲ ساله)'}
              onNavigate={onNavigate}
              currentScreen={activeScreen}
            />
          )}

          <div className="wf-layout-body">
            {!isAuthScreen && (
              <WireframeSidebar
                activeScreen={activeScreen}
                onNavigate={onNavigate}
                role={role}
              />
            )}

            <main className="wf-main-content" id="main-content">
              {children}
            </main>
          </div>

          {!isAuthScreen && (
            <WireframeMobileNavigation
              activeScreen={activeScreen}
              onNavigate={onNavigate}
              role={role}
            />
          )}
        </div>
      </div>
    </div>
  );
}

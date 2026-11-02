import React from 'react';

/**
 * Low-Fidelity Wireframe Mobile Navigation Component
 * Fixed bottom bar with large touch targets for easy thumb reach on mobile devices
 */
export default function WireframeMobileNavigation({
  activeScreen,
  onNavigate,
  role = 'patient'
}) {
  const patientTabs = [
    { id: 'patient-dashboard', label: 'خانه', icon: '[⌂]' },
    { id: 'reminder-create', label: 'یادآور +', icon: '[+]' },
    { id: 'my-schedule', label: 'برنامه', icon: '[📅]' },
    { id: 'doctors-list', label: 'پزشکان', icon: '[🩺]' },
    { id: 'accessibility-guidelines', label: 'راهنما', icon: '[♿]' }
  ];

  const doctorTabs = [
    { id: 'doctor-dashboard', label: 'میز کار', icon: '[⌂]' },
    { id: 'doctor-availability', label: 'حضور', icon: '[⏱]' },
    { id: 'accessibility-guidelines', label: 'راهنما', icon: '[♿]' },
    { id: 'settings', label: 'تنظیمات', icon: '[⚙]' }
  ];

  const tabs = role === 'doctor' ? doctorTabs : patientTabs;

  return (
    <nav className="wf-mobile-nav" aria-label="ناوبری سریع موبایل">
      {tabs.map((tab) => {
        const isActive = activeScreen === tab.id;
        return (
          <button
            key={tab.id}
            type="button"
            className={`wf-mobile-nav-btn ${isActive ? 'active' : ''}`}
            onClick={() => onNavigate(tab.id)}
            aria-current={isActive ? 'page' : undefined}
          >
            <span aria-hidden="true" style={{ fontSize: '1.25rem' }}>{tab.icon}</span>
            <span>{tab.label}</span>
          </button>
        );
      })}
    </nav>
  );
}

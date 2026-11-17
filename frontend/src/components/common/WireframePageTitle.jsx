import React from 'react';

/**
 * Low-Fidelity Wireframe Page Title Component
 * High visual hierarchy, breadcrumb/back link, and top-level action button
 */
export default function WireframePageTitle({
  title,
  subtitle = '',
  badge = '',
  action = null,
  breadcrumbs = null,
  className = ''
}) {
  return (
    <div className={`wf-page-header ${className}`.trim()} style={{ marginBottom: 'var(--spacing-lg)' }}>
      {breadcrumbs && (
        <div style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginBottom: '8px' }}>
          {breadcrumbs}
        </div>
      )}
      <div className="wf-page-title">
        <div style={{ display: 'flex', alignItems: 'center', gap: '12px', flexWrap: 'wrap' }}>
          <span>{title}</span>
          {badge && <span className="wf-tag wf-tag-active">{badge}</span>}
        </div>
        {action && <div>{action}</div>}
      </div>
      {subtitle && (
        <p style={{ fontSize: 'var(--font-size-base)', color: 'var(--color-text-muted)', marginTop: '-8px' }}>
          {subtitle}
        </p>
      )}
    </div>
  );
}

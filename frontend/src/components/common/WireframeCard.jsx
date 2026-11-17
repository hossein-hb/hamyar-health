import React from 'react';

/**
 * Low-Fidelity Wireframe Card
 * Neutral border, structured spacing, optional header & actions
 */
export default function WireframeCard({
  children,
  title = '',
  subtitle = '',
  action = null,
  highlight = false,
  className = '',
  tag = '',
  ...rest
}) {
  return (
    <div
      className={`wf-card ${highlight ? 'highlight' : ''} ${className}`.trim()}
      {...rest}
    >
      {(title || subtitle || action || tag) && (
        <div className="wf-card-header">
          <div>
            {title && (
              <h3 style={{ fontSize: 'var(--font-size-lg)', fontWeight: '700', margin: 0 }}>
                {title}
              </h3>
            )}
            {subtitle && (
              <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginTop: '4px', margin: 0 }}>
                {subtitle}
              </p>
            )}
          </div>

          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            {tag && <span className="wf-tag">{tag}</span>}
            {action}
          </div>
        </div>
      )}

      <div className="wf-card-body">{children}</div>
    </div>
  );
}

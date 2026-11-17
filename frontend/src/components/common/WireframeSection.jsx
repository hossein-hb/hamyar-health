import React from 'react';

/**
 * Low-Fidelity Wireframe Section Component
 * Groups content blocks logically with clear headings and actions
 */
export default function WireframeSection({
  title = '',
  description = '',
  action = null,
  children,
  className = '',
  ...rest
}) {
  return (
    <section className={`wf-section ${className}`.trim()} style={{ marginBottom: 'var(--spacing-xl)' }} {...rest}>
      {(title || action) && (
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            marginBottom: 'var(--spacing-md)',
            flexWrap: 'wrap',
            gap: '8px'
          }}
        >
          <div>
            {title && <h2 className="wf-section-title">{title}</h2>}
            {description && (
              <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)' }}>
                {description}
              </p>
            )}
          </div>
          {action && <div>{action}</div>}
        </div>
      )}
      {children}
    </section>
  );
}

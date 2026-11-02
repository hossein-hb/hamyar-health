import React from 'react';

/**
 * Low-Fidelity Wireframe Button Component
 * Compliant with accessibility standards (min 48px height touch target)
 */
export default function WireframeButton({
  children,
  variant = 'primary', // 'primary', 'secondary', 'outline', 'danger'
  size = 'normal',     // 'normal', 'lg'
  fullWidth = false,
  onClick,
  type = 'button',
  disabled = false,
  className = '',
  ariaLabel,
  ...rest
}) {
  const variantClass = `wf-btn-${variant}`;
  const sizeClass = size === 'lg' ? 'wf-btn-lg' : '';
  const blockClass = fullWidth ? 'wf-btn-block' : '';

  return (
    <button
      type={type}
      onClick={onClick}
      disabled={disabled}
      aria-label={ariaLabel}
      className={`wf-btn ${variantClass} ${sizeClass} ${blockClass} ${className}`.trim()}
      {...rest}
    >
      {children}
    </button>
  );
}

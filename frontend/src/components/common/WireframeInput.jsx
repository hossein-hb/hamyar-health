import React from 'react';

/**
 * Low-Fidelity Wireframe Input / Form Field Component
 * Guarantees visible label, clear border, focus outline, and accessible hints/errors.
 */
export default function WireframeInput({
  label,
  id,
  name,
  type = 'text',
  value,
  onChange,
  placeholder = '',
  hint = '',
  error = '',
  required = false,
  readOnly = false,
  disabled = false,
  className = '',
  options = [], // Used when type === 'select'
  rows = 3,     // Used when type === 'textarea'
  ...rest
}) {
  const inputId = id || (name ? `field-${name}` : undefined);
  const hintId = hint && inputId ? `${inputId}-hint` : undefined;
  const errorId = error && inputId ? `${inputId}-error` : undefined;

  return (
    <div className={`wf-form-group ${className}`.trim()}>
      {label && (
        <label htmlFor={inputId} className="wf-label">
          {label}
          {required && <span aria-hidden="true" style={{ color: 'var(--color-text-muted)' }}>*</span>}
          {hint && <span id={hintId} className="wf-label-hint">({hint})</span>}
        </label>
      )}

      {type === 'textarea' ? (
        <textarea
          id={inputId}
          name={name}
          value={value}
          onChange={onChange}
          placeholder={placeholder}
          required={required}
          readOnly={readOnly}
          disabled={disabled}
          rows={rows}
          aria-describedby={[hintId, errorId].filter(Boolean).join(' ') || undefined}
          aria-invalid={!!error}
          className="wf-textarea"
          {...rest}
        />
      ) : type === 'select' ? (
        <select
          id={inputId}
          name={name}
          value={value}
          onChange={onChange}
          required={required}
          disabled={disabled}
          aria-describedby={[hintId, errorId].filter(Boolean).join(' ') || undefined}
          aria-invalid={!!error}
          className="wf-select"
          {...rest}
        >
          {placeholder && <option value="">{placeholder}</option>}
          {options.map((opt, idx) => {
            const val = typeof opt === 'object' ? opt.value : opt;
            const text = typeof opt === 'object' ? opt.label : opt;
            return (
              <option key={idx} value={val}>
                {text}
              </option>
            );
          })}
        </select>
      ) : (
        <input
          type={type}
          id={inputId}
          name={name}
          value={value}
          onChange={onChange}
          placeholder={placeholder}
          required={required}
          readOnly={readOnly}
          disabled={disabled}
          aria-describedby={[hintId, errorId].filter(Boolean).join(' ') || undefined}
          aria-invalid={!!error}
          className="wf-input"
          {...rest}
        />
      )}

      {error && (
        <div id={errorId} role="alert" style={{ fontSize: 'var(--font-size-sm)', fontWeight: 'bold', color: '#18181b', marginTop: '4px' }}>
          [خطا]: {error}
        </div>
      )}
    </div>
  );
}

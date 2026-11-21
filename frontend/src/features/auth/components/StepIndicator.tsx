import React from 'react';

export interface StepItem {
  number: number;
  title: string;
  description?: string;
}

interface StepIndicatorProps {
  steps: StepItem[];
  currentStep: number;
}

export default function StepIndicator({ steps, currentStep }: StepIndicatorProps) {
  return (
    <nav aria-label="مراحل فرایند" style={{ marginBottom: '24px' }}>
      <ol
        style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          listStyle: 'none',
          padding: 0,
          margin: 0,
          position: 'relative'
        }}
      >
        {/* Background connecting line */}
        <div
          aria-hidden="true"
          style={{
            position: 'absolute',
            top: '20px',
            left: '30px',
            right: '30px',
            height: '2px',
            backgroundColor: 'var(--color-border)',
            zIndex: 0
          }}
        />

        {steps.map((step) => {
          const isCompleted = step.number < currentStep;
          const isActive = step.number === currentStep;

          let badgeBg = '#ffffff';
          let badgeBorder = '2px solid var(--color-border)';
          let badgeColor = 'var(--color-text-muted)';

          if (isCompleted) {
            badgeBg = '#18181b';
            badgeBorder = '2px solid #18181b';
            badgeColor = '#ffffff';
          } else if (isActive) {
            badgeBg = '#ffffff';
            badgeBorder = '2px solid #18181b';
            badgeColor = '#18181b';
          }

          return (
            <li
              key={step.number}
              style={{
                position: 'relative',
                zIndex: 1,
                display: 'flex',
                flexDirection: 'column',
                alignItems: 'center',
                textAlign: 'center',
                flex: 1
              }}
              aria-current={isActive ? 'step' : undefined}
            >
              <div
                style={{
                  width: '40px',
                  height: '40px',
                  borderRadius: '50%',
                  backgroundColor: badgeBg,
                  border: badgeBorder,
                  color: badgeColor,
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  fontWeight: '700',
                  fontSize: 'var(--font-size-sm)',
                  boxShadow: isActive ? '0 0 0 4px #e4e4e7' : 'none',
                  transition: 'all 0.2s ease-in-out'
                }}
              >
                {isCompleted ? '✓' : step.number}
              </div>

              <div style={{ marginTop: '8px' }}>
                <div
                  style={{
                    fontSize: 'var(--font-size-xs)',
                    fontWeight: isActive ? '700' : isCompleted ? '600' : '400',
                    color: isActive ? '#18181b' : isCompleted ? '#3f3f46' : 'var(--color-text-muted)'
                  }}
                >
                  {step.title}
                </div>
              </div>
            </li>
          );
        })}
      </ol>
    </nav>
  );
}

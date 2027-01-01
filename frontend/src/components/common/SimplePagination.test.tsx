import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import SimplePagination from './SimplePagination';

describe('SimplePagination', () => {
  afterEach(() => {
    cleanup();
  });

  it('renders nothing when totalPages is 1 or less', () => {
    const { container: onePage } = render(<SimplePagination page={0} totalPages={1} onChange={vi.fn()} />);
    expect(onePage.firstChild).toBeNull();

    const { container: zeroPages } = render(<SimplePagination page={0} totalPages={0} onChange={vi.fn()} />);
    expect(zeroPages.firstChild).toBeNull();
    expect(screen.queryByRole('navigation')).toBeNull();
  });

  it('calls onChange with page + 1 when the next button is clicked', () => {
    const onChange = vi.fn();
    render(<SimplePagination page={0} totalPages={3} onChange={onChange} />);

    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));

    expect(onChange).toHaveBeenCalledWith(1);
    expect(screen.getByText(/صفحه ۱ از ۳/)).toBeDefined();
  });

  it('disables the previous button on the first page and the next button on the last page', () => {
    const { rerender } = render(<SimplePagination page={0} totalPages={3} onChange={vi.fn()} />);

    expect((screen.getByRole('button', { name: /صفحه قبل/ }) as HTMLButtonElement).disabled).toBe(true);
    expect((screen.getByRole('button', { name: /صفحه بعد/ }) as HTMLButtonElement).disabled).toBe(false);

    rerender(<SimplePagination page={2} totalPages={3} onChange={vi.fn()} />);

    expect((screen.getByRole('button', { name: /صفحه قبل/ }) as HTMLButtonElement).disabled).toBe(false);
    expect((screen.getByRole('button', { name: /صفحه بعد/ }) as HTMLButtonElement).disabled).toBe(true);
  });

  it('disables both buttons when disabled is true', () => {
    render(<SimplePagination page={1} totalPages={3} onChange={vi.fn()} disabled />);

    expect((screen.getByRole('button', { name: /صفحه قبل/ }) as HTMLButtonElement).disabled).toBe(true);
    expect((screen.getByRole('button', { name: /صفحه بعد/ }) as HTMLButtonElement).disabled).toBe(true);
  });

  it('uses custom previous and next labels when provided', () => {
    const onChange = vi.fn();
    render(
      <SimplePagination
        page={0}
        totalPages={3}
        onChange={onChange}
        prevLabel="صفحه قبلی"
        nextLabel="صفحه بعدی"
      />
    );

    expect(screen.queryByRole('button', { name: /صفحه قبل$/ })).toBeNull();
    expect(screen.queryByRole('button', { name: /صفحه بعد$/ })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: /صفحه بعدی/ }));

    expect(onChange).toHaveBeenCalledWith(1);
    expect((screen.getByRole('button', { name: /صفحه قبلی/ }) as HTMLButtonElement).disabled).toBe(true);
  });
});

import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import ConfirmModal from './ConfirmModal';
import { MantineProvider } from '@mantine/core';
import { theme } from '../../theme/theme';

const renderWithTheme = (ui: React.ReactElement) => {
  return render(<MantineProvider theme={theme}>{ui}</MantineProvider>);
};

describe('ConfirmModal', () => {
  it('renders nothing when open is false', () => {
    renderWithTheme(
      <ConfirmModal open={false} onConfirm={vi.fn()} onCancel={vi.fn()} />,
    );
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('renders title and message when open', () => {
    renderWithTheme(
      <ConfirmModal
        open={true}
        title="Delete Item"
        message="Are you sure you want to delete this?"
        onConfirm={vi.fn()}
        onCancel={vi.fn()}
      />,
    );
    expect(screen.getByText('Delete Item')).toBeInTheDocument();
    expect(screen.getByText('Are you sure you want to delete this?')).toBeInTheDocument();
  });

  it('invokes onConfirm callback when confirm button is clicked', () => {
    const handleConfirm = vi.fn();
    renderWithTheme(
      <ConfirmModal
        open={true}
        confirmLabel="Yes, delete"
        onConfirm={handleConfirm}
        onCancel={vi.fn()}
      />,
    );
    fireEvent.click(screen.getByRole('button', { name: /yes, delete/i }));
    expect(handleConfirm).toHaveBeenCalledTimes(1);
  });

  it('invokes onCancel callback when cancel button is clicked', () => {
    const handleCancel = vi.fn();
    renderWithTheme(
      <ConfirmModal
        open={true}
        cancelLabel="No, keep"
        onConfirm={vi.fn()}
        onCancel={handleCancel}
      />,
    );
    fireEvent.click(screen.getByRole('button', { name: /no, keep/i }));
    expect(handleCancel).toHaveBeenCalledTimes(1);
  });
});

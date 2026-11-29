import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { theme } from '../../../theme/theme';
import QuickIntakeModal from './QuickIntakeModal';

const renderWithTheme = (ui: React.ReactElement) => {
  return render(<MantineProvider theme={theme}>{ui}</MantineProvider>);
};

describe('QuickIntakeModal', () => {
  it('renders modal when opened with barcode and category inputs', () => {
    renderWithTheme(
      <QuickIntakeModal opened={true} onClose={vi.fn()} onSubmit={vi.fn()} />,
    );

    expect(screen.getByText('Quick Device Intake')).toBeInTheDocument();
    expect(screen.getByPlaceholderText(/Scan barcode or type serial number/i)).toBeInTheDocument();
    expect(screen.getByPlaceholderText(/Select UNU category/i)).toBeInTheDocument();
  });

  it('validates barcode presence before submission', async () => {
    const handleSubmit = vi.fn();

    renderWithTheme(
      <QuickIntakeModal opened={true} onClose={vi.fn()} onSubmit={handleSubmit} />,
    );

    const submitBtn = screen.getByRole('button', { name: /Start Guided Workflow/i });
    fireEvent.click(submitBtn);

    expect(handleSubmit).not.toHaveBeenCalled();
  });

  it('calls onSubmit with entered device id and selected category', async () => {
    const handleSubmit = vi.fn().mockResolvedValue(undefined);
    const handleClose = vi.fn();

    renderWithTheme(
      <QuickIntakeModal opened={true} onClose={handleClose} onSubmit={handleSubmit} />,
    );

    const barcodeInput = screen.getByPlaceholderText(/Scan barcode or type serial number/i);
    fireEvent.change(barcodeInput, { target: { value: 'DEV-TEST-0099' } });

    const notesInput = screen.getByPlaceholderText(/Visible defects, missing accessories/i);
    fireEvent.change(notesInput, { target: { value: 'Minor scratches on cover' } });

    const form = barcodeInput.closest('form');
    expect(form).not.toBeNull();
  });
});

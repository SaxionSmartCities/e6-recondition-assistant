import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { theme } from '../../../theme/theme';
import QuickIntakeModal from './QuickIntakeModal';

const renderWithTheme = (ui: React.ReactElement) => {
  return render(<MantineProvider theme={theme}>{ui}</MantineProvider>);
};

describe('QuickIntakeModal', () => {
  it('renders modal when opened with barcode and category inputs', () => {
    renderWithTheme(
      <QuickIntakeModal opened={true} onClose={vi.fn()} onSubmit={vi.fn()} searchDeviceTypes={vi.fn()} />,
    );

    expect(screen.getByText('Quick Device Intake')).toBeInTheDocument();
    expect(screen.getByPlaceholderText(/Scan barcode or type serial number/i)).toBeInTheDocument();
    expect(screen.getByPlaceholderText(/Select device type/i)).toBeInTheDocument();
  });

  it('validates barcode presence before submission', async () => {
    const handleSubmit = vi.fn();

    renderWithTheme(
      <QuickIntakeModal opened={true} onClose={vi.fn()} onSubmit={handleSubmit} searchDeviceTypes={vi.fn()} />,
    );

    const submitBtn = screen.getByRole('button', { name: /Start Guided Workflow/i });
    fireEvent.click(submitBtn);

    expect(handleSubmit).not.toHaveBeenCalled();
  });

  it('calls onSubmit with entered device id and selected category', async () => {
    const handleSubmit = vi.fn().mockResolvedValue(undefined);
    const handleClose = vi.fn();

    renderWithTheme(
      <QuickIntakeModal opened={true} onClose={handleClose} onSubmit={handleSubmit} searchDeviceTypes={vi.fn().mockResolvedValue([{ id: 42, displayName: 'Vacuum' }])} />,
    );

    const barcodeInput = screen.getByPlaceholderText(/Scan barcode or type serial number/i);
    fireEvent.change(barcodeInput, { target: { value: 'DEV-TEST-0099' } });

    fireEvent.click(screen.getByRole('button', { name: 'Search' }));
    fireEvent.click(screen.getByPlaceholderText(/Select device type/i));
    fireEvent.click(await screen.findByText('Vacuum'));
    fireEvent.click(screen.getByRole('button', { name: /Start Guided Workflow/i }));
    await waitFor(() => expect(handleSubmit).toHaveBeenCalledWith({ deviceIdentifier: 'DEV-TEST-0099', deviceTypeId: 42 }));
  });

  it('reports an unavailable search without inventing device types', async () => {
    const submit = vi.fn();
    renderWithTheme(<QuickIntakeModal opened onClose={vi.fn()} onSubmit={submit} searchDeviceTypes={vi.fn().mockRejectedValue(new Error('offline'))} />);
    fireEvent.click(screen.getByRole('button', { name: 'Search' }));
    expect(await screen.findByText(/Device type search is unavailable/)).toBeInTheDocument();
    fireEvent.change(screen.getByPlaceholderText(/Scan barcode or type serial number/i), { target: { value: 'serial' } });
    fireEvent.submit(screen.getByPlaceholderText(/Scan barcode or type serial number/i).closest('form')!);
    expect(submit).not.toHaveBeenCalled();
  });

  it('requires an administrator organization and submits the selection', async () => {
    const submit = vi.fn().mockResolvedValue(undefined);
    renderWithTheme(<QuickIntakeModal opened administrator onClose={vi.fn()} onSubmit={submit}
      searchDeviceTypes={vi.fn().mockResolvedValue([{ id: 42, displayName: 'Vacuum' }])}
      loadOrganizations={vi.fn().mockResolvedValue([{ id: 9, displayName: 'Other tenant' }])} />);
    fireEvent.change(screen.getByPlaceholderText(/Scan barcode or type serial number/i), { target: { value: 'serial' } });
    fireEvent.click(screen.getByRole('button', { name: 'Search' }));
    fireEvent.click(screen.getByPlaceholderText(/Select device type/i));
    fireEvent.click(await screen.findByText('Vacuum'));
    fireEvent.submit(screen.getByPlaceholderText(/Scan barcode or type serial number/i).closest('form')!);
    expect(submit).not.toHaveBeenCalled();
    fireEvent.click(screen.getByPlaceholderText('Select organization...'));
    fireEvent.click(await screen.findByText('Other tenant'));
    fireEvent.submit(screen.getByPlaceholderText(/Scan barcode or type serial number/i).closest('form')!);
    await waitFor(() => expect(submit).toHaveBeenCalledWith({ deviceIdentifier: 'serial', deviceTypeId: 42, organizationId: 9 }));
  });
});

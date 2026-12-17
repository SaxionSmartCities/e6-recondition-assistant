import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { MantineProvider } from '@mantine/core';
import { WorkflowStartSection } from './WorkflowStartSection';
import { deviceTypesService } from '../../../services/device-types.service';
import { theme } from '../../../theme/theme';

window.HTMLElement.prototype.scrollIntoView = vi.fn();

vi.mock('../../../services/device-types.service', () => ({
  deviceTypesService: {
    searchDeviceTypes: vi.fn(),
  },
}));

describe('WorkflowStartSection', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  const renderSection = () =>
    render(
      <MantineProvider theme={theme}>
        <MemoryRouter>
          <WorkflowStartSection />
        </MemoryRouter>
      </MantineProvider>,
    );

  it('renders switch default on, and searchable combobox for device types', async () => {
    vi.mocked(deviceTypesService.searchDeviceTypes).mockResolvedValueOnce([
      { id: 12, displayName: 'Vacuum Cleaner' },
    ]);

    renderSection();

    const switchInput = screen.getByRole('switch', {
      name: 'Only show device types with published configuration',
    });
    expect(switchInput).toBeInTheDocument();
    expect(switchInput).toBeEnabled();
    expect(switchInput).toBeChecked();

    expect(screen.getByRole('textbox', { name: 'Device type' })).toBeInTheDocument();
    expect(screen.queryByLabelText('Search device types')).not.toBeInTheDocument();

    expect(screen.queryByText('Resume Existing Job')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Resume job ID')).not.toBeInTheDocument();

    await waitFor(() => {
      expect(deviceTypesService.searchDeviceTypes).toHaveBeenCalledWith(undefined, undefined, true);
    });
  });

  it('allows toggling the published configuration filter switch', async () => {
    vi.mocked(deviceTypesService.searchDeviceTypes).mockResolvedValue([
      { id: 12, displayName: 'Vacuum Cleaner' },
    ]);

    renderSection();

    const switchInput = screen.getByRole('switch', {
      name: 'Only show device types with published configuration',
    });
    await waitFor(() => {
      expect(deviceTypesService.searchDeviceTypes).toHaveBeenCalledWith(undefined, undefined, true);
    });

    fireEvent.click(switchInput);

    await waitFor(() => {
      expect(deviceTypesService.searchDeviceTypes).toHaveBeenCalledWith(
        undefined,
        undefined,
        false,
      );
    });
    expect(switchInput).not.toBeChecked();
  });

  it('allows selecting a device type from the combobox', async () => {
    vi.mocked(deviceTypesService.searchDeviceTypes).mockResolvedValueOnce([
      { id: 12, displayName: 'Vacuum Cleaner' },
      { id: 13, displayName: 'Laptop' },
    ]);

    renderSection();

    const select = screen.getByRole('textbox', { name: 'Device type' });
    await waitFor(() => {
      expect(select).toBeEnabled();
    });

    fireEvent.click(select);

    const option = await screen.findByRole('option', { name: 'Vacuum Cleaner' });
    fireEvent.click(option);

    expect(select).toHaveValue('Vacuum Cleaner');
  });

  it('displays search error when search fails and allows retry', async () => {
    vi.mocked(deviceTypesService.searchDeviceTypes)
      .mockRejectedValueOnce(new Error('Network error'))
      .mockResolvedValueOnce([{ id: 14, displayName: 'Television' }]);

    renderSection();

    expect(
      await screen.findByText('Device type search is unavailable. Try again when connected.'),
    ).toBeInTheDocument();

    const retryBtn = screen.getByRole('button', { name: 'Retry' });
    fireEvent.click(retryBtn);

    await waitFor(() => {
      expect(
        screen.queryByText('Device type search is unavailable. Try again when connected.'),
      ).not.toBeInTheDocument();
    });

    const select = screen.getByRole('textbox', { name: 'Device type' });
    await waitFor(() => {
      expect(select).toBeEnabled();
    });

    fireEvent.click(select);
    expect(await screen.findByRole('option', { name: 'Television' })).toBeInTheDocument();
  });

  it('renders cancel button linking to root dashboard', () => {
    vi.mocked(deviceTypesService.searchDeviceTypes).mockResolvedValue([]);
    renderSection();

    const cancelBtn = screen.getByRole('link', { name: 'Cancel' });
    expect(cancelBtn).toBeInTheDocument();
    expect(cancelBtn).toHaveAttribute('href', '/');
  });
});

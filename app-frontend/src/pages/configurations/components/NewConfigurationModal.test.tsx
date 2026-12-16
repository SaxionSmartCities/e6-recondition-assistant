import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { MemoryRouter } from 'react-router-dom';
import { NewConfigurationModal } from './NewConfigurationModal';
import { configurationSets } from '../../../services/configurations.service';
import { deviceTypesService } from '../../../services/device-types.service';
import { deviceFamiliesService } from '../../../services/device-families.service';

const role = vi.hoisted(() => ({ administrator: true, supervisor: false }));
window.HTMLElement.prototype.scrollIntoView = vi.fn();

vi.mock('../../../context/useAuth', () => ({
  useAuth: () => ({
    user: {
      hasRole: (name: string) =>
        name === 'administrator' ? role.administrator : name === 'supervisor' && role.supervisor,
    },
    initialized: true,
    loading: false,
  }),
}));

vi.mock('../../../services/users.service', () => ({
  usersService: {
    whoAmI: vi.fn().mockResolvedValue({ status: 'ACTIVE', organization: { id: 5 } }),
  },
}));

vi.mock('../../../services/configurations.service', () => ({
  configurationSets: {
    listConfigurationSets: vi.fn(),
    createConfigurationSet: vi.fn(),
    createDraftVersion: vi.fn(),
  },
}));

vi.mock('../../../services/device-types.service', () => ({
  deviceTypesService: {
    searchDeviceTypes: vi.fn(),
  },
}));

vi.mock('../../../services/device-families.service', () => ({
  deviceFamiliesService: {
    searchDeviceFamilies: vi.fn(),
  },
}));

describe('NewConfigurationModal', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    role.administrator = true;
    role.supervisor = false;

    vi.mocked(deviceFamiliesService.searchDeviceFamilies).mockResolvedValue([
      { id: 10, displayName: 'Vacuum Cleaners' },
      { id: 20, displayName: 'Coffee Makers' },
    ]);

    vi.mocked(deviceTypesService.searchDeviceTypes).mockResolvedValue([
      { id: 101, displayName: 'Hoover X1', deviceFamilyId: 10 },
      { id: 102, displayName: 'Miele S2', deviceFamilyId: 10 },
    ]);

    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: [
        {
          id: 1,
          displayName: 'Global Vacuum Base',
          scopeType: 'GLOBAL',
          deviceFamilyId: 10,
        },
      ],
    } as never);
  });

  function renderModal(props: Partial<Parameters<typeof NewConfigurationModal>[0]> = {}) {
    const defaultProps = {
      opened: true,
      onClose: vi.fn(),
      ...props,
    };

    return render(
      <MantineProvider>
        <MemoryRouter>
          <NewConfigurationModal {...defaultProps} />
        </MemoryRouter>
      </MantineProvider>,
    );
  }

  it('renders modal with target selector, scope, and name inputs', async () => {
    renderModal();

    expect(await screen.findByRole('dialog')).toBeInTheDocument();
    expect(screen.getByRole('radio', { name: 'Device type' })).toBeChecked();
    expect(screen.getByRole('textbox', { name: 'Device type' })).toBeInTheDocument();
    expect(screen.getByLabelText(/Configuration name/i)).toBeInTheDocument();
  });

  it('auto-suggests display name when selecting device type if empty', async () => {
    renderModal();

    const deviceSelect = await screen.findByRole('textbox', { name: 'Device type' });
    fireEvent.click(deviceSelect);
    fireEvent.click(await screen.findByRole('option', { name: /Hoover X1/i }));

    const nameInput = screen.getByLabelText(/Configuration name/i) as HTMLInputElement;
    expect(nameInput.value).toBe('Hoover X1 - Global');
  });

  it('does not overwrite existing display name when changing target', async () => {
    renderModal();

    const nameInput = (await screen.findByLabelText(/Configuration name/i)) as HTMLInputElement;
    fireEvent.change(nameInput, { target: { value: 'Custom Hand-typed Name' } });

    const deviceSelect = screen.getByRole('textbox', { name: 'Device type' });
    fireEvent.click(deviceSelect);
    fireEvent.click(await screen.findByRole('option', { name: /Miele S2/i }));

    expect(nameInput.value).toBe('Custom Hand-typed Name');
  });

  it('detects existing global family set and warns user', async () => {
    renderModal({ initialTargetType: 'families', initialTargetId: 10 });

    expect(
      await screen.findByText(/A configuration set already exists for this device family in this scope/i),
    ).toBeInTheDocument();

    const createButton = screen.getByRole('button', { name: 'Create' });
    expect(createButton).toBeDisabled();
  });

  it('creates configuration set and draft version when form is submitted', async () => {
    vi.mocked(configurationSets.createConfigurationSet).mockResolvedValue({
      data: { id: 42, recordVersion: 0 },
    } as never);
    vi.mocked(configurationSets.createDraftVersion).mockResolvedValue({
      data: { id: 101, versionNumber: 1, recordVersion: 0 },
    } as never);

    const onSuccess = vi.fn();
    const onClose = vi.fn();
    renderModal({ onSuccess, onClose });

    const deviceSelect = await screen.findByRole('textbox', { name: 'Device type' });
    fireEvent.click(deviceSelect);
    fireEvent.click(await screen.findByRole('option', { name: /Hoover X1/i }));

    const createButton = screen.getByRole('button', { name: 'Create' });
    expect(createButton).not.toBeDisabled();
    fireEvent.click(createButton);

    await waitFor(() => {
      expect(configurationSets.createConfigurationSet).toHaveBeenCalledWith({
        displayName: 'Hoover X1 - Global',
        scopeType: 'GLOBAL',
        deviceTypeId: 101,
      });
      expect(configurationSets.createDraftVersion).toHaveBeenCalledWith(42, {});
      expect(onSuccess).toHaveBeenCalledWith(42, 101);
      expect(onClose).toHaveBeenCalled();
    });
  });
});

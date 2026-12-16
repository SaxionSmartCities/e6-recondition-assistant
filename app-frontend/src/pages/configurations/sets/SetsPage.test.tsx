import { beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import type { ConfigurationSetRead, DeviceFamily } from '@api/model';
import { SetsPage } from './SetsPage';
import { configurationSets } from '../../../services/configurations.service';
import { deviceTypesService } from '../../../services/device-types.service';
import { deviceFamiliesService } from '../../../services/device-families.service';

const role = vi.hoisted(() => ({ administrator: false, supervisor: false }));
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
  },
}));
vi.mock('../../../services/device-types.service', () => ({
  deviceTypesService: {
    searchDeviceTypes: vi.fn(),
    getDeviceType: vi.fn().mockResolvedValue({ deviceFamilyId: 7 }),
  },
}));
vi.mock('../../../services/device-families.service', () => ({
  deviceFamiliesService: { searchDeviceFamilies: vi.fn(), getDeviceFamily: vi.fn() },
}));

describe('device overview', () => {
  beforeEach(() => {
    vi.mocked(deviceTypesService.searchDeviceTypes).mockReset();
  });

  function showSets(
    url = '/configurations?other=keep',
    setsData?: (Partial<Omit<ConfigurationSetRead, 'scopeType'>> & { scopeType?: string })[],
    familiesData?: DeviceFamily[],
  ) {
    vi.mocked(deviceFamiliesService.searchDeviceFamilies).mockResolvedValue(
      familiesData ?? [{ id: 7, displayName: 'Appliances' }],
    );
    vi.mocked(deviceTypesService.searchDeviceTypes).mockResolvedValue([
      { id: 42, displayName: 'Vacuum', deviceFamilyId: 7 },
      { id: 43, displayName: 'Toaster' },
    ]);
    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: setsData ?? [
        { id: 1, displayName: 'Global set', scopeType: 'GLOBAL', deviceTypeId: 42 },
        {
          id: 2,
          displayName: 'Org set',
          scopeType: 'ORGANIZATION',
          organizationId: 5,
          deviceTypeId: 42,
        },
        { id: 3, displayName: 'Other set', scopeType: 'GLOBAL', deviceTypeId: 43 },
      ],
    } as never);
    const router = createMemoryRouter(
      [
        { path: '/configurations', element: <SetsPage /> },
        { path: '/configurations/sets/:setId', element: <div>Versions destination</div> },
      ],
      { initialEntries: [url] },
    );
    render(
      <MantineProvider>
        <RouterProvider router={router} />
      </MantineProvider>,
    );
    return router;
  }

  it('restores filters and selection, displays assigned scope and preserves query in links', async () => {
    role.administrator = false;
    const router = showSets('/configurations?search=vac&family=7&deviceType=42&other=keep');
    expect(await screen.findByRole('button', { name: 'Vacuum' })).toBeInTheDocument();
    expect(deviceTypesService.searchDeviceTypes).toHaveBeenCalledWith('vac', 7);
    expect(screen.getByLabelText('Search device types')).toHaveValue('vac');
    expect(
      screen.getByRole('link', { name: 'Org set — ORGANIZATION — Organization: 5' }),
    ).toHaveAttribute(
      'href',
      '/configurations/sets/2?search=vac&family=7&deviceType=42&other=keep',
    );
    expect(screen.queryByText(/Other set/)).not.toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Search device types'), { target: { value: 'new' } });
    await waitFor(() =>
      expect(deviceTypesService.searchDeviceTypes).toHaveBeenCalledWith('new', 7),
    );
    expect(router.state.location.search).toContain('other=keep');
    fireEvent.click(screen.getByRole('button', { name: 'Toaster' }));
    expect(await screen.findByText(/Other set/)).toBeInTheDocument();
    expect(router.state.location.search).toContain('deviceType=43');
    expect(router.state.location.search).toContain('family=7');
  });

  it('creates a global set for the selected device and refreshes the list', async () => {
    role.administrator = true;
    vi.mocked(configurationSets.createConfigurationSet).mockResolvedValue({ data: {} } as never);
    showSets();
    fireEvent.click(await screen.findByRole('button', { name: 'Vacuum' }));
    fireEvent.change(screen.getByLabelText('New global configuration name'), {
      target: { value: ' New set ' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Create' }));
    await waitFor(() =>
      expect(configurationSets.createConfigurationSet).toHaveBeenCalledWith({
        deviceTypeId: 42,
        scopeType: 'GLOBAL',
        displayName: 'New set',
      }),
    );
    await waitFor(() =>
      expect(screen.getByLabelText('New global configuration name')).toHaveValue(''),
    );
  });

  it('creates an organization set using the supervisor identity', async () => {
    role.administrator = false;
    role.supervisor = true;
    vi.mocked(configurationSets.createConfigurationSet).mockResolvedValue({ data: {} } as never);
    showSets('/configurations?deviceType=42');
    const name = await screen.findByLabelText('New organization configuration name');
    fireEvent.change(name, { target: { value: 'My set' } });
    fireEvent.click(screen.getByRole('button', { name: 'Create' }));
    await waitFor(() =>
      expect(configurationSets.createConfigurationSet).toHaveBeenLastCalledWith({
        deviceTypeId: 42,
        scopeType: 'ORGANIZATION',
        organizationId: 5,
        displayName: 'My set',
      }),
    );
    role.supervisor = false;
  });

  it('updates and clears the family filter without discarding other parameters', async () => {
    role.administrator = false;
    const router = showSets('/configurations?search=vac&deviceType=42&other=keep');
    await screen.findByRole('button', { name: 'Vacuum' });
    fireEvent.click(screen.getByRole('textbox', { name: 'Device family' }));
    fireEvent.click(await screen.findByRole('option', { name: 'Appliances' }));
    await waitFor(() =>
      expect(deviceTypesService.searchDeviceTypes).toHaveBeenLastCalledWith('vac', 7),
    );
    expect(router.state.location.search).toContain('other=keep');
    expect(router.state.location.search).toContain('deviceType=42');
    fireEvent.click(screen.getByRole('textbox', { name: 'Device family' }));
    fireEvent.click(screen.getByRole('option', { name: 'Appliances' }));
    await waitFor(() =>
      expect(deviceTypesService.searchDeviceTypes).toHaveBeenLastCalledWith('vac', undefined),
    );
    expect(router.state.location.search).not.toContain('family=');
  });

  it('shows an empty state and retries a failed device search', async () => {
    role.administrator = false;
    showSets();
    await screen.findByRole('button', { name: 'Vacuum' });
    vi.mocked(deviceTypesService.searchDeviceTypes)
      .mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValueOnce([]);
    fireEvent.change(screen.getByLabelText('Search device types'), {
      target: { value: 'missing' },
    });
    fireEvent.click(await screen.findByRole('button', { name: 'Reload' }, { timeout: 3000 }));
    expect(await screen.findByText('No device types found.', {}, { timeout: 3000 })).toBeInTheDocument();
  });

  it('debounces search by 250ms and requires at least 2 characters before searching device types', async () => {
    role.administrator = false;
    showSets();
    await screen.findByRole('button', { name: 'Vacuum' });
    vi.mocked(deviceTypesService.searchDeviceTypes).mockClear();

    const searchInput = screen.getByLabelText('Search device types');

    // 1 character input should NOT trigger a search
    act(() => {
      fireEvent.change(searchInput, { target: { value: 'a' } });
    });
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 350));
    });
    expect(deviceTypesService.searchDeviceTypes).not.toHaveBeenCalled();

    // 2 characters input should trigger search after 250ms delay
    fireEvent.change(searchInput, { target: { value: 'ap' } });
    await waitFor(
      () =>
        expect(deviceTypesService.searchDeviceTypes).toHaveBeenCalledWith('ap', undefined),
      { timeout: 3000 },
    );

    // Reducing to 1 character should clear the search
    fireEvent.change(searchInput, { target: { value: 'a' } });
    await waitFor(
      () =>
        expect(deviceTypesService.searchDeviceTypes).toHaveBeenCalledWith('', undefined),
      { timeout: 3000 },
    );
  });

  it('switches to device families view, filters families, and creates organization family set', async () => {
    role.administrator = false;
    role.supervisor = true;
    const families = [
      { id: 7, displayName: 'Appliances', categoryEu6: 'CAT-6-APP' },
      { id: 8, displayName: 'Consumer IT', categoryEu6: 'CAT-6-IT' },
    ];
    const sets = [
      { id: 10, displayName: 'Global family set', scopeType: 'GLOBAL', deviceFamilyId: 7 },
    ];
    vi.mocked(configurationSets.createConfigurationSet).mockResolvedValue({ data: {} } as never);
    showSets('/configurations?view=families', sets, families);
    expect(await screen.findByRole('button', { name: 'Appliances' })).toBeInTheDocument();
    expect(screen.getByText('Consumer IT')).toBeInTheDocument();
    expect(screen.getByText('CAT-6-APP')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Appliances' }));
    expect(await screen.findByText(/Global family set — GLOBAL/)).toBeInTheDocument();

    const input = screen.getByLabelText('New organization configuration name');
    fireEvent.change(input, { target: { value: 'Org Family Set' } });
    fireEvent.click(screen.getByRole('button', { name: 'Create' }));
    await waitFor(() =>
      expect(configurationSets.createConfigurationSet).toHaveBeenCalledWith({
        deviceFamilyId: 7,
        scopeType: 'ORGANIZATION',
        organizationId: 5,
        displayName: 'Org Family Set',
      }),
    );
    role.supervisor = false;
  });

  it('proactively disables family set creation and warns if organization set already exists', async () => {
    role.administrator = false;
    role.supervisor = true;
    const sets = [
      {
        id: 11,
        displayName: 'Existing Org Family',
        scopeType: 'ORGANIZATION',
        organizationId: 5,
        deviceFamilyId: 7,
      },
    ];
    showSets('/configurations?view=families&deviceFamily=7', sets);
    expect(
      await screen.findByText(/Existing Org Family — ORGANIZATION — Organization: 5/),
    ).toBeInTheDocument();
    expect(
      screen.getByText('A configuration set already exists for this device family in this scope.'),
    ).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Create' })).toBeDisabled();
    role.supervisor = false;
  });

  it('displays status column and status badges for device types and device families', async () => {
    role.administrator = false;
    showSets();

    expect(await screen.findByRole('button', { name: 'Vacuum' })).toBeInTheDocument();
    expect(screen.getByRole('columnheader', { name: 'Status' })).toBeInTheDocument();
    // Vacuum and Toaster have configured sets in mock
    expect(screen.getAllByText('Configured').length).toBeGreaterThanOrEqual(1);
  });
});

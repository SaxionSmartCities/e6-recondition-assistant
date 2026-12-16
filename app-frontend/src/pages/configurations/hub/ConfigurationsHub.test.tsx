import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { ConfigurationsHub } from './ConfigurationsHub';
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
    listConfigurationVersions: vi.fn(),
    createConfigurationSet: vi.fn(),
    createDraftVersion: vi.fn(),
  },
}));

vi.mock('../../../services/device-types.service', () => ({
  deviceTypesService: {
    searchDeviceTypes: vi.fn(),
    getDeviceType: vi.fn(),
  },
}));

vi.mock('../../../services/device-families.service', () => ({
  deviceFamiliesService: {
    searchDeviceFamilies: vi.fn(),
    getDeviceFamily: vi.fn(),
  },
}));

describe('ConfigurationsHub', () => {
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
        {
          id: 2,
          displayName: 'Hoover X1 Org Config',
          scopeType: 'ORGANIZATION',
          organizationId: 5,
          deviceTypeId: 101,
        },
      ],
    } as never);

    vi.mocked(configurationSets.listConfigurationVersions).mockImplementation(async (setId) => {
      if (setId === 1) {
        return {
          data: [
            {
              id: 11,
              versionNumber: 1,
              status: 'PUBLISHED',
              configurationSetId: 1,
              recordVersion: 1,
              sections: [],
              effectiveFrom: '2026-01-01T00:00:00Z',
            },
            {
              id: 12,
              versionNumber: 2,
              status: 'DRAFT',
              configurationSetId: 1,
              recordVersion: 1,
              sections: [],
            },
          ],
        } as never;
      }
      if (setId === 2) {
        return {
          data: [
            {
              id: 21,
              versionNumber: 1,
              status: 'PUBLISHED',
              configurationSetId: 2,
              recordVersion: 1,
              sections: [],
              effectiveFrom: '2026-02-01T00:00:00Z',
            },
          ],
        } as never;
      }
      return { data: [] } as never;
    });
  });

  function renderHub(initialUrl = '/configurations') {
    const router = createMemoryRouter(
      [
        { path: '/configurations', element: <ConfigurationsHub /> },
        { path: '/configurations/sets/:setId', element: <div>Set details</div> },
        { path: '/configurations/versions/:versionId', element: <div>Version read-only</div> },
        { path: '/configurations/versions/:versionId/edit', element: <div>Draft editor</div> },
        { path: '/configurations/preview', element: <div>Workflow preview destination</div> },
      ],
      { initialEntries: [initialUrl] },
    );

    render(
      <MantineProvider>
        <RouterProvider router={router} />
      </MantineProvider>,
    );

    return router;
  }

  it('renders master table with sets, targets, published and draft versions', async () => {
    renderHub();

    expect(await screen.findByText('Global Vacuum Base')).toBeInTheDocument();
    expect(screen.getByText('Hoover X1 Org Config')).toBeInTheDocument();

    // Check targets
    expect(screen.getAllByText(/Vacuum Cleaners/).length).toBeGreaterThanOrEqual(1);
    expect(screen.getAllByText(/Hoover X1/).length).toBeGreaterThanOrEqual(1);

    // Check scopes
    expect(screen.getByText('GLOBAL')).toBeInTheDocument();
    expect(screen.getByText(/ORGANIZATION \(#5\)/)).toBeInTheDocument();

    // Check published version badges
    expect(screen.getAllByText('v1').length).toBeGreaterThanOrEqual(2);

    // Check draft version badge on set 1
    expect(screen.getByText('v2 (Draft)')).toBeInTheDocument();

    // Quick action buttons
    expect(screen.getByRole('button', { name: /Open Draft/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Create Draft/i })).toBeInTheDocument();
  });

  it('filters sets by search text', async () => {
    renderHub();

    await screen.findByText('Global Vacuum Base');

    const searchInput = screen.getByPlaceholderText(/Search by name or device/i);
    fireEvent.change(searchInput, { target: { value: 'Hoover' } });

    expect(screen.getByText('Hoover X1 Org Config')).toBeInTheDocument();
    expect(screen.queryByText('Global Vacuum Base')).not.toBeInTheDocument();
  });

  it('filters sets by status', async () => {
    renderHub();

    await screen.findByText('Global Vacuum Base');

    const statusSelect = screen.getByRole('textbox', { name: 'Status' });
    fireEvent.click(statusSelect);
    fireEvent.click(await screen.findByRole('option', { name: 'Has Draft' }));

    expect(screen.getByText('Global Vacuum Base')).toBeInTheDocument();
    expect(screen.queryByText('Hoover X1 Org Config')).not.toBeInTheDocument();
  });

  it('opens new configuration modal, creates set and draft version, and routes to draft editor', async () => {
    vi.mocked(configurationSets.createConfigurationSet).mockResolvedValue({
      data: { id: 99, recordVersion: 0 },
    } as never);
    vi.mocked(configurationSets.createDraftVersion).mockResolvedValue({
      data: { id: 501, versionNumber: 1, recordVersion: 0 },
    } as never);

    const router = renderHub();

    await screen.findByText('Global Vacuum Base');

    fireEvent.click(screen.getByRole('button', { name: /New configuration/i }));

    expect(await screen.findByRole('dialog')).toBeInTheDocument();

    // Select target device type
    const deviceSelect = screen.getByRole('textbox', { name: 'Device type' });
    fireEvent.click(deviceSelect);
    fireEvent.click(await screen.findByRole('option', { name: /Hoover X1/i }));

    // Set custom name
    const nameInput = screen.getByLabelText(/Configuration name/i);
    fireEvent.change(nameInput, { target: { value: 'New Hoover Test Config' } });

    // Ensure auto create draft is checked
    const autoDraftCheckbox = screen.getByLabelText(/Automatically create initial Draft Version #1/i);
    expect(autoDraftCheckbox).toBeChecked();

    // Submit
    fireEvent.click(screen.getByRole('button', { name: 'Create' }));

    await waitFor(() => {
      expect(configurationSets.createConfigurationSet).toHaveBeenCalledWith({
        displayName: 'New Hoover Test Config',
        scopeType: 'GLOBAL',
        deviceTypeId: 101,
      });
      expect(configurationSets.createDraftVersion).toHaveBeenCalledWith(99, {});
    });

    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/configurations/versions/501/edit');
    });
  });
});

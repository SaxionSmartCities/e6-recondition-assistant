import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import type { ConfigurationSetRead, DeviceFamily } from '@api/model';
import { DraftEditor, SetsPage, VersionPage, VersionsPage } from './ConfigurationPages';
import {
  configurationSets,
  configurationVersions,
  sectionDefinitions,
  updateVersionSettings,
} from '../../services/configurations.service';
import { deviceTypesService } from '../../services/device-types.service';
import { deviceFamiliesService } from '../../services/device-families.service';

const role = vi.hoisted(() => ({ administrator: false, supervisor: false }));
window.HTMLElement.prototype.scrollIntoView = vi.fn();
vi.mock('../../context/useAuth', () => ({
  useAuth: () => ({
    user: {
      hasRole: (name: string) =>
        name === 'administrator' ? role.administrator : name === 'supervisor' && role.supervisor,
    },
    initialized: true,
    loading: false,
  }),
}));
vi.mock('../../services/users.service', () => ({
  usersService: {
    whoAmI: vi.fn().mockResolvedValue({ status: 'ACTIVE', organization: { id: 5 } }),
  },
}));
vi.mock('../../services/configurations.service', () => ({
  configurationSets: {
    listConfigurationSets: vi.fn(),
    listConfigurationVersions: vi.fn(),
    createConfigurationSet: vi.fn(),
    createDraftVersion: vi.fn(),
  },
  configurationVersions: {
    getConfigurationVersion: vi.fn(),
    updateSection: vi.fn(),
    createSection: vi.fn(),
    createRule: vi.fn(),
    updateRule: vi.fn(),
  },
  rulesCatalog: {
    listRules: vi.fn().mockResolvedValue({
      data: [
        {
          id: 8,
          ruleKey: 'check',
          displayName: 'Existing check',
          ruleType: 'SAFETY_GATE',
          global: true,
        },
        {
          id: 9,
          ruleKey: 'inspect',
          displayName: 'Inspection rule',
          ruleType: 'INSPECTION_POINT',
          global: true,
        },
        {
          id: 10,
          ruleKey: 'act',
          displayName: 'Action rule',
          ruleType: 'APPROVED_ACTION',
          global: true,
        },
      ],
    }),
  },
  riskManagement: {
    listRiskManagementCharacteristics: vi.fn().mockResolvedValue({
      data: [
        { id: 101, code: 'ELEC_01', characteristic: 'Electrical Shock Hazard' },
      ],
    }),
  },
  sectionDefinitions: vi.fn().mockResolvedValue([
    { key: 'inspection', displayName: 'Inspection', phaseType: 'INSPECTION', organizationId: null },
    { key: 'safety', displayName: 'Safety', phaseType: 'SAFETY_CHECK', organizationId: null },
    { key: 'action', displayName: 'Action', phaseType: 'ACTION', organizationId: null },
  ]),
  updateVersionSettings: vi.fn(),
}));
vi.mock('../../services/device-types.service', () => ({
  deviceTypesService: {
    searchDeviceTypes: vi.fn(),
    getDeviceType: vi.fn().mockResolvedValue({ deviceFamily: { id: 7 } }),
  },
}));
vi.mock('../../services/device-families.service', () => ({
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
      { id: 42, displayName: 'Vacuum', deviceFamily: { id: 7, displayName: 'Appliances' } },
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
});

function show(status: string, sectionKey = 'safety') {
  vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
    data: [{ id: 1, scopeType: 'GLOBAL' }],
  } as never);
  vi.mocked(configurationVersions.getConfigurationVersion).mockResolvedValue({
    data: {
      id: 2,
      configurationSetId: 1,
      versionNumber: 1,
      status,
      sections: [
        {
          id: 3,
          recordVersion: 1,
          sectionDefinitionKey: sectionKey,
          sortOrder: 1,
          required: true,
          overrideMode: 'INHERIT',
          rules: [],
        },
      ],
    },
  } as never);
  const router = createMemoryRouter(
    [{ path: '/configurations/versions/:versionId/edit', element: <DraftEditor /> }],
    { initialEntries: ['/configurations/versions/2/edit'] },
  );
  render(
    <MantineProvider>
      <RouterProvider router={router} />
    </MantineProvider>,
  );
}

describe('version workspace', () => {
  it('lets a supervisor edit their draft but not a linked global rule', async () => {
    role.administrator = false;
    role.supervisor = true;
    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: [{ id: 1, scopeType: 'ORGANIZATION', organizationId: 5 }],
    } as never);
    vi.mocked(configurationVersions.getConfigurationVersion).mockResolvedValue({
      data: {
        id: 2,
        configurationSetId: 1,
        status: 'DRAFT',
        sections: [
          {
            id: 3,
            recordVersion: 1,
            sectionDefinitionKey: 'safety',
            sortOrder: 1,
            required: false,
            overrideMode: 'INHERIT',
            rules: [
              {
                rule: {
                  id: 8,
                  ruleKey: 'global',
                  displayName: 'Shared',
                  ruleType: 'SAFETY_GATE',
                  global: true,
                },
              },
              {
                rule: {
                  id: 9,
                  organizationId: 5,
                  ruleKey: 'own',
                  displayName: 'Owned',
                  ruleType: 'SAFETY_GATE',
                  global: true,
                },
              },
            ],
          },
        ],
      },
    } as never);
    const router = createMemoryRouter(
      [{ path: '/configurations/versions/:versionId/edit', element: <DraftEditor /> }],
      { initialEntries: ['/configurations/versions/2/edit'] },
    );
    render(
      <MantineProvider>
        <RouterProvider router={router} />
      </MantineProvider>,
    );
    const section = await screen.findByRole('button', { name: '1. safety' });
    await waitFor(() => expect(section).toBeEnabled());
    fireEvent.click(section);
    expect(screen.getAllByRole('button', { name: 'Edit rule' })).toHaveLength(1);
    role.supervisor = false;
  });

  it('does not let a supervisor edit another organization draft', async () => {
    role.administrator = false;
    role.supervisor = true;
    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: [{ id: 1, scopeType: 'ORGANIZATION', organizationId: 6 }],
    } as never);
    vi.mocked(configurationVersions.getConfigurationVersion).mockResolvedValue({
      data: {
        id: 2,
        configurationSetId: 1,
        status: 'DRAFT',
        sections: [{ id: 3, sectionDefinitionKey: 'safety', sortOrder: 1, rules: [] }],
      },
    } as never);
    const router = createMemoryRouter(
      [{ path: '/configurations/versions/:versionId/edit', element: <DraftEditor /> }],
      { initialEntries: ['/configurations/versions/2/edit'] },
    );
    render(
      <MantineProvider>
        <RouterProvider router={router} />
      </MantineProvider>,
    );
    expect(await screen.findByRole('button', { name: '1. safety' })).toBeDisabled();
    expect(screen.queryByRole('button', { name: 'Add section' })).not.toBeInTheDocument();
    role.supervisor = false;
  });

  it('keeps unsaved section inputs when switching is rejected', async () => {
    role.administrator = true;
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: [{ id: 1, scopeType: 'GLOBAL' }],
    } as never);
    vi.mocked(configurationVersions.getConfigurationVersion).mockResolvedValue({
      data: {
        id: 2,
        configurationSetId: 1,
        status: 'DRAFT',
        sections: [
          {
            id: 3,
            sectionDefinitionKey: 'safety',
            sortOrder: 1,
            required: false,
            overrideMode: 'INHERIT',
            rules: [],
          },
          {
            id: 4,
            sectionDefinitionKey: 'inspection',
            sortOrder: 2,
            required: false,
            overrideMode: 'INHERIT',
            rules: [],
          },
        ],
      },
    } as never);
    const router = createMemoryRouter(
      [{ path: '/configurations/versions/:versionId/edit', element: <DraftEditor /> }],
      { initialEntries: ['/configurations/versions/2/edit'] },
    );
    render(
      <MantineProvider>
        <RouterProvider router={router} />
      </MantineProvider>,
    );
    fireEvent.click(await screen.findByRole('button', { name: '1. safety' }));
    fireEvent.change(screen.getByLabelText('Order'), { target: { value: '5' } });
    fireEvent.click(screen.getByRole('button', { name: '2. inspection' }));
    expect(confirm).toHaveBeenCalled();
    expect(screen.getByLabelText('Order')).toHaveValue(5);
    vi.restoreAllMocks();
  });
  it('keeps published versions read-only for administrators', async () => {
    role.administrator = true;
    show('PUBLISHED');
    await screen.findByText(/PUBLISHED/);
    expect(screen.queryByRole('button', { name: 'Edit' })).not.toBeInTheDocument();
  });

  it('does not expose draft editing to operators', async () => {
    role.administrator = false;
    show('DRAFT');
    await waitFor(() => expect(screen.getByText(/DRAFT/)).toBeInTheDocument());
    expect(screen.queryByRole('button', { name: 'Edit' })).not.toBeInTheDocument();
  });

  it('creates a section from the authorized catalog', async () => {
    role.administrator = true;
    vi.mocked(configurationVersions.createSection).mockResolvedValue({ data: {} } as never);
    show('DRAFT');
    await waitFor(() => expect(sectionDefinitions).toHaveBeenCalledWith(2));
    fireEvent.click(screen.getByRole('textbox', { name: 'Section definition' }));
    expect(screen.queryByText('Safety')).not.toBeInTheDocument();
    fireEvent.click(await screen.findByText('Inspection'));
    fireEvent.click(screen.getByRole('button', { name: 'Add section' }));
    await waitFor(() =>
      expect(configurationVersions.createSection).toHaveBeenCalledWith(
        2,
        expect.objectContaining({ sectionDefinitionKey: 'inspection', ruleIds: [] }),
      ),
    );
  });

  it('retries linking a created rule without creating it twice', async () => {
    role.administrator = true;
    vi.mocked(configurationVersions.createRule).mockResolvedValue({
      data: { id: 44, recordVersion: 1 },
    } as never);
    vi.mocked(configurationVersions.updateSection)
      .mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValueOnce({ data: {} } as never);
    show('DRAFT');
    fireEvent.click(await screen.findByRole('button', { name: '1. safety' }));
    fireEvent.click(screen.getByRole('button', { name: 'Add rule' }));
    expect(screen.queryByLabelText('Metadata (JSON object)')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Schema version')).not.toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Rule key'), { target: { value: 'r1' } });
    fireEvent.change(screen.getByLabelText('Rule name'), { target: { value: 'Check' } });
    fireEvent.click(screen.getByRole('textbox', { name: 'Hazardous answer' }));
    fireEvent.click(await screen.findByRole('option', { name: 'YES' }));
    fireEvent.click(screen.getByRole('button', { name: 'Save rule' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Retry linking' }));
    await waitFor(() => expect(configurationVersions.updateSection).toHaveBeenCalledTimes(2));
    expect(configurationVersions.createRule).toHaveBeenCalledTimes(1);
    expect(configurationVersions.createRule).toHaveBeenCalledWith(2, {
      ruleKey: 'r1',
      ruleType: 'SAFETY_GATE',
      displayName: 'Check',
      description: '',
      global: true,
      deviceFamilyId: undefined,
      hazardousAnswer: 'YES',
    });
    expect(configurationVersions.updateSection).toHaveBeenLastCalledWith(
      2,
      3,
      expect.objectContaining({ ruleIds: [44], recordVersion: 1 }),
    );
  });

  it('uses the catalog type for new rules and filters existing rules by type', async () => {
    role.administrator = true;
    show('DRAFT', 'inspection');
    fireEvent.click(await screen.findByRole('button', { name: '1. inspection' }));
    fireEvent.click(screen.getByRole('textbox', { name: 'Existing rule' }));
    expect(await screen.findByText('Inspection rule (inspect)')).toBeInTheDocument();
    expect(screen.queryByText('Existing check (check)')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Add rule' }));
    expect(screen.getByRole('textbox', { name: 'Rule type' })).toHaveValue('INSPECTION_POINT');
  });

  it.each([
    ['safety', 'Existing check (check)', 'SAFETY_GATE'],
    ['action', 'Action rule (act)', 'APPROVED_ACTION'],
  ])('maps the %s phase to its rule type', async (section, label, type) => {
    role.administrator = true;
    show('DRAFT', section);
    fireEvent.click(await screen.findByRole('button', { name: `1. ${section}` }));
    fireEvent.click(screen.getByRole('textbox', { name: 'Existing rule' }));
    expect(await screen.findByText(label)).toBeInTheDocument();
    expect(screen.queryByText('Inspection rule (inspect)')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Add rule' }));
    expect(screen.getByRole('textbox', { name: 'Rule type' })).toHaveValue(type);
  });

  it('updates a linked rule without removed fields', async () => {
    role.administrator = true;
    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: [{ id: 1, scopeType: 'GLOBAL' }],
    } as never);
    vi.mocked(configurationVersions.getConfigurationVersion).mockResolvedValue({
      data: {
        id: 2,
        configurationSetId: 1,
        status: 'DRAFT',
        sections: [
          {
            id: 3,
            recordVersion: 1,
            sectionDefinitionKey: 'safety',
            sortOrder: 1,
            required: false,
            overrideMode: 'INHERIT',
            rules: [
              {
                rule: {
                  id: 8,
                  recordVersion: 4,
                  ruleKey: 'check',
                  displayName: 'Check',
                  ruleType: 'SAFETY_GATE',
                  global: true,
                  hazardousAnswer: 'YES',
                },
              },
            ],
          },
        ],
      },
    } as never);
    vi.mocked(configurationVersions.updateRule).mockResolvedValue({ data: {} } as never);
    const router = createMemoryRouter(
      [{ path: '/configurations/versions/:versionId/edit', element: <DraftEditor /> }],
      { initialEntries: ['/configurations/versions/2/edit'] },
    );
    render(
      <MantineProvider>
        <RouterProvider router={router} />
      </MantineProvider>,
    );
    fireEvent.click(await screen.findByRole('button', { name: '1. safety' }));
    fireEvent.click(screen.getByRole('button', { name: 'Edit rule' }));
    expect(screen.queryByLabelText('Metadata (JSON object)')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Schema version')).not.toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Rule name'), { target: { value: 'Updated' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save rule' }));
    await waitFor(() =>
      expect(configurationVersions.updateRule).toHaveBeenCalledWith(2, 8, {
        ruleType: 'SAFETY_GATE',
        displayName: 'Updated',
        description: '',
        global: true,
        deviceFamilyId: undefined,
        hazardousAnswer: 'YES',
        recordVersion: 4,
      }),
    );
  });

  it('links and removes catalog rules before saving the section', async () => {
    role.administrator = true;
    vi.mocked(configurationVersions.updateSection).mockResolvedValue({ data: {} } as never);
    show('DRAFT');
    fireEvent.click(await screen.findByRole('button', { name: '1. safety' }));
    fireEvent.click(screen.getByRole('textbox', { name: 'Existing rule' }));
    fireEvent.click(await screen.findByText('Existing check (check)'));
    expect(screen.queryByText('Inspection rule (inspect)')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Link rule' }));
    expect(screen.getByText('Existing check')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Remove rule' }));
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() =>
      expect(configurationVersions.updateSection).toHaveBeenLastCalledWith(
        2,
        3,
        expect.objectContaining({ ruleIds: [] }),
      ),
    );
  });

  it('requires review after a conflict and preserves inputs', async () => {
    role.administrator = true;
    vi.mocked(configurationVersions.updateSection).mockRejectedValueOnce({
      isAxiosError: true,
      response: { status: 409 },
    });
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    show('DRAFT');
    fireEvent.click(await screen.findByRole('button', { name: '1. safety' }));
    fireEvent.change(screen.getByLabelText('Order'), { target: { value: '5' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    await screen.findByText(/Another change was saved/);
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: 'Reload' }));
    fireEvent.click(
      await screen.findByRole('button', { name: 'Use my inputs with the latest version' }),
    );
    expect(screen.getByLabelText('Order')).toHaveValue(5);
    expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled();
    vi.restoreAllMocks();
  });

  it('warns before navigating away from a modified section', async () => {
    role.administrator = true;
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
    show('DRAFT');
    fireEvent.click(await screen.findByRole('button', { name: '1. safety' }));
    fireEvent.change(screen.getByLabelText('Order'), { target: { value: '5' } });
    fireEvent.click(screen.getByRole('link', { name: 'Back to versions' }));
    expect(confirm).toHaveBeenCalled();
    expect(screen.getByLabelText('Order')).toHaveValue(5);
    vi.restoreAllMocks();
  });

  it('saves section score cutoffs, scrapOnAllScoredRulesFail, and rule weights', async () => {
    role.administrator = true;
    vi.mocked(configurationVersions.updateSection).mockResolvedValue({ data: {} } as never);
    show('DRAFT');
    fireEvent.click(await screen.findByRole('button', { name: '1. safety' }));
    fireEvent.change(screen.getByLabelText('Score lower cutoff'), { target: { value: '2.5' } });
    fireEvent.change(screen.getByLabelText('Score upper cutoff'), { target: { value: '7.0' } });
    fireEvent.click(screen.getByLabelText('Scrap on all scored rules fail'));
    fireEvent.click(screen.getByRole('textbox', { name: 'Existing rule' }));
    fireEvent.click(await screen.findByText('Existing check (check)'));
    fireEvent.click(screen.getByRole('button', { name: 'Link rule' }));
    fireEvent.change(screen.getByPlaceholderText('Score weight'), { target: { value: '1.5' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() =>
      expect(configurationVersions.updateSection).toHaveBeenCalledWith(
        2,
        3,
        expect.objectContaining({
          scoreLowerCutoff: 2.5,
          scoreUpperCutoff: 7.0,
          scrapOnAllScoredRulesFail: true,
          ruleLinks: [{ ruleId: 8, scoreWeight: 1.5 }],
        }),
      ),
    );
  });

  it('resets section score cutoffs when requested', async () => {
    role.administrator = true;
    vi.mocked(configurationVersions.updateSection).mockResolvedValue({ data: {} } as never);
    show('DRAFT');
    fireEvent.click(await screen.findByRole('button', { name: '1. safety' }));
    fireEvent.click(screen.getByLabelText('Reset score cutoffs'));
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() =>
      expect(configurationVersions.updateSection).toHaveBeenCalledWith(
        2,
        3,
        expect.objectContaining({
          resetScoreCutoffs: true,
        }),
      ),
    );
  });

  it('creates a rule with scrapOnFailure, handling instructions, hazardous answer, and risk characteristic', async () => {
    role.administrator = true;
    vi.mocked(configurationVersions.createRule).mockResolvedValue({
      data: { id: 55, recordVersion: 1 },
    } as never);
    vi.mocked(configurationVersions.updateSection).mockResolvedValue({ data: {} } as never);
    show('DRAFT');
    fireEvent.click(await screen.findByRole('button', { name: '1. safety' }));
    fireEvent.click(screen.getByRole('button', { name: 'Add rule' }));
    fireEvent.change(screen.getByLabelText('Rule key'), { target: { value: 'r_safety' } });
    fireEvent.change(screen.getByLabelText('Rule name'), {
      target: { value: 'Battery Leak Check' },
    });
    fireEvent.click(screen.getByLabelText('Scrap directly on failure'));
    fireEvent.change(screen.getByLabelText('Physical handling instructions'), {
      target: { value: 'Wear chemical gloves.' },
    });
    fireEvent.click(screen.getByRole('textbox', { name: 'Hazardous answer' }));
    fireEvent.click(await screen.findByRole('option', { name: 'YES' }));
    fireEvent.click(screen.getByRole('textbox', { name: 'Safety priority' }));
    fireEvent.click(await screen.findByRole('option', { name: 'URGENT' }));
    fireEvent.click(screen.getByRole('textbox', { name: 'Risk characteristic' }));
    fireEvent.click(await screen.findByRole('option', { name: 'Electrical Shock Hazard (ELEC_01)' }));
    expect(screen.queryByLabelText('Photo required')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Fixable')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Save rule' }));
    await waitFor(() =>
      expect(configurationVersions.createRule).toHaveBeenCalledWith(
        2,
        expect.objectContaining({
          ruleKey: 'r_safety',
          displayName: 'Battery Leak Check',
          ruleType: 'SAFETY_GATE',
          scrapOnFailure: true,
          handlingInstructions: 'Wear chemical gloves.',
          hazardousAnswer: 'YES',
          safetyPriority: 'URGENT',
          riskCharacteristicId: 101,
        }),
      ),
    );
  });

  it('creates an inspection point rule with photo required, fixable, and corrective action', async () => {
    role.administrator = true;
    vi.mocked(configurationVersions.createRule).mockResolvedValue({
      data: { id: 56, recordVersion: 1 },
    } as never);
    vi.mocked(configurationVersions.updateSection).mockResolvedValue({ data: {} } as never);
    show('DRAFT');
    fireEvent.click(await screen.findByRole('button', { name: '1. safety' }));
    fireEvent.click(screen.getByRole('button', { name: 'Add rule' }));
    fireEvent.change(screen.getByLabelText('Rule key'), { target: { value: 'r_defect' } });
    fireEvent.change(screen.getByLabelText('Rule name'), {
      target: { value: 'Casing Inspection' },
    });
    fireEvent.click(screen.getByRole('textbox', { name: 'Rule type' }));
    fireEvent.click(await screen.findByRole('option', { name: 'INSPECTION_POINT' }));
    expect(screen.queryByRole('textbox', { name: 'Hazardous answer' })).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Scrap directly on failure')).not.toBeInTheDocument();
    fireEvent.click(screen.getByLabelText('Photo required'));
    fireEvent.click(screen.getByLabelText('Fixable'));
    fireEvent.change(screen.getByLabelText('Corrective action'), {
      target: { value: 'Replace housing shell' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Save rule' }));
    await waitFor(() =>
      expect(configurationVersions.createRule).toHaveBeenCalledWith(
        2,
        expect.objectContaining({
          ruleKey: 'r_defect',
          displayName: 'Casing Inspection',
          ruleType: 'INSPECTION_POINT',
          photoRequired: true,
          fixable: true,
          correctiveAction: 'Replace housing shell',
        }),
      ),
    );
  });

  it('loads family draft without device type and toggles familyOnlyStart setting', async () => {
    role.administrator = false;
    role.supervisor = true;
    vi.mocked(deviceFamiliesService.getDeviceFamily).mockResolvedValue({
      id: 7,
      displayName: 'Appliances',
    });
    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: [
        {
          id: 10,
          displayName: 'Family Base',
          scopeType: 'ORGANIZATION',
          organizationId: 5,
          deviceFamilyId: 7,
        },
      ],
    } as never);
    vi.mocked(configurationVersions.getConfigurationVersion).mockResolvedValue({
      data: {
        id: 20,
        configurationSetId: 10,
        versionNumber: 1,
        status: 'DRAFT',
        recordVersion: 3,
        familyOnlyStart: true,
        sections: [
          {
            id: 30,
            recordVersion: 1,
            sectionDefinitionKey: 'safety',
            sortOrder: 1,
            required: true,
            overrideMode: 'REPLACE',
            rules: [],
          },
        ],
      },
    } as never);
    vi.mocked(updateVersionSettings).mockResolvedValue({} as never);

    const router = createMemoryRouter(
      [{ path: '/configurations/versions/:versionId/edit', element: <DraftEditor /> }],
      { initialEntries: ['/configurations/versions/20/edit'] },
    );
    render(
      <MantineProvider>
        <RouterProvider router={router} />
      </MantineProvider>,
    );

    expect(await screen.findByRole('button', { name: '1. safety' })).toBeInTheDocument();
    expect(deviceFamiliesService.getDeviceFamily).toHaveBeenCalledWith(7);
    expect(screen.getByText('Family configuration')).toBeInTheDocument();

    const checkbox = screen.getByLabelText('Allow starting jobs with family configuration only');
    expect(checkbox).toBeChecked();
    fireEvent.click(checkbox);
    await waitFor(() =>
      expect(updateVersionSettings).toHaveBeenCalledWith(20, {
        recordVersion: 3,
        familyOnlyStart: false,
      }),
    );

    fireEvent.click(screen.getByRole('button', { name: '1. safety' }));
    expect(screen.getByText('Base section')).toBeInTheDocument();
    expect(screen.queryByRole('textbox', { name: 'Override mode' })).not.toBeInTheDocument();

    role.supervisor = false;
  });

  it('toggles typeUsesFamily setting on device type drafts', async () => {
    role.administrator = false;
    role.supervisor = true;
    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: [
        {
          id: 1,
          displayName: 'Vacuum Type Set',
          scopeType: 'ORGANIZATION',
          organizationId: 5,
          deviceTypeId: 42,
        },
      ],
    } as never);
    vi.mocked(configurationVersions.getConfigurationVersion).mockResolvedValue({
      data: {
        id: 2,
        configurationSetId: 1,
        versionNumber: 1,
        status: 'DRAFT',
        recordVersion: 2,
        typeUsesFamily: true,
        sections: [
          {
            id: 3,
            recordVersion: 1,
            sectionDefinitionKey: 'safety',
            sortOrder: 1,
            required: true,
            overrideMode: 'REPLACE',
            rules: [],
          },
        ],
      },
    } as never);
    vi.mocked(updateVersionSettings).mockResolvedValue({} as never);

    const router = createMemoryRouter(
      [{ path: '/configurations/versions/:versionId/edit', element: <DraftEditor /> }],
      { initialEntries: ['/configurations/versions/2/edit'] },
    );
    render(
      <MantineProvider>
        <RouterProvider router={router} />
      </MantineProvider>,
    );

    const checkbox = await screen.findByLabelText('Inherit rules from device family configuration');
    expect(checkbox).toBeChecked();
    fireEvent.click(checkbox);
    await waitFor(() =>
      expect(updateVersionSettings).toHaveBeenCalledWith(2, {
        recordVersion: 2,
        typeUsesFamily: false,
      }),
    );

    role.supervisor = false;
  });
});

describe('version inspection', () => {
  function inspect(
    status = 'DRAFT',
    scope = 'GLOBAL',
    url = '/configurations/versions/2?section=4&other=keep',
  ) {
    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: [{ id: 1, displayName: 'Vacuum configuration', scopeType: scope, deviceTypeId: 42 }],
    } as never);
    vi.mocked(configurationSets.listConfigurationVersions).mockResolvedValue({
      data: [{ id: 2, versionNumber: 7, status }],
    } as never);
    vi.mocked(configurationVersions.getConfigurationVersion).mockResolvedValue({
      data: {
        id: 2,
        configurationSetId: 1,
        versionNumber: 7,
        status,
        sections: [
          {
            id: 3,
            sectionDefinitionKey: 'safety',
            sortOrder: 1,
            required: true,
            overrideMode: 'INHERIT',
            rules: [],
          },
          {
            id: 4,
            sectionDefinitionKey: 'inspection',
            sortOrder: 2,
            required: false,
            overrideMode: 'REPLACE',
            rules: [
              {
                rule: {
                  id: 9,
                  displayName: 'Inspect cable',
                  ruleKey: 'cable',
                  ruleType: 'INSPECTION_POINT',
                },
              },
            ],
          },
        ],
      },
    } as never);
    const router = createMemoryRouter(
      [
        { path: '/configurations/versions/:versionId', element: <VersionPage /> },
        { path: '/configurations/sets/:setId', element: <VersionsPage /> },
        { path: '/configurations/versions/:versionId/edit', element: <DraftEditor /> },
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

  it('restores a deep-linked section and browser back while preserving other parameters', async () => {
    role.administrator = true;
    const router = inspect();
    expect(await screen.findByText('Inspect cable (cable)')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Vacuum configuration' })).toHaveAttribute(
      'href',
      '/configurations/sets/1?section=4&other=keep',
    );
    expect(screen.getByRole('link', { name: 'Draft editor' })).toHaveAttribute(
      'href',
      '/configurations/versions/2/edit?section=4&other=keep',
    );
    expect(screen.queryByRole('button', { name: 'Edit' })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: '1. safety' }));
    expect(await screen.findByText('No rules in this section.')).toBeInTheDocument();
    expect(router.state.location.search).toContain('other=keep');
    await act(async () => {
      await router.navigate(-1);
    });
    expect(await screen.findByText('Inspect cable (cable)')).toBeInTheDocument();
  });

  it.each([
    ['PUBLISHED', 'GLOBAL', true],
    ['DRAFT', 'GLOBAL', false],
    ['DRAFT', 'SITE', true],
  ])(
    'does not offer editing for status %s scope %s administrator %s',
    async (status, scope, admin) => {
      role.administrator = admin;
      inspect(status, scope);
      await screen.findByText('Inspect cable (cable)');
      expect(screen.queryByRole('link', { name: 'Draft editor' })).not.toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Add section' })).not.toBeInTheDocument();
    },
  );

  it('shows data-derived breadcrumbs and version statuses on a direct set link', async () => {
    role.administrator = false;
    inspect('PUBLISHED', 'GLOBAL', '/configurations/sets/1?deviceType=42');
    expect(
      await screen.findByRole('heading', { name: 'Vacuum configuration' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Configurations' })).toHaveAttribute(
      'href',
      '/configurations?deviceType=42',
    );
    expect(screen.getByRole('link', { name: '#7' })).toHaveAttribute(
      'href',
      '/configurations/versions/2?deviceType=42',
    );
    expect(screen.getByText('PUBLISHED')).toBeInTheDocument();
  });

  it('displays status instructions, section score cutoffs, and rule details', async () => {
    role.administrator = false;
    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: [{ id: 1, displayName: 'Vacuum configuration', scopeType: 'GLOBAL', deviceTypeId: 42 }],
    } as never);
    vi.mocked(configurationVersions.getConfigurationVersion).mockResolvedValue({
      data: {
        id: 2,
        configurationSetId: 1,
        versionNumber: 3,
        status: 'PUBLISHED',
        metadata: {
          statusInstructions: {
            ON_HOLD: 'Hold instruction text',
            ESCALATED: 'Escalation review instruction',
          },
        },
        sections: [
          {
            id: 3,
            sectionDefinitionKey: 'inspection',
            sortOrder: 1,
            required: true,
            overrideMode: 'REPLACE',
            scoreLowerCutoff: 3.0,
            scoreUpperCutoff: 8.0,
            scrapOnAllScoredRulesFail: true,
            rules: [
              {
                scoreWeight: 2.0,
                rule: {
                  id: 8,
                  ruleKey: 'cable',
                  displayName: 'Cable check',
                  ruleType: 'INSPECTION_POINT',
                  scrapOnFailure: true,
                  handlingInstructions: 'Unplug and tag device.',
                  photoRequired: true,
                  fixable: true,
                  correctiveAction: 'Replace cord',
                },
              },
            ],
          },
        ],
      },
    } as never);
    const router = createMemoryRouter(
      [{ path: '/configurations/versions/:versionId', element: <VersionPage /> }],
      { initialEntries: ['/configurations/versions/2?section=3'] },
    );
    render(
      <MantineProvider>
        <RouterProvider router={router} />
      </MantineProvider>,
    );
    expect(await screen.findByText('Status instructions')).toBeInTheDocument();
    expect(screen.getByText('Hold instruction text')).toBeInTheDocument();
    expect(screen.getByText('Escalation review instruction')).toBeInTheDocument();
    expect(screen.getByText('Score cutoffs: 3 – 8')).toBeInTheDocument();
    expect(screen.getByText('Scrap on all scored rules fail: Yes')).toBeInTheDocument();
    expect(screen.getByText(/Weight: 2/)).toBeInTheDocument();
    expect(screen.getByText(/Unplug and tag device\./)).toBeInTheDocument();
    expect(screen.getByText(/Replace cord/)).toBeInTheDocument();
  });

  it('displays family badge and familyOnlyStart setting on family version inspection', async () => {
    role.administrator = false;
    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: [
        {
          id: 10,
          displayName: 'Family baseline',
          scopeType: 'ORGANIZATION',
          organizationId: 5,
          deviceFamilyId: 7,
        },
      ],
    } as never);
    vi.mocked(configurationVersions.getConfigurationVersion).mockResolvedValue({
      data: {
        id: 20,
        configurationSetId: 10,
        versionNumber: 1,
        status: 'PUBLISHED',
        familyOnlyStart: true,
        sections: [],
      },
    } as never);
    const router = createMemoryRouter(
      [{ path: '/configurations/versions/:versionId', element: <VersionPage /> }],
      { initialEntries: ['/configurations/versions/20'] },
    );
    render(
      <MantineProvider>
        <RouterProvider router={router} />
      </MantineProvider>,
    );

    expect(await screen.findByText('Family configuration')).toBeInTheDocument();
    expect(
      screen.getByText('Allow starting jobs with family configuration only:'),
    ).toBeInTheDocument();
    expect(screen.getByText('Yes')).toBeInTheDocument();
  });

  it('creates draft with configured status instructions', async () => {
    role.administrator = true;
    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: [{ id: 1, displayName: 'Vacuum set', scopeType: 'GLOBAL', deviceTypeId: 42 }],
    } as never);
    vi.mocked(configurationSets.listConfigurationVersions).mockResolvedValue({
      data: [{ id: 10, versionNumber: 1, status: 'PUBLISHED' }],
    } as never);
    vi.mocked(configurationSets.createDraftVersion).mockResolvedValue({
      data: { id: 11, versionNumber: 2 },
    } as never);
    const router = createMemoryRouter(
      [
        { path: '/configurations/sets/:setId', element: <VersionsPage /> },
        { path: '/configurations/versions/:versionId', element: <div>Version page</div> },
      ],
      { initialEntries: ['/configurations/sets/1'] },
    );
    render(
      <MantineProvider>
        <RouterProvider router={router} />
      </MantineProvider>,
    );
    expect(await screen.findByRole('heading', { name: 'Vacuum set' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Status instructions/ }));
    fireEvent.change(screen.getByLabelText('Instruction for ON_HOLD'), {
      target: { value: 'Supervisor hold guidance' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Create draft' }));
    await waitFor(() =>
      expect(configurationSets.createDraftVersion).toHaveBeenCalledWith(1, {
        statusInstructions: { ON_HOLD: 'Supervisor hold guidance' },
      }),
    );
  });
});

import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { DraftEditor } from './DraftEditor';
import type { ConfigurationRuleRead } from '@api/model';
import {
  configurationSets,
  configurationVersions,
  sectionDefinitions,
  updateVersionSettings,
} from '../../../../services/configurations.service';
import { deviceFamiliesService } from '../../../../services/device-families.service';

const role = vi.hoisted(() => ({ administrator: false, supervisor: false }));
window.HTMLElement.prototype.scrollIntoView = vi.fn();
vi.mock('../../../../context/useAuth', () => ({
  useAuth: () => ({
    user: {
      hasRole: (name: string) =>
        name === 'administrator' ? role.administrator : name === 'supervisor' && role.supervisor,
    },
    initialized: true,
    loading: false,
  }),
}));
vi.mock('../../../../services/users.service', () => ({
  usersService: {
    whoAmI: vi.fn().mockResolvedValue({ status: 'ACTIVE', organization: { id: 5 } }),
  },
}));
vi.mock('../../../../services/configurations.service', () => ({
  configurationSets: {
    listConfigurationSets: vi.fn(),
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
        },
        {
          id: 9,
          ruleKey: 'inspect',
          displayName: 'Inspection rule',
          ruleType: 'INSPECTION_POINT',
        },
        {
          id: 10,
          ruleKey: 'act',
          displayName: 'Action rule',
          ruleType: 'APPROVED_ACTION',
        },
      ],
    }),
  },
  riskManagement: {
    listRiskManagementCharacteristics: vi.fn().mockResolvedValue({
      data: [{ id: 101, code: 'ELEC_01', characteristic: 'Electrical Shock Hazard' }],
    }),
  },
  sectionDefinitions: vi.fn().mockResolvedValue([
    { key: 'inspection', displayName: 'Inspection', phaseType: 'INSPECTION', organizationId: null },
    { key: 'safety', displayName: 'Safety', phaseType: 'SAFETY_CHECK', organizationId: null },
    { key: 'action', displayName: 'Action', phaseType: 'ACTION', organizationId: null },
  ]),
  updateVersionSettings: vi.fn(),
}));
vi.mock('../../../../services/device-types.service', () => ({
  deviceTypesService: {
    getDeviceType: vi.fn().mockResolvedValue({ deviceFamilyId: 7 }),
  },
}));
vi.mock('../../../../services/device-families.service', () => ({
  deviceFamiliesService: { searchDeviceFamilies: vi.fn(), getDeviceFamily: vi.fn() },
}));

function show(
  status: string,
  sectionKey = 'safety',
  initialRules: Array<{ rule: Partial<ConfigurationRuleRead>; scoreWeight?: number }> = [],
) {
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
          rules: initialRules,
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
                },
              },
              {
                rule: {
                  id: 9,
                  organizationId: 5,
                  ruleKey: 'own',
                  displayName: 'Owned',
                  ruleType: 'SAFETY_GATE',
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
      prompt: '',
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
        prompt: '',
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

  it('moves rules up and down in section inspector table', async () => {
    role.administrator = true;
    vi.mocked(configurationVersions.updateSection).mockResolvedValue({ data: {} } as never);
    show('DRAFT', 'safety', [
      { rule: { id: 7, ruleKey: 'first', displayName: 'First rule', ruleType: 'SAFETY_GATE' } },
      { rule: { id: 8, ruleKey: 'second', displayName: 'Second rule', ruleType: 'SAFETY_GATE' } },
    ]);
    fireEvent.click(await screen.findByRole('button', { name: '1. safety' }));

    const table = screen.getByRole('table');
    const upButtons = within(table).getAllByRole('button', { name: 'Move up' });
    const downButtons = within(table).getAllByRole('button', { name: 'Move down' });
    expect(upButtons).toHaveLength(2);
    expect(downButtons).toHaveLength(2);
    expect(upButtons[0]).toBeDisabled();
    expect(downButtons[0]).toBeEnabled();
    expect(upButtons[1]).toBeEnabled();
    expect(downButtons[1]).toBeDisabled();

    // Move first rule down
    fireEvent.click(downButtons[0]);
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() =>
      expect(configurationVersions.updateSection).toHaveBeenCalledWith(
        2,
        3,
        expect.objectContaining({ ruleIds: [8, 7] }),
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
    fireEvent.click(
      await screen.findByRole('option', { name: 'Electrical Shock Hazard (ELEC_01)' }),
    );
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

  it('renders breadcrumbs and opens publication review modal when review button clicked', async () => {
    role.administrator = true;
    show('DRAFT');
    expect(await screen.findByRole('link', { name: 'Configurations' })).toHaveAttribute(
      'href',
      '/configurations',
    );
    const reviewBtn = screen.getByRole('button', { name: 'Review Impact & Publish' });
    expect(reviewBtn).toBeInTheDocument();
    fireEvent.click(reviewBtn);
    expect(await screen.findByRole('dialog')).toBeInTheDocument();
  });

  it('renders two-panel master-detail builder with sections tree and contextual inspectors', async () => {
    role.administrator = true;
    show('DRAFT');
    // Initially shows placeholder inspector
    expect(await screen.findByText('Configuration Inspector')).toBeInTheDocument();
    expect(
      screen.getByText(
        'Select a section or rule from the tree on the left to view and edit its details.',
      ),
    ).toBeInTheDocument();

    // Clicking section button opens Section Inspector
    fireEvent.click(screen.getByRole('button', { name: '1. safety' }));
    expect(await screen.findByText('Section Inspector: 1. safety')).toBeInTheDocument();
    expect(screen.getByLabelText('Order')).toHaveValue(1);

    // Clicking Add rule opens Rule Inspector
    fireEvent.click(screen.getByRole('button', { name: 'Add rule' }));
    expect(await screen.findByText('Rule type')).toBeInTheDocument();
    expect(screen.getByLabelText('Rule name')).toBeInTheDocument();

    // Clicking Back to Section returns to Section Inspector
    fireEvent.click(screen.getByRole('button', { name: 'Back to Section' }));
    expect(await screen.findByText('Section Inspector: 1. safety')).toBeInTheDocument();
  });

  it('opens LinkCatalogRuleModal and allows linking rule from catalog', async () => {
    role.administrator = true;
    show('DRAFT');
    expect(await screen.findByRole('button', { name: '1. safety' })).toBeInTheDocument();

    // Click Link from Catalog on the tree node
    const linkCatalogBtn = screen.getByRole('button', { name: 'Link from Catalog' });
    fireEvent.click(linkCatalogBtn);

    // Modal opens
    const modal = await screen.findByRole('dialog');
    expect(within(modal).getByText('Link Rule from Catalog')).toBeInTheDocument();
    expect(
      within(modal).getByPlaceholderText('Search rules by name, key, or prompt...'),
    ).toBeInTheDocument();

    // Existing check rule from catalog is available to link
    expect(within(modal).getByText('Existing check')).toBeInTheDocument();
    const linkBtn = within(modal).getByRole('button', { name: 'Link rule' });
    fireEvent.click(linkBtn);
    expect(within(modal).getByText('Already linked')).toBeInTheDocument();

    // Click close
    fireEvent.click(within(modal).getByRole('button', { name: 'Close' }));
    await waitFor(() => {
      expect(screen.queryByText('Link Rule from Catalog')).not.toBeInTheDocument();
    });
  });

  it('opens styled modal when cancelling rule edits with unsaved changes and allows keeping or discarding', async () => {
    role.administrator = true;
    show('DRAFT');
    expect(await screen.findByRole('button', { name: '1. safety' })).toBeInTheDocument();

    // Open Rule Inspector
    fireEvent.click(screen.getByRole('button', { name: 'Add rule' }));
    expect(await screen.findByText('Rule type')).toBeInTheDocument();

    // When clean, clicking Cancel immediately returns to Section Inspector without modal
    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(await screen.findByText('Section Inspector: 1. safety')).toBeInTheDocument();

    // Re-open Rule Inspector and make changes
    fireEvent.click(screen.getByRole('button', { name: 'Add rule' }));
    expect(await screen.findByText('Rule type')).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Rule name'), { target: { value: 'Dirty Rule' } });

    // Click Cancel while dirty -> styled Mantine Modal opens
    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    const modal = await screen.findByRole('dialog');
    expect(within(modal).getByText('Discard Unsaved Changes?')).toBeInTheDocument();
    expect(
      within(modal).getByText(
        'You have unsaved changes in this rule. Are you sure you want to discard them? Any modifications will be lost.',
      ),
    ).toBeInTheDocument();

    // Click Keep editing -> modal closes and rule inputs remain intact
    fireEvent.click(within(modal).getByRole('button', { name: 'Keep editing' }));
    await waitFor(() => {
      expect(screen.queryByText('Discard Unsaved Changes?')).not.toBeInTheDocument();
    });
    expect(screen.getByLabelText('Rule name')).toHaveValue('Dirty Rule');

    // Click Cancel again and click Discard changes
    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    const discardModal = await screen.findByRole('dialog');
    fireEvent.click(within(discardModal).getByRole('button', { name: 'Discard changes' }));

    // Rule inspector closes and returns to Section Inspector
    expect(await screen.findByText('Section Inspector: 1. safety')).toBeInTheDocument();
  });

  it('opens styled modal when cancelling section edits with unsaved changes', async () => {
    role.administrator = true;
    show('DRAFT');
    fireEvent.click(await screen.findByRole('button', { name: '1. safety' }));
    expect(await screen.findByText('Section Inspector: 1. safety')).toBeInTheDocument();

    // Modify order to mark dirty
    fireEvent.change(screen.getByLabelText('Order'), { target: { value: '99' } });

    // Click Cancel -> styled modal opens with section message
    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    const modal = await screen.findByRole('dialog');
    expect(within(modal).getByText('Discard Unsaved Changes?')).toBeInTheDocument();
    expect(
      within(modal).getByText(
        'You have unsaved changes in this section. Are you sure you want to discard them? Any modifications will be lost.',
      ),
    ).toBeInTheDocument();

    // Discard section changes
    fireEvent.click(within(modal).getByRole('button', { name: 'Discard changes' }));
    await waitFor(() => {
      expect(screen.queryByText('Section Inspector: 1. safety')).not.toBeInTheDocument();
    });
    expect(screen.getByText('Configuration Inspector')).toBeInTheDocument();
  });
});

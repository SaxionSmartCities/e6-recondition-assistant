import { beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { theme } from '../../theme/theme';
import RulesPage from './RulesPage';
import { rulesCatalog } from '../../services/configurations.service';

vi.mock('../../context/useAuth', () => ({ useAuth: () => ({ user: {}, initialized: true, loading: false }) }));
vi.mock('../../services/device-families.service', () => ({
  deviceFamiliesService: {
    searchDeviceFamilies: vi.fn().mockResolvedValue([{ id: 7, displayName: 'Appliances' }]),
    getDeviceFamily: vi.fn(),
  },
}));
vi.mock('../../services/configurations.service', () => ({
  rulesCatalog: { listRules: vi.fn(), deleteRule: vi.fn() },
  riskManagement: {
    listRiskManagementCharacteristics: vi.fn().mockResolvedValue({
      data: [{ id: 101, code: 'ELEC_01', characteristic: 'Electrical Shock Hazard' }],
    }),
  },
}));

const rules = [
  {
    id: 8,
    recordVersion: 3,
    ruleKey: 'safety',
    displayName: 'Safety check',
    ruleType: 'SAFETY_GATE',
    organizationId: 5,
    deviceFamilyId: 7,
    prompt: 'Check first',
    riskCharacteristicId: 101,
    scrapOnFailure: true,
    handlingInstructions: 'Quarantine immediately.',
    hazardousAnswer: 'YES',
    safetyPriority: 'URGENT',
  },
  {
    id: 9,
    recordVersion: 1,
    ruleKey: 'inspect',
    displayName: 'Inspection',
    ruleType: 'INSPECTION_POINT',
    organizationId: 5,
    deviceFamilyId: 7,
    prompt: 'Inspect carefully',
    photoRequired: true,
    fixable: true,
    correctiveAction: 'Replace thermal fuse',
    handlingInstructions: 'Handle with care.',
  },
  {
    id: 10,
    recordVersion: 2,
    ruleKey: 'action',
    displayName: 'Approved action check',
    ruleType: 'APPROVED_ACTION',
    organizationId: 5,
    deviceFamilyId: 7,
    prompt: 'Perform action',
    handlingInstructions: 'Standard action procedure.',
  },
];

function show(url = '/configurations/rules') {
  const router = createMemoryRouter([{ path: '/configurations/rules', element: <RulesPage /> }], { initialEntries: [url] });
  render(<MantineProvider theme={theme}><RouterProvider router={router} /></MantineProvider>);
  return router;
}

describe('rules catalog', () => {
  beforeEach(() => {
    vi.mocked(rulesCatalog.listRules).mockReset();
    vi.mocked(rulesCatalog.deleteRule).mockReset();
  });

  it('restores URL filters and tab selection, displays rule attributes in table and preserves unrelated parameters', async () => {
    vi.mocked(rulesCatalog.listRules).mockResolvedValue({ data: rules } as never);
    const router = show('/configurations/rules?search=safety&scope=ORGANIZATION&organization=5&family=7&type=SAFETY_GATE&rule=8&other=keep');
    expect(await screen.findByText('Safety check')).toBeInTheDocument();
    expect(rulesCatalog.listRules).toHaveBeenCalledWith(undefined, undefined, undefined, undefined, false);
    expect(screen.queryByLabelText('Scope')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Organization ID')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Device family ID')).not.toBeInTheDocument();
    expect(screen.queryByRole('columnheader', { name: 'Rule key' })).not.toBeInTheDocument();
    expect(screen.queryByRole('columnheader', { name: 'Rule type' })).not.toBeInTheDocument();
    expect(screen.queryByRole('columnheader', { name: 'Ownership' })).not.toBeInTheDocument();
    expect(screen.queryByRole('columnheader', { name: 'Organization' })).not.toBeInTheDocument();
    expect(screen.getByRole('columnheader', { name: 'Prompt' })).toBeInTheDocument();
    expect(screen.getByText('Check first')).toBeInTheDocument();
    expect(screen.getByText('Appliances')).toBeInTheDocument();
    fireEvent.mouseEnter(screen.getByText('Appliances'));
    expect(await screen.findByText('7')).toBeInTheDocument();
    fireEvent.mouseEnter(screen.getByText('Safety check'));
    expect(await screen.findByText('safety')).toBeInTheDocument();
    expect(screen.getByText('Electrical Shock Hazard')).toBeInTheDocument();
    expect(screen.getByText('Quarantine immediately.')).toBeInTheDocument();
    expect(screen.getByText('YES')).toBeInTheDocument();
    expect(screen.getByText('URGENT')).toBeInTheDocument();
    expect(screen.queryByText(/Schema version:/)).not.toBeInTheDocument();
    expect(screen.queryByText(/Metadata/)).not.toBeInTheDocument();
    expect(screen.queryByText('Inspection')).not.toBeInTheDocument();

    // Clear search and switch to Inspection Point tab
    fireEvent.change(screen.getByLabelText('Search rules'), { target: { value: '' } });
    fireEvent.click(screen.getByRole('tab', { name: /Inspection Point/i }));
    expect(router.state.location.search).toContain('type=INSPECTION_POINT');
    expect(router.state.location.search).toContain('other=keep');
    expect(await screen.findByText('Inspection')).toBeInTheDocument();
    expect(screen.getByText('Replace thermal fuse')).toBeInTheDocument();
    expect(screen.getByText('Handle with care.')).toBeInTheDocument();
    expect(screen.queryByRole('link')).not.toBeInTheDocument();
  });

  it('does not render scope, organization ID, or device family ID inputs', async () => {
    vi.mocked(rulesCatalog.listRules).mockResolvedValue({ data: rules } as never);
    const router = show('/configurations/rules?other=keep');
    await screen.findByText('Safety check');
    expect(screen.getByLabelText('Search rules')).toBeInTheDocument();
    expect(screen.queryByLabelText('Scope')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Organization ID')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Device family ID')).not.toBeInTheDocument();
    expect(router.state.location.search).toContain('other=keep');
  });

  it('shows loading, failure, retry and empty results', async () => {
    let reject!: (error: Error) => void;
    vi.mocked(rulesCatalog.listRules).mockImplementationOnce(() => new Promise((_resolve, fail) => { reject = fail; }));
    vi.mocked(rulesCatalog.listRules).mockResolvedValueOnce({ data: [] } as never);
    show();
    expect(screen.getByRole('status')).toHaveTextContent('Please wait');
    reject(new Error('offline'));
    expect(await screen.findByRole('alert')).toHaveTextContent('Request failed');
    fireEvent.click(screen.getByRole('button', { name: 'Reload' }));
    expect(await screen.findByText('No rules found.')).toBeInTheDocument();
  });

  it('debounces search by 250ms and requires at least 2 characters before filtering', async () => {
    vi.mocked(rulesCatalog.listRules).mockResolvedValue({ data: rules } as never);
    show('/configurations/rules');
    await screen.findByText('Safety check');

    const searchInput = screen.getByLabelText('Search rules');

    // 1 character should not filter
    act(() => {
      fireEvent.change(searchInput, { target: { value: 's' } });
    });
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 350));
    });
    expect(screen.getByText('Safety check')).toBeInTheDocument();

    // 2 or more characters should filter after debounce
    fireEvent.change(searchInput, { target: { value: 'nonexistent' } });
    await waitFor(
      () => {
        expect(screen.queryByText('Safety check')).not.toBeInTheDocument();
        expect(screen.getByText('No rules found.')).toBeInTheDocument();
      },
      { timeout: 3000 },
    );
  });

  it('orders the rules on each tab alphabetically on display name ascending', async () => {
    const unorderedRules = [
      { id: 1, ruleKey: 'z', displayName: 'Zebra safety', ruleType: 'SAFETY_GATE' },
      { id: 2, ruleKey: 'a', displayName: 'Alpha safety', ruleType: 'SAFETY_GATE' },
      { id: 3, ruleKey: 'b', displayName: 'Beta safety', ruleType: 'SAFETY_GATE' },
      { id: 4, ruleKey: 'zi', displayName: 'Zebra inspect', ruleType: 'INSPECTION_POINT' },
      { id: 5, ruleKey: 'ai', displayName: 'Alpha inspect', ruleType: 'INSPECTION_POINT' },
    ];
    vi.mocked(rulesCatalog.listRules).mockResolvedValue({ data: unorderedRules } as never);
    show('/configurations/rules');
    await screen.findByText('Alpha safety');
    const safetyRows = screen.getAllByRole('row');
    const textContents = safetyRows.map((r) => r.textContent);
    const alphaIndex = textContents.findIndex((t) => t?.includes('Alpha safety'));
    const betaIndex = textContents.findIndex((t) => t?.includes('Beta safety'));
    const zebraIndex = textContents.findIndex((t) => t?.includes('Zebra safety'));
    expect(alphaIndex).toBeLessThan(betaIndex);
    expect(betaIndex).toBeLessThan(zebraIndex);

    // Switch to Inspection Point tab
    fireEvent.click(screen.getByRole('tab', { name: /Inspection Point/i }));
    await screen.findByText('Alpha inspect');
    const inspectRows = screen.getAllByRole('row');
    const inspectTexts = inspectRows.map((r) => r.textContent);
    const alphaInspectIndex = inspectTexts.findIndex((t) => t?.includes('Alpha inspect'));
    const zebraInspectIndex = inspectTexts.findIndex((t) => t?.includes('Zebra inspect'));
    expect(alphaInspectIndex).toBeLessThan(zebraInspectIndex);
  });

  it('toggles retired rules and displays retired badge', async () => {
    const retiredRules = [
      { id: 11, ruleKey: 'ret1', displayName: 'Old retired rule', ruleType: 'SAFETY_GATE', retired: true },
    ];
    vi.mocked(rulesCatalog.listRules).mockResolvedValue({ data: retiredRules } as never);
    const router = show('/configurations/rules');
    await screen.findByText('Old retired rule');
    expect(screen.getByText('Retired')).toBeInTheDocument();

    const switchInput = screen.getByLabelText('Show retired rules');
    fireEvent.click(switchInput);
    expect(router.state.location.search).toContain('retired=true');
    await waitFor(() => {
      expect(rulesCatalog.listRules).toHaveBeenCalledWith(undefined, undefined, undefined, undefined, true);
    });
  });

  it('opens confirmation modal and deletes rule on confirm', async () => {
    vi.mocked(rulesCatalog.listRules).mockResolvedValue({ data: rules } as never);
    vi.mocked(rulesCatalog.deleteRule).mockResolvedValue({} as never);
    show('/configurations/rules');
    await screen.findByText('Safety check');

    const removeButtons = screen.getAllByRole('button', { name: 'Remove rule' });
    fireEvent.click(removeButtons[0]);

    expect(await screen.findByText('Remove Rule')).toBeInTheDocument();
    expect(screen.getByText(/Are you sure you want to remove rule "Safety check"/)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Delete' }));
    await waitFor(() => {
      expect(rulesCatalog.deleteRule).toHaveBeenCalledWith(8);
    });
  });
});

import { beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import RulesPage from './RulesPage';
import { rulesCatalog } from '../../services/configurations.service';

vi.mock('../../context/useAuth', () => ({ useAuth: () => ({ user: {}, initialized: true, loading: false }) }));
vi.mock('../../services/configurations.service', () => ({
  rulesCatalog: { listRules: vi.fn() },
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
    global: true,
    organizationId: 5,
    deviceFamilyId: 7,
    description: 'Check first',
    riskCharacteristicId: 101,
    scrapOnFailure: true,
    handlingInstructions: 'Quarantine immediately.',
    hazardousAnswer: 'YES',
    safetyPriority: 'URGENT',
    photoRequired: true,
    fixable: true,
    correctiveAction: 'Replace thermal fuse',
  },
  { id: 9, recordVersion: 1, ruleKey: 'inspect', displayName: 'Inspection', ruleType: 'INSPECTION_POINT', global: false },
];

function show(url = '/configurations/rules') {
  const router = createMemoryRouter([{ path: '/configurations/rules', element: <RulesPage /> }], { initialEntries: [url] });
  render(<MantineProvider><RouterProvider router={router} /></MantineProvider>);
  return router;
}

describe('rules catalog', () => {
  beforeEach(() => vi.mocked(rulesCatalog.listRules).mockReset());

  it('restores URL filters and selection, displays returned details and preserves unrelated parameters', async () => {
    vi.mocked(rulesCatalog.listRules).mockResolvedValue({ data: rules } as never);
    const router = show('/configurations/rules?search=safety&scope=ORGANIZATION&organization=5&family=7&type=SAFETY_GATE&rule=8&other=keep');
    expect(await screen.findByRole('heading', { name: 'Safety check' })).toBeInTheDocument();
    expect(rulesCatalog.listRules).toHaveBeenCalledWith('ORGANIZATION', 5, 7, 'SAFETY_GATE');
    expect(screen.getByText('Ownership: Organization')).toBeInTheDocument();
    expect(screen.getByText('Globally applicable: Yes')).toBeInTheDocument();
    expect(screen.getByText('Description: Check first')).toBeInTheDocument();
    expect(screen.getByText('Risk characteristic: Electrical Shock Hazard (ELEC_01)')).toBeInTheDocument();
    expect(screen.getByText('Scrap directly on failure: Yes')).toBeInTheDocument();
    expect(screen.getByText('Physical handling instructions: Quarantine immediately.')).toBeInTheDocument();
    expect(screen.getByText('Hazardous answer: YES')).toBeInTheDocument();
    expect(screen.getByText('Safety priority: URGENT')).toBeInTheDocument();
    expect(screen.getByText('Photo required: Yes')).toBeInTheDocument();
    expect(screen.getByText('Fixable: Yes (Replace thermal fuse)')).toBeInTheDocument();
    expect(screen.queryByText(/Schema version:/)).not.toBeInTheDocument();
    expect(screen.queryByText(/Metadata/)).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Inspection' })).not.toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Search rules'), { target: { value: '' } });
    fireEvent.click(screen.getByRole('button', { name: 'Inspection' }));
    expect(router.state.location.search).toContain('rule=9');
    expect(router.state.location.search).toContain('other=keep');
    expect(screen.getByRole('heading', { name: 'Inspection' })).toBeInTheDocument();
    expect(screen.queryByRole('link')).not.toBeInTheDocument();
  });

  it('updates server filters and clears a filter', async () => {
    vi.mocked(rulesCatalog.listRules).mockResolvedValue({ data: rules } as never);
    const router = show('/configurations/rules?other=keep');
    await screen.findByRole('button', { name: 'Safety check' });
    fireEvent.change(screen.getByLabelText('Device family ID'), { target: { value: '7' } });
    await waitFor(() => expect(rulesCatalog.listRules).toHaveBeenLastCalledWith(undefined, undefined, 7, undefined));
    fireEvent.change(screen.getByLabelText('Device family ID'), { target: { value: '' } });
    await waitFor(() => expect(rulesCatalog.listRules).toHaveBeenLastCalledWith(undefined, undefined, undefined, undefined));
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
    await screen.findByRole('button', { name: 'Safety check' });
    expect(screen.getByRole('button', { name: 'Inspection' })).toBeInTheDocument();

    const searchInput = screen.getByLabelText('Search rules');

    // 1 character should not filter
    act(() => {
      fireEvent.change(searchInput, { target: { value: 's' } });
    });
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 350));
    });
    expect(screen.getByRole('button', { name: 'Inspection' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Safety check' })).toBeInTheDocument();

    // 2 or more characters should filter after debounce
    fireEvent.change(searchInput, { target: { value: 'safe' } });
    await waitFor(
      () => {
        expect(screen.getByRole('button', { name: 'Safety check' })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Inspection' })).not.toBeInTheDocument();
      },
      { timeout: 3000 },
    );
  });
});

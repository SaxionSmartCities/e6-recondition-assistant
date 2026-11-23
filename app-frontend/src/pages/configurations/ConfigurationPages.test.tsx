import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { VersionPage } from './ConfigurationPages';
import { configurationSets, configurationVersions, configurationSections, configurationRules, sectionDefinitions } from '../../services/configurations.service';

const role = vi.hoisted(() => ({ administrator: false }));
vi.mock('../../context/useAuth', () => ({ useAuth: () => ({ user: { hasRole: () => role.administrator }, initialized: true, loading: false }) }));
vi.mock('../../services/configurations.service', () => ({
  configurationSets: { listConfigurationSets: vi.fn() },
  configurationVersions: { getConfigurationVersion: vi.fn() },
  configurationSections: { updateSection: vi.fn(), createSection: vi.fn() },
  configurationRules: { createRule: vi.fn(), updateRule: vi.fn() },
  rulesCatalog: { listRules: vi.fn().mockResolvedValue({ data: [{ id: 8, ruleKey: 'check', displayName: 'Existing check', ruleType: 'SAFETY_GATE', global: true }, { id: 9, ruleKey: 'inspect', displayName: 'Inspection rule', ruleType: 'INSPECTION_POINT', global: true }] }) },
  sectionDefinitions: vi.fn().mockResolvedValue([{ key: 'inspection', displayName: 'Inspection', ruleType: 'INSPECTION_POINT', organizationId: null }, { key: 'safety', displayName: 'Safety', ruleType: 'SAFETY_GATE', organizationId: null }]),
}));

function show(status: string, sectionKey = 'safety') {
  vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({ data: [{ id: 1, scopeType: 'GLOBAL' }] } as never);
  vi.mocked(configurationVersions.getConfigurationVersion).mockResolvedValue({ data: {
    id: 2, configurationSetId: 1, versionNumber: 1, status,
    sections: [{ id: 3, recordVersion: 1, sectionDefinitionKey: sectionKey, sortOrder: 1, required: true, overrideMode: 'INHERIT', rules: [] }],
  } } as never);
  const router = createMemoryRouter([{ path: '/configurations/versions/:versionId', element: <VersionPage /> }], { initialEntries: ['/configurations/versions/2'] });
  render(<MantineProvider><RouterProvider router={router} /></MantineProvider>);
}

describe('version workspace', () => {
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
    vi.mocked(configurationSections.createSection).mockResolvedValue({ data: {} } as never);
    show('DRAFT');
    await waitFor(() => expect(sectionDefinitions).toHaveBeenCalledWith(2));
    fireEvent.click(screen.getByRole('textbox', { name: 'Section definition' }));
    expect(screen.queryByText('Safety')).not.toBeInTheDocument();
    fireEvent.click(await screen.findByText('Inspection'));
    fireEvent.click(screen.getByRole('button', { name: 'Add section' }));
    await waitFor(() => expect(configurationSections.createSection).toHaveBeenCalledWith(2, expect.objectContaining({ sectionDefinitionKey: 'inspection', ruleIds: [] })));
  });

  it('retries linking a created rule without creating it twice', async () => {
    role.administrator = true;
    vi.mocked(configurationRules.createRule).mockResolvedValue({ data: { id: 44, recordVersion: 1 } } as never);
    vi.mocked(configurationSections.updateSection).mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({ data: {} } as never);
    show('DRAFT');
    fireEvent.click(await screen.findByRole('button', { name: 'Edit' }));
    fireEvent.click(screen.getByRole('button', { name: 'Add rule' }));
    fireEvent.change(screen.getByLabelText('Rule key'), { target: { value: 'r1' } });
    fireEvent.change(screen.getByLabelText('Rule name'), { target: { value: 'Check' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save rule' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Retry linking' }));
    await waitFor(() => expect(configurationSections.updateSection).toHaveBeenCalledTimes(2));
    expect(configurationRules.createRule).toHaveBeenCalledTimes(1);
    expect(configurationSections.updateSection).toHaveBeenLastCalledWith(2, 3, expect.objectContaining({ ruleIds: [44], recordVersion: 1 }));
  });

  it('uses the catalog type for new rules and filters existing rules by type', async () => {
    role.administrator = true;
    show('DRAFT', 'inspection');
    fireEvent.click(await screen.findByRole('button', { name: 'Edit' }));
    fireEvent.click(screen.getByRole('textbox', { name: 'Existing rule' }));
    expect(await screen.findByText('Inspection rule (inspect)')).toBeInTheDocument();
    expect(screen.queryByText('Existing check (check)')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Add rule' }));
    expect(screen.getByRole('textbox', { name: 'Rule type' })).toHaveValue('INSPECTION_POINT');
  });

  it('links and removes catalog rules before saving the section', async () => {
    role.administrator = true;
    vi.mocked(configurationSections.updateSection).mockResolvedValue({ data: {} } as never);
    show('DRAFT');
    fireEvent.click(await screen.findByRole('button', { name: 'Edit' }));
    fireEvent.click(screen.getByRole('textbox', { name: 'Existing rule' }));
    fireEvent.click(await screen.findByText('Existing check (check)'));
    expect(screen.queryByText('Inspection rule (inspect)')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Link rule' }));
    expect(screen.getByText('Existing check')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Remove rule' }));
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(configurationSections.updateSection).toHaveBeenLastCalledWith(2, 3, expect.objectContaining({ ruleIds: [] })));
  });

  it('requires review after a conflict and preserves inputs', async () => {
    role.administrator = true;
    vi.mocked(configurationSections.updateSection).mockRejectedValueOnce({ isAxiosError: true, response: { status: 409 } });
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    show('DRAFT');
    fireEvent.click(await screen.findByRole('button', { name: 'Edit' }));
    fireEvent.change(screen.getByLabelText('Order'), { target: { value: '5' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    await screen.findByText(/Another change was saved/);
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: 'Reload' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Use my inputs with the latest version' }));
    expect(screen.getByLabelText('Order')).toHaveValue(5);
    expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled();
    vi.restoreAllMocks();
  });

  it('warns before navigating away from a modified section', async () => {
    role.administrator = true;
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
    show('DRAFT');
    fireEvent.click(await screen.findByRole('button', { name: 'Edit' }));
    fireEvent.change(screen.getByLabelText('Order'), { target: { value: '5' } });
    fireEvent.click(screen.getByRole('link', { name: 'Back to versions' }));
    expect(confirm).toHaveBeenCalled();
    expect(screen.getByLabelText('Order')).toHaveValue(5);
    vi.restoreAllMocks();
  });
});
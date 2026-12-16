import { beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import EffectiveConfigurationPage from './EffectiveConfigurationPage';
import { appServerApi } from '../../../services/api';
import { configurationSets } from '../../../services/configurations.service';
import { deviceTypesService } from '../../../services/device-types.service';
import { usersService } from '../../../services/users.service';

const auth = vi.hoisted(() => ({ role: 'administrator', user: { hasRole: (role: string) => role === auth.role } }));
window.HTMLElement.prototype.scrollIntoView = vi.fn();
vi.mock('../../../context/useAuth', () => ({ useAuth: () => ({ user: auth.user, initialized: true, loading: false }) }));
vi.mock('../../../services/api', () => ({
  appServerApi: {
    organizations: { listOrganizations: vi.fn() },
    deviceTypes: { createPreviewSnapshot: vi.fn() },
  },
}));
vi.mock('../../../services/configurations.service', () => ({
  configurationSets: {
    listConfigurationSets: vi.fn(),
    listConfigurationVersions: vi.fn(),
  },
}));
vi.mock('../../../services/device-types.service', () => ({ deviceTypesService: { searchDeviceTypes: vi.fn(), getEffectiveConfiguration: vi.fn() } }));
vi.mock('../../../services/users.service', () => ({ usersService: { whoAmI: vi.fn() } }));

function show(url: string) {
  const router = createMemoryRouter([{ path: '/configurations/effective', element: <EffectiveConfigurationPage /> }], { initialEntries: [url] });
  render(<MantineProvider><RouterProvider router={router} /></MantineProvider>);
  return router;
}

describe('effective configuration', () => {
  beforeEach(() => {
    vi.resetAllMocks(); auth.role = 'administrator';
    vi.mocked(deviceTypesService.searchDeviceTypes).mockResolvedValue([{ id: 2, displayName: 'Vacuum' }]);
    vi.mocked(appServerApi.organizations.listOrganizations).mockResolvedValue({ data: [{ id: 5, displayName: 'Acme' }, { id: 6, displayName: 'Other' }] } as never);
    vi.mocked(usersService.whoAmI).mockResolvedValue({ status: 'ACTIVE', organization: { id: 5, displayName: 'Acme' } } as never);
    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: [
        { id: 1, displayName: 'Family', scopeType: 'ORGANIZATION', organizationId: 5, deviceFamilyId: 10 },
        { id: 2, displayName: 'Type', scopeType: 'ORGANIZATION', organizationId: 5, deviceTypeId: 2 },
      ],
    } as never);
    vi.mocked(configurationSets.listConfigurationVersions).mockImplementation(async (setId: number) => {
      if (setId === 1) {
        return { data: [{ id: 3, versionNumber: 1, status: 'PUBLISHED' }] } as never;
      }
      if (setId === 2) {
        return { data: [{ id: 4, versionNumber: 2, status: 'PUBLISHED' }] } as never;
      }
      return { data: [] } as never;
    });
    vi.mocked(deviceTypesService.getEffectiveConfiguration).mockResolvedValue({
      formatVersion: 3,
      sourceConfigurations: [
        { id: 3, versionNumber: 1, status: 'PUBLISHED', configurationSet: { id: 1, displayName: 'Family', scopeType: 'ORGANIZATION' } },
        { id: 4, versionNumber: 2, status: 'PUBLISHED', configurationSet: { id: 2, displayName: 'Type', scopeType: 'ORGANIZATION' } },
      ],
      sections: [
        { occurrenceId: 'section:1', sectionKey: 'safety', displayName: 'Safety', phase: 'SAFETY_CHECK', scrapCutoff: 0, escalationCutoff: 5, scrapOnAllScoredRulesFail: false, rules: [
          { displayName: 'Check cable', ruleId: 'cable', type: 'SAFETY_GATE', instructions: 'Inspect the cable', weight: 1, hazardousAnswer: 'YES', safetyPriority: 'URGENT' },
          { displayName: 'Check plug', ruleId: 'plug', type: 'INSPECTION_POINT', instructions: null, weight: 0, hazardousAnswer: null, safetyPriority: null },
        ] },
        { occurrenceId: 'section:2', sectionKey: 'finish', displayName: 'Finish', phase: 'ACTION', scrapCutoff: null, escalationCutoff: null, scrapOnAllScoredRulesFail: true, rules: [] },
      ],
    });
  });

  it('restores selections and renders ordered workflow and source descriptions', async () => {
    show('/configurations/effective?type=2&organization=5&version=4');
    expect(await screen.findByText('Check cable')).toBeInTheDocument();
    expect(deviceTypesService.getEffectiveConfiguration).toHaveBeenCalledWith(2, 5);
    expect(screen.getByText('Organization: Acme')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Safety' })).toBeInTheDocument();
    expect(screen.getByText('Scrap cutoff: 0')).toBeInTheDocument();
    expect(screen.getByText('Scrap on all scored rules fail: false')).toBeInTheDocument();
    expect(screen.getByText('Weight: 0')).toBeInTheDocument();
    expect(screen.getByText('Safety priority: URGENT')).toBeInTheDocument();
    expect(screen.getByText('Inspect the cable')).toBeInTheDocument();
    expect(screen.getByText('Family: 1')).toBeInTheDocument();
    expect(screen.getByText('Type: 2')).toBeInTheDocument();
    expect(screen.getByText('Check cable').compareDocumentPosition(screen.getByText('Check plug')) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(screen.getByRole('heading', { name: 'Safety' }).compareDocumentPosition(screen.getByRole('heading', { name: 'Finish' })) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(screen.queryByText(/Override mode/)).not.toBeInTheDocument();
    expect(screen.queryByText(/^Required:/)).not.toBeInTheDocument();
  });

  it('ignores a manipulated supervisor organization and uses only the authenticated organization', async () => {
    auth.role = 'supervisor';
    const router = show('/configurations/effective?type=2&organization=6&version=4&other=keep');
    expect(await screen.findByText('Organization: Acme')).toBeInTheDocument();
    expect(deviceTypesService.getEffectiveConfiguration).toHaveBeenCalledWith(2, undefined);
    expect(appServerApi.organizations.listOrganizations).not.toHaveBeenCalled();
    expect(screen.queryByLabelText('Organization')).not.toBeInTheDocument();
    await act(() => router.navigate('/configurations/effective?type=2&organization=999&version=4&other=keep'));
    expect(deviceTypesService.getEffectiveConfiguration).not.toHaveBeenCalledWith(2, 999);
  });

  it('rejects unknown URL selections and preserves unrelated query parameters', async () => {
    const router = show('/configurations/effective?type=2&organization=999&other=keep');
    expect(await screen.findByText('The selected organization is unavailable.')).toBeInTheDocument();
    expect(deviceTypesService.getEffectiveConfiguration).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('textbox', { name: 'Organization' }));
    fireEvent.click(await screen.findByRole('option', { name: 'Other' }));
    expect(router.state.location.search).toContain('other=keep');
  });

  it('shows loading, errors, retry and an empty configuration', async () => {
    let reject!: (error: Error) => void;
    vi.mocked(deviceTypesService.getEffectiveConfiguration).mockImplementationOnce(() => new Promise((_resolve, fail) => { reject = fail; }));
    vi.mocked(deviceTypesService.getEffectiveConfiguration).mockResolvedValue({ formatVersion: 3, sourceConfigurations: [], sections: [] });
    show('/configurations/effective?type=2&organization=5&version=4');
    await waitFor(() => expect(reject).toBeDefined());
    expect(screen.getByRole('status')).toBeInTheDocument();
    reject(new Error('offline'));
    expect(await screen.findByRole('alert')).toHaveTextContent('Request failed');
    fireEvent.click(screen.getByRole('button', { name: 'Reload' }));
    expect(await screen.findByText('No resolved sections.')).toBeInTheDocument();
  });

  it('supports search, rule type filtering, and safety-critical toggle', async () => {
    show('/configurations/effective?type=2&organization=5&version=4');
    expect(await screen.findByText('Check cable')).toBeInTheDocument();
    expect(screen.getByText('Check plug')).toBeInTheDocument();

    const searchInput = screen.getByPlaceholderText('Search sections and rules...');
    fireEvent.change(searchInput, { target: { value: 'cable' } });
    expect(screen.getByText('Check cable')).toBeInTheDocument();
    expect(screen.queryByText('Check plug')).not.toBeInTheDocument();

    fireEvent.change(searchInput, { target: { value: '' } });
    expect(screen.getByText('Check plug')).toBeInTheDocument();

    const safetyToggle = screen.getByRole('switch', { name: 'Safety critical only' });
    fireEvent.click(safetyToggle);
    expect(screen.getByText('Check cable')).toBeInTheDocument();
    expect(screen.queryByText('Check plug')).not.toBeInTheDocument();
  });

  it('provides workflow preview link, configuration set links, and collapsible sections', async () => {
    show('/configurations/effective?type=2&organization=5&version=4');
    expect(await screen.findByText('Check cable')).toBeInTheDocument();

    const previewLink = screen.getByRole('link', { name: 'Preview workflow' });
    expect(previewLink).toHaveAttribute('href', '/configurations/preview?type=2&version=4');

    const familyLink = screen.getByRole('link', { name: 'Family: 1' });
    expect(familyLink).toHaveAttribute('href', '/configurations/sets/1');
    const typeLink = screen.getByRole('link', { name: 'Type: 2' });
    expect(typeLink).toHaveAttribute('href', '/configurations/sets/2');

    const collapseButtons = screen.getAllByRole('button', { name: 'Collapse' });
    fireEvent.click(collapseButtons[0]);
    expect(screen.queryByText('Check cable')).not.toBeInTheDocument();

    const expandButton = screen.getByRole('button', { name: 'Expand' });
    fireEvent.click(expandButton);
    expect(screen.getByText('Check cable')).toBeInTheDocument();
  });

  it('only lists device types that have a configuration version at all', async () => {
    vi.mocked(deviceTypesService.searchDeviceTypes).mockResolvedValue([
      { id: 2, displayName: 'Vacuum' },
      { id: 99, displayName: 'Blender' },
    ]);
    show('/configurations/effective?organization=5');
    fireEvent.click(screen.getByRole('textbox', { name: 'Device type' }));
    expect(await screen.findByRole('option', { name: 'Vacuum' })).toBeInTheDocument();
    expect(screen.queryByRole('option', { name: 'Blender' })).not.toBeInTheDocument();
  });

  it('prompts for version when device type is selected and loads effective configuration after user selects version', async () => {
    show('/configurations/effective?type=2&organization=5');
    expect(
      await screen.findByText('Select a configuration version to view its effective configuration.'),
    ).toBeInTheDocument();
    expect(deviceTypesService.getEffectiveConfiguration).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('textbox', { name: 'Version' }));
    const versionOption = await screen.findByRole('option', { name: /Version 2 \(PUBLISHED\)/ });
    expect(versionOption).toBeInTheDocument();
    fireEvent.click(versionOption);

    expect(await screen.findByText('Check cable')).toBeInTheDocument();
    expect(deviceTypesService.getEffectiveConfiguration).toHaveBeenCalledWith(2, 5);
  });

  it('clears version selection when device type is changed', async () => {
    vi.mocked(deviceTypesService.searchDeviceTypes).mockResolvedValue([
      { id: 2, displayName: 'Vacuum' },
      { id: 3, displayName: 'Dryer' },
    ]);
    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: [
        { id: 2, displayName: 'Vacuum Type', scopeType: 'ORGANIZATION', organizationId: 5, deviceTypeId: 2 },
        { id: 3, displayName: 'Dryer Type', scopeType: 'ORGANIZATION', organizationId: 5, deviceTypeId: 3 },
      ],
    } as never);
    vi.mocked(configurationSets.listConfigurationVersions).mockImplementation(async (setId: number) => {
      if (setId === 2) return { data: [{ id: 4, versionNumber: 2, status: 'PUBLISHED' }] } as never;
      if (setId === 3) return { data: [{ id: 5, versionNumber: 1, status: 'PUBLISHED' }] } as never;
      return { data: [] } as never;
    });

    const router = show('/configurations/effective?type=2&organization=5&version=4');
    expect(await screen.findByText('Check cable')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('textbox', { name: 'Device type' }));
    fireEvent.click(await screen.findByRole('option', { name: 'Dryer' }));

    await waitFor(() => {
      expect(router.state.location.search).toContain('type=3');
      expect(router.state.location.search).not.toContain('version=4');
    });
    expect(screen.queryByText('Check cable')).not.toBeInTheDocument();
  });
});
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import EffectiveConfigurationPage from './EffectiveConfigurationPage';
import { appServerApi } from '../../services/api';
import { deviceTypesService } from '../../services/device-types.service';
import { usersService } from '../../services/users.service';

const auth = vi.hoisted(() => ({ role: 'administrator', user: { hasRole: (role: string) => role === auth.role } }));
vi.mock('../../context/useAuth', () => ({ useAuth: () => ({ user: auth.user, initialized: true, loading: false }) }));
vi.mock('../../services/api', () => ({ appServerApi: { organizations: { listOrganizations: vi.fn() } } }));
vi.mock('../../services/device-types.service', () => ({ deviceTypesService: { searchDeviceTypes: vi.fn(), getEffectiveConfiguration: vi.fn() } }));
vi.mock('../../services/users.service', () => ({ usersService: { whoAmI: vi.fn() } }));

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
    vi.mocked(deviceTypesService.getEffectiveConfiguration).mockResolvedValue({
      workflowConfig: { configurationVersionId: 4, schemaVersion: 'v1', sections: [
        { sectionKey: 'safety', displayName: 'Safety', ruleType: 'CHECK', rules: [
          { displayName: 'Check cable', ruleKey: 'cable', ruleType: 'CHECK', description: 'Inspect the cable', lockJobOnUnacceptableOutcome: true, fixable: false, correctiveAction: 'Repair', photoRequired: 'YES' },
          { displayName: 'Check plug', ruleKey: 'plug', ruleType: 'CHECK', description: '', lockJobOnUnacceptableOutcome: false },
        ] },
        { sectionKey: 'finish', displayName: 'Finish', ruleType: 'ACTION', rules: [] },
      ] },
      sourceConfigurations: [
        { versionId: 4, versionNumber: 2, setId: 10, displayName: 'Local', scope: 'ORGANIZATION', organizationName: 'Acme' },
        { versionId: 3, versionNumber: 1, setId: 9, displayName: 'Base', scope: 'GLOBAL' },
      ],
    });
  });

  it('restores selections and renders ordered workflow and source descriptions', async () => {
    show('/configurations/effective?type=2&organization=5');
    expect(await screen.findByText('Check cable')).toBeInTheDocument();
    expect(deviceTypesService.getEffectiveConfiguration).toHaveBeenCalledWith(2, 5);
    expect(screen.getByText('Organization: Acme')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Safety' })).toBeInTheDocument();
    expect(screen.getByText('Schema version: v1')).toBeInTheDocument();
    expect(screen.getByText('lockJobOnUnacceptableOutcome: true')).toBeInTheDocument();
    expect(screen.getByText('lockJobOnUnacceptableOutcome: false')).toBeInTheDocument();
    expect(screen.getByText('fixable: false')).toBeInTheDocument();
    expect(screen.getByText('correctiveAction: Repair')).toBeInTheDocument();
    expect(screen.getByText('photoRequired: YES')).toBeInTheDocument();
    expect(screen.getByText('Inspect the cable')).toBeInTheDocument();
    expect(screen.getByText(/Local.*ORGANIZATION.*2/)).toBeInTheDocument();
    expect(screen.getByText(/Local.*ORGANIZATION.*Acme/)).toBeInTheDocument();
    expect(screen.getByText(/Base.*GLOBAL.*1/)).toBeInTheDocument();
    expect(screen.getByText(/Local.*ORGANIZATION/).compareDocumentPosition(screen.getByText(/Base.*GLOBAL/)) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(screen.getByText('Check cable').compareDocumentPosition(screen.getByText('Check plug')) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(screen.getByRole('heading', { name: 'Safety' }).compareDocumentPosition(screen.getByRole('heading', { name: 'Finish' })) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(screen.queryByText(/Override mode/)).not.toBeInTheDocument();
    expect(screen.queryByText(/^Required:/)).not.toBeInTheDocument();
  });

  it('ignores a manipulated supervisor organization and uses only the authenticated organization', async () => {
    auth.role = 'supervisor';
    const router = show('/configurations/effective?type=2&organization=6&other=keep');
    expect(await screen.findByText('Organization: Acme')).toBeInTheDocument();
    expect(deviceTypesService.getEffectiveConfiguration).toHaveBeenCalledWith(2, undefined);
    expect(appServerApi.organizations.listOrganizations).not.toHaveBeenCalled();
    expect(screen.queryByLabelText('Organization')).not.toBeInTheDocument();
    await act(() => router.navigate('/configurations/effective?type=2&organization=999&other=keep'));
    expect(deviceTypesService.getEffectiveConfiguration).not.toHaveBeenCalledWith(2, 999);
  });

  it('rejects unknown URL selections and preserves unrelated query parameters', async () => {
    const router = show('/configurations/effective?type=2&organization=999&other=keep');
    expect(await screen.findByText('The selected organization is unavailable.')).toBeInTheDocument();
    expect(deviceTypesService.getEffectiveConfiguration).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('textbox', { name: 'Organization' }));
    fireEvent.click(await screen.findByRole('option', { name: 'Other' }));
    await waitFor(() => expect(deviceTypesService.getEffectiveConfiguration).toHaveBeenCalledWith(2, 6));
    expect(router.state.location.search).toContain('other=keep');
  });

  it('shows loading, errors, retry and an empty configuration', async () => {
    let reject!: (error: Error) => void;
    vi.mocked(deviceTypesService.getEffectiveConfiguration).mockImplementationOnce(() => new Promise((_resolve, fail) => { reject = fail; }));
    vi.mocked(deviceTypesService.getEffectiveConfiguration).mockResolvedValue({ workflowConfig: { configurationVersionId: null, schemaVersion: 'v1', sections: [] }, sourceConfigurations: [] });
    show('/configurations/effective?type=2&organization=5');
    await waitFor(() => expect(reject).toBeDefined());
    expect(screen.getByRole('status')).toBeInTheDocument();
    reject(new Error('offline'));
    expect(await screen.findByRole('alert')).toHaveTextContent('Request failed');
    fireEvent.click(screen.getByRole('button', { name: 'Reload' }));
    expect(await screen.findByText('No resolved sections.')).toBeInTheDocument();
  });
});
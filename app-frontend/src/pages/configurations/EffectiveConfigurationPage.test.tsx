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
    vi.mocked(deviceTypesService.getEffectiveConfiguration).mockResolvedValue({ schemaVersion: 'v1', metadata: { limit: 3 }, configurationSections: [{ id: 1, sectionDefinition: { displayName: 'Safety' }, rules: [{ id: 8, displayName: 'Check cable', ruleKey: 'cable' }] }] });
  });

  it('restores administrator selections and renders returned rules without invented provenance', async () => {
    show('/configurations/effective?type=2&organization=5');
    expect(await screen.findByText('Check cable')).toBeInTheDocument();
    expect(deviceTypesService.getEffectiveConfiguration).toHaveBeenCalledWith(2, 5);
    expect(screen.getByText('Organization: Acme')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Safety' })).toBeInTheDocument();
    expect(screen.getByText('Schema version: v1')).toBeInTheDocument();
    expect(screen.getByText(/"limit": 3/)).toBeInTheDocument();
    expect(screen.queryByText('Returned source configurations')).not.toBeInTheDocument();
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
    vi.mocked(deviceTypesService.getEffectiveConfiguration).mockResolvedValue({ configurationSections: [] });
    show('/configurations/effective?type=2&organization=5');
    await waitFor(() => expect(reject).toBeDefined());
    expect(screen.getByRole('status')).toBeInTheDocument();
    reject(new Error('offline'));
    expect(await screen.findByRole('alert')).toHaveTextContent('Request failed');
    fireEvent.click(screen.getByRole('button', { name: 'Reload' }));
    expect(await screen.findByText('No resolved sections.')).toBeInTheDocument();
  });
});
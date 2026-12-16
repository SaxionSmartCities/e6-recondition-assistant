import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { VersionsPage } from './VersionsPage';
import {
  configurationSets,
  deleteDraftVersion,
} from '../../../services/configurations.service';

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
    listConfigurationVersions: vi.fn(),
    createDraftVersion: vi.fn(),
    updateConfigurationSet: vi.fn(),
  },
  deleteDraftVersion: vi.fn(),
}));

describe('versions overview', () => {
  it('shows data-derived breadcrumbs and version statuses on a direct set link', async () => {
    role.administrator = false;
    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: [{ id: 1, displayName: 'Vacuum configuration', scopeType: 'GLOBAL', deviceTypeId: 42 }],
    } as never);
    vi.mocked(configurationSets.listConfigurationVersions).mockResolvedValue({
      data: [{ id: 2, versionNumber: 7, status: 'PUBLISHED' }],
    } as never);
    const router = createMemoryRouter(
      [
        { path: '/configurations/sets/:setId', element: <VersionsPage /> },
      ],
      { initialEntries: ['/configurations/sets/1?deviceType=42'] },
    );
    render(
      <MantineProvider>
        <RouterProvider router={router} />
      </MantineProvider>,
    );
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
        { path: '/configurations/versions/:versionId/edit', element: <div>Draft editor</div> },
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

  it('deletes a draft version upon confirmation', async () => {
    role.administrator = true;
    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: [{ id: 1, displayName: 'Vacuum set', scopeType: 'GLOBAL', deviceTypeId: 42 }],
    } as never);
    vi.mocked(configurationSets.listConfigurationVersions).mockResolvedValue({
      data: [
        { id: 10, versionNumber: 1, status: 'PUBLISHED' },
        { id: 11, versionNumber: 2, status: 'DRAFT' },
      ],
    } as never);
    vi.mocked(deleteDraftVersion).mockResolvedValue(undefined as never);
    const router = createMemoryRouter(
      [{ path: '/configurations/sets/:setId', element: <VersionsPage /> }],
      { initialEntries: ['/configurations/sets/1'] },
    );
    render(
      <MantineProvider>
        <RouterProvider router={router} />
      </MantineProvider>,
    );
    expect(await screen.findByRole('heading', { name: 'Vacuum set' })).toBeInTheDocument();
    const deleteButton = screen.getByRole('button', { name: 'Delete draft' });
    expect(deleteButton).toBeInTheDocument();
    fireEvent.click(deleteButton);
    expect(await screen.findByRole('dialog')).toBeInTheDocument();
    const confirmDelete = screen.getByRole('button', { name: 'Delete' });
    fireEvent.click(confirmDelete);
    await waitFor(() =>
      expect(deleteDraftVersion).toHaveBeenCalledWith(11, 1),
    );
  });

  it('deletes the only draft version and navigates back to configurations list', async () => {
    role.administrator = true;
    vi.mocked(configurationSets.listConfigurationSets).mockResolvedValue({
      data: [{ id: 1, displayName: 'Vacuum set', scopeType: 'GLOBAL', deviceTypeId: 42 }],
    } as never);
    vi.mocked(configurationSets.listConfigurationVersions).mockResolvedValue({
      data: [
        { id: 11, versionNumber: 1, status: 'DRAFT' },
      ],
    } as never);
    vi.mocked(deleteDraftVersion).mockResolvedValue(undefined as never);
    const router = createMemoryRouter(
      [
        { path: '/configurations/sets/:setId', element: <VersionsPage /> },
        { path: '/configurations', element: <div>Configurations overview</div> },
      ],
      { initialEntries: ['/configurations/sets/1?deviceType=42'] },
    );
    render(
      <MantineProvider>
        <RouterProvider router={router} />
      </MantineProvider>,
    );
    expect(await screen.findByRole('heading', { name: 'Vacuum set' })).toBeInTheDocument();
    const deleteButton = screen.getByRole('button', { name: 'Delete draft' });
    fireEvent.click(deleteButton);
    expect(await screen.findByRole('dialog')).toBeInTheDocument();
    const confirmDelete = screen.getByRole('button', { name: 'Delete' });
    fireEvent.click(confirmDelete);
    await waitFor(() =>
      expect(deleteDraftVersion).toHaveBeenCalledWith(11, 1),
    );
    expect(await screen.findByText('Configurations overview')).toBeInTheDocument();
  });
});

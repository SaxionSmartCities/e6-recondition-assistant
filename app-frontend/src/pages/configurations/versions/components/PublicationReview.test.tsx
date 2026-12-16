import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { VersionPage } from '../VersionPage';
import { publicationImpact, publishVersion } from '../../../../services/configurations.service';

const state = vi.hoisted(() => ({ admin: true, supervisor: false, scope: 'GLOBAL', org: 5 }));
vi.mock('../../../../context/useAuth', () => ({
  useAuth: () => ({
    user: {
      hasRole: (name: string) =>
        name === 'administrator' ? state.admin : name === 'supervisor' && state.supervisor,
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
    listConfigurationSets: vi.fn(async () => ({
      data: [{ id: 1, scopeType: state.scope, organizationId: state.org }],
    })),
  },
  configurationVersions: {
    getConfigurationVersion: vi.fn(async () => ({
      data: { id: 2, configurationSetId: 1, versionNumber: 1, status: 'DRAFT', sections: [] },
    })),
  },
  rulesCatalog: {},
  sectionDefinitions: vi.fn(),
  publicationImpact: vi.fn(),
  publishVersion: vi.fn(),
}));

const report = {
  candidateId: 2,
  candidateRevision: 3,
  fingerprint: 'first',
  changes: [
    {
      typeId: 42,
      layer: 'FAMILY' as const,
      before: { setId: 1, versionId: 4, conflictingSetIds: [] },
      after: { conflictingSetIds: [] },
      lost: true,
    },
  ],
  newlyUnavailable: [{ typeId: 42, organizationId: 5 }],
  conflicts: [],
  availability: [
    { typeId: 42, organizationId: 5, available: false },
    { typeId: 43, organizationId: 5, available: true },
  ],
};
const error = (status: number, data = {}) => ({ isAxiosError: true, response: { status, data } });
function show() {
  const router = createMemoryRouter(
    [{ path: '/configurations/versions/:versionId', element: <VersionPage /> }],
    { initialEntries: ['/configurations/versions/2'] },
  );
  render(
    <MantineProvider>
      <RouterProvider router={router} />
    </MantineProvider>,
  );
}
beforeEach(() => {
  state.admin = true;
  state.supervisor = false;
  state.scope = 'GLOBAL';
  state.org = 5;
  vi.mocked(publicationImpact).mockReset().mockResolvedValue(report);
  vi.mocked(publishVersion).mockReset().mockResolvedValue();
});

describe('publication review', () => {
  it('requires confirmation of gaps and publishes the reviewed revision', async () => {
    show();
    fireEvent.click(await screen.findByRole('button', { name: 'Review publication impact' }));
    expect(await screen.findByText(/layer lost/)).toBeInTheDocument();
    expect(screen.getByText('Device type 42 · organization 5')).toBeInTheDocument();
    expect(
      screen.getByText('Device type 42 · organization 5: Unavailable or invalid'),
    ).toBeInTheDocument();
    expect(screen.getByText('Device type 43 · organization 5: Available')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Publish draft' })).toBeDisabled();
    fireEvent.click(screen.getByRole('checkbox', { name: 'I confirm the identified gaps' }));
    fireEvent.click(screen.getByRole('button', { name: 'Publish draft' }));
    await waitFor(() =>
      expect(publishVersion).toHaveBeenCalledWith(1, 2, {
        candidateRevision: 3,
        fingerprint: 'first',
        confirmGaps: true,
      }),
    );
  });
  it('does not require confirmation for a lost layer when the workflow remains available', async () => {
    vi.mocked(publicationImpact).mockResolvedValueOnce({ ...report, newlyUnavailable: [] });
    show();
    fireEvent.click(await screen.findByRole('button', { name: 'Review publication impact' }));
    expect(await screen.findByText(/layer lost/)).toBeInTheDocument();
    expect(
      screen.queryByRole('checkbox', { name: 'I confirm the identified gaps' }),
    ).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Publish draft' }));
    await waitFor(() =>
      expect(publishVersion).toHaveBeenCalledWith(1, 2, {
        candidateRevision: 3,
        fingerprint: 'first',
        confirmGaps: false,
      }),
    );
  });
  it('refreshes stale reports and clears confirmation', async () => {
    vi.mocked(publicationImpact)
      .mockResolvedValueOnce(report)
      .mockResolvedValueOnce({ ...report, fingerprint: 'second', candidateRevision: 4 });
    vi.mocked(publishVersion).mockRejectedValueOnce(error(409, { code: 'STALE_REPORT' }));
    show();
    fireEvent.click(await screen.findByRole('button', { name: 'Review publication impact' }));
    fireEvent.click(await screen.findByRole('checkbox', { name: 'I confirm the identified gaps' }));
    fireEvent.click(screen.getByRole('button', { name: 'Publish draft' }));
    expect(await screen.findByText(/review was stale/)).toBeInTheDocument();
    await waitFor(() => expect(publicationImpact).toHaveBeenCalledTimes(2));
    expect(
      await screen.findByRole('checkbox', { name: 'I confirm the identified gaps' }),
    ).not.toBeChecked();
    expect(screen.getByRole('button', { name: 'Publish draft' })).toBeDisabled();
  });
  it('blocks conflicts and displays their identities', async () => {
    vi.mocked(publicationImpact).mockResolvedValueOnce({
      ...report,
      conflicts: [{ typeId: 42, layer: 'FAMILY', setIds: [1, 9] }],
    });
    show();
    fireEvent.click(await screen.findByRole('button', { name: 'Review publication impact' }));
    expect(await screen.findByText('Conflicting sets: 1, 9', { exact: false })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Publish draft' })).toBeDisabled();
  });
  it('hides actions from unauthorized users and permits an owning supervisor', async () => {
    state.admin = false;
    state.supervisor = true;
    state.scope = 'ORGANIZATION';
    state.org = 6;
    const view = render(
      <MantineProvider>
        <RouterProvider
          router={createMemoryRouter([{ path: '/:versionId', element: <VersionPage /> }], {
            initialEntries: ['/2'],
          })}
        />
      </MantineProvider>,
    );
    await screen.findByText('DRAFT');
    expect(
      screen.queryByRole('button', { name: 'Review publication impact' }),
    ).not.toBeInTheDocument();
    view.unmount();
    state.org = 5;
    show();
    expect(
      await screen.findByRole('button', { name: 'Review publication impact' }),
    ).toBeInTheDocument();
  });
  it('shows denied errors and retries review', async () => {
    vi.mocked(publicationImpact).mockRejectedValueOnce(error(403));
    show();
    fireEvent.click(await screen.findByRole('button', { name: 'Review publication impact' }));
    expect(await screen.findByText(/Access denied/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Reload' }));
    expect(await screen.findByText(/layer lost/)).toBeInTheDocument();
  });
  it('shows conflicts returned by publication and requires a new review', async () => {
    vi.mocked(publishVersion).mockRejectedValueOnce(
      error(409, {
        code: 'AMBIGUOUS_ASSIGNMENTS',
        conflicts: [{ typeId: 42, layer: 'FAMILY', setIds: [1, 9] }],
      }),
    );
    show();
    fireEvent.click(await screen.findByRole('button', { name: 'Review publication impact' }));
    fireEvent.click(await screen.findByRole('checkbox', { name: 'I confirm the identified gaps' }));
    fireEvent.click(screen.getByRole('button', { name: 'Publish draft' }));
    expect(await screen.findByText(/Conflicting sets: 1, 9/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Publish draft' })).not.toBeInTheDocument();
  });
  it('retains the review on a publication failure', async () => {
    vi.mocked(publishVersion).mockRejectedValueOnce(error(403));
    show();
    fireEvent.click(await screen.findByRole('button', { name: 'Review publication impact' }));
    fireEvent.click(await screen.findByRole('checkbox', { name: 'I confirm the identified gaps' }));
    fireEvent.click(screen.getByRole('button', { name: 'Publish draft' }));
    expect(await screen.findByText(/Access denied/)).toBeInTheDocument();
    expect(screen.getByRole('checkbox', { name: 'I confirm the identified gaps' })).toBeChecked();
  });
});

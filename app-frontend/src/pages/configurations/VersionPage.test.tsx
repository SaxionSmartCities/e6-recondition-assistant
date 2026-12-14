import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { VersionPage } from './VersionPage';
import {
  configurationSets,
  configurationVersions,
} from '../../services/configurations.service';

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
  },
  configurationVersions: {
    getConfigurationVersion: vi.fn(),
  },
  publicationImpact: vi.fn(),
  publishVersion: vi.fn(),
  updateVersionSettings: vi.fn(),
}));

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
        { path: '/configurations/sets/:setId', element: <div>Set details</div> },
        { path: '/configurations/versions/:versionId/edit', element: <div>Draft editor</div> },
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
});

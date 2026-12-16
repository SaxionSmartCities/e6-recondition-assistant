import { beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import i18n from 'i18next';
import en from '../../../../public/locales/en/translation.json';
import nl from '../../../../public/locales/nl/translation.json';
import WorkflowPreviewPage from './WorkflowPreviewPage';
import { appServerApi } from '../../../services/api';
import { configurationSets } from '../../../services/configurations.service';
import { usersService } from '../../../services/users.service';
import { deviceTypesService } from '../../../services/device-types.service';

const auth = vi.hoisted(() => ({ role: 'supervisor', user: { hasRole: (role: string) => role === auth.role } }));
window.HTMLElement.prototype.scrollIntoView = vi.fn();
vi.mock('../../../context/useAuth', () => ({ useAuth: () => ({ user: auth.user, initialized: true, loading: false }) }));
vi.mock('../../../services/api', () => ({ appServerApi: { workflowPreviews: { createWorkflowPreview: vi.fn(), replayWorkflowPreview: vi.fn() } } }));
vi.mock('../../../services/users.service', () => ({ usersService: { whoAmI: vi.fn() } }));
vi.mock('../../../services/device-types.service', () => ({ deviceTypesService: { searchDeviceTypes: vi.fn() } }));
vi.mock('../../../services/configurations.service', () => ({
  configurationSets: {
    listConfigurationSets: vi.fn(),
    listConfigurationVersions: vi.fn(),
  },
}));

const cursor = { occurrenceId: 's', ruleId: 'r' };
const initial = { cursor, status: 'IN_PROGRESS' as const, priority: null, intendedDisposition: null, outcomes: [[]], scores: [null] };
const created = {
  token: 'signed',
  state: initial,
  snapshot: {
    formatVersion: 3,
    sourceConfigurations: [{ id: 1, versionNumber: 1, status: 'PUBLISHED', configurationSet: { id: 1, displayName: 'Family', scopeType: 'ORGANIZATION' } }],
    sections: [{
      occurrenceId: 's',
      displayName: 'Inspection',
      phase: 'INSPECTION',
      scrapCutoff: 3,
      escalationCutoff: 7,
      scrapOnAllScoredRulesFail: true,
      rules: [{ ruleId: 'r', displayName: 'Inspect', type: 'INSPECTION_POINT', instructions: 'Look', hazardousAnswer: null, safetyPriority: null, weight: 1, scrapOnFailure: false, handlingInstructions: null }],
    }],
  },
};

function show(url = '/configurations/preview') {
  const router = createMemoryRouter(
    [{ path: '/configurations/preview', element: <WorkflowPreviewPage /> }],
    { initialEntries: [url] },
  );
  render(
    <MantineProvider>
      <RouterProvider router={router} />
    </MantineProvider>,
  );
  return router;
}
async function start() {
  fireEvent.click(await screen.findByRole('textbox', { name: 'Device type' }));
  fireEvent.click(await screen.findByRole('option', { name: 'Vacuum' }));
  fireEvent.click(screen.getByRole('button', { name: 'Start preview' }));
  await screen.findByText('Current rule: Inspect');
}

describe('workflow preview', () => {
  beforeEach(() => {
    vi.resetAllMocks(); auth.role = 'supervisor';
    vi.mocked(usersService.whoAmI).mockResolvedValue({ status: 'ACTIVE', organization: { id: 5, displayName: 'Acme' } } as never);
    vi.mocked(deviceTypesService.searchDeviceTypes).mockResolvedValue([{ id: 2, displayName: 'Vacuum' }]);
    vi.mocked(appServerApi.workflowPreviews.createWorkflowPreview).mockResolvedValue({ data: created } as never);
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
  });

  it('labels simulation, replays accepted history and displays outcomes', async () => {
    vi.mocked(appServerApi.workflowPreviews.replayWorkflowPreview).mockResolvedValue({
      data: { ...initial, status: 'COMPLETED', cursor: null, outcomes: [['PASS']], scores: [{ numerator: 1, denominator: 1 }] },
    } as never);
    show(); await start();
    expect(screen.getByText(/simulation only/)).toBeInTheDocument();
    expect(screen.getByText('Family: 1')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'PASS' }));
    expect(await screen.findByText('Simulated status: COMPLETED')).toBeInTheDocument();
    expect(screen.getByText('Inspect: PASS')).toBeInTheDocument();
    expect(appServerApi.workflowPreviews.replayWorkflowPreview).toHaveBeenCalledWith({ token: 'signed', events: [{ type: 'ANSWER', cursor, outcome: 'PASS' }] });
  });

  it('keeps history on errors and restarts', async () => {
    vi.mocked(appServerApi.workflowPreviews.replayWorkflowPreview).mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({ data: initial } as never);
    show(); await start(); fireEvent.click(screen.getByRole('button', { name: 'HOLD' }));
    expect(await screen.findByText(/No event was added/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'HOLD' }));
    await waitFor(() => expect(screen.getByText('Accepted simulated events: 1')).toBeInTheDocument());
    expect(vi.mocked(appServerApi.workflowPreviews.replayWorkflowPreview).mock.calls[1][0].events).toHaveLength(1);
    fireEvent.click(screen.getByRole('button', { name: 'Restart preview' }));
    await waitFor(() => expect(screen.getByText('Accepted simulated events: 0')).toBeInTheDocument());
  });

  it('denies other roles and accounts without an active organization', async () => {
    auth.role = 'operator'; show();
    expect(screen.getByRole('alert')).toHaveTextContent('Only supervisors');
    expect(usersService.whoAmI).not.toHaveBeenCalled();
  });

  it('does not allow an administrator without an organization to start', async () => {
    auth.role = 'administrator'; vi.mocked(usersService.whoAmI).mockResolvedValue({ status: 'ACTIVE' } as never);
    show(); expect(await screen.findByText(/active account with an organization/)).toBeInTheDocument();
    expect(appServerApi.workflowPreviews.createWorkflowPreview).not.toHaveBeenCalled();
  });

  it('supports review with REPAIR decision leading to in-repair state', async () => {
    vi.mocked(appServerApi.workflowPreviews.replayWorkflowPreview).mockResolvedValue({
      data: { ...initial, status: 'ESCALATED', priority: 'NORMAL' },
    } as never);
    show(); await start();
    fireEvent.click(screen.getByRole('button', { name: 'TECH REVIEW' }));
    expect(await screen.findByRole('button', { name: 'REPAIR' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'REPAIR' })).toBeDisabled();

    fireEvent.change(screen.getByLabelText('Review justification'), { target: { value: 'Hardware repair required' } });
    expect(screen.getByRole('button', { name: 'REPAIR' })).toBeEnabled();

    vi.mocked(appServerApi.workflowPreviews.replayWorkflowPreview).mockResolvedValue({
      data: { ...initial, status: 'IN_REPAIR' },
    } as never);
    fireEvent.click(screen.getByRole('button', { name: 'REPAIR' }));
    await waitFor(() => expect(appServerApi.workflowPreviews.replayWorkflowPreview).toHaveBeenCalledWith({
      token: 'signed',
      events: [
        { type: 'COMMAND', cursor, command: 'TECH_REVIEW' },
        { type: 'REVIEW', cursor, decision: 'REPAIR', justification: 'Hardware repair required' },
      ],
    }));
  });

  it('provides repair decision controls when in IN_REPAIR and resumes from REPAIRED', async () => {
    vi.mocked(appServerApi.workflowPreviews.replayWorkflowPreview).mockResolvedValueOnce({
      data: { ...initial, status: 'IN_REPAIR' },
    } as never);
    show(); await start();
    fireEvent.click(screen.getByRole('button', { name: 'TECH REVIEW' }));
    expect(await screen.findByText('Simulate technical repair')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Complete repair' })).toBeDisabled();

    fireEvent.change(screen.getByLabelText('Repair justification'), { target: { value: 'Replaced thermal fuse' } });
    expect(screen.getByRole('button', { name: 'Complete repair' })).toBeEnabled();

    vi.mocked(appServerApi.workflowPreviews.replayWorkflowPreview).mockResolvedValueOnce({
      data: { ...initial, status: 'REPAIRED' },
    } as never);
    fireEvent.click(screen.getByRole('button', { name: 'Complete repair' }));
    await waitFor(() => expect(appServerApi.workflowPreviews.replayWorkflowPreview).toHaveBeenCalledWith({
      token: 'signed',
      events: [
        { type: 'COMMAND', cursor, command: 'TECH_REVIEW' },
        { type: 'REPAIR_DECISION', cursor, repairDecision: 'REPAIR_DONE', justification: 'Replaced thermal fuse' },
      ],
    }));

    expect(await screen.findByRole('button', { name: 'Resume workflow' })).toBeInTheDocument();
    vi.mocked(appServerApi.workflowPreviews.replayWorkflowPreview).mockResolvedValueOnce({
      data: { ...initial, status: 'IN_PROGRESS' },
    } as never);
    fireEvent.click(screen.getByRole('button', { name: 'Resume workflow' }));
    await waitFor(() => expect(appServerApi.workflowPreviews.replayWorkflowPreview).toHaveBeenCalledWith({
      token: 'signed',
      events: [
        { type: 'COMMAND', cursor, command: 'TECH_REVIEW' },
        { type: 'REPAIR_DECISION', cursor, repairDecision: 'REPAIR_DONE', justification: 'Replaced thermal fuse' },
        { type: 'COMMAND', cursor, command: 'RESUME' },
      ],
    }));
  });

  it('provides simulated evidence controls when in PENDING_EVIDENCE', async () => {
    vi.mocked(appServerApi.workflowPreviews.replayWorkflowPreview).mockResolvedValueOnce({
      data: { ...initial, status: 'PENDING_EVIDENCE', intendedDisposition: 'COMPLETED' },
    } as never);
    show(); await start();
    fireEvent.click(screen.getByRole('button', { name: 'PASS' }));
    expect(await screen.findByText('Simulate evidence resolution')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Simulate attach evidence' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Simulate waive requirement' })).toBeInTheDocument();

    vi.mocked(appServerApi.workflowPreviews.replayWorkflowPreview).mockResolvedValueOnce({
      data: { ...initial, status: 'COMPLETED', cursor: null },
    } as never);
    fireEvent.click(screen.getByRole('button', { name: 'Simulate attach evidence' }));
    await waitFor(() => expect(appServerApi.workflowPreviews.replayWorkflowPreview).toHaveBeenCalledWith({
      token: 'signed',
      events: [
        { type: 'ANSWER', cursor, outcome: 'PASS' },
        { type: 'RESOLVE_EVIDENCE', cursor, evidenceAction: 'ATTACH' },
      ],
    }));
  });

  it('surfaces active physical handling instructions and direct scrap notice', async () => {
    const safetyCreated = {
      ...created,
      state: {
        ...initial,
        handlingInstructions: 'Wear ESD-safe protective gloves.',
      },
      snapshot: {
        ...created.snapshot,
        sections: [{
          ...created.snapshot.sections[0],
          rules: [{
            ...created.snapshot.sections[0].rules[0],
            scrapOnFailure: true,
            handlingInstructions: 'Wear ESD-safe protective gloves.',
          }],
        }],
      },
    };
    vi.mocked(appServerApi.workflowPreviews.createWorkflowPreview).mockResolvedValue({ data: safetyCreated } as never);
    show(); await start();
    expect(screen.getAllByText('Wear ESD-safe protective gloves.').length).toBeGreaterThanOrEqual(1);
    expect(screen.getByText('This safety gate scraps directly on failure.')).toBeInTheDocument();
  });

  it.each([['YES', 'YES', 'FAIL'], ['YES', 'NO', 'PASS'], ['NO', 'YES', 'PASS'], ['NO', 'NO', 'FAIL']])('maps pinned %s and answer %s to %s', async (hazardousAnswer, answer, outcome) => {
    const safety = { ...created, snapshot: { ...created.snapshot, sections: [{ ...created.snapshot.sections[0], rules: [{ ...created.snapshot.sections[0].rules[0], type: 'SAFETY_GATE', hazardousAnswer }] }] } };
    vi.mocked(appServerApi.workflowPreviews.createWorkflowPreview).mockResolvedValue({ data: safety } as never);
    vi.mocked(appServerApi.workflowPreviews.replayWorkflowPreview).mockResolvedValue({ data: initial } as never);
    show(); await start(); fireEvent.click(screen.getByRole('button', { name: answer }));
    await waitFor(() => expect(appServerApi.workflowPreviews.replayWorkflowPreview).toHaveBeenCalledWith({ token: 'signed', events: [{ type: 'ANSWER', cursor, outcome }] }));
  });

  it('does not offer pass/fail or yes/no when the pinned hazardous answer is missing', async () => {
    const safety = { ...created, snapshot: { ...created.snapshot, sections: [{ ...created.snapshot.sections[0], rules: [{ ...created.snapshot.sections[0].rules[0], type: 'SAFETY_GATE' }] }] } };
    vi.mocked(appServerApi.workflowPreviews.createWorkflowPreview).mockResolvedValue({ data: safety } as never);
    show(); await start();
    expect(screen.queryByRole('button', { name: 'PASS' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'FAIL' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'YES' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'NO' })).not.toBeInTheDocument();
    expect(screen.getByText(/pinned hazardous answer is missing/)).toBeInTheDocument();
    expect(appServerApi.workflowPreviews.replayWorkflowPreview).not.toHaveBeenCalled();
  });

  it('provides matching preview translation keys and renders Dutch', async () => {
    expect(Object.keys(nl.preview).sort()).toEqual(Object.keys(en.preview).sort());
    expect(Object.keys(nl.preview.values).sort()).toEqual(Object.keys(en.preview.values).sort());
    await i18n.changeLanguage('nl');
    try {
      show();
      expect(screen.getByRole('heading', { name: 'Werkstroomvoorbeeld — alleen simulatie' })).toBeInTheDocument();
      expect(await screen.findByRole('textbox', { name: 'Apparaattype' })).toBeInTheDocument();
    } finally { await act(() => i18n.changeLanguage('en')); }
  });

  it('restores type and version parameters from URL and populates selections', async () => {
    show('/configurations/preview?type=2&version=4');
    expect(await screen.findByDisplayValue('Vacuum')).toBeInTheDocument();
    expect(await screen.findByDisplayValue('Version 2 (PUBLISHED)')).toBeInTheDocument();
  });

  it('supports deviceType and deviceFamily fallback query parameters', async () => {
    vi.mocked(deviceTypesService.searchDeviceTypes).mockResolvedValue([
      { id: 2, displayName: 'Vacuum', deviceFamilyId: 10 },
    ]);
    show('/configurations/preview?deviceType=2');
    expect(await screen.findByDisplayValue('Vacuum')).toBeInTheDocument();
  });

  it('updates URL when selecting device type and version and clears version on type change', async () => {
    const router = show('/configurations/preview');
    fireEvent.click(await screen.findByRole('textbox', { name: 'Device type' }));
    fireEvent.click(await screen.findByRole('option', { name: 'Vacuum' }));
    expect(router.state.location.search).toContain('type=2');

    fireEvent.click(await screen.findByRole('textbox', { name: 'Version' }));
    fireEvent.click(await screen.findByRole('option', { name: /Version 2 \(PUBLISHED\)/ }));
    expect(router.state.location.search).toContain('version=4');

    fireEvent.click(screen.getByRole('textbox', { name: 'Device type' }));
    fireEvent.click(await screen.findByRole('option', { name: 'Vacuum' }));
    expect(router.state.location.search).not.toContain('version=');
  });

  it('only lists device types that have an available configuration', async () => {
    vi.mocked(deviceTypesService.searchDeviceTypes).mockResolvedValue([
      { id: 2, displayName: 'Vacuum' },
      { id: 99, displayName: 'Unconfigured Toaster' },
    ]);
    show();
    fireEvent.click(await screen.findByRole('textbox', { name: 'Device type' }));
    expect(await screen.findByRole('option', { name: 'Vacuum' })).toBeInTheDocument();
    expect(screen.queryByRole('option', { name: 'Unconfigured Toaster' })).not.toBeInTheDocument();
  });

  it('renders split view with progress tree, answer tiles, and lifecycle bar', async () => {
    show();
    await start();
    expect(screen.getByText('Pinned source provenance')).toBeInTheDocument();
    expect(screen.getByText('Simulated outcomes')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'PASS' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'FAIL' })).toBeInTheDocument();
    expect(screen.getByText('Lifecycle Commands')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'GO BACK' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'TECH REVIEW' })).toBeEnabled();
    expect(screen.getByRole('button', { name: 'HOLD' })).toBeEnabled();
  });

  it('renders safety gate answer tiles with safe and hazardous badges', async () => {
    const safety = {
      ...created,
      snapshot: {
        ...created.snapshot,
        sections: [
          {
            ...created.snapshot.sections[0],
            rules: [
              {
                ...created.snapshot.sections[0].rules[0],
                type: 'SAFETY_GATE',
                hazardousAnswer: 'YES',
              },
            ],
          },
        ],
      },
    };
    vi.mocked(appServerApi.workflowPreviews.createWorkflowPreview).mockResolvedValue({
      data: safety,
    } as never);
    show();
    await start();
    expect(screen.getByText('Safe')).toBeInTheDocument();
    expect(screen.getByText('Hazardous')).toBeInTheDocument();
  });

  it('displays completion card when workflow reaches terminal status', async () => {
    vi.mocked(appServerApi.workflowPreviews.replayWorkflowPreview).mockResolvedValue({
      data: {
        ...initial,
        status: 'COMPLETED',
        cursor: null,
        outcomes: [['PASS']],
      },
    } as never);
    show();
    await start();
    fireEvent.click(screen.getByRole('button', { name: 'PASS' }));
    expect(
      await screen.findByText('Workflow Simulation Completed'),
    ).toBeInTheDocument();
  });

  it('renders outcomes in scroll area and scrolls active items into view', async () => {
    const scrollIntoViewMock = vi.fn();
    window.HTMLElement.prototype.scrollIntoView = scrollIntoViewMock;

    const multiSection = {
      ...created,
      snapshot: {
        ...created.snapshot,
        sections: [
          created.snapshot.sections[0],
          {
            occurrenceId: 'sec-2',
            displayName: 'Deep Inspection',
            phase: 'INSPECTION',
            rules: [
              {
                ruleId: 'r-deep',
                displayName: 'Check internal filter',
                type: 'INSPECTION_POINT',
              },
            ],
          },
        ],
      },
    };
    vi.mocked(appServerApi.workflowPreviews.createWorkflowPreview).mockResolvedValue({
      data: multiSection,
    } as never);
    show();
    await start();

    expect(screen.getByTestId('preview-outcomes-scroll-area')).toBeInTheDocument();
    expect(scrollIntoViewMock).toHaveBeenCalled();

    scrollIntoViewMock.mockClear();
    vi.mocked(appServerApi.workflowPreviews.replayWorkflowPreview).mockResolvedValue({
      data: {
        ...initial,
        cursor: { occurrenceId: 'sec-2', ruleId: 'r-deep' },
        outcomes: [['PASS'], []],
      },
    } as never);

    fireEvent.click(screen.getByRole('button', { name: 'PASS' }));
    await waitFor(() => expect(scrollIntoViewMock).toHaveBeenCalled());
  });
});

import { beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import i18n from 'i18next';
import en from '../../../public/locales/en/translation.json';
import nl from '../../../public/locales/nl/translation.json';
import WorkflowPreviewPage from './WorkflowPreviewPage';
import { appServerApi } from '../../services/api';
import { usersService } from '../../services/users.service';
import { deviceTypesService } from '../../services/device-types.service';

const auth = vi.hoisted(() => ({ role: 'supervisor', user: { hasRole: (role: string) => role === auth.role } }));
vi.mock('../../context/useAuth', () => ({ useAuth: () => ({ user: auth.user, initialized: true, loading: false }) }));
vi.mock('../../services/api', () => ({ appServerApi: { workflowPreviews: { createWorkflowPreview: vi.fn(), replayWorkflowPreview: vi.fn() } } }));
vi.mock('../../services/users.service', () => ({ usersService: { whoAmI: vi.fn() } }));
vi.mock('../../services/device-types.service', () => ({ deviceTypesService: { searchDeviceTypes: vi.fn() } }));

const cursor = { occurrenceId: 's', ruleId: 'r' };
const initial = { cursor, status: 'IN_PROGRESS', priority: null, intendedDisposition: null, outcomes: [[]], scores: [null] };
const created = { token: 'signed', state: initial, snapshot: { formatVersion: 3, sourceConfigurations: [{ id: 1, versionNumber: 1, status: 'PUBLISHED', configurationSet: { id: 1, displayName: 'Family', scopeType: 'ORGANIZATION' } }], sections: [{ occurrenceId: 's', displayName: 'Inspection', rules: [{ ruleId: 'r', displayName: 'Inspect', type: 'INSPECTION_POINT', instructions: 'Look' }] }] } };

function show() { render(<MantineProvider><WorkflowPreviewPage /></MantineProvider>); }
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
  });
  it('labels simulation, replays accepted history and displays outcomes', async () => {
    vi.mocked(appServerApi.workflowPreviews.replayWorkflowPreview).mockResolvedValue({ data: { ...initial, status: 'COMPLETED', cursor: null, outcomes: [['PASS']], scores: [{ numerator: 1, denominator: 1 }] } } as never);
    show(); await start();
    expect(screen.getByText(/simulation only/)).toBeInTheDocument();
    expect(screen.getByText('Family: 1')).toBeInTheDocument();
    expect(screen.getByText(/Evidence and repair are not supported/)).toBeInTheDocument();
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
  it('supports review but not repair after escalation', async () => {
    vi.mocked(appServerApi.workflowPreviews.replayWorkflowPreview).mockResolvedValue({ data: { ...initial, status: 'ESCALATED', priority: 'NORMAL' } } as never);
    show(); await start(); fireEvent.click(screen.getByRole('button', { name: 'TECH REVIEW' }));
    expect(await screen.findByText('Repair decisions are not supported.')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'REPAIR' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'TERMINATE' })).toBeDisabled();
    fireEvent.change(screen.getByLabelText('Review justification'), { target: { value: 'Reviewed' } });
    fireEvent.click(screen.getByRole('button', { name: 'TERMINATE' }));
    await waitFor(() => expect(appServerApi.workflowPreviews.replayWorkflowPreview).toHaveBeenCalledTimes(2));
    expect(vi.mocked(appServerApi.workflowPreviews.replayWorkflowPreview).mock.calls[1][0].events).toHaveLength(2);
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
    expect(screen.queryByRole('button', { name: /evidence|repair/i })).not.toBeInTheDocument();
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
      expect(screen.getByText(/Bewijsmateriaal en reparatie worden niet ondersteund/)).toBeInTheDocument();
    } finally { await act(() => i18n.changeLanguage('en')); }
  });
});
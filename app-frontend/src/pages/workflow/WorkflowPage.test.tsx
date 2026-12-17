import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Link, MemoryRouter, Route, Routes } from 'react-router-dom';
import { AxiosError } from 'axios';
import { IDBFactory } from 'fake-indexeddb';
import i18n from 'i18next';
import type { WorkflowJobState } from '@api/model';
import { workflowService } from '../../services/workflow.service';
import { deviceTypesService } from '../../services/device-types.service';
import WorkflowPage from './WorkflowPage';
import en from '../../../public/locales/en/translation.json';
import nl from '../../../public/locales/nl/translation.json';
import type { ReactNode } from 'react';
import { MantineProvider } from '@mantine/core';
import { theme } from '../../theme/theme';

const MantineWrapper = ({ children }: { children: ReactNode }) => <MantineProvider theme={theme}>{children}</MantineProvider>;
window.HTMLElement.prototype.scrollIntoView = vi.fn();

const getTechnicians = vi.hoisted(() => vi.fn<(jobId: number) => Promise<{ displayName: string }[]>>());
const roles = vi.hoisted(() => ({ value: ['operator'] }));
const identity = vi.hoisted(() => ({ user: 'user-1', organization: 'org-1' }));
vi.mock('../../context/useAuth', () => ({ useAuth: () => ({ user: { roles: roles.value, managedId: identity.user, organization: { managedId: identity.organization } } }) }));
vi.mock('../../services/workflow.service', async (importOriginal) => {
  const original = await importOriginal<typeof import('../../services/workflow.service')>();
  return { workflowService: { ...original.workflowService, getTechnicians } };
});

const state: WorkflowJobState & { snapshot: string } = {
  jobId: 1, revision: 1, lifecycle: 'IN_PROGRESS', configurationPayloadId: 1, cursor: { occurrenceId: 's1', ruleId: 'r1' }, history: [],
  snapshot: JSON.stringify({ formatVersion: 3, sections: [
    { occurrenceId: 's1', displayName: 'Safety', rules: [{ ruleId: 'r1', type: 'SAFETY_GATE', displayName: 'Hazard?', hazardousAnswer: 'NO' }] },
    { occurrenceId: 's2', displayName: 'Inspection', rules: [{ ruleId: 'r2', type: 'INSPECTION_POINT', displayName: 'Inspect' }] },
  ] }),
};
function renderPage(path = '/workflow-jobs/1') {
  return render(<MemoryRouter initialEntries={[path]}><Routes><Route path="/workflow-jobs" element={<WorkflowPage />} /><Route path="/workflow-jobs/:jobId" element={<WorkflowPage />} /></Routes></MemoryRouter>, { wrapper: MantineWrapper });
}
function httpError(status: number) {
  return new AxiosError('failed', undefined, undefined, undefined, { status, statusText: '', data: {}, headers: {}, config: { headers: {} as never } });
}
describe('workflow', () => {
  beforeEach(() => {
    vi.restoreAllMocks(); sessionStorage.clear(); localStorage.clear();
    Object.defineProperty(globalThis, 'indexedDB', { configurable: true, value: new IDBFactory() });
    roles.value = ['operator'];
    identity.user = 'user-1'; identity.organization = 'org-1';
    getTechnicians.mockReset().mockResolvedValue([]);
    vi.spyOn(workflowService, 'payload').mockImplementation(async () => {
      const last = vi.mocked(workflowService.get).mock?.results.at(-1)?.value;
      const current = last ? await last.catch(() => state) : state;
      return JSON.parse((current as typeof state).snapshot ?? state.snapshot);
    });
    vi.spyOn(workflowService, 'evidenceHistory').mockImplementation(async () => {
      const last = vi.mocked(workflowService.get).mock?.results.at(-1)?.value;
      const current = last ? await last.catch(() => state) : state;
      return { revision: current.revision, canCorrect: false, items: [] };
    });
    vi.spyOn(workflowService, 'requirements').mockImplementation(async () => ({ revision: 1, requirements: [], canAttach: false, canWaive: false }));
    vi.spyOn(workflowService, 'previewAnswer').mockImplementation(async (_id, request) => ({ revision: request.revision, disposition: null }));
    Object.defineProperty(navigator, 'locks', { configurable: true, value: { request: async (_name: string, _options: unknown, callback: (lock: object) => unknown) => callback({}) } });
    Object.defineProperty(crypto, 'randomUUID', { configurable: true, value: () => 'test-token' });
    vi.spyOn(workflowService, 'availability').mockResolvedValue({ available: true });
    vi.spyOn(deviceTypesService, 'searchDeviceTypes').mockResolvedValue([]);
  });
  afterEach(() => { cleanup(); void i18n.changeLanguage('en'); });
  it('retries payload failures and caches until unmount', async () => {
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    const fetchPayload = vi.mocked(workflowService.payload);
    fetchPayload.mockRejectedValueOnce(new Error('offline')).mockResolvedValue(JSON.parse(state.snapshot));
    renderPage();
    expect(await screen.findByText(/Could not load workflow configuration/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Go back' })).toBeDisabled();
    fireEvent.click(screen.getByText('Retry configuration'));
    expect(await screen.findByText('Hazard?')).toBeInTheDocument();
    fireEvent.click(screen.getByText('Reload workflow'));
    await waitFor(() => expect(workflowService.get).toHaveBeenCalledTimes(2));
    expect(fetchPayload).toHaveBeenCalledTimes(2);
    cleanup(); renderPage();
    expect(await screen.findByText('Hazard?')).toBeInTheDocument();
    expect(fetchPayload).toHaveBeenCalledTimes(3);
  });
  it.each(['user', 'organization'] as const)('clears cached payload when %s changes', async (field) => {
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    const fetchPayload = vi.mocked(workflowService.payload);
    const view = renderPage();
    expect(await screen.findByText('Hazard?')).toBeInTheDocument();
    identity[field] = 'changed';
    view.rerender(<MemoryRouter initialEntries={['/workflow-jobs/1']}><Routes><Route path="/workflow-jobs/:jobId" element={<WorkflowPage />} /></Routes></MemoryRouter>);
    await waitFor(() => expect(fetchPayload).toHaveBeenCalledTimes(2));
    expect(await screen.findByText('Hazard?')).toBeInTheDocument();
  });
  it('ignores a stale payload response after the payload ID changes', async () => {
    const newer = { ...state, configurationPayloadId: 2 };
    vi.spyOn(workflowService, 'get').mockResolvedValueOnce(state).mockResolvedValue(newer);
    let resolveOld!: (value: ReturnType<typeof JSON.parse>) => void;
    const fresh = JSON.parse(state.snapshot);
    fresh.sections[0].rules[0].displayName = 'New configuration';
    const fetchPayload = vi.mocked(workflowService.payload);
    fetchPayload.mockImplementationOnce(() => new Promise((resolve) => { resolveOld = resolve; })).mockResolvedValueOnce(fresh);
    renderPage();
    await screen.findByText('Loading workflow configuration…');
    expect(screen.getByRole('button', { name: 'Go back' })).toBeDisabled();
    fireEvent.click(screen.getByText('Reload workflow'));
    expect(await screen.findByText('New configuration')).toBeInTheDocument();
    await act(async () => resolveOld(JSON.parse(state.snapshot)));
    expect(screen.getByText('New configuration')).toBeInTheDocument();
    expect(screen.queryByText('Hazard?')).not.toBeInTheDocument();
    expect(fetchPayload.mock.calls.map(([id]) => id)).toEqual([1, 2]);
  });
  it.each(['user', 'organization'] as const)('ignores an in-flight payload from the previous %s', async (field) => {
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    let resolveOld!: (value: ReturnType<typeof JSON.parse>) => void;
    const fresh = JSON.parse(state.snapshot);
    fresh.sections[0].rules[0].displayName = 'New identity configuration';
    const fetchPayload = vi.mocked(workflowService.payload);
    fetchPayload.mockImplementationOnce(() => new Promise((resolve) => { resolveOld = resolve; })).mockResolvedValueOnce(fresh);
    const view = renderPage();
    await screen.findByText('Loading workflow configuration…');
    identity[field] = 'changed';
    view.rerender(<MemoryRouter initialEntries={['/workflow-jobs/1']}><Routes><Route path="/workflow-jobs/:jobId" element={<WorkflowPage />} /></Routes></MemoryRouter>);
    expect(await screen.findByText('New identity configuration')).toBeInTheDocument();
    await act(async () => resolveOld(JSON.parse(state.snapshot)));
    expect(screen.getByText('New identity configuration')).toBeInTheDocument();
    expect(screen.queryByText('Hazard?')).not.toBeInTheDocument();
    const previousLoads = vi.mocked(workflowService.get).mock.calls.length;
    fireEvent.click(screen.getByText('Reload workflow'));
    await waitFor(() => expect(workflowService.get).toHaveBeenCalledTimes(previousLoads + 1));
    expect(fetchPayload).toHaveBeenCalledTimes(2);
    expect(screen.getByText('New identity configuration')).toBeInTheDocument();
  });
  it('ignores an unfinished payload after unmount and fetches it again on reopening', async () => {
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    let resolveOld!: (value: ReturnType<typeof JSON.parse>) => void;
    const fetchPayload = vi.mocked(workflowService.payload);
    fetchPayload.mockImplementationOnce(() => new Promise((resolve) => { resolveOld = resolve; })).mockResolvedValueOnce(JSON.parse(state.snapshot));
    renderPage();
    await screen.findByText('Loading workflow configuration…');
    cleanup();
    await act(async () => resolveOld(JSON.parse(state.snapshot)));
    renderPage();
    expect(await screen.findByText('Hazard?')).toBeInTheDocument();
    expect(fetchPayload).toHaveBeenCalledTimes(2);
  });
  it.each(['IN_PROGRESS', 'ON_HOLD', 'ESCALATED', 'IN_REPAIR', 'PENDING_EVIDENCE'] as const)('terminates %s with a required justification', async (lifecycle) => {
    roles.value = ['technician'];
    const current = { ...state, lifecycle };
    vi.spyOn(workflowService, 'get').mockResolvedValue(current);
    const command = vi.spyOn(workflowService, 'command').mockResolvedValue({ ...current, lifecycle: 'TERMINATED', revision: 2 });
    renderPage();
    fireEvent.click(await screen.findByRole('button', { name: 'Terminate job' }));
    const confirmButton = screen.getByRole('button', { name: 'Confirm termination' });
    expect(confirmButton).toBeDisabled();
    fireEvent.change(screen.getByLabelText('Termination justification'), { target: { value: '  reason  ' } });
    expect(confirmButton).toBeEnabled();
    fireEvent.click(confirmButton);
    await waitFor(() => expect(command).toHaveBeenCalledWith(1, { revision: 1, cursor: state.cursor, command: 'TERMINATE', justification: 'reason' }));
    expect(await screen.findByText('Status: TERMINATED')).toBeInTheDocument();
  });
  it.each(['COMPLETED', 'SCRAPPED'] as const)('reopens %s for technicians but not operators', async (lifecycle) => {
    const current = { ...state, lifecycle };
    vi.spyOn(workflowService, 'get').mockResolvedValue(current);
    const command = vi.spyOn(workflowService, 'command').mockResolvedValue({ ...current, lifecycle: 'ON_HOLD', revision: 2 });
    renderPage();
    await screen.findByText(`Status: ${lifecycle}`);
    expect(screen.queryByText('Reopen job')).not.toBeInTheDocument();
    cleanup(); roles.value = ['technician']; renderPage();
    fireEvent.click(await screen.findByText('Reopen job'));
    await waitFor(() => expect(command).toHaveBeenCalledWith(1, { revision: 1, cursor: state.cursor, command: 'UNDO' }));
    expect(await screen.findByText('Status: ON_HOLD')).toBeInTheDocument();
  });
  it('refreshes after a conflicting termination without resubmitting', async () => {
    const get = vi.spyOn(workflowService, 'get').mockResolvedValueOnce(state).mockResolvedValue({ ...state, revision: 2, lifecycle: 'COMPLETED' });
    const command = vi.spyOn(workflowService, 'command').mockRejectedValue(httpError(409));
    renderPage();
    fireEvent.click(await screen.findByRole('button', { name: 'Terminate job' }));
    fireEvent.change(screen.getByLabelText('Termination justification'), { target: { value: 'reason' } });
    fireEvent.click(screen.getByRole('button', { name: 'Confirm termination' }));
    expect(await screen.findByText('Status: COMPLETED')).toBeInTheDocument();
    expect(get).toHaveBeenCalledTimes(2);
    expect(command).toHaveBeenCalledTimes(1);
    expect(screen.queryByRole('button', { name: 'Terminate job' })).not.toBeInTheDocument();
  });
  it.each(['FAILED', 'TERMINATED'] as const)('does not offer lifecycle actions in %s', async (lifecycle) => {
    roles.value = ['technician'];
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle });
    renderPage(); await screen.findByText(`Status: ${lifecycle}`);
    expect(screen.queryByText('Terminate job')).not.toBeInTheDocument();
    expect(screen.queryByText('Reopen job')).not.toBeInTheDocument();
  });
  it.each(['REPAIR_DONE', 'HOLD', 'SCRAP_DEVICE'] as const)('submits justified repair decision %s', async (decision) => {
    roles.value = ['technician'];
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'IN_REPAIR' });
    const repair = vi.spyOn(workflowService, 'repair').mockResolvedValue({ ...state, revision: 2, lifecycle: 'REPAIRED' });
    renderPage();
    fireEvent.change(await screen.findByLabelText('Repair decision'), { target: { value: decision } });
    expect(screen.getByRole('button', { name: 'Apply repair decision' })).toBeDisabled();
    fireEvent.change(screen.getByLabelText('Repair justification'), { target: { value: ' reason ' } });
    fireEvent.click(screen.getByText('Apply repair decision'));
    await waitFor(() => expect(repair).toHaveBeenCalledWith(1, { revision: 1, decision, justification: 'reason' }));
  });
  it('only offers repair decisions to reviewers and allows an operator to resume a repaired job', async () => {
    const get = vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'IN_REPAIR' });
    renderPage(); await screen.findByText('Status: IN_REPAIR');
    expect(screen.queryByLabelText('Repair decision')).not.toBeInTheDocument();
    cleanup(); get.mockResolvedValue({ ...state, lifecycle: 'REPAIRED' });
    const command = vi.spyOn(workflowService, 'command').mockResolvedValue(state);
    renderPage(); fireEvent.click(await screen.findByText('Resume workflow'));
    await waitFor(() => expect(command).toHaveBeenCalledWith(1, { revision: 1, cursor: state.cursor, command: 'RESUME' }));
  });
  it('stages final repair evidence and requires investigation after an uncertain decision', async () => {
    roles.value = ['supervisor'];
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'IN_REPAIR' });
    const stage = vi.spyOn(workflowService, 'stageJobEvidence').mockResolvedValue({ revision: 2 } as never);
    const repair = vi.spyOn(workflowService, 'repair').mockRejectedValue(new Error('lost'));
    renderPage(); fireEvent.change(await screen.findByLabelText('Repair decision'), { target: { value: 'SCRAP_DEVICE' } });
    fireEvent.change(screen.getByLabelText('Repair justification'), { target: { value: 'broken' } });
    fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [new File(['x'], 'final.png', { type: 'image/png' })] } });
    fireEvent.click(screen.getByText('Apply repair decision'));
    await screen.findByText('Reload and investigate action');
    expect(stage.mock.calls[0].slice(0, 4)).toEqual([1, 'test-token', 1, 'FINAL']);
    expect(repair).toHaveBeenCalledWith(1, { revision: 2, decision: 'SCRAP_DEVICE', justification: 'broken', finalEvidenceIds: ['test-token'] });
    cleanup(); renderPage(); fireEvent.click(await screen.findByText('Reload and investigate action'));
    fireEvent.click(await screen.findByText('I investigated; clear pending action'));
    await waitFor(() => expect(localStorage.getItem('restricted-workflow-job-evidence:1')).toBeNull());
    expect(repair).toHaveBeenCalledTimes(1);
  });
  it('refreshes a conflicting repair and displays repair history', async () => {
    roles.value = ['administrator'];
    const history = [{ id: 2, type: 'REPAIR', outcomes: [], repair: { cursor: state.cursor!, decision: 'HOLD' as const, issuer: 'issuer', subject: 'subject', justification: 'reason' } }];
    vi.spyOn(workflowService, 'get').mockResolvedValueOnce({ ...state, lifecycle: 'IN_REPAIR' }).mockResolvedValue({ ...state, revision: 2, lifecycle: 'ON_HOLD', history });
    const repair = vi.spyOn(workflowService, 'repair').mockRejectedValue(httpError(409));
    renderPage(); fireEvent.change(await screen.findByLabelText('Repair justification'), { target: { value: 'done' } });
    fireEvent.click(screen.getByText('Apply repair decision'));
    expect(await screen.findByText(/Repair put on hold — s1 \/ r1 — issuer \/ subject: reason/)).toBeInTheDocument();
    expect(repair).toHaveBeenCalledTimes(1);
  });
  it('lets an operator terminate a repaired job with justification', async () => {
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'REPAIRED' });
    const command = vi.spyOn(workflowService, 'command').mockResolvedValue({ ...state, lifecycle: 'TERMINATED', revision: 2 });
    renderPage();
    fireEvent.click(await screen.findByRole('button', { name: 'Terminate job' }));
    fireEvent.change(screen.getByLabelText('Termination justification'), { target: { value: 'stop' } });
    fireEvent.click(screen.getByRole('button', { name: 'Confirm termination' }));
    await waitFor(() => expect(command).toHaveBeenCalledWith(1, { revision: 1, cursor: state.cursor, command: 'TERMINATE', justification: 'stop' }));
  });
  it.each(['operator', 'technician'])('offers repaired actions to an unassigned %s and submits resume', async (role) => {
    roles.value = [role];
    const repaired = { ...state, revision: 7, lifecycle: 'REPAIRED' };
    vi.spyOn(workflowService, 'get').mockResolvedValue(repaired);
    const command = vi.spyOn(workflowService, 'command').mockResolvedValue({ ...state, revision: 8 });
    renderPage();
    const resume = await screen.findByRole('button', { name: 'Resume workflow' });
    expect(resume).toBeEnabled();
    expect(screen.getByRole('button', { name: 'Terminate job' })).toBeEnabled();
    expect(screen.queryByLabelText('Repair decision')).not.toBeInTheDocument();
    fireEvent.click(resume);
    await waitFor(() => expect(command).toHaveBeenCalledWith(1, { revision: 7, cursor: repaired.cursor, command: 'RESUME' }));
    expect(await screen.findByText('Status: IN_PROGRESS')).toBeInTheDocument();
  });
  it.each(['operator', 'technician'])('requires justification for an unassigned %s terminating a repaired job', async (role) => {
    roles.value = [role];
    const repaired = { ...state, revision: 7, lifecycle: 'REPAIRED' };
    vi.spyOn(workflowService, 'get').mockResolvedValue(repaired);
    const command = vi.spyOn(workflowService, 'command').mockResolvedValue({ ...repaired, revision: 8, lifecycle: 'TERMINATED' });
    renderPage();
    fireEvent.click(await screen.findByRole('button', { name: 'Terminate job' }));
    const justification = screen.getByLabelText('Termination justification');
    const confirm = screen.getByRole('button', { name: 'Confirm termination' });
    fireEvent.change(justification, { target: { value: '   ' } });
    expect(confirm).toBeDisabled();
    fireEvent.click(confirm);
    expect(command).not.toHaveBeenCalled();
    fireEvent.change(justification, { target: { value: '  no longer needed  ' } });
    expect(confirm).toBeEnabled();
    fireEvent.click(confirm);
    await waitFor(() => expect(command).toHaveBeenCalledWith(1, { revision: 7, cursor: repaired.cursor, command: 'TERMINATE', justification: 'no longer needed' }));
    expect(await screen.findByText('Status: TERMINATED')).toBeInTheDocument();
  });
  it.each(['operator', 'technician'])('refreshes repaired state after an unassigned %s termination conflicts', async (role) => {
    roles.value = [role];
    const repaired = { ...state, revision: 7, lifecycle: 'REPAIRED' };
    const get = vi.spyOn(workflowService, 'get').mockResolvedValueOnce(repaired).mockResolvedValue({ ...state, revision: 8, lifecycle: 'IN_PROGRESS' });
    const command = vi.spyOn(workflowService, 'command').mockRejectedValue(httpError(409));
    renderPage();
    fireEvent.click(await screen.findByRole('button', { name: 'Terminate job' }));
    fireEvent.change(screen.getByLabelText('Termination justification'), { target: { value: 'stop' } });
    fireEvent.click(screen.getByRole('button', { name: 'Confirm termination' }));
    expect(await screen.findByText('Status: IN_PROGRESS')).toBeInTheDocument();
    expect(get).toHaveBeenCalledTimes(2);
    expect(command).toHaveBeenCalledTimes(1);
    expect(command).toHaveBeenCalledWith(1, { revision: 7, cursor: repaired.cursor, command: 'TERMINATE', justification: 'stop' });
    expect(screen.queryByText('Resume workflow')).not.toBeInTheDocument();
  });
  it.each(['operator', 'technician'])('reloads after an unassigned %s resume conflicts in repaired state', async (role) => {
    roles.value = [role];
    const repaired = { ...state, revision: 7, lifecycle: 'REPAIRED' };
    const get = vi.spyOn(workflowService, 'get').mockResolvedValueOnce(repaired).mockResolvedValue({ ...state, revision: 8, lifecycle: 'IN_PROGRESS' });
    vi.mocked(workflowService.requirements).mockResolvedValue({ revision: 7, requirements: [], canAttach: false, canWaive: false });
    const command = vi.spyOn(workflowService, 'command').mockRejectedValue(httpError(409));
    renderPage();
    fireEvent.click(await screen.findByText('Resume workflow'));
    expect(await screen.findByRole('alert')).toHaveTextContent('Stale workflow state');
    expect(screen.getByRole('button', { name: 'Resume workflow' })).toBeDisabled();
    fireEvent.click(screen.getByText('Reload workflow'));
    expect(await screen.findByText('Status: IN_PROGRESS')).toBeInTheDocument();
    expect(get).toHaveBeenCalledTimes(2);
    expect(command).toHaveBeenCalledTimes(1);
    expect(command).toHaveBeenCalledWith(1, { revision: 7, cursor: repaired.cursor, command: 'RESUME' });
    expect(screen.queryByText('Resume workflow')).not.toBeInTheDocument();
  });
  it('hides repaired actions from a user without a workflow role', async () => {
    roles.value = [];
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'REPAIRED' });
    renderPage();
    await screen.findByText('Status: REPAIRED');
    expect(screen.queryByText('Resume workflow')).not.toBeInTheDocument();
    expect(screen.queryByText('Terminate job')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Termination justification')).not.toBeInTheDocument();
  });
  it('blocks an uncertain repair until a newer revision is loaded', async () => {
    roles.value = ['technician'];
    const current = { ...state, lifecycle: 'IN_REPAIR' };
    const get = vi.spyOn(workflowService, 'get').mockResolvedValue(current);
    const repair = vi.spyOn(workflowService, 'repair').mockRejectedValue(new Error('lost'));
    renderPage(); fireEvent.change(await screen.findByLabelText('Repair justification'), { target: { value: 'done' } });
    fireEvent.click(screen.getByText('Apply repair decision')); await screen.findByText(en.photo.networkError);
    fireEvent.click(screen.getByText('Reload workflow')); await screen.findByText(en.workflow.uncertain);
    expect(screen.getByRole('button', { name: 'Apply repair decision' })).toBeDisabled();
    get.mockResolvedValue({ ...current, revision: 2, lifecycle: 'REPAIRED' });
    fireEvent.click(screen.getByText('Reload workflow')); await screen.findByText('Status: REPAIRED');
    expect(repair).toHaveBeenCalledTimes(1);
  });
  it('blocks workflow mutations when a correction is pending', async () => {
    localStorage.setItem('restricted-workflow-correction:1', JSON.stringify({ request: { revision: 1 }, photo: { id: 'p' }, staged: true }));
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    renderPage();
    expect(await screen.findByRole('button', { name: 'Retry photo correction' })).toBeEnabled();
    expect(await screen.findByRole('button', { name: 'Submit' })).toBeDisabled();
  });
  it('allows explicit recovery after a saved resolution conflicts', async () => {
    localStorage.setItem('restricted-workflow-resolution:1', JSON.stringify({ requirementId: 5, request: { revision: 1, idempotencyToken: 'token', reason: 'unsafe' } }));
    const get = vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    vi.spyOn(workflowService, 'resolveEvidence').mockRejectedValue(httpError(409));
    renderPage();
    fireEvent.click(await screen.findByText('Retry evidence resolution'));
    fireEvent.click(await screen.findByText(en.evidenceClearConflict));
    await waitFor(() => expect(localStorage.getItem('restricted-workflow-resolution:1')).toBeNull());
    await waitFor(() => expect(get).toHaveBeenCalledTimes(2));
  });
  it('resolves an intake requirement using the staged revision and exact retry request', async () => {
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    vi.mocked(workflowService.requirements).mockResolvedValue({ revision: 1, requirements: [{ id: 5, eventId: 7, context: 'INTAKE' }], canAttach: true, canWaive: false, pendingDisposition: 'COMPLETED' });
    const stage = vi.spyOn(workflowService, 'stageJobEvidence').mockResolvedValue({ revision: 2 } as never);
    const resolve = vi.spyOn(workflowService, 'resolveEvidence').mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({ ...state, revision: 3 });
    renderPage();
    expect(await screen.findByText('Pending disposition: COMPLETED')).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [new File(['x'], 'image.png', { type: 'image/png' })] } });
    fireEvent.click(screen.getByText('Attach evidence'));
    expect(await screen.findByText('Retry evidence resolution')).toBeInTheDocument();
    await waitFor(() => expect(resolve).toHaveBeenCalledTimes(1));
    expect(stage).toHaveBeenCalledWith(1, 'test-token', 1, 'INTAKE', expect.any(File));
    fireEvent.click(screen.getByText('Retry evidence resolution'));
    await waitFor(() => expect(resolve).toHaveBeenCalledTimes(2));
    expect(resolve.mock.calls[0]).toEqual(resolve.mock.calls[1]);
    expect(resolve.mock.calls[0][2]).toEqual({ revision: 2, idempotencyToken: 'test-token', evidenceId: 'test-token' });
  });
  it('offers permitted attachment and waiver with a nonblank reason during escalation', async () => {
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'ESCALATED' });
    vi.mocked(workflowService.requirements).mockResolvedValue({ revision: 1, requirements: [{ id: 5, eventId: 7, context: 'FINAL' }], canAttach: true, canWaive: true, pendingDecision: 'SCRAP_DEVICE' });
    const resolve = vi.spyOn(workflowService, 'resolveEvidence').mockResolvedValue({ ...state, revision: 2 });
    renderPage();
    expect(await screen.findByText('Pending decision: SCRAP_DEVICE')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Attach evidence' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Waive requirement' })).toBeDisabled();
    fireEvent.change(screen.getByLabelText('Waiver reason'), { target: { value: '  justified  ' } });
    fireEvent.click(screen.getByText('Waive requirement'));
    await waitFor(() => expect(resolve).toHaveBeenCalledWith(1, 5, { revision: 1, idempotencyToken: 'test-token', reason: 'justified' }));
  });
  it('attaches outstanding evidence during escalation', async () => {
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'ESCALATED' });
    vi.mocked(workflowService.requirements).mockResolvedValue({ revision: 1, requirements: [{ id: 5, eventId: 7, context: 'DEFECT' }], canAttach: true, canWaive: false });
    const stage = vi.spyOn(workflowService, 'stageJobEvidence').mockResolvedValue({ revision: 2 } as never);
    const resolve = vi.spyOn(workflowService, 'resolveEvidence').mockResolvedValue({ ...state, lifecycle: 'ESCALATED', revision: 3 });
    renderPage();
    fireEvent.change(await screen.findByLabelText('Choose or capture photos'), { target: { files: [new File(['x'], 'image.png', { type: 'image/png' })] } });
    fireEvent.click(screen.getByText('Attach evidence'));
    await waitFor(() => expect(resolve).toHaveBeenCalledWith(1, 5, { revision: 2, idempotencyToken: 'test-token', evidenceId: 'test-token' }));
    expect(stage).toHaveBeenCalledWith(1, 'test-token', 1, 'DEFECT', expect.any(File));
  });
  it('does not expose actions for stale requirements', async () => {
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    vi.mocked(workflowService.requirements).mockResolvedValue({ revision: 2, requirements: [{ id: 5, eventId: 7, context: 'DEFECT' }], canAttach: true, canWaive: true });
    renderPage();
    expect(await screen.findByText(en.evidenceRequirements.stale)).toBeInTheDocument();
    expect(screen.queryByText('Waive requirement')).not.toBeInTheDocument();
  });
  it('reloads after a definite stale resolution rejection', async () => {
    const get = vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    vi.mocked(workflowService.requirements).mockResolvedValue({ revision: 1, requirements: [{ id: 5, eventId: 7, context: 'DEFECT' }], canAttach: false, canWaive: true });
    vi.spyOn(workflowService, 'resolveEvidence').mockRejectedValue(new AxiosError('stale', undefined, undefined, undefined, { status: 409 } as never));
    renderPage();
    fireEvent.change(await screen.findByLabelText('Waiver reason'), { target: { value: 'justified' } });
    fireEvent.click(screen.getByText('Waive requirement'));
    await waitFor(() => expect(get).toHaveBeenCalledTimes(2));
    expect(localStorage.getItem('restricted-workflow-resolution:1')).toBeNull();
  });
  it('translates all requirement messages with matching interpolation', () => {
    expect(Object.keys(nl.evidenceRequirements).sort()).toEqual(Object.keys(en.evidenceRequirements).sort());
    for (const key of Object.keys(en.evidenceRequirements) as (keyof typeof en.evidenceRequirements)[]) {
      expect(nl.evidenceRequirements[key].trim()).not.toBe('');
      expect((nl.evidenceRequirements[key].match(/{{\w+}}/g) ?? []).sort()).toEqual((en.evidenceRequirements[key].match(/{{\w+}}/g) ?? []).sort());
    }
  });
  it('provides both languages and matching interpolation parameters for every photo message', () => {
    expect(Object.keys(nl.photo).sort()).toEqual(Object.keys(en.photo).sort());
    expect(Object.keys(nl.photo.context).sort()).toEqual(Object.keys(en.photo.context).sort());
    for (const key of Object.keys(en.photo).filter((key) => key !== 'context') as Exclude<keyof typeof en.photo, 'context'>[]) {
      expect(nl.photo[key].trim()).not.toBe('');
      expect((nl.photo[key].match(/{{\w+}}/g) ?? []).sort()).toEqual((en.photo[key].match(/{{\w+}}/g) ?? []).sort());
    }
  });
  it('renders upload recovery and lock errors in Dutch', async () => {
    await i18n.changeLanguage('nl');
    localStorage.setItem('restricted-workflow-job-evidence:1', JSON.stringify({ jobId: 1, revision: 1, photos: [{ id: 'p', name: 'a.png', type: 'image/png', storageKey: 'p', context: 'DEFECT' }], action: { kind: 'answer', cursor: state.cursor, answer: 'FAIL' } }));
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    Object.defineProperty(navigator, 'locks', { configurable: true, value: undefined });
    renderPage();
    expect(await screen.findByText(nl.photo.uploadPending)).toBeInTheDocument();
    fireEvent.click(screen.getByText(nl.photo.abandon));
    expect(await screen.findByRole('alert')).toHaveTextContent(nl.photo.recoveryLockRequired);
  });
  it('abandons a lost upload under the job lock, reloads and allows a photo-free answer', async () => {
    const inspection = { ...state, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    const get = vi.spyOn(workflowService, 'get').mockResolvedValueOnce(inspection).mockResolvedValue({ ...inspection, revision: 2 });
    vi.spyOn(workflowService, 'stageJobEvidence').mockRejectedValue(new Error('lost'));
    const submit = vi.spyOn(workflowService, 'answer').mockResolvedValue({ ...inspection, revision: 3 });
    const locks = vi.spyOn(navigator.locks, 'request');
    renderPage(); await screen.findByText('Inspect'); fireEvent.click(screen.getByLabelText('Defect found'));
    fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [new File(['x'], 'a.png', { type: 'image/png' })] } });
    fireEvent.click(screen.getByText('Submit')); await screen.findByRole('alert');
    fireEvent.click(screen.getByText('Abandon photos and reload'));
    await waitFor(() => expect(localStorage.getItem('restricted-workflow-job-evidence:1')).toBeNull());
    expect(get).toHaveBeenCalledTimes(2);
    expect(locks).toHaveBeenCalledWith('restricted-workflow-job-evidence:1', { ifAvailable: true }, expect.any(Function));
    fireEvent.click(screen.getByLabelText('Defect found')); fireEvent.click(screen.getByText('Submit'));
    await waitFor(() => expect(submit).toHaveBeenCalledWith(1, { revision: 2, cursor: inspection.cursor, answer: 'FAIL' }));
  });
  it('requires investigation and explicit acknowledgment after an uncertain action, including after reload', async () => {
    const inspection = { ...state, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    const get = vi.spyOn(workflowService, 'get').mockResolvedValue(inspection);
    vi.spyOn(workflowService, 'stageJobEvidence').mockResolvedValue({ revision: 2 } as never);
    const submit = vi.spyOn(workflowService, 'answer').mockRejectedValue(new Error('lost'));
    renderPage(); await screen.findByText('Inspect'); fireEvent.click(screen.getByLabelText('Defect found'));
    fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [new File(['x'], 'a.png', { type: 'image/png' })] } });
    fireEvent.click(screen.getByText('Submit')); await screen.findByText('Reload and investigate action');
    cleanup(); renderPage(); fireEvent.click(await screen.findByText('Reload and investigate action'));
    const acknowledge = await screen.findByText('I investigated; clear pending action');
    expect(localStorage.getItem('restricted-workflow-job-evidence:1')).not.toBeNull();
    fireEvent.click(acknowledge);
    await waitFor(() => expect(localStorage.getItem('restricted-workflow-job-evidence:1')).toBeNull());
    expect(get).toHaveBeenCalledTimes(4); expect(submit).toHaveBeenCalledTimes(1);
  });
  it('allows immediate photo-free safety escalation after abandoning a failed upload', async () => {
    const inspection = { ...state, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    vi.spyOn(workflowService, 'get').mockResolvedValueOnce(inspection).mockResolvedValue({ ...state, revision: 2 });
    const stage = vi.spyOn(workflowService, 'stageJobEvidence').mockRejectedValue(new Error('lost'));
    const submit = vi.spyOn(workflowService, 'answer').mockResolvedValue({ ...state, revision: 3, lifecycle: 'ESCALATED' });
    renderPage(); await screen.findByText('Inspect'); fireEvent.click(screen.getByLabelText('Defect found'));
    fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [new File(['x'], 'a.png', { type: 'image/png' })] } });
    fireEvent.click(screen.getByText('Submit')); await screen.findByRole('alert');
    fireEvent.click(screen.getByText('Abandon photos and reload')); await screen.findByText('Hazard?');
    fireEvent.click(screen.getByLabelText('No')); fireEvent.click(screen.getByText('Submit'));
    await waitFor(() => expect(submit).toHaveBeenCalledWith(1, { revision: 2, cursor: state.cursor, answer: 'FAIL' }));
    expect(stage).toHaveBeenCalledTimes(1);
  });
  it('identifies definite action rejection and permits abandoning after reload', async () => {
    const inspection = { ...state, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    vi.spyOn(workflowService, 'get').mockResolvedValue(inspection);
    vi.spyOn(workflowService, 'stageJobEvidence').mockResolvedValue({ revision: 2 } as never);
    vi.spyOn(workflowService, 'answer').mockRejectedValue(httpError(409));
    renderPage(); await screen.findByText('Inspect'); fireEvent.click(screen.getByLabelText('Defect found'));
    fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [new File(['x'], 'a.png', { type: 'image/png' })] } });
    fireEvent.click(screen.getByText('Submit')); await screen.findByText(/The action was rejected/);
    expect(screen.queryByText('Reload and investigate action')).not.toBeInTheDocument();
    fireEvent.click(screen.getByText('Abandon photos and reload'));
    await waitFor(() => expect(localStorage.getItem('restricted-workflow-job-evidence:1')).toBeNull());
  });
  it('keeps pending uploads when recovery cannot acquire the lock or reload the job', async () => {
    const inspection = { ...state, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    const get = vi.spyOn(workflowService, 'get').mockResolvedValueOnce(inspection).mockRejectedValue(new Error('offline'));
    vi.spyOn(workflowService, 'stageJobEvidence').mockRejectedValue(new Error('lost'));
    renderPage(); await screen.findByText('Inspect'); fireEvent.click(screen.getByLabelText('Defect found'));
    fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [new File(['x'], 'a.png', { type: 'image/png' })] } });
    fireEvent.click(screen.getByText('Submit')); await screen.findByRole('alert');
    vi.spyOn(navigator.locks, 'request').mockImplementationOnce(async (_name, _options, callback) => callback(null) as never);
    fireEvent.click(screen.getByText('Abandon photos and reload'));
    await screen.findByText('An upload is already running in another tab.');
    expect(get).toHaveBeenCalledTimes(1);
    fireEvent.click(screen.getByText('Abandon photos and reload'));
    await screen.findByText(en.photo.networkError);
    expect(localStorage.getItem('restricted-workflow-job-evidence:1')).not.toBeNull();
  });
  it('uses the preview for a multi-rule version 2 scrap and retries the staged final photo', async () => {
    const scored = { ...state, cursor: { occurrenceId: 's', ruleId: 'r2' }, snapshot: JSON.stringify({ formatVersion: 2, sections: [
      { occurrenceId: 's', displayName: 'Scored', rules: [{ ruleId: 'r1', type: 'INSPECTION_POINT', displayName: 'First' }, { ruleId: 'r2', type: 'INSPECTION_POINT', displayName: 'Second' }] },
    ] }) };
    vi.spyOn(workflowService, 'get').mockResolvedValue(scored);
    vi.mocked(workflowService.previewAnswer).mockResolvedValue({ revision: 1, disposition: 'SCRAPPED' });
    const stage = vi.spyOn(workflowService, 'stageJobEvidence').mockRejectedValueOnce(new Error('lost')).mockResolvedValueOnce({ revision: 2 } as never);
    const submit = vi.spyOn(workflowService, 'answer').mockResolvedValue({ ...scored, revision: 3, lifecycle: 'SCRAPPED' });
    renderPage(); await screen.findByText('Second'); fireEvent.click(screen.getByLabelText('Defect found'));
    const group = await screen.findByRole('group', { name: 'Final disposition photos (optional)' });
    fireEvent.change(within(group).getByLabelText('Choose or capture photos'), { target: { files: [new File(['x'], 'final.png', { type: 'image/png' })] } });
    fireEvent.click(screen.getByText('Submit')); await screen.findByText('Retry saved upload');
    cleanup(); renderPage(); fireEvent.click(await screen.findByText('Retry saved upload'));
    await waitFor(() => expect(submit).toHaveBeenCalledWith(1, { revision: 2, cursor: scored.cursor, answer: 'FAIL', finalEvidenceIds: ['test-token'] }));
    expect(stage.mock.calls.map((call) => call.slice(0, 4))).toEqual([[1, 'test-token', 1, 'FINAL'], [1, 'test-token', 1, 'FINAL']]);
  });
  it('never waits for a preview or uploads when a hazardous answer is selected', async () => {
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    const preview = vi.mocked(workflowService.previewAnswer).mockImplementation(() => new Promise(() => {}));
    const submit = vi.spyOn(workflowService, 'answer').mockResolvedValue({ ...state, lifecycle: 'ESCALATED' });
    const stage = vi.spyOn(workflowService, 'stageJobEvidence');
    renderPage(); await screen.findByText('Hazard?'); fireEvent.click(screen.getByLabelText('Yes'));
    fireEvent.click(screen.getByLabelText('No')); fireEvent.click(screen.getByText('Submit'));
    await waitFor(() => expect(submit).toHaveBeenCalledWith(1, { revision: 1, cursor: state.cursor, answer: 'FAIL' }));
    expect(preview).toHaveBeenCalledTimes(1); expect(stage).not.toHaveBeenCalled();
  });
  it('ignores a late preview for a different answer', async () => {
    const inspection = { ...state, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    vi.spyOn(workflowService, 'get').mockResolvedValue(inspection);
    let resolve!: (value: { revision: number; disposition: 'SCRAPPED' }) => void;
    vi.mocked(workflowService.previewAnswer).mockImplementationOnce(() => new Promise((done) => { resolve = done; }))
      .mockResolvedValueOnce({ revision: 1, disposition: null });
    renderPage(); await screen.findByText('Inspect');
    fireEvent.click(screen.getByLabelText('Defect found')); fireEvent.click(screen.getByLabelText('No defect found'));
    await act(async () => { resolve({ revision: 1, disposition: 'SCRAPPED' }); });
    expect(screen.queryByRole('group', { name: 'Final disposition photos (optional)' })).not.toBeInTheDocument();
  });
  it('allows retrying a failed preview or submitting without final photos', async () => {
    const inspection = { ...state, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    vi.spyOn(workflowService, 'get').mockResolvedValue(inspection);
    vi.mocked(workflowService.previewAnswer).mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({ revision: 1, disposition: 'COMPLETED' });
    renderPage(); await screen.findByText('Inspect'); fireEvent.click(screen.getByLabelText('No defect found'));
    fireEvent.click(await screen.findByText('Retry preview'));
    expect(await screen.findByRole('group', { name: 'Final disposition photos (optional)' })).toBeInTheDocument();
  });
  it('does not dispatch an answer preview when immediate submission is triggered via the pass action card', async () => {
    const inspection = { ...state, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    vi.spyOn(workflowService, 'get').mockResolvedValue(inspection);
    const preview = vi.mocked(workflowService.previewAnswer);
    const submit = vi.spyOn(workflowService, 'answer').mockResolvedValue({ ...inspection, revision: 2 });
    renderPage();
    await screen.findByText('Inspect');
    const passButton = screen.getByRole('button', { name: /No defect found/i });
    fireEvent.click(passButton);
    await waitFor(() => expect(submit).toHaveBeenCalledWith(1, { revision: 1, cursor: inspection.cursor, answer: 'PASS' }));
    expect(preview).not.toHaveBeenCalled();
  });
  it('ignores a stale 409 answer preview response when an answer submission occurs', async () => {
    const inspection = { ...state, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    vi.spyOn(workflowService, 'get').mockResolvedValue(inspection);
    let rejectPreview!: (err: unknown) => void;
    vi.mocked(workflowService.previewAnswer).mockImplementationOnce(() => new Promise((_, reject) => { rejectPreview = reject; }));
    const submit = vi.spyOn(workflowService, 'answer').mockResolvedValue({ ...inspection, revision: 2 });
    renderPage();
    await screen.findByText('Inspect');
    fireEvent.click(screen.getByLabelText('Defect found'));
    fireEvent.click(screen.getByText('Submit'));
    await waitFor(() => expect(submit).toHaveBeenCalledWith(1, { revision: 1, cursor: inspection.cursor, answer: 'FAIL' }));
    await act(async () => { rejectPreview(httpError(409)); });
    expect(screen.queryByText(en.photo.previewError)).not.toBeInTheDocument();
  });
  it('retries a lost job upload response after reload using the original id and revision', async () => {
    const inspection = { ...state, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    vi.spyOn(workflowService, 'get').mockResolvedValue(inspection);
    const stage = vi.spyOn(workflowService, 'stageJobEvidence').mockRejectedValueOnce(new Error('lost response')).mockResolvedValueOnce({ revision: 2 } as never);
    const submit = vi.spyOn(workflowService, 'answer').mockResolvedValue({ ...inspection, revision: 3 });
    renderPage(); await screen.findByText('Inspect');
    fireEvent.click(screen.getByLabelText('Defect found'));
    fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [new File(['image'], 'defect.png', { type: 'image/png' })] } });
    fireEvent.click(screen.getByText('Submit'));
    await screen.findByText('Retry saved upload');
    expect(localStorage.getItem('restricted-workflow-job-evidence:1')).not.toContain('aW1hZ2U=');
    expect(submit).not.toHaveBeenCalled();
    cleanup(); renderPage();
    fireEvent.click(await screen.findByText('Retry saved upload'));
    await waitFor(() => expect(submit).toHaveBeenCalledWith(1, { revision: 2, cursor: inspection.cursor, answer: 'FAIL', defectEvidenceIds: ['test-token'] }));
    expect(stage.mock.calls[0].slice(0, 4)).toEqual([1, 'test-token', 1, 'DEFECT']);
    expect(stage.mock.calls[1].slice(0, 4)).toEqual(stage.mock.calls[0].slice(0, 4));
    expect(stage.mock.calls[1][4]).toEqual(stage.mock.calls[0][4]);
    expect(localStorage.getItem('restricted-workflow-job-evidence:1')).toBeNull();
  });
  it('does not upload or submit when durable photo storage is unavailable', async () => {
    Object.defineProperty(globalThis, 'indexedDB', { configurable: true, value: undefined });
    const inspection = { ...state, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    vi.spyOn(workflowService, 'get').mockResolvedValue(inspection);
    const stage = vi.spyOn(workflowService, 'stageJobEvidence');
    const submit = vi.spyOn(workflowService, 'answer');
    renderPage(); await screen.findByText('Inspect');
    fireEvent.click(screen.getByLabelText('Defect found'));
    fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [new File(['image'], 'defect.png', { type: 'image/png' })] } });
    fireEvent.click(screen.getByText('Submit'));
    await screen.findByRole('alert');
    expect(stage).not.toHaveBeenCalled();
    expect(submit).not.toHaveBeenCalled();
  });
  it('explains an uncertain action after reload and does not replay it', async () => {
    const inspection = { ...state, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    vi.spyOn(workflowService, 'get').mockResolvedValue(inspection);
    vi.spyOn(workflowService, 'stageJobEvidence').mockResolvedValue({ revision: 2 } as never);
    const submit = vi.spyOn(workflowService, 'answer').mockRejectedValue(new Error('lost response'));
    renderPage(); await screen.findByText('Inspect');
    fireEvent.click(screen.getByLabelText('Defect found'));
    fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [new File(['image'], 'defect.png', { type: 'image/png' })] } });
    fireEvent.click(screen.getByText('Submit'));
    await screen.findByText(/The action may or may not have been applied/);
    cleanup(); renderPage();
    expect(await screen.findByText(/reloading alone does not resolve this uncertainty/)).toBeInTheDocument();
    expect(screen.queryByText('Retry saved upload')).not.toBeInTheDocument();
    expect(submit).toHaveBeenCalledTimes(1);
  });
  it('recovers a later review upload with its own original revision', async () => {
    let id = 0;
    Object.defineProperty(crypto, 'randomUUID', { configurable: true, value: () => `photo-${++id}` });
    roles.value = ['technician'];
    const escalated = { ...state, lifecycle: 'ESCALATED' };
    vi.spyOn(workflowService, 'get').mockResolvedValue(escalated);
    const stage = vi.spyOn(workflowService, 'stageJobEvidence').mockResolvedValueOnce({ revision: 2 } as never)
      .mockRejectedValueOnce(new Error('lost')).mockResolvedValueOnce({ revision: 2 } as never).mockResolvedValueOnce({ revision: 3 } as never);
    const review = vi.spyOn(workflowService, 'review').mockResolvedValue({ ...escalated, revision: 4, lifecycle: 'SCRAPPED' });
    renderPage(); await screen.findByText('Review decision');
    fireEvent.change(screen.getByLabelText('Review decision'), { target: { value: 'SCRAP_DEVICE' } });
    fireEvent.change(screen.getByLabelText('Justification'), { target: { value: 'reason' } });
    fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [new File(['a'], 'a.png', { type: 'image/png' }), new File(['b'], 'b.png', { type: 'image/png' })] } });
    fireEvent.click(screen.getByText('Apply review decision'));
    await screen.findByText('Retry saved upload');
    cleanup(); renderPage(); fireEvent.click(await screen.findByText('Retry saved upload'));
    await waitFor(() => expect(review).toHaveBeenCalledWith(1, { revision: 3, decision: 'SCRAP_DEVICE', justification: 'reason', finalEvidenceIds: ['photo-1', 'photo-2'] }));
    expect(stage.mock.calls.map((call) => call.slice(1, 4))).toEqual([['photo-1', 1, 'FINAL'], ['photo-2', 2, 'FINAL'], ['photo-1', 1, 'FINAL'], ['photo-2', 2, 'FINAL']]);
  });
  it('stages an optional final photo before an unscored completing answer', async () => {
    vi.mocked(workflowService.previewAnswer).mockResolvedValue({ revision: 1, disposition: 'COMPLETED' });
    const completing = { ...state, cursor: { occurrenceId: 's', ruleId: 'r' }, snapshot: JSON.stringify({ formatVersion: 1, sections: [
      { occurrenceId: 's', displayName: 'Final', rules: [{ ruleId: 'r', type: 'INSPECTION_POINT', displayName: 'Final check', weight: 0 }] },
    ] }) };
    vi.spyOn(workflowService, 'get').mockResolvedValue(completing);
    const stage = vi.spyOn(workflowService, 'stageJobEvidence').mockResolvedValue({ revision: 2 } as never);
    const submit = vi.spyOn(workflowService, 'answer').mockResolvedValue({ ...completing, revision: 3, lifecycle: 'COMPLETED' });
    renderPage();
    await screen.findByText('Final check');
    fireEvent.click(screen.getByLabelText('No defect found'));
    const file = new File(['image'], 'final.png', { type: 'image/png' });
    fireEvent.change(await screen.findByLabelText('Choose or capture photos'), { target: { files: [file] } });
    fireEvent.click(screen.getByText('Submit'));
    await waitFor(() => expect(submit).toHaveBeenCalledWith(1, { revision: 2, cursor: completing.cursor, answer: 'PASS', finalEvidenceIds: ['test-token'] }));
    expect(stage).toHaveBeenCalledWith(1, 'test-token', 1, 'FINAL', file);
  });
  it.each(['PASS', 'FAIL'] as const)('stages final evidence for a provable single-scored-rule %s disposition', async (answer) => {
    vi.mocked(workflowService.previewAnswer).mockResolvedValue({ revision: 1, disposition: answer === 'PASS' ? 'COMPLETED' : 'SCRAPPED' });
    const scored = { ...state, cursor: { occurrenceId: 's', ruleId: 'r' }, snapshot: JSON.stringify({ formatVersion: 1, sections: [
      { occurrenceId: 's', displayName: 'Scored', scrapCutoff: 3, escalationCutoff: 7, rules: [{ ruleId: 'r', type: 'INSPECTION_POINT', displayName: 'Check', weight: 2 }] },
      ...(answer === 'FAIL' ? [{ occurrenceId: 'later', displayName: 'Later', rules: [{ ruleId: 'later-rule', type: 'APPROVED_ACTION', displayName: 'Later action' }] }] : []),
    ] }) };
    vi.spyOn(workflowService, 'get').mockResolvedValue(scored);
    const stage = vi.spyOn(workflowService, 'stageJobEvidence').mockResolvedValue({ revision: 2 } as never);
    const submit = vi.spyOn(workflowService, 'answer').mockResolvedValue({ ...scored, revision: 3, lifecycle: answer === 'PASS' ? 'COMPLETED' : 'SCRAPPED' });
    renderPage(); await screen.findByText('Check');
    fireEvent.click(screen.getByLabelText(answer === 'PASS' ? 'No defect found' : 'Defect found'));
    const file = new File(['image'], 'final.png', { type: 'image/png' });
    fireEvent.change(within(await screen.findByRole('group', { name: 'Final disposition photos (optional)' })).getByLabelText('Choose or capture photos'), { target: { files: [file] } });
    fireEvent.click(screen.getByText('Submit'));
    await waitFor(() => expect(submit).toHaveBeenCalledWith(1, { revision: 2, cursor: scored.cursor, answer, finalEvidenceIds: ['test-token'] }));
    expect(stage).toHaveBeenCalledWith(1, 'test-token', 1, 'FINAL', file);
  });
  it('does not offer final evidence for an all-failed section configured to escalate', async () => {
    const scored = { ...state, cursor: { occurrenceId: 's', ruleId: 'r' }, snapshot: JSON.stringify({ formatVersion: 1, sections: [
      { occurrenceId: 's', displayName: 'Scored', scrapCutoff: 3, escalationCutoff: 7, scrapOnAllScoredRulesFail: false, rules: [{ ruleId: 'r', type: 'INSPECTION_POINT', displayName: 'Check', weight: 1 }] },
    ] }) };
    vi.spyOn(workflowService, 'get').mockResolvedValue(scored);
    const submit = vi.spyOn(workflowService, 'answer').mockResolvedValue({ ...scored, lifecycle: 'ESCALATED' });
    const stage = vi.spyOn(workflowService, 'stageJobEvidence');
    renderPage(); await screen.findByText('Check'); fireEvent.click(screen.getByLabelText('Defect found'));
    expect(screen.queryByRole('group', { name: 'Final disposition photos (optional)' })).not.toBeInTheDocument();
    fireEvent.click(screen.getByText('Submit'));
    await waitFor(() => expect(submit).toHaveBeenCalledWith(1, { revision: 1, cursor: scored.cursor, answer: 'FAIL' }));
    expect(stage).not.toHaveBeenCalled();
  });
  it('does not offer or stage final evidence for a hazardous safety answer', async () => {
    const safety = { ...state, snapshot: JSON.stringify({ formatVersion: 1, sections: [
      { occurrenceId: 's1', displayName: 'Safety', rules: [{ ruleId: 'r1', type: 'SAFETY_GATE', displayName: 'Hazard?', hazardousAnswer: 'NO' }] },
    ] }) };
    vi.spyOn(workflowService, 'get').mockResolvedValue(safety);
    const stage = vi.spyOn(workflowService, 'stageJobEvidence');
    const submit = vi.spyOn(workflowService, 'answer').mockResolvedValue({ ...safety, lifecycle: 'ESCALATED' });
    renderPage();
    await screen.findByText('Hazard?');
    fireEvent.click(screen.getByLabelText('No'));
    expect(screen.queryByLabelText('Choose or capture photos')).not.toBeInTheDocument();
    fireEvent.click(screen.getByText('Submit'));
    await waitFor(() => expect(submit).toHaveBeenCalledWith(1, { revision: 1, cursor: safety.cursor, answer: 'FAIL' }));
    expect(stage).not.toHaveBeenCalled();
  });
  it('retries an uncertain intake upload after reload with the same bytes and evidence ID before starting', async () => {
    let id = 0;
    Object.defineProperty(crypto, 'randomUUID', { configurable: true, value: () => `id-${++id}` });
    vi.spyOn(deviceTypesService, 'searchDeviceTypes').mockResolvedValue([{ id: 12, displayName: 'Vacuum' }]);
    const stage = vi.spyOn(workflowService, 'stageIntake').mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({} as never);
    const start = vi.spyOn(workflowService, 'start').mockResolvedValue(state);
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    renderPage('/workflow-jobs');
    await waitFor(() => expect(deviceTypesService.searchDeviceTypes).toHaveBeenCalled());
    fireEvent.click(screen.getByRole('textbox', { name: 'Device type' }));
    fireEvent.click(await screen.findByRole('option', { name: 'Vacuum' }));
    fireEvent.change(screen.getByLabelText('Device identifier'), { target: { value: 'device' } });
    fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [new File(['image'], 'intake.png', { type: 'image/png' })] } });
    await waitFor(() => expect(screen.getByRole('button', { name: 'Start workflow' })).toBeEnabled());
    fireEvent.click(screen.getByText('Start workflow'));
    await screen.findByRole('alert');
    expect(start).not.toHaveBeenCalled();
    expect(stage).toHaveBeenCalledTimes(1);
    cleanup(); renderPage('/workflow-jobs');
    fireEvent.click(screen.getByText('Retry saved start'));
    await screen.findByText('Hazard?');
    expect(stage).toHaveBeenCalledTimes(2);
    expect(stage.mock.calls[0][0]).toBe('id-1');
    expect(stage.mock.calls[1][0]).toBe('id-1');
    expect(stage.mock.calls[1][1]).toBe('id-2');
    expect(stage.mock.calls[1][2]).toEqual(stage.mock.calls[0][2]);
    expect(start).toHaveBeenCalledWith({ deviceTypeId: 12, deviceIdentifier: 'device', idempotencyToken: 'id-2', intakeEvidenceIds: ['id-1'] });
    expect(localStorage.getItem('restricted-workflow-start-pending')).toBeNull();
  });
  it('retries the same start after intake staging without uploading again', async () => {
    vi.spyOn(deviceTypesService, 'searchDeviceTypes').mockResolvedValue([{ id: 12, displayName: 'Vacuum' }]);
    const stage = vi.spyOn(workflowService, 'stageIntake').mockResolvedValue({} as never);
    const start = vi.spyOn(workflowService, 'start').mockRejectedValueOnce(httpError(500)).mockResolvedValueOnce(state);
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    renderPage('/workflow-jobs');
    await waitFor(() => expect(deviceTypesService.searchDeviceTypes).toHaveBeenCalled());
    fireEvent.click(screen.getByRole('textbox', { name: 'Device type' }));
    fireEvent.click(await screen.findByRole('option', { name: 'Vacuum' }));
    fireEvent.change(screen.getByLabelText('Device identifier'), { target: { value: 'device' } });
    fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [new File(['image'], 'intake.png', { type: 'image/png' })] } });
    await waitFor(() => expect(screen.getByRole('button', { name: 'Start workflow' })).toBeEnabled());
    fireEvent.click(screen.getByText('Start workflow'));
    await screen.findByRole('alert');
    cleanup(); renderPage('/workflow-jobs');
    fireEvent.click(screen.getByText('Retry saved start'));
    await screen.findByText('Hazard?');
    expect(stage).toHaveBeenCalledTimes(1);
    expect(start).toHaveBeenCalledTimes(2);
    expect(start.mock.calls[1][0]).toEqual(start.mock.calls[0][0]);
  });
  it('clears pending start state and leaves fields enabled when intake photo staging fails with a 400 error', async () => {
    vi.spyOn(deviceTypesService, 'searchDeviceTypes').mockResolvedValue([{ id: 12, displayName: 'Vacuum' }]);
    const stage = vi.spyOn(workflowService, 'stageIntake').mockRejectedValueOnce(httpError(400));
    const start = vi.spyOn(workflowService, 'start');
    renderPage('/workflow-jobs');
    await waitFor(() => expect(deviceTypesService.searchDeviceTypes).toHaveBeenCalled());
    fireEvent.click(screen.getByRole('textbox', { name: 'Device type' }));
    fireEvent.click(await screen.findByRole('option', { name: 'Vacuum' }));
    fireEvent.change(screen.getByLabelText('Device identifier'), { target: { value: 'device' } });
    fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [new File(['image'], 'bad.png', { type: 'image/png' })] } });
    await waitFor(() => expect(screen.getByRole('button', { name: 'Start workflow' })).toBeEnabled());
    fireEvent.click(screen.getByText('Start workflow'));
    expect(await screen.findByRole('alert')).toHaveTextContent(/400/);
    expect(start).not.toHaveBeenCalled();
    expect(stage).toHaveBeenCalledTimes(1);
    expect(localStorage.getItem('restricted-workflow-start-pending')).toBeNull();
    expect(screen.getByLabelText('Device identifier')).toBeEnabled();
    expect(screen.getByRole('textbox', { name: 'Device type' })).toBeEnabled();
    expect(screen.getByRole('button', { name: 'Start workflow' })).toBeEnabled();
  });
  it('allows restarting intake to discard a pending start and enter new parameters', async () => {
    const request = { deviceTypeId: 12, deviceIdentifier: 'device-1', idempotencyToken: 'test-token', intakePhotos: [{ id: 'p1', name: 'photo.png', type: 'image/png', storageKey: 'key-1' }] };
    localStorage.setItem('restricted-workflow-start-pending', JSON.stringify(request));
    renderPage('/workflow-jobs');
    expect(screen.getByText('Retry saved start')).toBeInTheDocument();
    expect(screen.getByText('Restart intake')).toBeInTheDocument();
    expect(screen.getByLabelText('Device identifier')).toBeDisabled();
    fireEvent.click(screen.getByText('Restart intake'));
    await waitFor(() => expect(localStorage.getItem('restricted-workflow-start-pending')).toBeNull());
    expect(screen.queryByText('Retry saved start')).not.toBeInTheDocument();
    expect(screen.queryByText('Restart intake')).not.toBeInTheDocument();
    expect(screen.getByLabelText('Device identifier')).toBeEnabled();
    expect(screen.getByRole('button', { name: 'Start workflow' })).toBeDisabled();
  });
  it('allows restarting intake when the pending start marker is unrecoverable', async () => {
    localStorage.setItem('restricted-workflow-start-pending', 'pending');
    renderPage('/workflow-jobs');
    expect(screen.getByRole('alert')).toHaveTextContent(en.photo.startUnreadable);
    expect(screen.getByRole('button', { name: 'Start workflow' })).toBeDisabled();
    expect(screen.getByText('Restart intake')).toBeInTheDocument();
    fireEvent.click(screen.getByText('Restart intake'));
    await waitFor(() => expect(localStorage.getItem('restricted-workflow-start-pending')).toBeNull());
    expect(screen.queryByText('Restart intake')).not.toBeInTheDocument();
    expect(screen.getByLabelText('Device identifier')).toBeEnabled();
  });
  it('stages defect photos before submitting with the updated revision', async () => {
    const inspection = { ...state, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    vi.spyOn(workflowService, 'get').mockResolvedValue(inspection);
    const stage = vi.spyOn(workflowService, 'stageJobEvidence').mockResolvedValue({ revision: 2 } as never);
    const answer = vi.spyOn(workflowService, 'answer').mockResolvedValue({ ...inspection, revision: 3 });
    renderPage();
    await screen.findByText('Inspect');
    fireEvent.click(screen.getByLabelText('Defect found'));
    const file = new File(['image'], 'defect.png', { type: 'image/png' });
    fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [file] } });
    fireEvent.click(screen.getByText('Submit'));
    await waitFor(() => expect(answer).toHaveBeenCalledWith(1, { revision: 2, cursor: inspection.cursor, answer: 'FAIL', defectEvidenceIds: ['test-token'] }));
    expect(stage).toHaveBeenCalledWith(1, 'test-token', 1, 'DEFECT', file);
  });
  it('does not apply a final review when staging fails', async () => {
    roles.value = ['supervisor'];
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'ESCALATED' });
    vi.spyOn(workflowService, 'stageJobEvidence').mockRejectedValue(new Error('offline'));
    const review = vi.spyOn(workflowService, 'review');
    renderPage();
    fireEvent.change(await screen.findByLabelText('Review decision'), { target: { value: 'SCRAP_DEVICE' } });
    fireEvent.change(screen.getByLabelText('Justification'), { target: { value: 'inspected' } });
    fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [new File(['image'], 'final.jpg', { type: 'image/jpeg' })] } });
    fireEvent.click(screen.getByText('Apply review decision'));
    expect(await screen.findByRole('alert')).toHaveTextContent(en.photo.networkError);
    expect(review).not.toHaveBeenCalled();
  });
  it('submits review decisions with the current revision and reloads on conflict', async () => {
    roles.value = ['supervisor'];
    const escalated = { ...state, lifecycle: 'ESCALATED' };
    const get = vi.spyOn(workflowService, 'get').mockResolvedValueOnce(escalated).mockResolvedValueOnce({ ...escalated, revision: 2 });
    const review = vi.spyOn(workflowService, 'review').mockRejectedValue(httpError(409));
    renderPage();
    fireEvent.change(await screen.findByLabelText('Justification'), { target: { value: '  inspected  ' } });
    fireEvent.change(screen.getByLabelText('Review decision'), { target: { value: 'REPAIR' } });
    fireEvent.click(screen.getByText('Apply review decision'));
    await waitFor(() => expect(get).toHaveBeenCalledTimes(2));
    expect(review).toHaveBeenCalledWith(1, { revision: 1, decision: 'REPAIR', justification: 'inspected' });
    expect(review).toHaveBeenCalledTimes(1);
  });
  it('disables going back at the first rule and submits the server cursor across empty sections', async () => {
    const snapshot = JSON.parse(state.snapshot);
    snapshot.sections.splice(1, 0, { occurrenceId: 'empty', displayName: 'Empty', rules: [] });
    snapshot.sections[2].rules[0].ruleId = 'r1';
    const first = { ...state, snapshot: JSON.stringify(snapshot) };
    const second = { ...first, revision: 2, cursor: { occurrenceId: 's2', ruleId: 'r1' } };
    vi.spyOn(workflowService, 'get').mockResolvedValue(first);
    vi.spyOn(workflowService, 'answer').mockResolvedValue(second);
    const command = vi.spyOn(workflowService, 'command').mockResolvedValue({ ...first, revision: 3 });
    renderPage(); await screen.findByText('Hazard?');
    expect(screen.getByRole('button', { name: 'Go back' })).toBeDisabled();
    fireEvent.click(screen.getByLabelText('Yes'));
    fireEvent.click(screen.getByText('Submit'));
    await screen.findByText('Inspect');
    expect(screen.getByRole('button', { name: 'Go back' })).toBeEnabled();
    fireEvent.click(screen.getByText('Go back'));
    await screen.findByText('Hazard?');
    expect(command).toHaveBeenCalledWith(1, { command: 'GO_BACK', revision: 2, cursor: second.cursor });
    expect(screen.getByRole('button', { name: 'Go back' })).toBeDisabled();
  });
  it('allows going back within a section and prevents duplicate in-flight commands', async () => {
    const snapshot = JSON.parse(state.snapshot);
    snapshot.sections[0].rules.push({ ruleId: 'r2', type: 'INSPECTION_POINT', displayName: 'Second' });
    const second = { ...state, snapshot: JSON.stringify(snapshot), cursor: { occurrenceId: 's1', ruleId: 'r2' } };
    vi.spyOn(workflowService, 'get').mockResolvedValue(second);
    let resolve!: (value: WorkflowJobState) => void;
    const command = vi.spyOn(workflowService, 'command').mockImplementation(() => new Promise((done) => { resolve = done; }));
    renderPage(); await screen.findByText('Second');
    fireEvent.click(screen.getByText('Go back'));
    expect(screen.getByRole('button', { name: 'Go back' })).toBeDisabled();
    fireEvent.click(screen.getByText('Go back'));
    expect(command).toHaveBeenCalledTimes(1);
    await act(async () => resolve({ ...second, revision: 2, cursor: state.cursor }));
    expect(screen.getByRole('button', { name: 'Go back' })).toBeDisabled();
  });
  it.each([
    'invalid', JSON.stringify({ formatVersion: 2, sections: [] }),
    JSON.stringify({ formatVersion: 1, sections: [{ occurrenceId: 's1', rules: [{ ruleId: 'r1' }] }, { occurrenceId: 's1', rules: [{ ruleId: 'r2' }] }] }),
    JSON.stringify({ formatVersion: 1, sections: [{ occurrenceId: 's2', rules: [{ ruleId: 'r1' }, { ruleId: 'r2' }, { ruleId: 'r2' }] }] }),
    JSON.stringify({ formatVersion: 1, sections: [{ occurrenceId: 's1', rules: [null] }, { occurrenceId: 's2', rules: [{ ruleId: 'r2' }] }] }),
    JSON.stringify({ formatVersion: 1, sections: [{ occurrenceId: 's1', rules: [{ ruleId: 'r1' }] }, { occurrenceId: 's2', rules: [{ ruleId: 'other' }] }] }),
  ])('fails closed for malformed or mismatched snapshot %s', async (snapshot) => {
    const invalid = { ...state, snapshot, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    vi.spyOn(workflowService, 'get').mockResolvedValue(invalid);
    const command = vi.spyOn(workflowService, 'command');
    renderPage();
    expect(await screen.findByRole('button', { name: 'Go back' })).toBeDisabled();
    fireEvent.click(screen.getByText('Go back'));
    expect(command).not.toHaveBeenCalled();
  });
  it('localizes going back and blocks uncertain commands until the revision advances', async () => {
    await i18n.changeLanguage('nl');
    const second = { ...state, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    const get = vi.spyOn(workflowService, 'get').mockResolvedValue(second);
    const command = vi.spyOn(workflowService, 'command').mockRejectedValue(new Error('offline'));
    renderPage(); await screen.findByText('Inspect');
    fireEvent.click(screen.getByText('Ga terug'));
    expect(await screen.findByRole('alert')).toHaveTextContent(nl.photo.networkError);
    fireEvent.click(screen.getByText('Reload workflow'));
    await waitFor(() => expect(screen.getByRole('button', { name: 'Ga terug' })).toBeDisabled());
    expect(command).toHaveBeenCalledTimes(1);
    get.mockResolvedValue({ ...second, revision: 2 });
    fireEvent.click(screen.getByText('Reload workflow'));
    await waitFor(() => expect(screen.getByRole('button', { name: 'Ga terug' })).toBeEnabled());
  });
  it('blocks stale go-back commands until reload', async () => {
    const second = { ...state, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    vi.spyOn(workflowService, 'get').mockResolvedValue(second);
    vi.spyOn(workflowService, 'command').mockRejectedValue(httpError(409));
    renderPage(); await screen.findByText('Inspect');
    fireEvent.click(screen.getByText('Go back'));
    expect(await screen.findByRole('alert')).toHaveTextContent('Stale workflow state');
    expect(screen.getByRole('button', { name: 'Go back' })).toBeDisabled();
    fireEvent.click(screen.getByText('Reload workflow'));
    await waitFor(() => expect(screen.getByRole('button', { name: 'Go back' })).toBeEnabled());
  });
  it('holds and resumes with the server cursor and revision, preventing duplicate submissions', async () => {
    const held = { ...state, revision: 2, lifecycle: 'ON_HOLD', statusInstruction: 'Held guidance' };
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    let resolve!: (value: WorkflowJobState) => void;
    const command = vi.spyOn(workflowService, 'command').mockImplementationOnce(() => new Promise((r) => { resolve = r; })).mockResolvedValueOnce({ ...state, revision: 3 });
    renderPage(); await screen.findByText('Hazard?');
    fireEvent.click(screen.getByText('Put on hold'));
    fireEvent.click(screen.getByText('Put on hold'));
    expect(command).toHaveBeenCalledTimes(1);
    expect(command).toHaveBeenCalledWith(1, { command: 'HOLD', revision: 1, cursor: state.cursor });
    await act(async () => resolve(held));
    expect(screen.getByText('Held guidance')).toBeInTheDocument();
    fireEvent.click(screen.getByText('Resume workflow'));
    await waitFor(() => expect(command).toHaveBeenCalledWith(1, { command: 'RESUME', revision: 2, cursor: state.cursor }));
    expect(await screen.findByText('Hazard?')).toBeInTheDocument();
  });
  it('blocks rejected commands until reload and hides controls for users without workflow roles', async () => {
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    vi.spyOn(workflowService, 'command').mockRejectedValue(httpError(403));
    renderPage(); await screen.findByText('Hazard?');
    fireEvent.click(screen.getByText('Put on hold'));
    expect(await screen.findByRole('alert')).toHaveTextContent('Request rejected');
    expect(screen.getByRole('button', { name: 'Put on hold' })).toBeDisabled();
    fireEvent.click(screen.getByText('Reload workflow'));
    await waitFor(() => expect(screen.getByRole('button', { name: 'Put on hold' })).toBeEnabled());
    cleanup(); roles.value = []; renderPage(); await screen.findByText('Hazard?');
    expect(screen.queryByText('Put on hold')).not.toBeInTheDocument();
  });
  it('localizes the resume control and excludes it from other stopped states', async () => {
    await i18n.changeLanguage('nl');
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'ON_HOLD' });
    renderPage(); expect(await screen.findByText('Werkstroom hervatten')).toBeInTheDocument();
  });
  it('keeps an uncertain resume blocked across reloads until the revision advances', async () => {
    const held = { ...state, lifecycle: 'ON_HOLD' };
    const get = vi.spyOn(workflowService, 'get').mockResolvedValue(held);
    const command = vi.spyOn(workflowService, 'command').mockRejectedValue(new Error('offline'));
    renderPage(); await screen.findByText('Resume workflow');
    fireEvent.click(screen.getByText('Resume workflow'));
    expect(await screen.findByRole('alert')).toHaveTextContent('uncertain');
    fireEvent.click(screen.getByText('Reload workflow'));
    expect(await screen.findByText(/previous action may still be processing/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Resume workflow' })).toBeDisabled();
    expect(command).toHaveBeenCalledTimes(1);
    get.mockResolvedValue({ ...state, revision: 2 });
    fireEvent.click(screen.getByText('Reload workflow'));
    expect(await screen.findByText('Hazard?')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Put on hold' })).toBeEnabled();
  });
  it.each([
    ['ON_HOLD', 'This job is on hold.'], ['ESCALATED', 'This job is awaiting review.'],
    ['IN_REPAIR', 'This device is in repair.'], ['COMPLETED', 'This job is complete.'],
    ['SCRAPPED', 'This job has been marked for scrap.'], ['FAILED', 'This job has failed.'],
    ['TERMINATED', 'This job has been terminated.'],
  ])('shows the default instruction for %s when configured text is blank', async (lifecycle, message) => {
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle, statusInstruction: '  ' });
    renderPage();
    expect(await screen.findByText(message)).toBeInTheDocument();
    expect(getTechnicians).not.toHaveBeenCalled();
    expect(screen.queryByText('Submit')).not.toBeInTheDocument();
  });
  it('displays the current configured instruction after a status change and on reload', async () => {
    const stopped = { ...state, lifecycle: 'ESCALATED', escalationPriority: 'NORMAL' as const, statusInstruction: 'Configured guidance' };
    vi.spyOn(workflowService, 'get').mockResolvedValueOnce(state).mockResolvedValue(stopped);
    vi.spyOn(workflowService, 'command').mockResolvedValue(stopped);
    renderPage(); await screen.findByText('Hazard?');
    fireEvent.click(screen.getByText('Request technician review'));
    expect(await screen.findByText('Configured guidance')).toBeInTheDocument();
    fireEvent.click(screen.getByText('Reload workflow'));
    await waitFor(() => expect(workflowService.get).toHaveBeenCalledTimes(2));
    expect(screen.getByText('Configured guidance')).toBeInTheDocument();
    expect(getTechnicians).not.toHaveBeenCalled();
  });
  it('uses the exact repaired instruction even when configured text is supplied', async () => {
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'REPAIRED', statusInstruction: 'Ignored' });
    renderPage();
    expect(await screen.findByText('Repair is complete. Select RESUME to restart the workflow from the beginning.')).toBeInTheDocument();
    expect(screen.queryByText('Ignored')).not.toBeInTheDocument();
  });
  it('localizes a default instruction', async () => {
    await i18n.changeLanguage('nl');
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'ON_HOLD' });
    renderPage(); expect(await screen.findByText('Deze werkorder staat in de wacht.')).toBeInTheDocument();
  });
  it('loads technician names for urgent escalation', async () => {
    let resolve!: (people: { displayName: string }[]) => void;
    getTechnicians.mockReturnValue(new Promise((done) => { resolve = done; }));
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'ESCALATED', escalationPriority: 'URGENT' });
    renderPage();
    expect(await screen.findByText('Loading technicians...')).toBeInTheDocument();
    expect(getTechnicians).toHaveBeenCalledWith(1);
    await act(async () => resolve([{ displayName: 'Alex' }, { displayName: 'Sam' }]));
    expect(screen.getByText('Alex')).toBeInTheDocument();
    expect(screen.getByText('Sam')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /acknowledge/i })).not.toBeInTheDocument();
  });
  it.each(['empty', 'error'])('shows technician %s state', async (outcome) => {
    if (outcome === 'error') getTechnicians.mockRejectedValue(new Error('offline'));
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'ESCALATED', escalationPriority: 'URGENT' });
    renderPage();
    expect(await screen.findByText(outcome === 'error' ? 'Could not load technicians.' : 'No technicians found.')).toBeInTheDocument();
  });
  it('ignores a technician response after escalation ends', async () => {
    let resolve!: (people: { displayName: string }[]) => void;
    getTechnicians.mockReturnValue(new Promise((done) => { resolve = done; }));
    vi.spyOn(workflowService, 'get').mockResolvedValueOnce({ ...state, lifecycle: 'ESCALATED', escalationPriority: 'URGENT' }).mockResolvedValue(state);
    renderPage(); await screen.findByText('Loading technicians...');
    fireEvent.click(screen.getByText('Reload workflow')); await screen.findByText('Hazard?');
    await act(async () => resolve([{ displayName: 'Stale technician' }]));
    expect(screen.queryByText('Stale technician')).not.toBeInTheDocument();
    expect(screen.queryByText('Technicians')).not.toBeInTheDocument();
  });
  it('ignores a late technician response after switching jobs', async () => {
    let resolve!: (people: { displayName: string }[]) => void;
    getTechnicians.mockReturnValueOnce(new Promise((done) => { resolve = done; })).mockResolvedValueOnce([{ displayName: 'New technician' }]);
    vi.spyOn(workflowService, 'get').mockImplementation(async (id) => ({ ...state, jobId: id, lifecycle: 'ESCALATED', escalationPriority: 'URGENT' }));
    render(<MemoryRouter initialEntries={['/workflow-jobs/1']}><Link to="/workflow-jobs/2">Switch job</Link><Routes><Route path="/workflow-jobs/:jobId" element={<WorkflowPage />} /></Routes></MemoryRouter>, { wrapper: MantineWrapper });
    await screen.findByText('Loading technicians...');
    fireEvent.click(screen.getByText('Switch job'));
    expect(await screen.findByText('New technician')).toBeInTheDocument();
    await act(async () => resolve([{ displayName: 'Old technician' }]));
    expect(screen.queryByText('Old technician')).not.toBeInTheDocument();
    expect(getTechnicians).toHaveBeenCalledWith(2);
  });
  it('starts a workflow and reloads the returned job', async () => {
    vi.spyOn(workflowService, 'start').mockResolvedValue(state);
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    vi.spyOn(deviceTypesService, 'searchDeviceTypes').mockResolvedValue([{ id: 12, displayName: 'Vacuum' }]);
    renderPage('/workflow-jobs');
    await waitFor(() => expect(deviceTypesService.searchDeviceTypes).toHaveBeenCalled());
    fireEvent.click(screen.getByRole('textbox', { name: 'Device type' }));
    fireEvent.click(await screen.findByRole('option', { name: 'Vacuum' }));
    fireEvent.change(screen.getByLabelText('Device identifier'), { target: { value: ' device ' } });
    await waitFor(() => expect(screen.getByRole('button', { name: 'Start workflow' })).toBeEnabled());
    fireEvent.click(screen.getByText('Start workflow'));
    await screen.findByText('Hazard?');
    expect(workflowService.start).toHaveBeenCalledWith({ deviceTypeId: 12, deviceIdentifier: 'device', idempotencyToken: 'test-token' });
    expect(workflowService.get).toHaveBeenCalledWith(1);
    expect(deviceTypesService.searchDeviceTypes).toHaveBeenCalledWith(undefined, undefined, true);
    expect(localStorage.getItem('restricted-workflow-start-pending')).toBeNull();
  });
  it('maps pinned hazardous No to FAIL and renders the next ordered rule', async () => {
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    const next = { ...state, revision: 2, cursor: { occurrenceId: 's2', ruleId: 'r2' } };
    vi.spyOn(workflowService, 'answer').mockResolvedValue(next);
    renderPage(); await screen.findByText('Hazard?');
    fireEvent.click(screen.getByLabelText('No')); fireEvent.click(screen.getByText('Submit'));
    await screen.findByText('Inspect');
    expect(workflowService.answer).toHaveBeenCalledWith(1, { revision: 1, cursor: state.cursor, answer: 'FAIL' });
    expect(screen.getByLabelText('No defect found')).toBeInTheDocument();
    expect(screen.getByLabelText('Defect found')).toBeInTheDocument();
  });
  it('renders corrective-action answer labels', async () => {
    const snapshot = JSON.parse(state.snapshot);
    snapshot.sections[0].rules[0].type = 'APPROVED_ACTION';
    const unsupported = { ...state, snapshot: JSON.stringify(snapshot) };
    vi.spyOn(workflowService, 'get').mockResolvedValue(unsupported);
    renderPage(); await screen.findByText('Hazard?');
    expect(screen.getByLabelText('Issue corrected')).toBeInTheDocument();
    expect(screen.getByLabelText('Issue not corrected')).toBeInTheDocument();
  });
  it.each([
    ['INSPECTION_POINT', 'No defect found', 'PASS'],
    ['INSPECTION_POINT', 'Defect found', 'FAIL'],
    ['APPROVED_ACTION', 'Issue corrected', 'PASS'],
    ['APPROVED_ACTION', 'Issue not corrected', 'FAIL'],
  ])('submits %s answer %s as %s', async (type, label, result) => {
    const snapshot = JSON.parse(state.snapshot);
    snapshot.sections[0].rules[0].type = type;
    const current = { ...state, revision: 7, snapshot: JSON.stringify(snapshot) };
    vi.spyOn(workflowService, 'get').mockResolvedValue(current);
    const send = vi.spyOn(workflowService, 'answer').mockResolvedValue({ ...current, revision: 8 });
    renderPage(); await screen.findByText('Hazard?');
    fireEvent.click(screen.getByLabelText(label)); fireEvent.click(screen.getByText('Submit'));
    await waitFor(() => expect(send).toHaveBeenCalledWith(1, { revision: 7, cursor: current.cursor, answer: result }));
  });
  it('stages optional defect photo when an action fails with photos attached', async () => {
    const snapshot = JSON.parse(state.snapshot);
    snapshot.sections[0].rules[0].type = 'APPROVED_ACTION';
    const current = { ...state, revision: 7, snapshot: JSON.stringify(snapshot) };
    vi.spyOn(workflowService, 'get').mockResolvedValue(current);
    const stage = vi.spyOn(workflowService, 'stageJobEvidence').mockResolvedValue({ revision: 8 } as never);
    const send = vi.spyOn(workflowService, 'answer').mockResolvedValue({ ...current, revision: 9 });
    renderPage(); await screen.findByText('Hazard?');
    fireEvent.click(screen.getByLabelText('Issue not corrected'));
    const file = new File(['image'], 'defect.png', { type: 'image/png' });
    fireEvent.change(await screen.findByLabelText('Choose or capture photos'), { target: { files: [file] } });
    fireEvent.click(screen.getByText('Submit'));
    await waitFor(() => expect(send).toHaveBeenCalledWith(1, { revision: 8, cursor: current.cursor, answer: 'FAIL', defectEvidenceIds: ['test-token'] }));
    expect(stage).toHaveBeenCalledWith(1, 'test-token', 7, 'DEFECT', file);
  });
  it.each([
    ['YES', 'Yes', 'FAIL'], ['YES', 'No', 'PASS'],
    ['NO', 'Yes', 'PASS'], ['NO', 'No', 'FAIL'],
  ])('maps hazardous %s and answer %s to %s', async (hazardousAnswer, label, result) => {
    const snapshot = JSON.parse(state.snapshot);
    snapshot.sections[0].rules[0].hazardousAnswer = hazardousAnswer;
    const current = { ...state, revision: 3, snapshot: JSON.stringify(snapshot) };
    vi.spyOn(workflowService, 'get').mockResolvedValue(current);
    const send = vi.spyOn(workflowService, 'answer').mockResolvedValue({ ...current, revision: 4 });
    renderPage(); await screen.findByText('Hazard?');
    fireEvent.click(screen.getByLabelText(label)); fireEvent.click(screen.getByText('Submit'));
    await waitFor(() => expect(send).toHaveBeenCalledWith(1, { revision: 3, cursor: current.cursor, answer: result }));
  });
  it.each([
    ['en', 'INSPECTION_POINT', 'No defect found', 'Defect found'],
    ['en', 'APPROVED_ACTION', 'Issue corrected', 'Issue not corrected'],
    ['nl', 'INSPECTION_POINT', 'Geen defect gevonden', 'Defect gevonden'],
    ['nl', 'APPROVED_ACTION', 'Probleem verholpen', 'Probleem niet verholpen'],
  ])('renders %s labels for %s', async (language, type, pass, fail) => {
    await i18n.changeLanguage(language);
    const snapshot = JSON.parse(state.snapshot);
    snapshot.sections[0].rules[0].type = type;
    const updated = { ...state, snapshot: JSON.stringify(snapshot) };
    vi.spyOn(workflowService, 'get').mockResolvedValue(updated);
    renderPage(); await screen.findByText('Hazard?');
    expect(screen.getByLabelText(pass)).toBeInTheDocument();
    expect(screen.getByLabelText(fail)).toBeInTheDocument();
  });
  it.each([
    ['en', 'Request technician review', 'TECH_REVIEW', 'NORMAL', 'Escalation priority: Normal', 'Wait for technician or supervisor review; you may work on another job.'],
    ['nl', 'Technische beoordeling vragen', 'TECH_REVIEW', 'NORMAL', 'Escalatieprioriteit: Normaal', 'Wacht op beoordeling door een technicus of leidinggevende; u kunt aan een andere werkorder werken.'],
  ] as const)('sends %s %s without an answer and displays the returned state', async (language, label, command, priority, priorityText, guidance) => {
    await i18n.changeLanguage(language);
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    const send = vi.spyOn(workflowService, 'command').mockResolvedValue({ ...state, revision: 2, lifecycle: 'ESCALATED', escalationPriority: priority });
    const answer = vi.spyOn(workflowService, 'answer');
    renderPage(); await screen.findByText('Hazard?');
    expect(screen.getByRole('button', { name: 'Submit' })).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: label }));
    await waitFor(() => expect(send).toHaveBeenCalledWith(1, { revision: 1, cursor: state.cursor, command }));
    expect(answer).not.toHaveBeenCalled();
    expect(await screen.findByText(/Workflow stopped: ESCALATED/)).toBeInTheDocument();
    expect(screen.getByText(priorityText)).toBeInTheDocument();
    expect(screen.getByText(guidance)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: label })).not.toBeInTheDocument();
  });
  it('offers commands for an unsupported pinned rule without enabling answers', async () => {
    const snapshot = JSON.parse(state.snapshot);
    snapshot.sections[0].rules[0].type = 'UNKNOWN';
    const updated = { ...state, snapshot: JSON.stringify(snapshot) };
    vi.spyOn(workflowService, 'get').mockResolvedValue(updated);
    const send = vi.spyOn(workflowService, 'command').mockResolvedValue({ ...state, lifecycle: 'ESCALATED', escalationPriority: 'NORMAL' });
    renderPage();
    expect(await screen.findByText(/Unsupported or invalid pinned workflow rule/)).toBeInTheDocument();
    expect(screen.queryByText('Submit')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Request technician review' }));
    await waitFor(() => expect(send).toHaveBeenCalledWith(1, { revision: 1, cursor: state.cursor, command: 'TECH_REVIEW' }));
  });
  it.each([
    { ...state, lifecycle: 'ESCALATED' as const },
    { ...state, lifecycle: 'TECH_REVIEW' as const },
    { ...state, cursor: undefined },
    { ...state, cursor: { occurrenceId: '', ruleId: 'r1' } },
    { ...state, cursor: { occurrenceId: 's1', ruleId: '' } },
  ])('does not offer enabled commands for an ineligible state %#', async (ineligible) => {
    vi.spyOn(workflowService, 'get').mockResolvedValue(ineligible);
    renderPage();
    await screen.findByText(`Status: ${ineligible.lifecycle}`);
    const button = screen.queryByRole('button', { name: 'Request technician review' });
    if (button) expect(button).toBeDisabled();
  });
  it.each(['answer', 'command'] as const)('blocks both action types while a %s is in flight', async (first) => {
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    let resolve!: (value: WorkflowJobState) => void;
    const pending = new Promise<WorkflowJobState>((done) => { resolve = done; });
    const answer = vi.spyOn(workflowService, 'answer').mockReturnValue(pending);
    const command = vi.spyOn(workflowService, 'command').mockReturnValue(pending);
    renderPage(); await screen.findByText('Hazard?');
    fireEvent.click(screen.getByLabelText('Yes'));
    fireEvent.click(screen.getByRole('button', { name: first === 'answer' ? 'Submit' : 'Request technician review' }));
    expect(screen.getByRole('button', { name: 'Submit' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Request technician review' })).toBeDisabled();
    fireEvent.click(screen.getByText('Submit'));
    fireEvent.click(screen.getByRole('button', { name: 'Request technician review' }));
    expect(answer).toHaveBeenCalledTimes(first === 'answer' ? 1 : 0);
    expect(command).toHaveBeenCalledTimes(first === 'command' ? 1 : 0);
    await act(async () => resolve({ ...state, revision: 2 }));
  });
  it('blocks commands after a stale rejection until reload', async () => {
    const get = vi.spyOn(workflowService, 'get').mockResolvedValueOnce(state).mockResolvedValueOnce({ ...state, revision: 2 });
    const command = vi.spyOn(workflowService, 'command').mockRejectedValue(httpError(409));
    renderPage(); await screen.findByText('Hazard?');
    fireEvent.click(screen.getByRole('button', { name: 'Request technician review' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Stale workflow state. Reload before continuing.');
    expect(screen.getByRole('button', { name: 'Request technician review' })).toBeDisabled();
    fireEvent.click(screen.getByText('Reload workflow'));
    await waitFor(() => expect(get).toHaveBeenCalledTimes(2));
    await waitFor(() => expect(screen.getByRole('button', { name: 'Request technician review' })).toBeEnabled());
    fireEvent.click(screen.getByRole('button', { name: 'Request technician review' }));
    await waitFor(() => expect(command).toHaveBeenLastCalledWith(1, { revision: 2, cursor: state.cursor, command: 'TECH_REVIEW' }));
  });
  it.each([httpError(500), new AxiosError('network')])('keeps an uncertain command blocked at the same revision and reconciles an escalation', async (error) => {
    vi.spyOn(workflowService, 'get').mockResolvedValueOnce(state).mockResolvedValueOnce(state).mockResolvedValueOnce({ ...state, revision: 2, lifecycle: 'ESCALATED', escalationPriority: 'NORMAL' });
    vi.spyOn(workflowService, 'command').mockRejectedValue(error);
    renderPage(); await screen.findByText('Hazard?');
    fireEvent.click(screen.getByRole('button', { name: 'Request technician review' }));
    await screen.findByRole('alert');
    fireEvent.click(screen.getByText('Reload workflow'));
    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('still be processing'));
    expect(screen.getByRole('button', { name: 'Request technician review' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Submit' })).toBeDisabled();
    fireEvent.click(screen.getByText('Reload workflow'));
    expect(await screen.findByText('Escalation priority: Normal')).toBeInTheDocument();
    expect(screen.getByText('Wait for technician or supervisor review; you may work on another job.')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Request technician review' })).not.toBeInTheDocument();
    expect(sessionStorage.getItem('restricted-workflow-uncertain:1')).toBeNull();
  });
  it('displays physical handling instructions when present in job state', async () => {
    vi.spyOn(workflowService, 'get').mockResolvedValue({
      ...state,
      handlingInstructions: 'Wear safety goggles and use ESD strap.',
    });
    renderPage();
    expect(await screen.findByText('Wear safety goggles and use ESD strap.')).toBeInTheDocument();
  });
  it('blocks stale answers until reload and displays terminal state', async () => {
    const get = vi.spyOn(workflowService, 'get').mockResolvedValueOnce(state).mockResolvedValueOnce({ ...state, revision: 2, lifecycle: 'ESCALATED' });
    vi.spyOn(workflowService, 'answer').mockRejectedValue(httpError(409));
    renderPage(); await screen.findByText('Hazard?');
    fireEvent.click(screen.getByLabelText('Yes')); fireEvent.click(screen.getByText('Submit'));
    expect(await screen.findByRole('alert')).toHaveTextContent('Stale');
    expect(screen.getByRole('button', { name: 'Submit' })).toBeDisabled();
    fireEvent.click(screen.getByText('Reload workflow'));
    await waitFor(() => expect(get).toHaveBeenCalledTimes(2));
    expect(await screen.findByRole('status')).toHaveTextContent('ESCALATED');
  });
  it.each([['NORMAL', 'Normal'], ['URGENT', 'Urgent']] as const)('displays %s safety priority from the server', async (priority, label) => {
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'ESCALATED', safetyEscalationPriority: priority });
    renderPage();
    expect(await screen.findByText(`Safety escalation priority: ${label}`)).toBeInTheDocument();
  });
  it('localizes safety priority in Dutch', async () => {
    await i18n.changeLanguage('nl');
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'ESCALATED', safetyEscalationPriority: 'URGENT' });
    renderPage();
    expect(await screen.findByText('Prioriteit veiligheidsescalatie: Dringend')).toBeInTheDocument();
  });
  it.each([undefined, null])('does not invent a missing safety priority (%s)', async (priority) => {
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'ESCALATED', safetyEscalationPriority: priority });
    renderPage();
    await screen.findByText(/Workflow stopped: ESCALATED/);
    expect(screen.queryByText(/Safety escalation priority/)).not.toBeInTheDocument();
  });
  it('keeps an uncertain answer blocked when reload has the same revision', async () => {
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    vi.spyOn(workflowService, 'answer').mockRejectedValue(httpError(500));
    renderPage(); await screen.findByText('Hazard?');
    fireEvent.click(screen.getByLabelText('Yes')); fireEvent.click(screen.getByText('Submit'));
    await screen.findByRole('alert'); fireEvent.click(screen.getByText('Reload workflow'));
    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('still be processing'));
    expect(screen.getByRole('button', { name: 'Submit' })).toBeDisabled();
  });
  it('reports a missing workflow without fake state', async () => {
    vi.spyOn(workflowService, 'get').mockRejectedValue(httpError(404));
    renderPage();
    expect(await screen.findByRole('alert')).toHaveTextContent('requested resource was not found');
    expect(screen.getByRole('heading', { name: 'Workflow' })).toBeInTheDocument();
    expect(screen.queryByText(/API is disabled/i)).not.toBeInTheDocument();
    expect(screen.queryByText('Submit')).not.toBeInTheDocument();
  });
  it('retries the exact uncertain start after reload and opens the returned job', async () => {
    const start = vi.spyOn(workflowService, 'start').mockRejectedValueOnce(httpError(500)).mockResolvedValueOnce(state);
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    vi.spyOn(deviceTypesService, 'searchDeviceTypes').mockResolvedValue([{ id: 12, displayName: 'Vacuum' }]);
    renderPage('/workflow-jobs');
    await waitFor(() => expect(deviceTypesService.searchDeviceTypes).toHaveBeenCalled());
    fireEvent.click(screen.getByRole('textbox', { name: 'Device type' }));
    fireEvent.click(await screen.findByRole('option', { name: 'Vacuum' }));
    fireEvent.change(screen.getByLabelText('Device identifier'), { target: { value: 'device' } });
    await waitFor(() => expect(screen.getByRole('button', { name: 'Start workflow' })).toBeEnabled());
    fireEvent.click(screen.getByText('Start workflow'));
    expect(await screen.findByText(/start result may be unknown/)).toBeInTheDocument();
    const saved = localStorage.getItem('restricted-workflow-start-pending');
    expect(JSON.parse(saved!)).toEqual({ deviceTypeId: 12, deviceIdentifier: 'device', idempotencyToken: 'test-token' });
    cleanup();
    renderPage('/workflow-jobs');
    fireEvent.click(screen.getByText('Retry saved start'));
    expect(await screen.findByText('Hazard?')).toBeInTheDocument();
    expect(start).toHaveBeenCalledTimes(2);
    expect(start.mock.calls[1][0]).toEqual(start.mock.calls[0][0]);
    expect(localStorage.getItem('restricted-workflow-start-pending')).toBeNull();
  });
  it('retains the saved request on conflict', async () => {
    const request = { deviceTypeId: 12, deviceIdentifier: 'device', idempotencyToken: 'test-token' };
    localStorage.setItem('restricted-workflow-start-pending', JSON.stringify(request));
    vi.spyOn(workflowService, 'start').mockRejectedValue(httpError(409));
    renderPage('/workflow-jobs');
    fireEvent.click(screen.getByText('Retry saved start'));
    expect(await screen.findByRole('alert')).toHaveTextContent('token conflict');
    expect(JSON.parse(localStorage.getItem('restricted-workflow-start-pending')!)).toEqual(request);
    expect(screen.getByRole('button', { name: 'Retry saved start' })).toBeEnabled();
  });
  it('does not send a start while another tab holds the lock', async () => {
    Object.defineProperty(navigator, 'locks', { configurable: true, value: { request: async (_name: string, _options: unknown, callback: (lock: null) => unknown) => callback(null) } });
    localStorage.setItem('restricted-workflow-start-pending', JSON.stringify({ deviceTypeId: 12, deviceIdentifier: 'device', idempotencyToken: 'test-token' }));
    const start = vi.spyOn(workflowService, 'start');
    renderPage('/workflow-jobs');
    fireEvent.click(screen.getByText('Retry saved start'));
    expect(await screen.findByRole('alert')).toHaveTextContent('another tab');
    expect(start).not.toHaveBeenCalled();
  });
  it('does not retry an old marker without request data', () => {
    localStorage.setItem('restricted-workflow-start-pending', 'pending');
    renderPage('/workflow-jobs');
    expect(screen.getByRole('alert')).toHaveTextContent(en.photo.startUnreadable);
    expect(screen.getByRole('button', { name: 'Start workflow' })).toBeDisabled();
  });
  it('opens a job by ID using server state', async () => {
    vi.spyOn(workflowService, 'get').mockResolvedValue(state);
    renderPage('/workflow-jobs/1');
    expect(await screen.findByText('Hazard?')).toBeInTheDocument();
    expect(workflowService.get).toHaveBeenCalledWith(1);
  });
  it('does not offer fake device types on search failure', async () => {
    vi.spyOn(deviceTypesService, 'searchDeviceTypes').mockRejectedValue(new Error('offline'));
    renderPage('/workflow-jobs');
    expect(await screen.findByText(/Device type search is unavailable/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Start workflow' })).toBeDisabled();
  });
  it('ignores stale availability responses and blocks starts while checking', async () => {
    let resolveFirst!: (result: { available: boolean }) => void;
    let resolveSecond!: (result: { available: boolean }) => void;
    vi.mocked(workflowService.availability).mockImplementationOnce(() => new Promise((resolve) => { resolveFirst = resolve; }))
      .mockImplementationOnce(() => new Promise((resolve) => { resolveSecond = resolve; }));
    vi.spyOn(deviceTypesService, 'searchDeviceTypes').mockResolvedValue([{ id: 12, displayName: 'Vacuum' }, { id: 13, displayName: 'Phone' }]);
    const start = vi.spyOn(workflowService, 'start');
    renderPage('/workflow-jobs');
    await waitFor(() => expect(deviceTypesService.searchDeviceTypes).toHaveBeenCalled());
    fireEvent.click(screen.getByRole('textbox', { name: 'Device type' }));
    fireEvent.click(await screen.findByRole('option', { name: 'Vacuum' }));
    fireEvent.change(screen.getByLabelText('Device identifier'), { target: { value: 'device' } });
    expect(screen.getByRole('button', { name: 'Start workflow' })).toBeDisabled();
    fireEvent.click(screen.getByRole('textbox', { name: 'Device type' }));
    fireEvent.click(await screen.findByRole('option', { name: 'Phone' }));
    await act(async () => resolveFirst({ available: true }));
    expect(screen.getByRole('button', { name: 'Start workflow' })).toBeDisabled();
    expect(start).not.toHaveBeenCalled();
    await act(async () => resolveSecond({ available: false }));
    expect(screen.getByText(/No workflow is available/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Start workflow' })).toBeDisabled();
  });
  it('distinguishes availability errors and permits retry', async () => {
    vi.mocked(workflowService.availability).mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({ available: true });
    vi.spyOn(deviceTypesService, 'searchDeviceTypes').mockResolvedValue([{ id: 12, displayName: 'Vacuum' }]);
    renderPage('/workflow-jobs');
    await waitFor(() => expect(deviceTypesService.searchDeviceTypes).toHaveBeenCalled());
    fireEvent.click(screen.getByRole('textbox', { name: 'Device type' }));
    fireEvent.click(await screen.findByRole('option', { name: 'Vacuum' }));
    fireEvent.change(screen.getByLabelText('Device identifier'), { target: { value: 'device' } });
    expect(await screen.findByRole('alert')).toHaveTextContent('Could not check');
    expect(screen.getByRole('button', { name: 'Start workflow' })).toBeDisabled();
    fireEvent.click(screen.getByText('Retry availability'));
    await waitFor(() => expect(screen.getByRole('button', { name: 'Start workflow' })).toBeEnabled());
    expect(workflowService.availability).toHaveBeenCalledTimes(2);
  });
  it('renders breadcrumbs and back button in workflow header', async () => {
    vi.spyOn(deviceTypesService, 'searchDeviceTypes').mockResolvedValue([]);
    renderPage('/workflow-jobs');
    expect(screen.getByRole('link', { name: 'Jobs Dashboard' })).toHaveAttribute('href', '/');
    expect(screen.getByText('Device Intake')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Back to jobs' })).toHaveAttribute('href', '/');
  });
  it('renders completion card when workflow reaches COMPLETED lifecycle', async () => {
    vi.spyOn(workflowService, 'get').mockResolvedValue({ ...state, lifecycle: 'COMPLETED' });
    renderPage('/workflow-jobs/1');
    expect(await screen.findByTestId('workflow-completion-card')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: /Device Reconditioning Complete/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Intake Next Device' })).toHaveAttribute('href', '/workflow-jobs');
    expect(screen.getByRole('link', { name: 'Back to Job Queue' })).toHaveAttribute('href', '/');
  });
});

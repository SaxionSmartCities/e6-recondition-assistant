import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import type { StepAction } from '@api/model';
import { jobsService } from '../../services/jobs.service';
import WorkflowPage from './WorkflowPage';

const safety: StepAction = {
  jobId: 'job-1', stepKey: 'safety', actionRevision: 1, status: 'IN_PROGRESS',
  rules: [{ ruleKey: 'hazard', ruleType: 'SAFETY_GATE', promptText: 'Hazard?', lockJobOnUnacceptableOutcome: true }],
};
const inspection: StepAction = {
  ...safety, actionRevision: 2,
  rules: [{ ruleKey: 'inspect', ruleType: 'INSPECTION_POINT', promptText: 'Inspect device' }],
};

function renderPage() {
  render(<MemoryRouter initialEntries={['/workflow/job-1']}><Routes><Route path="/workflow/:jobId" element={<WorkflowPage />} /></Routes></MemoryRouter>);
}

describe('WorkflowPage', () => {
  beforeEach(() => { vi.restoreAllMocks(); sessionStorage.clear(); vi.spyOn(jobsService, 'getTechnicians').mockResolvedValue([]); });
  afterEach(cleanup);

  it('pauses and resumes using the returned revision and optional reason', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue(inspection);
    const hold = vi.spyOn(jobsService, 'changeJobHold')
      .mockResolvedValueOnce({ ...inspection, status: 'ON_HOLD', actionRevision: 3 })
      .mockResolvedValueOnce({ ...inspection, actionRevision: 4 });
    renderPage();
    await screen.findByLabelText('Pass');
    fireEvent.change(screen.getByLabelText('Hold reason (optional)'), { target: { value: ' break ' } });
    fireEvent.click(screen.getByRole('button', { name: 'Pause job' }));
    await screen.findByRole('button', { name: 'Resume job' });
    expect(hold).toHaveBeenNthCalledWith(1, 'job-1', expect.any(String), { operation: 'PAUSE', actionRevision: 2, reason: 'break' });
    fireEvent.click(screen.getByRole('button', { name: 'Resume job' }));
    await screen.findByLabelText('Pass');
    expect(hold).toHaveBeenNthCalledWith(2, 'job-1', expect.any(String), { operation: 'RESUME', actionRevision: 3 });
  });

  it('blocks further commands after an uncertain hold result', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue(inspection);
    const hold = vi.spyOn(jobsService, 'changeJobHold').mockRejectedValue(new Error('offline'));
    renderPage();
    fireEvent.click(await screen.findByRole('button', { name: 'Pause job' }));
    await screen.findByText(/previous submission may still be processing/);
    expect(screen.getByRole('button', { name: 'Pause job' })).toBeDisabled();
    expect(hold).toHaveBeenCalledTimes(1);
  });

  it.each([['ESCALATE', 'Escalate for review'], ['HOLD', 'Hold job'], ['SCRAP', 'Scrap device'], ['REJECT', 'Reject device']] as const)('submits %s only for an unacceptable answer', async (choice, label) => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue(inspection);
    const submit = vi.spyOn(jobsService, 'submitStepAction').mockResolvedValue(inspection);
    renderPage();
    fireEvent.click(await screen.findByLabelText('Pass'));
    expect(screen.queryByLabelText(label)).not.toBeInTheDocument();
    fireEvent.click(screen.getByLabelText('Defect'));
    for (const option of ['Escalate for review', 'Hold job', 'Scrap device', 'Reject device']) expect(screen.getByLabelText(option)).toBeInTheDocument();
    fireEvent.click(screen.getByLabelText(label));
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    await waitFor(() => expect(submit).toHaveBeenCalledWith('job-1', expect.any(String), { stepKey: 'safety', actionRevision: 2, answers: { inspect: false }, unacceptableResponse: choice }));
  });

  it.each([['HOLD', 'Hold job'], ['SCRAP', 'Scrap device'], ['REJECT', 'Reject device'], ['ESCALATE', 'Escalate for review']] as const)('submits approved action no with %s', async (choice, label) => {
    const approved: StepAction = { ...inspection, stepKey: 'approved', rules: [{ ruleKey: 'approved-rule', ruleType: 'APPROVED_ACTION', promptText: 'Apply action' }] };
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue(approved);
    const submit = vi.spyOn(jobsService, 'submitStepAction').mockResolvedValue(approved);
    renderPage();
    fireEvent.click(await screen.findByLabelText('Yes'));
    expect(screen.queryByLabelText(label)).not.toBeInTheDocument();
    fireEvent.click(screen.getByLabelText('No'));
    expect(screen.getByRole('button', { name: 'Submit' })).toBeDisabled();
    fireEvent.click(screen.getByLabelText(label));
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    await waitFor(() => expect(submit).toHaveBeenCalledWith('job-1', expect.any(String), { stepKey: 'approved', actionRevision: 2, answers: { 'approved-rule': false }, unacceptableResponse: choice }));
  });

  it('keeps synthetic correction confirmation-only', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...inspection, stepKey: 'corrective-actions', rules: [{ ruleKey: 'corrective-fix-confirm', ruleType: 'APPROVED_ACTION', promptText: 'Confirm repair' }] });
    renderPage();
    expect(await screen.findByLabelText('Done')).toBeInTheDocument();
    expect(screen.queryByLabelText('No')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Hold job')).not.toBeInTheDocument();
  });

  it.each([
    { fixable: false, correctiveAction: 'Repair' },
    { fixable: undefined, correctiveAction: 'Repair' },
  ])('does not offer correction without fixability: %o', async (config) => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...inspection, rules: [{ ...inspection.rules![0], ...config }] });
    renderPage();
    fireEvent.click(await screen.findByLabelText('Defect'));
    expect(screen.queryByLabelText('Correct and retest')).not.toBeInTheDocument();
  });

  it.each(['safetyRelated', 'lockJobOnUnacceptableOutcome'] as const)('does not offer correction when %s takes precedence', async (flag) => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...inspection, rules: [{ ...inspection.rules![0], fixable: true, correctiveAction: 'Repair', [flag]: true }] });
    renderPage();
    fireEvent.click(await screen.findByLabelText('Defect'));
    expect(screen.queryByLabelText('Correct and retest')).not.toBeInTheDocument();
  });

  it('does not offer correction on an approved action', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...inspection, rules: [{ ...inspection.rules![0], ruleType: 'APPROVED_ACTION', fixable: true, correctiveAction: 'Repair' }] });
    renderPage();
    fireEvent.click(await screen.findByLabelText('No'));
    expect(screen.queryByLabelText('Correct and retest')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Submit' })).toBeDisabled();
  });

  it.each([undefined, '  ', 'Repair'])('offers correction for a fixable inspection with instructions %s', async (correctiveAction) => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...inspection, rules: [{ ...inspection.rules![0], fixable: true, correctiveAction }] });
    renderPage();
    fireEvent.click(await screen.findByLabelText('Defect'));
    expect(screen.getByLabelText('Correct and retest')).toBeInTheDocument();
  });

  it.each(['safetyRelated', 'lockJobOnUnacceptableOutcome'] as const)('honors approved action %s precedence', async (flag) => {
    const prompt = { ruleKey: 'approved-rule', ruleType: 'APPROVED_ACTION', promptText: 'Apply action', [flag]: true };
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...inspection, rules: [prompt] });
    const submit = vi.spyOn(jobsService, 'submitStepAction').mockResolvedValue(inspection);
    renderPage();
    fireEvent.click(await screen.findByLabelText('No'));
    expect(screen.queryByLabelText('Hold job')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    await waitFor(() => expect(submit).toHaveBeenCalledWith('job-1', expect.any(String), { stepKey: 'safety', actionRevision: 2, answers: { 'approved-rule': false } }));
  });

  it('blocks approved action no when conditional photo evidence is required', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...inspection, rules: [{ ruleKey: 'approved-rule', ruleType: 'APPROVED_ACTION', promptText: 'Apply action', photoRequired: 'ON_UNACCEPTABLE_OUTCOME' }] });
    renderPage();
    fireEvent.click(await screen.findByLabelText('No'));
    fireEvent.click(screen.getByLabelText('Hold job'));
    expect(screen.getByRole('button', { name: 'Submit' })).toBeDisabled();
    expect(screen.getByText(/required photo evidence/)).toBeInTheDocument();
    fireEvent.click(screen.getByLabelText('Yes'));
    expect(screen.getByRole('button', { name: 'Submit' })).toBeEnabled();
  });

  it('suppresses rule choices for safety, locking and reported hazards', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...inspection, rules: [{ ...inspection.rules![0], lockJobOnUnacceptableOutcome: true }] });
    renderPage();
    fireEvent.click(await screen.findByLabelText('Defect'));
    expect(screen.queryByLabelText('Hold job')).not.toBeInTheDocument();
    fireEvent.click(screen.getByLabelText('Report an observed hazard and stop the job'));
    expect(screen.getByRole('button', { name: 'Pause job' })).toBeDisabled();
  });

  it('shows technician names only for a stopped job without implying assignment or notification', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...safety, status: 'SAFETY_STOP' });
    vi.mocked(jobsService.getTechnicians).mockResolvedValue([{ id: 1, displayName: 'Alex' }, { id: 2, displayName: 'Sam' }]);
    renderPage();
    expect(await screen.findByText('Alex')).toBeInTheDocument();
    expect(screen.getByText('Sam')).toBeInTheDocument();
    expect(screen.getByText(/no technician has been assigned or notified/i)).toBeInTheDocument();
    expect(jobsService.getTechnicians).toHaveBeenCalledWith('job-1');
  });

  it('distinguishes an empty technician list from a lookup failure', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...safety, status: 'ESCALATED' });
    renderPage();
    expect(await screen.findByText('No active technicians found.')).toBeInTheDocument();
    cleanup();
    vi.mocked(jobsService.getTechnicians).mockRejectedValue(new Error('offline'));
    renderPage();
    expect(await screen.findByText('Technicians could not be loaded.')).toBeInTheDocument();
    expect(screen.queryByText('No active technicians found.')).not.toBeInTheDocument();
  });

  it('does not request technicians for an active job', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue(safety);
    renderPage();
    await screen.findByText('Hazard?');
    expect(jobsService.getTechnicians).not.toHaveBeenCalled();
  });

  it('submits the server rule and revision once and renders the returned next action', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue(safety);
    let resolve!: (action: StepAction) => void;
    const submit = vi.spyOn(jobsService, 'submitStepAction').mockReturnValue(new Promise((r) => { resolve = r; }));
    renderPage();
    fireEvent.click(await screen.findByLabelText('No'));
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    expect(screen.getByRole('button', { name: 'Submitting…' })).toBeDisabled();
    expect(submit).toHaveBeenCalledTimes(1);
    expect(submit).toHaveBeenCalledWith('job-1', expect.any(String), { stepKey: 'safety', actionRevision: 1, answers: { hazard: false } });
    resolve(inspection);
    expect(await screen.findByText('Inspect device')).toBeInTheDocument();
    fireEvent.click(screen.getByLabelText('Pass'));
    expect(screen.getByRole('button', { name: 'Submit' })).toBeEnabled();
  });

  it('blocks rule evidence and unsupported rule types', async () => {
    const get = vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...inspection, photoRequired: true });
    renderPage();
    expect(await screen.findByText(/required photo evidence/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Submit' })).toBeDisabled();
    get.mockResolvedValue({ ...inspection, rules: [{ ruleKey: 'x', promptText: 'Unknown', ruleType: 'OTHER' }] });
    fireEvent.click(screen.getByRole('button', { name: 'Reload current action' }));
    expect(await screen.findByText(/unsupported rule action/)).toBeInTheDocument();
  });

  it('shows a server lock and completed state without submission controls', async () => {
    const get = vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...safety, status: 'AWAITING_SUPERVISOR', rules: [] });
    renderPage();
    expect(await screen.findByText(/Locked or unavailable/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Submit' })).not.toBeInTheDocument();
    get.mockResolvedValue({ ...safety, status: 'COMPLETED', completionMessage: 'Finished', rules: [] });
    fireEvent.click(screen.getByRole('button', { name: 'Reload current action' }));
    expect(await screen.findByText(/Completed: Finished/)).toBeInTheDocument();
  });

  it('shows section independently of status and step, with a safe missing-section fallback', async () => {
    const get = vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...safety, currentSectionKey: 'electrical', currentSection: 'Electrical checks' });
    renderPage();
    expect(await screen.findByText('Current section: Electrical checks')).toBeInTheDocument();
    expect(screen.getByText('Status: IN PROGRESS')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'safety' })).toBeInTheDocument();
    get.mockResolvedValue({ ...safety, status: 'AWAITING_SUPERVISOR', currentSectionKey: 'electrical' });
    fireEvent.click(screen.getByRole('button', { name: 'Reload current action' }));
    expect(await screen.findByText('Current section: electrical')).toBeInTheDocument();
    expect(screen.getByText('Status: AWAITING SUPERVISOR')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Submit' })).not.toBeInTheDocument();
    get.mockResolvedValue(safety);
    fireEvent.click(screen.getByRole('button', { name: 'Reload current action' }));
    expect(await screen.findByText('Current section: —')).toBeInTheDocument();
  });

  it('reloads after an uncertain submission and blocks resubmitting the same revision', async () => {
    const get = vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue(safety);
    const submit = vi.spyOn(jobsService, 'submitStepAction').mockRejectedValue(new Error('network error'));
    renderPage();
    fireEvent.click(await screen.findByLabelText('No'));
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    expect(await screen.findByText(/previous submission may still be processing/)).toBeInTheDocument();
    expect(screen.getByText(/network error/)).toBeInTheDocument();
    expect(get).toHaveBeenCalledTimes(2);
    expect(submit).toHaveBeenCalledTimes(1);
    expect(screen.getByRole('button', { name: 'Submit' })).toBeDisabled();
    get.mockResolvedValue(inspection);
    fireEvent.click(screen.getByRole('button', { name: 'Reload current action' }));
    await screen.findByText('Inspect device');
    expect(screen.queryByText(/previous submission may still be processing/)).not.toBeInTheDocument();
  });

  it('shows load errors and permits retry', async () => {
    const get = vi.spyOn(jobsService, 'getCurrentAction').mockRejectedValueOnce(new Error('offline')).mockResolvedValue(safety);
    renderPage();
    expect(await screen.findByRole('alert')).toHaveTextContent('offline');
    fireEvent.click(screen.getByRole('button', { name: 'Reload' }));
    await waitFor(() => expect(get).toHaveBeenCalledTimes(2));
    expect(await screen.findByText('Hazard?')).toBeInTheDocument();
  });

  it('blocks section-only required photos without accepting a fabricated reference', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...safety, rules: [], photoRequired: true });
    const submit = vi.spyOn(jobsService, 'submitStepAction');
    renderPage();
    expect(await screen.findByText(/required photo evidence/)).toBeInTheDocument();
    expect(screen.queryByLabelText(/Existing evidence reference/)).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Submit' })).toBeDisabled();
    expect(submit).not.toHaveBeenCalled();
  });

  it('submits a defect and confirms the returned corrective action before retest', async () => {
    const corrective: StepAction = { ...inspection, stepKey: 'corrective-actions', actionRevision: 3, instructionText: 'Repair the device', rules: [{ ruleKey: 'corrective-fix-confirm', ruleType: 'APPROVED_ACTION', promptText: 'Confirm repair' }] };
    const fixable: StepAction = { ...inspection, rules: [{ ...inspection.rules![0], fixable: true, correctiveAction: 'Repair the device' }] };
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue(fixable);
    const submit = vi.spyOn(jobsService, 'submitStepAction').mockResolvedValueOnce(corrective).mockResolvedValueOnce({ ...inspection, actionRevision: 4 });
    renderPage();
    fireEvent.click(await screen.findByLabelText('Defect'));
    fireEvent.click(screen.getByLabelText('Correct and retest'));
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    expect(await screen.findByText('Repair the device')).toBeInTheDocument();
    expect(submit).toHaveBeenNthCalledWith(1, 'job-1', expect.any(String), { stepKey: 'safety', actionRevision: 2, answers: { inspect: false }, unacceptableResponse: 'CORRECT_AND_RETEST' });
    fireEvent.click(screen.getByLabelText('Done'));
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    await waitFor(() => expect(submit).toHaveBeenNthCalledWith(2, 'job-1', expect.any(String), { stepKey: 'corrective-actions', actionRevision: 3, answers: { 'corrective-fix-confirm': true } }));
    expect(await screen.findByLabelText('Pass')).toBeInTheDocument();
  });

  it('allows a failed retest response and displays server escalation', async () => {
    const retest: StepAction = { ...inspection, actionRevision: 7, displayName: 'Retest', rules: [{ ...inspection.rules![0], fixable: true, correctiveAction: 'Repair' }] };
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue(retest);
    const submit = vi.spyOn(jobsService, 'submitStepAction').mockResolvedValue({ ...retest, actionRevision: 8, status: 'ESCALATED', completionMessage: 'Correction attempt limit reached' });
    renderPage();
    fireEvent.click(await screen.findByLabelText('Defect'));
    fireEvent.click(screen.getByLabelText('Correct and retest'));
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    await waitFor(() => expect(submit).toHaveBeenCalledWith('job-1', expect.any(String), { stepKey: 'safety', actionRevision: 7, answers: { inspect: false }, unacceptableResponse: 'CORRECT_AND_RETEST' }));
    expect(await screen.findByText(/Correction attempt limit reached/)).toBeInTheDocument();
    expect(screen.queryByLabelText('Correct and retest')).not.toBeInTheDocument();
  });

  it('keeps an uncertain revision blocked after remount and clears it when the action advances', async () => {
    const get = vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue(safety);
    vi.spyOn(jobsService, 'submitStepAction').mockRejectedValue(new Error('offline'));
    renderPage();
    fireEvent.click(await screen.findByLabelText('No'));
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    await screen.findByText(/previous submission may still be processing/);
    cleanup();
    renderPage();
    expect(await screen.findByText(/previous submission may still be processing/)).toBeInTheDocument();
    get.mockResolvedValue(inspection);
    fireEvent.click(screen.getByRole('button', { name: 'Reload current action' }));
    expect(await screen.findByLabelText('Pass')).toBeInTheDocument();
    expect(sessionStorage.getItem('workflow-uncertain:job-1')).toBeNull();
  });

  it.each([false, undefined])('blocks safety hazards when locking is %s', async (lockJobOnUnacceptableOutcome) => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...safety, rules: [{ ...safety.rules![0], lockJobOnUnacceptableOutcome }] });
    const submit = vi.spyOn(jobsService, 'submitStepAction');
    renderPage();
    fireEvent.click(await screen.findByLabelText('Yes'));
    expect(screen.getByText(/unsupported safety risk action/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Submit' })).toBeDisabled();
    expect(submit).not.toHaveBeenCalled();
    fireEvent.click(screen.getByLabelText('No'));
    expect(screen.getByRole('button', { name: 'Submit' })).toBeEnabled();
  });

  it('shows scrapped terminal state', async () => {
    const get = vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue(safety);
    renderPage();
    await screen.findByLabelText('Yes');
    get.mockResolvedValue({ ...safety, status: 'SCRAPPED', completionMessage: 'Not repairable' });
    fireEvent.click(screen.getByRole('button', { name: 'Reload current action' }));
    expect(await screen.findByText(/Scrapped: Not repairable/)).toBeInTheDocument();
  });

  it('submits a supported hazard and displays the returned safety lock', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue(safety);
    const submit = vi.spyOn(jobsService, 'submitStepAction').mockResolvedValue({ ...safety, status: 'AWAITING_SUPERVISOR', actionRevision: 2 });
    renderPage();
    fireEvent.click(await screen.findByLabelText('Yes'));
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    expect(await screen.findByText(/Locked or unavailable/)).toBeInTheDocument();
    expect(submit).toHaveBeenCalledWith('job-1', expect.any(String), { stepKey: 'safety', actionRevision: 1, answers: { hazard: true } });
  });

  it('reloads a stale conflict and allows the newly returned revision', async () => {
    const get = vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValueOnce(safety).mockResolvedValue(inspection);
    const conflict = Object.assign(new Error('stale'), { isAxiosError: true, response: { status: 409 } });
    vi.spyOn(jobsService, 'submitStepAction').mockRejectedValue(conflict);
    renderPage();
    fireEvent.click(await screen.findByLabelText('No'));
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    fireEvent.click(await screen.findByLabelText('Pass'));
    expect(screen.getByRole('button', { name: 'Submit' })).toBeEnabled();
    expect(get).toHaveBeenCalledTimes(2);
  });

  it('reports an observed hazard without inventing an answer and displays the safety stop', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue(inspection);
    const submit = vi.spyOn(jobsService, 'submitStepAction').mockResolvedValue({ ...inspection, status: 'SAFETY_STOP', instructionText: 'A technician or supervisor must attend.' });
    renderPage();
    fireEvent.click(await screen.findByLabelText('Report an observed hazard and stop the job'));
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    expect(await screen.findByText(/technician or supervisor must attend/)).toBeInTheDocument();
    expect(screen.getByText('Status: SAFETY STOP')).toBeInTheDocument();
    expect(submit).toHaveBeenCalledWith('job-1', expect.any(String), { stepKey: 'safety', actionRevision: 2, hazardReported: true });
    expect(screen.queryByRole('button', { name: 'Submit' })).not.toBeInTheDocument();
  });

  it('offers escalation for a non-safety unlocked unacceptable result', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue(inspection);
    const submit = vi.spyOn(jobsService, 'submitStepAction').mockResolvedValue({ ...inspection, status: 'ESCALATED' });
    renderPage();
    fireEvent.click(await screen.findByLabelText('Defect'));
    fireEvent.click(screen.getByLabelText('Escalate for review'));
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    expect(await screen.findByText('Status: ESCALATED')).toBeInTheDocument();
    expect(submit).toHaveBeenCalledWith('job-1', expect.any(String), { stepKey: 'safety', actionRevision: 2, answers: { inspect: false }, unacceptableResponse: 'ESCALATE' });
  });

  it('does not offer escalation when the lock takes precedence', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...inspection, rules: [{ ...inspection.rules![0], lockJobOnUnacceptableOutcome: true }] });
    renderPage();
    fireEvent.click(await screen.findByLabelText('Defect'));
    expect(screen.queryByLabelText('Escalate for review')).not.toBeInTheDocument();
  });

  it('does not offer escalation for a safety-related unacceptable result', async () => {
    const prompt = { ...inspection.rules![0], safetyRelated: true };
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...inspection, rules: [prompt] });
    const submit = vi.spyOn(jobsService, 'submitStepAction').mockResolvedValue({ ...inspection, status: 'SAFETY_STOP' });
    renderPage();
    fireEvent.click(await screen.findByLabelText('Defect'));
    expect(screen.queryByLabelText('Escalate for review')).not.toBeInTheDocument();
    expect(screen.getByText(/Safety-related:/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    await waitFor(() => expect(submit).toHaveBeenCalledWith('job-1', expect.any(String), { stepKey: 'safety', actionRevision: 2, answers: { inspect: false } }));
  });

  it('blocks unacceptable results requiring photo evidence but allows changing the answer', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...inspection, rules: [{ ...inspection.rules![0], photoRequired: 'ON_UNACCEPTABLE_OUTCOME' }] });
    renderPage();
    fireEvent.click(await screen.findByLabelText('Defect'));
    expect(screen.getByRole('button', { name: 'Submit' })).toBeDisabled();
    fireEvent.click(screen.getByLabelText('Pass'));
    expect(screen.getByRole('button', { name: 'Submit' })).toBeEnabled();
  });

  it('does not bypass required evidence when reporting a hazard', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...inspection, photoRequired: true });
    renderPage();
    fireEvent.click(await screen.findByLabelText('Report an observed hazard and stop the job'));
    expect(screen.getByRole('button', { name: 'Submit' })).toBeDisabled();
  });

  it('refreshes a stopped action without clearing it and shows the review handoff', async () => {
    const stopped: StepAction = { ...inspection, status: 'AWAITING_SUPERVISOR', completionMessage: 'Default stop', rules: [{ ...inspection.rules![0], lockedOutcomeMessage: 'Disconnect power' }] };
    let finish!: (action: StepAction) => void;
    const pending = new Promise<StepAction>((resolve) => { finish = resolve; });
    const get = vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValueOnce(stopped).mockReturnValueOnce(pending);
    vi.useFakeTimers();
    await act(async () => { renderPage(); });
    expect(screen.getByText(/Disconnect power/)).toBeInTheDocument();
    expect(screen.queryByText(/Default stop/)).not.toBeInTheDocument();
    await act(async () => { await vi.advanceTimersByTimeAsync(5000); });
    expect(get).toHaveBeenCalledTimes(2);
    expect(screen.getByText(/Disconnect power/)).toBeInTheDocument();
    await act(async () => { finish({ ...inspection, actionRevision: 3, reviewHandoff: { decision: 'RETRY_STEP', justificationText: 'Reviewed', operatorInstructions: 'Check cable' } }); });
    expect(screen.getByText(/Review decision: RETRY STEP/)).toBeInTheDocument();
    expect(screen.getByText(/Instructions for operator: Check cable/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Submit' })).toBeInTheDocument();
    vi.useRealTimers();
  });

  it('keeps the stopped action visible when background refresh fails', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValueOnce({ ...inspection, status: 'ESCALATED' }).mockRejectedValue(new Error('offline'));
    vi.useFakeTimers();
    await act(async () => { renderPage(); });
    expect(screen.getByText('Status: ESCALATED')).toBeInTheDocument();
    await act(async () => { await vi.advanceTimersByTimeAsync(5000); });
    expect(screen.getByText('Status: ESCALATED')).toBeInTheDocument();
    expect(screen.queryByText(/Could not load/)).not.toBeInTheDocument();
    vi.useRealTimers();
  });
});
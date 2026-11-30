import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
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
  beforeEach(() => { vi.restoreAllMocks(); sessionStorage.clear(); });
  afterEach(cleanup);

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
    const corrective: StepAction = { ...inspection, actionRevision: 3, instructionText: 'Repair the device', rules: [{ ruleKey: 'fix', ruleType: 'APPROVED_ACTION', promptText: 'Confirm repair' }] };
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue(inspection);
    const submit = vi.spyOn(jobsService, 'submitStepAction').mockResolvedValueOnce(corrective).mockResolvedValueOnce({ ...inspection, actionRevision: 4 });
    renderPage();
    fireEvent.click(await screen.findByLabelText('Defect'));
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    expect(await screen.findByText('Repair the device')).toBeInTheDocument();
    expect(submit).toHaveBeenNthCalledWith(1, 'job-1', expect.any(String), { stepKey: 'safety', actionRevision: 2, answers: { inspect: false } });
    fireEvent.click(screen.getByLabelText('Done'));
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    await waitFor(() => expect(submit).toHaveBeenNthCalledWith(2, 'job-1', expect.any(String), { stepKey: 'safety', actionRevision: 3, answers: { fix: true } }));
    expect(await screen.findByLabelText('Pass')).toBeInTheDocument();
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
});
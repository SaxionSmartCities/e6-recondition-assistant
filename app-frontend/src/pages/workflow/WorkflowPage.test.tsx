import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import type { StepAction } from '@api/model';
import { jobsService } from '../../services/jobs.service';
import WorkflowPage from './WorkflowPage';

const safety: StepAction = {
  jobId: 'job-1', stepKey: 'safety', actionRevision: 1, status: 'IN_PROGRESS',
  rules: [{ ruleKey: 'hazard', ruleType: 'SAFETY_GATE', promptText: 'Hazard?', metadata: { risk_action: 'LOCK_JOB' } }],
};
const inspection: StepAction = {
  ...safety, actionRevision: 2,
  rules: [{ ruleKey: 'inspect', ruleType: 'INSPECTION_POINT', promptText: 'Inspect device' }],
};

function renderPage() {
  render(<MemoryRouter initialEntries={['/workflow/job-1']}><Routes><Route path="/workflow/:jobId" element={<WorkflowPage />} /></Routes></MemoryRouter>);
}

describe('WorkflowPage', () => {
  beforeEach(() => vi.restoreAllMocks());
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
    fireEvent.click(screen.getByLabelText('Done'));
    expect(screen.getByRole('button', { name: 'Submit' })).toBeEnabled();
  });

  it('blocks rule evidence and unsupported rule types', async () => {
    const get = vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...inspection, photoRequired: true });
    renderPage();
    expect(await screen.findByText(/required rule evidence/)).toBeInTheDocument();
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

  it('submits a section-only action with an existing evidence reference', async () => {
    vi.spyOn(jobsService, 'getCurrentAction').mockResolvedValue({ ...safety, rules: [], photoRequired: true });
    const submit = vi.spyOn(jobsService, 'submitStepAction').mockResolvedValue(inspection);
    renderPage();
    fireEvent.change(await screen.findByLabelText(/Existing evidence reference/), { target: { value: 'asset-1' } });
    fireEvent.click(screen.getByRole('button', { name: 'Submit' }));
    await waitFor(() => expect(submit).toHaveBeenCalledWith('job-1', expect.any(String), { stepKey: 'safety', actionRevision: 1, assetReferences: ['asset-1'] }));
  });
});
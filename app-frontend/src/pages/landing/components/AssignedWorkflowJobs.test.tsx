import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { MemoryRouter } from 'react-router-dom';
import { AxiosError } from 'axios';
import { workflowService } from '../../../services/workflow.service';
import AssignedWorkflowJobs from './AssignedWorkflowJobs';

vi.mock('react-i18next', () => ({ useTranslation: () => ({ t: (key: string) => key }) }));

afterEach(() => { cleanup(); vi.restoreAllMocks(); });

function renderList() {
  render(<MemoryRouter><MantineProvider><AssignedWorkflowJobs /></MantineProvider></MemoryRouter>);
}

describe('assigned workflow jobs', () => {
  it('lists server jobs and paginates without mixing legacy jobs', async () => {
    const first = Array.from({ length: 25 }, (_, i) => ({ jobId: `job-${i}`, status: 'IN_PROGRESS', createdAt: '2026-01-01T00:00:00Z' }));
    const list = vi.spyOn(workflowService, 'list').mockResolvedValueOnce(first).mockResolvedValueOnce([{ jobId: 'last', status: 'COMPLETED', createdAt: '2025-01-01T00:00:00Z' }]).mockResolvedValueOnce(first);
    renderList();
    expect(await screen.findByRole('link', { name: 'job-0' })).toHaveAttribute('href', '/workflow-jobs/job-0');
    expect(screen.getAllByText('IN_PROGRESS')).toHaveLength(25);
    fireEvent.click(screen.getByRole('button', { name: 'assignedWorkflows.next' }));
    expect(await screen.findByRole('link', { name: 'last' })).toHaveAttribute('href', '/workflow-jobs/last');
    expect(list).toHaveBeenNthCalledWith(2, 25, 25);
    expect(screen.getByRole('button', { name: 'assignedWorkflows.next' })).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: 'assignedWorkflows.previous' }));
    await screen.findByRole('link', { name: 'job-0' });
    expect(list).toHaveBeenNthCalledWith(3, 0, 25);
  });

  it('shows an empty result only after a successful response', async () => {
    vi.spyOn(workflowService, 'list').mockResolvedValue([]);
    renderList();
    expect(await screen.findByText('assignedWorkflows.empty')).toBeInTheDocument();
  });

  it.each([[404, 'unavailable'], [403, 'denied'], [500, 'error']])('reports server status %s and retries', async (status, key) => {
    const error = new AxiosError('failed', undefined, undefined, undefined, { status, statusText: '', headers: {}, config: { headers: {} as never }, data: {} });
    const list = vi.spyOn(workflowService, 'list').mockRejectedValueOnce(error).mockResolvedValueOnce([]);
    renderList();
    expect(await screen.findByRole('alert')).toHaveTextContent(`assignedWorkflows.${key}`);
    expect(screen.queryByText('assignedWorkflows.empty')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'assignedWorkflows.retry' }));
    await waitFor(() => expect(list).toHaveBeenCalledTimes(2));
    expect(await screen.findByText('assignedWorkflows.empty')).toBeInTheDocument();
  });
});

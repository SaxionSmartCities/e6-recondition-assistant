import { afterEach, describe, expect, it, vi } from 'vitest';
import { appServerApi } from './api';
import { jobsService } from './jobs.service';

afterEach(() => vi.restoreAllMocks());

describe('JobsService', () => {
  it('reads scoped statistics and each live queue, preserving errors', async () => {
    vi.spyOn(appServerApi.workflowDashboard, 'getWorkflowStats').mockResolvedValue({ data: { active: 9, escalated: 2, completed: 7 } } as never);
    const row = { jobId: 'live-id', deviceIdentifier: 'serial', deviceTypeId: 3, status: 'ESCALATED', createdAt: '2026-01-01', organizationId: 1, revision: 1, escalationPriority: 'URGENT' };
    const queue = vi.spyOn(appServerApi.workflowDashboard, 'getWorkflowQueue').mockResolvedValue({ data: [row] } as never);
    expect(await jobsService.getKpiStats()).toMatchObject({ activeJobsCount: 9, escalationsPendingCount: 2, completedTodayCount: 7 });
    expect(await jobsService.getActiveJobs()).toMatchObject([{ jobId: 'live-id', deviceId: 'serial' }]);
    expect(await jobsService.getEscalations()).toMatchObject([{ escalationReason: 'Priority: URGENT' }]);
    await jobsService.getRecentCompleted();
    expect(queue.mock.calls.map(call => call.slice(0, 3))).toEqual([['active', 0, 25], ['escalated', 0, 25], ['completed', 0, 25]]);
    queue.mockRejectedValueOnce(new Error('Authentication required'));
    await expect(jobsService.getActiveJobs()).rejects.toThrow('Authentication required');
  });

  it('rejects retired actions without reporting success', async () => {
    await expect(jobsService.createIntakeJob({ deviceIdentifier: 'device', deviceTypeId: 1 })).rejects.toThrow('not available yet');
    await expect(jobsService.resolveEscalation({ jobId: 'job', decision: 'RETRY_STEP', justificationText: 'retry' })).rejects.toThrow('not available yet');
  });

  it('does not present job creation time as an escalation timestamp', async () => {
    vi.spyOn(appServerApi.workflowDashboard, 'getWorkflowQueue').mockResolvedValue({ data: [{ jobId: 'live', deviceIdentifier: 'device', deviceTypeId: 1, status: 'ESCALATED', createdAt: '2026-01-01', organizationId: 1, revision: 1 }] } as never);
    expect((await jobsService.getEscalations())[0].escalatedAt).toBeUndefined();
  });

  it('uses the current device type search and propagates errors', async () => {
    const search = vi.spyOn(appServerApi, 'searchDeviceTypes').mockResolvedValueOnce({ data: [{ id: 1 }] } as never).mockRejectedValueOnce(new Error('offline'));
    await expect(jobsService.searchDeviceTypes('vacuum')).resolves.toEqual([{ id: 1 }]);
    expect(search).toHaveBeenCalledWith('vacuum');
    await expect(jobsService.searchDeviceTypes('vacuum')).rejects.toThrow('offline');
  });
});

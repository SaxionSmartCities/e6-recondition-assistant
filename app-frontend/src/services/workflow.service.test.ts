import { afterEach, expect, it, vi } from 'vitest';
import { appServerApi } from './api';
import { workflowService } from './workflow.service';

afterEach(() => vi.restoreAllMocks());

it('loads workflow technicians for the requested job, including an empty list', async () => {
  const api = vi.spyOn(appServerApi.workflowJobs, 'getWorkflowTechnicians')
    .mockResolvedValueOnce({ data: [{ displayName: 'Alex' }] } as never)
    .mockResolvedValueOnce({ data: [] } as never);
  await expect(workflowService.getTechnicians('job-1')).resolves.toEqual([{ displayName: 'Alex' }]);
  await expect(workflowService.getTechnicians('job-2')).resolves.toEqual([]);
  expect(api).toHaveBeenNthCalledWith(1, 'job-1');
  expect(api).toHaveBeenNthCalledWith(2, 'job-2');
});

it.each([null, {}, [null], [{}], [{ displayName: 42 }]])('rejects malformed technician payload %j', async (data) => {
  vi.spyOn(appServerApi.workflowJobs, 'getWorkflowTechnicians').mockResolvedValue({ data } as never);
  await expect(workflowService.getTechnicians('job')).rejects.toThrow('Invalid workflow technicians response');
});

it('preserves technician lookup errors', async () => {
  const error = new Error('denied');
  vi.spyOn(appServerApi.workflowJobs, 'getWorkflowTechnicians').mockRejectedValue(error);
  await expect(workflowService.getTechnicians('job')).rejects.toBe(error);
});

it('rejects malformed workflow list responses instead of treating them as empty', async () => {
  vi.spyOn(appServerApi.workflowJobs, 'listWorkflowJobs').mockResolvedValue({ data: { data: [] } } as never);
  await expect(workflowService.list(0, 25)).rejects.toThrow('Invalid workflow list response');
});

it('returns valid workflow lists and forwards pagination', async () => {
  const jobs = [{ jobId: 'job', status: 'IN_PROGRESS', createdAt: '2026-01-01' }];
  const api = vi.spyOn(appServerApi.workflowJobs, 'listWorkflowJobs')
    .mockResolvedValueOnce({ data: jobs } as never).mockResolvedValueOnce({ data: [] } as never);
  await expect(workflowService.list(25, 10)).resolves.toEqual(jobs);
  await expect(workflowService.list(0, 10)).resolves.toEqual([]);
  expect(api).toHaveBeenNthCalledWith(1, 25, 10);
});

it.each([null, {}, 'invalid'])('rejects non-array workflow list payload %j', async (data) => {
  vi.spyOn(appServerApi.workflowJobs, 'listWorkflowJobs').mockResolvedValue({ data } as never);
  await expect(workflowService.list(0, 25)).rejects.toThrow('Invalid workflow list response');
});

it.each(['HELP', 'TECH_REVIEW', 'HOLD', 'RESUME', 'GO_BACK'] as const)('forwards the %s command and returns its state', async (command) => {
  const state = { lifecycle: 'ESCALATED', escalationPriority: command === 'HELP' ? 'URGENT' : 'NORMAL' };
  const api = vi.spyOn(appServerApi.workflowJobs, 'commandWorkflowJob').mockResolvedValue({ data: state } as never);
  const request = { revision: 7, cursor: { occurrenceId: 'occurrence', ruleId: 'rule' }, command };

  await expect(workflowService.command('job', request)).resolves.toEqual(state);
  expect(api).toHaveBeenCalledWith('job', request);
});

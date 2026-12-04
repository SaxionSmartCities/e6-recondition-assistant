import { afterEach, expect, it, vi } from 'vitest';
import { appServerApi } from './api';
import { workflowService } from './workflow.service';

afterEach(() => vi.restoreAllMocks());

it('rejects malformed workflow list responses instead of treating them as empty', async () => {
  vi.spyOn(appServerApi.workflowJobs, 'listWorkflowJobs').mockResolvedValue({ data: { data: [] } } as never);
  await expect(workflowService.list(0, 25)).rejects.toThrow('Invalid workflow list response');
});

it.each(['HELP', 'TECH_REVIEW'] as const)('forwards the %s command and returns its state', async (command) => {
  const state = { lifecycle: 'ESCALATED', escalationPriority: command === 'HELP' ? 'URGENT' : 'NORMAL' };
  const api = vi.spyOn(appServerApi.workflowJobs, 'commandWorkflowJob').mockResolvedValue({ data: state } as never);
  const request = { revision: 7, cursor: { occurrenceId: 'occurrence', ruleId: 'rule' }, command };

  await expect(workflowService.command('job', request)).resolves.toEqual(state);
  expect(api).toHaveBeenCalledWith('job', request);
});

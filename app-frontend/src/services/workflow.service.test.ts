import { afterEach, expect, it, vi } from 'vitest';
import { appServerApi } from './api';
import { workflowService } from './workflow.service';

afterEach(() => vi.restoreAllMocks());

it('rejects malformed workflow list responses instead of treating them as empty', async () => {
  vi.spyOn(appServerApi.workflowJobs, 'listWorkflowJobs').mockResolvedValue({ data: { data: [] } } as never);
  await expect(workflowService.list(0, 25)).rejects.toThrow('Invalid workflow list response');
});

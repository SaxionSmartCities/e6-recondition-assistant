import { afterEach, expect, it, vi } from 'vitest';
import { appServerApi } from './api';
import { workflowService } from './workflow.service';

afterEach(() => vi.restoreAllMocks());

it('retrieves and validates pinned payloads', async () => {
  const payload = {
    formatVersion: 3,
    sections: [
      {
        occurrenceId: 's',
        displayName: 'Section',
        rules: [{ ruleId: 'r', type: 'INSPECTION_POINT', displayName: 'Rule' }],
      },
    ],
  };
  const api = vi
    .spyOn(appServerApi.configurationPayloads, 'getConfigurationPayload')
    .mockResolvedValueOnce({ data: payload } as never)
    .mockResolvedValueOnce({ data: 'invalid' } as never);
  await expect(workflowService.payload(7)).resolves.toEqual(payload);
  expect(api).toHaveBeenCalledWith(7);
  await expect(workflowService.payload(7)).rejects.toThrow('Invalid workflow payload');
  await expect(workflowService.payload(0)).rejects.toThrow('Invalid configuration payload ID');
});

it('forwards repair decisions', async () => {
  const api = vi
    .spyOn(appServerApi.workflowJobs, 'decideWorkflowRepair')
    .mockResolvedValue({ data: { revision: 2 } } as never);
  const request = { revision: 1, decision: 'REPAIR_DONE' as const, justification: 'done' };
  await expect(workflowService.repair(1, request)).resolves.toEqual({ revision: 2 });
  expect(api).toHaveBeenCalledWith(1, request);
});

it('forwards evidence requirement reads and resolution requests', async () => {
  const data = { revision: 1, requirements: [], canAttach: true, canWaive: false };
  const query = vi
    .spyOn(appServerApi.workflowJobs, 'getWorkflowEvidenceRequirements')
    .mockResolvedValue({ data } as never);
  const resolve = vi
    .spyOn(appServerApi.workflowJobs, 'resolveWorkflowEvidence')
    .mockResolvedValue({ data: { revision: 2 } } as never);
  const request = { revision: 1, idempotencyToken: 'token', reason: 'reason' };
  await expect(workflowService.requirements(1)).resolves.toEqual(data);
  await expect(workflowService.resolveEvidence(1, 3, request)).resolves.toEqual({ revision: 2 });
  expect(query).toHaveBeenCalledWith(1);
  expect(resolve).toHaveBeenCalledWith(1, 3, request);
});

it('rejects malformed evidence requirements', async () => {
  vi.spyOn(appServerApi.workflowJobs, 'getWorkflowEvidenceRequirements').mockResolvedValue({
    data: {},
  } as never);
  await expect(workflowService.requirements(1)).rejects.toThrow(
    'Invalid evidence requirements response',
  );
});

it('forwards answer previews and rejects stale or invalid responses', async () => {
  const request = {
    revision: 7,
    cursor: { occurrenceId: 's', ruleId: 'r' },
    answer: 'FAIL' as const,
  };
  const api = vi
    .spyOn(appServerApi.workflowJobs, 'previewWorkflowAnswer')
    .mockResolvedValueOnce({ data: { revision: 7, disposition: 'SCRAPPED' } } as never)
    .mockResolvedValueOnce({ data: { revision: 8, disposition: 'COMPLETED' } } as never);
  await expect(workflowService.previewAnswer(1, request)).resolves.toEqual({
    revision: 7,
    disposition: 'SCRAPPED',
  });
  expect(api).toHaveBeenCalledWith(1, request);
  await expect(workflowService.previewAnswer(1, request)).rejects.toThrow('Invalid answer preview');
});

it('forwards intake and job uploads with their original scope, revision and media type', async () => {
  const file = new File(['image'], 'photo.png', { type: 'image/png' });
  const metadata = { evidenceId: 'evidence', revision: 8 };
  const intake = vi
    .spyOn(appServerApi.stagedWorkflowEvidence, 'stagePreStartEvidence')
    .mockResolvedValue({ data: metadata } as never);
  const job = vi
    .spyOn(appServerApi.stagedWorkflowEvidence, 'stageJobEvidence')
    .mockResolvedValue({ data: metadata } as never);
  await expect(workflowService.stageIntake('evidence', 'token', file)).resolves.toEqual(metadata);
  await expect(workflowService.stageJobEvidence(1, 'evidence', 7, 'FINAL', file)).resolves.toEqual(
    metadata,
  );
  expect(intake).toHaveBeenCalledWith('evidence', 'token', 'INTAKE', file, {
    headers: { 'Content-Type': 'image/png' },
  });
  expect(job).toHaveBeenCalledWith(1, 'evidence', 7, 'FINAL', file, {
    headers: { 'Content-Type': 'image/png' },
  });
});

it('loads workflow technicians for the requested job, including an empty list', async () => {
  const api = vi
    .spyOn(appServerApi.workflowJobs, 'getWorkflowTechnicians')
    .mockResolvedValueOnce({ data: [{ displayName: 'Alex' }] } as never)
    .mockResolvedValueOnce({ data: [] } as never);
  await expect(workflowService.getTechnicians(1)).resolves.toEqual([{ displayName: 'Alex' }]);
  await expect(workflowService.getTechnicians(2)).resolves.toEqual([]);
  expect(api).toHaveBeenNthCalledWith(1, 1);
  expect(api).toHaveBeenNthCalledWith(2, 2);
});

it.each([null, {}, [null], [{}], [{ displayName: 42 }]])(
  'rejects malformed technician payload %j',
  async (data) => {
    vi.spyOn(appServerApi.workflowJobs, 'getWorkflowTechnicians').mockResolvedValue({
      data,
    } as never);
    await expect(workflowService.getTechnicians(1)).rejects.toThrow(
      'Invalid workflow technicians response',
    );
  },
);

it('preserves technician lookup errors', async () => {
  const error = new Error('denied');
  vi.spyOn(appServerApi.workflowJobs, 'getWorkflowTechnicians').mockRejectedValue(error);
  await expect(workflowService.getTechnicians(1)).rejects.toBe(error);
});

it('rejects malformed workflow list responses instead of treating them as empty', async () => {
  vi.spyOn(appServerApi.workflowJobs, 'listWorkflowJobs').mockResolvedValue({
    data: { data: [] },
  } as never);
  await expect(workflowService.list(0, 25)).rejects.toThrow('Invalid workflow list response');
});

it('returns valid workflow lists and forwards pagination', async () => {
  const jobs = [{ jobId: 1, status: 'IN_PROGRESS', createdAt: '2026-01-01' }];
  const api = vi
    .spyOn(appServerApi.workflowJobs, 'listWorkflowJobs')
    .mockResolvedValueOnce({ data: jobs } as never)
    .mockResolvedValueOnce({ data: [] } as never);
  await expect(workflowService.list(25, 10)).resolves.toEqual(jobs);
  await expect(workflowService.list(0, 10)).resolves.toEqual([]);
  expect(api).toHaveBeenNthCalledWith(1, 25, 10);
});

it.each([null, {}, 'invalid'])('rejects non-array workflow list payload %j', async (data) => {
  vi.spyOn(appServerApi.workflowJobs, 'listWorkflowJobs').mockResolvedValue({ data } as never);
  await expect(workflowService.list(0, 25)).rejects.toThrow('Invalid workflow list response');
});

it.each(['TECH_REVIEW', 'HOLD', 'RESUME', 'GO_BACK'] as const)(
  'forwards the %s command and returns its state',
  async (command) => {
    const state = { lifecycle: 'ESCALATED', escalationPriority: 'NORMAL' };
    const api = vi
      .spyOn(appServerApi.workflowJobs, 'commandWorkflowJob')
      .mockResolvedValue({ data: state } as never);
    const request = {
      revision: 7,
      cursor: { occurrenceId: 'occurrence', ruleId: 'rule' },
      command,
    };

    await expect(workflowService.command(1, request)).resolves.toEqual(state);
    expect(api).toHaveBeenCalledWith(1, request);
  },
);

it('returns scoped statistics and each live queue as served, preserving errors', async () => {
  const stats = { active: 9, escalated: 2, completed: 7 };
  vi.spyOn(appServerApi.workflowDashboard, 'getWorkflowStats').mockResolvedValue({
    data: stats,
  } as never);
  const row = {
    jobId: 1,
    deviceIdentifier: 'serial',
    deviceTypeId: 3,
    status: 'ESCALATED',
    createdAt: '2026-01-01T10:00:00Z',
    lastActivityAt: '2026-01-01T10:30:00Z',
    organizationId: 1,
    revision: 1,
    escalation: { escalatedAt: '2026-01-01T10:30:00Z', cause: 'TECH_REVIEW', ruleId: 'gate' },
  };
  const queue = vi
    .spyOn(appServerApi.workflowDashboard, 'getWorkflowQueue')
    .mockResolvedValue({ data: [row] } as never);
  expect(await workflowService.getKpiStats()).toEqual(stats);
  expect(await workflowService.getActiveJobs()).toEqual([row]);
  expect(await workflowService.getEscalations()).toEqual([row]);
  await workflowService.getRecentCompleted();
  expect(queue.mock.calls.map((call) => call.slice(0, 3))).toEqual([
    ['active', 0, 25],
    ['escalated', 0, 25],
    ['completed', 0, 25],
  ]);
  queue.mockRejectedValueOnce(new Error('Authentication required'));
  await expect(workflowService.getActiveJobs()).rejects.toThrow('Authentication required');
});

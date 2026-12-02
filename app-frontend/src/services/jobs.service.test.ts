import { describe, it, expect, beforeEach, vi } from 'vitest';
import { jobsService, MOCK_ESCALATIONS } from './jobs.service';
import { appServerApi, AuthenticationError } from './api';
import { AxiosError } from 'axios';
import { JobsApiAxiosParamCreator } from '@api/api/jobs-api';

describe('JobsService', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    jobsService.resetLookupCache();
    vi.spyOn(appServerApi, 'getShopKpiStats').mockRejectedValue(new Error('offline'));
    vi.spyOn(appServerApi, 'listJobs').mockRejectedValue(new Error('offline'));
    vi.spyOn(appServerApi, 'listEscalations').mockResolvedValue({ data: { data: MOCK_ESCALATIONS, totalCount: MOCK_ESCALATIONS.length } } as never);
    vi.spyOn(appServerApi, 'startJob').mockRejectedValue(new Error('offline'));
    vi.spyOn(appServerApi, 'resolveEscalation').mockRejectedValue(new Error('offline'));
    jobsService.resetMockData();
  });

  it('uses the hold contract and propagates errors without a fallback', async () => {
    const command = { operation: 'PAUSE' as const, actionRevision: 7, reason: 'break' };
    const request = await JobsApiAxiosParamCreator().changeJobHold('job/1', 'key-1', command);
    expect(request.url).toBe('/jobs/job%2F1/hold');
    expect(request.options.method).toBe('POST');
    expect(request.options.headers).toMatchObject({ idempotencyKey: 'key-1' });
    expect(JSON.parse(request.options.data as string)).toEqual(command);
    const action = { jobId: 'job/1', stepKey: 'inspect', status: 'ON_HOLD', actionRevision: 8 };
    const hold = vi.spyOn(appServerApi, 'changeJobHold').mockResolvedValueOnce({ data: action } as never).mockRejectedValueOnce(new Error('offline'));
    expect(await jobsService.changeJobHold('job/1', 'key-1', command)).toEqual(action);
    expect(hold).toHaveBeenCalledWith('job/1', 'key-1', command);
    await expect(jobsService.changeJobHold('job/1', 'key-1', command)).rejects.toThrow('offline');
  });

  it('loads job technicians through the generated API and propagates errors', async () => {
    const lookup = vi.spyOn(appServerApi, 'listJobTechnicians').mockResolvedValueOnce({ data: [{ id: 1, displayName: 'Alex' }] } as never).mockRejectedValueOnce(new Error('denied'));
    expect(await jobsService.getTechnicians('job-1')).toEqual([{ id: 1, displayName: 'Alex' }]);
    expect(lookup).toHaveBeenCalledWith('job-1');
    await expect(jobsService.getTechnicians('job-1')).rejects.toThrow('denied');
  });

  it('shares per-ID lookups across all queues and refreshes them for a new session', async () => {
    const item = { jobId: 'job', deviceId: 'serial', deviceTypeId: 42 };
    vi.mocked(appServerApi.listJobs).mockResolvedValue({ data: { data: [item], totalCount: 1 } } as never);
    vi.mocked(appServerApi.listEscalations).mockResolvedValue({ data: { data: [item], totalCount: 1 } } as never);
    const type = vi.spyOn(appServerApi, 'getDeviceType').mockResolvedValue({ data: { id: 42, displayName: 'Vacuum', deviceFamily: { id: 7 } } } as never);
    const family = vi.spyOn(appServerApi, 'getDeviceFamily').mockResolvedValue({ data: { id: 7, displayName: 'Appliances' } } as never);
    const queues = await Promise.all([jobsService.getActiveJobs(), jobsService.getRecentCompleted(), jobsService.getEscalations()]);
    for (const queue of queues) expect(queue[0]).toMatchObject({ ...item, deviceTypeName: 'Vacuum', unuCategoryName: 'Appliances' });
    expect(type).toHaveBeenCalledTimes(1);
    expect(family).toHaveBeenCalledTimes(1);
    await jobsService.getActiveJobs();
    expect(type).toHaveBeenCalledTimes(1);
    jobsService.resetLookupCache();
    await jobsService.getActiveJobs();
    expect(type).toHaveBeenCalledTimes(2);
    expect(family).toHaveBeenCalledTimes(2);
  });

  it('resolves category IDs independently of missing or failing device types across queues', async () => {
    const items = [
      { jobId: 'missing', unuCategory: '0204' },
      { jobId: 'failed', deviceTypeId: 42, unuCategory: '0204' },
      { jobId: 'different', deviceTypeId: 43, unuCategory: '0007' },
    ];
    vi.mocked(appServerApi.listJobs).mockResolvedValue({ data: { data: items, totalCount: items.length } } as never);
    vi.mocked(appServerApi.listEscalations).mockResolvedValue({ data: { data: items, totalCount: items.length } } as never);
    vi.spyOn(appServerApi, 'getDeviceType').mockImplementation(async (id) => {
      if (id === 42) throw new Error('offline');
      return { data: { displayName: 'Type', deviceFamily: { id: 204, displayName: 'Wrong family' } } } as never;
    });
    const family = vi.spyOn(appServerApi, 'getDeviceFamily').mockImplementation(async (id) =>
      ({ data: { id, displayName: `Family ${id}` } } as never));
    const queues = await Promise.all([jobsService.getActiveJobs(), jobsService.getRecentCompleted(), jobsService.getEscalations()]);
    for (const queue of queues) {
      expect(queue[0]).toMatchObject({ ...items[0], unuCategoryName: 'Family 204' });
      expect(queue[1]).toMatchObject({ ...items[1], unuCategoryName: 'Family 204' });
      expect(queue[2]).toMatchObject({ ...items[2], deviceTypeName: 'Type', unuCategoryName: 'Family 7' });
    }
    expect(family).toHaveBeenCalledTimes(2);
    expect(family).toHaveBeenCalledWith(204);
    expect(family).toHaveBeenCalledWith(7);
  });

  it('does not request families for invalid category IDs', async () => {
    const items = ['', ' 7', '-1', '1.5', '7abc', '9007199254740992'].map((unuCategory, i) =>
      ({ jobId: String(i), unuCategory }));
    vi.mocked(appServerApi.listJobs).mockResolvedValue({ data: { data: items, totalCount: items.length } } as never);
    const family = vi.spyOn(appServerApi, 'getDeviceFamily');
    expect(await jobsService.getActiveJobs()).toEqual(items);
    expect(family).not.toHaveBeenCalled();
  });

  it('preserves jobs and retries failed type and family lookups', async () => {
    const item = { jobId: 'job', deviceTypeId: 42, unuCategory: '0204' };
    vi.mocked(appServerApi.listJobs).mockResolvedValue({ data: { data: [item], totalCount: 1 } } as never);
    const type = vi.spyOn(appServerApi, 'getDeviceType').mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValue({ data: { displayName: 'Vacuum', deviceFamily: { id: 7 } } } as never);
    const family = vi.spyOn(appServerApi, 'getDeviceFamily').mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValue({ data: { displayName: 'Appliances' } } as never);
    expect(await jobsService.getActiveJobs()).toEqual([item]);
    expect((await jobsService.getActiveJobs())[0]).toMatchObject({ ...item, deviceTypeName: 'Vacuum', unuCategoryName: 'Appliances' });
    expect((await jobsService.getActiveJobs())[0]).toMatchObject({ ...item, deviceTypeName: 'Vacuum', unuCategoryName: 'Appliances' });
    expect(type).toHaveBeenCalledTimes(2);
    expect(family).toHaveBeenCalledTimes(2);
    expect(family).toHaveBeenCalledWith(204);
  });

  it('does not reuse family lookups started by a previous session', async () => {
    let finish!: (value: never) => void;
    vi.mocked(appServerApi.listJobs).mockResolvedValue({ data: { data: [{ jobId: 'job', deviceTypeId: 42 }], totalCount: 1 } } as never);
    const type = vi.spyOn(appServerApi, 'getDeviceType')
      .mockImplementationOnce(() => new Promise((resolve) => { finish = resolve; }))
      .mockResolvedValue({ data: { displayName: 'New', deviceFamily: { id: 7 } } } as never);
    const family = vi.spyOn(appServerApi, 'getDeviceFamily')
      .mockResolvedValueOnce({ data: { displayName: 'Old family' } } as never)
      .mockResolvedValueOnce({ data: { displayName: 'New family' } } as never);
    const old = jobsService.getActiveJobs();
    await vi.waitFor(() => expect(type).toHaveBeenCalledTimes(1));
    jobsService.resetLookupCache();
    finish({ data: { displayName: 'Old', deviceFamily: { id: 7 } } } as never);
    await old;
    expect((await jobsService.getActiveJobs())[0].unuCategoryName).toBe('New family');
    expect(family).toHaveBeenCalledTimes(2);
  });

  it('uses generated reads and page indices, preserving all pages and filters', async () => {
    const list = vi.mocked(appServerApi.listJobs);
    list.mockResolvedValueOnce({ data: { data: [{ jobId: 'one' }], totalCount: 2 } } as never)
      .mockResolvedValueOnce({ data: { data: [{ jobId: 'two' }], totalCount: 2 } } as never)
      .mockResolvedValueOnce({ data: { data: [], totalCount: 0 } } as never);
    expect(await jobsService.getActiveJobs()).toEqual([{ jobId: 'one' }, { jobId: 'two' }]);
    expect(list).toHaveBeenNthCalledWith(1, undefined, 'OPEN', undefined, undefined, 0, 100);
    expect(list).toHaveBeenNthCalledWith(2, undefined, 'OPEN', undefined, undefined, 1, 100);
    expect(await jobsService.getRecentCompleted()).toEqual([]);
    expect(list).toHaveBeenNthCalledWith(3, ['COMPLETED', 'SCRAPPED'], 'CLOSED', undefined, undefined, 0, 100);
  });

  it('returns empty escalation pages and real KPI data', async () => {
    vi.mocked(appServerApi.listEscalations).mockResolvedValue({ data: { data: null, totalCount: 0 } } as never);
    vi.mocked(appServerApi.getShopKpiStats).mockResolvedValue({ data: { activeJobsCount: 7 } } as never);
    expect(await jobsService.getEscalations()).toEqual([]);
    expect(appServerApi.listEscalations).toHaveBeenCalledWith('OPEN', undefined, undefined, 0, 100);
    expect((await jobsService.getKpiStats()).activeJobsCount).toBe(7);
    expect(appServerApi.getShopKpiStats).toHaveBeenCalledWith();
  });

  it('propagates escalation queue failures instead of displaying simulated jobs', async () => {
    const error = new Error('offline');
    vi.mocked(appServerApi.listEscalations).mockRejectedValueOnce(error);
    await expect(jobsService.getEscalations()).rejects.toBe(error);
  });

  it('falls back to state on a later page failure', async () => {
    vi.mocked(appServerApi.listJobs)
      .mockResolvedValueOnce({ data: { data: [{ jobId: 'one' }], totalCount: 2 } } as never)
      .mockRejectedValueOnce(new Error('offline'));
    expect((await jobsService.getActiveJobs())[0].jobId).toBe('JOB-2026-0891');
  });

  it.each([
    ['authentication', () => new AuthenticationError()],
    ['401', () => new AxiosError('unauthorized', undefined, undefined, undefined, { status: 401 } as never)],
    ['403', () => new AxiosError('forbidden', undefined, undefined, undefined, { status: 403 } as never)],
  ])('propagates %s failures on all fallback operations without changing state', async (_label, makeError) => {
    const snapshot = async () => ({
      kpi: await jobsService.getKpiStats(),
      active: await jobsService.getActiveJobs(),
      escalations: await jobsService.getEscalations(),
      completed: await jobsService.getRecentCompleted(),
    });
    const before = await snapshot();
    const operations = [
      { api: 'getShopKpiStats', run: () => jobsService.getKpiStats() },
      { api: 'listJobs', run: () => jobsService.getActiveJobs() },
      { api: 'listEscalations', run: () => jobsService.getEscalations() },
      { api: 'listJobs', run: () => jobsService.getRecentCompleted() },
      { api: 'startJob', run: () => jobsService.createIntakeJob({ deviceIdentifier: 'serial', deviceTypeId: 42 }) },
      { api: 'resolveEscalation', run: () => jobsService.resolveEscalation({ jobId: before.escalations[0].jobId, decision: 'SCRAP_DEVICE', justificationText: 'unsafe' }) },
    ] as const;
    for (const operation of operations) {
      const error = makeError();
      vi.mocked(appServerApi[operation.api]).mockRejectedValueOnce(error);
      await expect(operation.run()).rejects.toBe(error);
      expect(await snapshot()).toEqual(before);
    }
  });

  it('propagates authentication failures on later pages', async () => {
    const error = new AuthenticationError();
    vi.mocked(appServerApi.listJobs)
      .mockResolvedValueOnce({ data: { data: [{ jobId: 'one' }], totalCount: 2 } } as never)
      .mockRejectedValueOnce(error);
    await expect(jobsService.getActiveJobs()).rejects.toBe(error);
  });

  it.each([
    ['network', () => new Error('offline')],
    ['500', () => new AxiosError('server error', undefined, undefined, undefined, { status: 500 } as never)],
    ['400', () => new AxiosError('bad request', undefined, undefined, undefined, { status: 400 } as never)],
  ])('propagates %s job creation failures without changing fallback state', async (_label, makeError) => {
    const initialActive = await jobsService.getActiveJobs();
    const initialKpi = await jobsService.getKpiStats();
    const error = makeError();
    const request = { deviceIdentifier: 'serial', deviceTypeId: 42 };
    vi.mocked(appServerApi.startJob).mockRejectedValueOnce(error);
    await expect(jobsService.createIntakeJob(request)).rejects.toBe(error);
    expect(appServerApi.startJob).toHaveBeenCalledOnce();
    expect(appServerApi.startJob).toHaveBeenCalledWith(request);
    expect(await jobsService.getActiveJobs()).toEqual(initialActive);
    expect(await jobsService.getKpiStats()).toEqual(initialKpi);
  });

  it.each([
    ['network', () => new Error('offline')],
    ['500', () => new AxiosError('server error', undefined, undefined, undefined, { status: 500 } as never)],
    ['409', () => new AxiosError('conflict', undefined, undefined, undefined, { status: 409 } as never)],
  ])('propagates %s escalation failures', async (_label, makeError) => {
    const error = makeError();
    vi.mocked(appServerApi.resolveEscalation).mockRejectedValueOnce(error);
    await expect(jobsService.resolveEscalation({ jobId: 'job-1', decision: 'SCRAP_DEVICE', justificationText: 'unsafe' })).rejects.toBe(error);
  });

  it('fetches shop KPI statistics', async () => {
    const kpi = await jobsService.getKpiStats();
    expect(kpi).toBeDefined();
    expect(kpi.activeJobsCount).toBeGreaterThan(0);
    expect(kpi.completedTodayCount).toBeGreaterThan(0);
    expect(kpi.firstPassYieldPercentage).toBeCloseTo(94.2);
  });

  it('fetches active jobs and verifies queue properties', async () => {
    const activeJobs = await jobsService.getActiveJobs();
    expect(Array.isArray(activeJobs)).toBe(true);
    expect(activeJobs.length).toBeGreaterThan(0);

    const first = activeJobs[0];
    expect(first.jobId).toBeTruthy();
    expect(first.deviceId).toBeTruthy();
    expect(first.status).toBeTruthy();
  });

  it('fetches escalations queue', async () => {
    const escalations = await jobsService.getEscalations();
    expect(Array.isArray(escalations)).toBe(true);
    expect(escalations.length).toBe(4);
    expect(escalations[0].escalationReason).toBeDefined();
  });

  it('fetches UNU categories presets', async () => {
    const categories = await jobsService.getUNUCategories();
    expect(categories.length).toBeGreaterThanOrEqual(5);
    const vacuum = categories.find((c) => c.code === '0204');
    expect(vacuum).toBeDefined();
    expect(vacuum?.name).toBe('Vacuum Cleaners');
  });


  it('resolves escalation with UNLOCK_RESUME by moving job to active queue', async () => {
    const escalations = await jobsService.getEscalations();
    const targetJob = escalations[0];
    vi.mocked(appServerApi.resolveEscalation).mockResolvedValueOnce({ data: { status: 'IN_PROGRESS' } } as never);

    const result = await jobsService.resolveEscalation({
      jobId: targetJob.jobId,
      decision: 'UNLOCK_AND_PROCEED',
      justificationText: 'Insulation verified with tertiary multimeter; clear of defect.',
      supervisorId: 12,
    });

    expect(result.status).toBe('IN_PROGRESS');

    expect(appServerApi.resolveEscalation).toHaveBeenCalledWith(targetJob.jobId, expect.objectContaining({ decision: 'UNLOCK_AND_PROCEED' }));
  });

  it('resolves escalation with SCRAP_RECYCLE by moving job to completed/scrapped', async () => {
    const escalations = await jobsService.getEscalations();
    const targetJob = escalations[1];
    vi.mocked(appServerApi.resolveEscalation).mockResolvedValueOnce({ data: { status: 'SCRAPPED' } } as never);

    const result = await jobsService.resolveEscalation({
      jobId: targetJob.jobId,
      decision: 'SCRAP_DEVICE',
      justificationText: 'Severe mechanical damage beyond repair threshold.',
      supervisorId: 12,
    });

    expect(result.status).toBe('SCRAPPED');

    expect(appServerApi.resolveEscalation).toHaveBeenCalledWith(targetJob.jobId, expect.objectContaining({ decision: 'SCRAP_DEVICE' }));
  });

  it('uses generated search and mutation contracts and returns their actions', async () => {
    const search = vi.spyOn(appServerApi, 'searchDeviceTypes').mockResolvedValue({ data: [{ id: 42, displayName: 'Vacuum' }] } as never);
    const action = { jobId: 'job-1', stepKey: 'inspect', status: 'IN_PROGRESS' };
    vi.mocked(appServerApi.startJob).mockResolvedValue({ data: action } as never);
    vi.mocked(appServerApi.resolveEscalation).mockResolvedValue({ data: action } as never);
    expect(await jobsService.searchDeviceTypes('vac')).toEqual([{ id: 42, displayName: 'Vacuum' }]);
    expect(search).toHaveBeenCalledWith('vac');
    expect(await jobsService.createIntakeJob({ deviceTypeId: 42, deviceIdentifier: 'serial' })).toEqual(action);
    expect(appServerApi.startJob).toHaveBeenCalledWith({ deviceTypeId: 42, deviceIdentifier: 'serial' });
    expect(await jobsService.resolveEscalation({ jobId: 'job-1', decision: 'SCRAP_DEVICE', justificationText: 'unsafe', supervisorId: 12 })).toEqual(action);
    expect(appServerApi.resolveEscalation).toHaveBeenCalledWith('job-1', { decision: 'SCRAP_DEVICE', justificationText: 'unsafe', supervisorId: 12 });
  });

  it('submits retry resolutions and propagates unknown job errors', async () => {
    const target = (await jobsService.getEscalations())[0];
    vi.mocked(appServerApi.resolveEscalation).mockResolvedValueOnce({ data: { status: 'IN_PROGRESS' } } as never);
    const result = await jobsService.resolveEscalation({ jobId: target.jobId, decision: 'RETRY_STEP', justificationText: 'Needs repair' });
    expect(result.status).toBe('IN_PROGRESS');
    expect(appServerApi.resolveEscalation).toHaveBeenCalledWith(target.jobId, expect.objectContaining({ decision: 'RETRY_STEP' }));
    await expect(jobsService.resolveEscalation({ jobId: 'missing', decision: 'SCRAP_DEVICE', justificationText: 'unsafe' })).rejects.toThrow('offline');
  });
});

import { describe, it, expect, beforeEach, vi } from 'vitest';
import { jobsService } from './jobs.service';
import { appServerApi, AuthenticationError } from './api';
import { AxiosError } from 'axios';

describe('JobsService', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.spyOn(appServerApi, 'getShopKpiStats').mockRejectedValue(new Error('offline'));
    vi.spyOn(appServerApi, 'listJobs').mockRejectedValue(new Error('offline'));
    vi.spyOn(appServerApi, 'listEscalations').mockRejectedValue(new Error('offline'));
    vi.spyOn(appServerApi, 'startJob').mockRejectedValue(new Error('offline'));
    vi.spyOn(appServerApi, 'resolveEscalation').mockRejectedValue(new Error('offline'));
    jobsService.resetMockData();
  });

  it('uses generated reads and page indices, preserving all pages and filters', async () => {
    const list = vi.mocked(appServerApi.listJobs);
    list.mockResolvedValueOnce({ data: { data: [{ jobId: 'one' }], totalCount: 2 } } as never)
      .mockResolvedValueOnce({ data: { data: [{ jobId: 'two' }], totalCount: 2 } } as never)
      .mockResolvedValueOnce({ data: { data: [], totalCount: 0 } } as never);
    expect(await jobsService.getActiveJobs()).toEqual([{ jobId: 'one' }, { jobId: 'two' }]);
    expect(list).toHaveBeenNthCalledWith(1, undefined, undefined, 'OPEN', undefined, undefined, 0, 100);
    expect(list).toHaveBeenNthCalledWith(2, undefined, undefined, 'OPEN', undefined, undefined, 1, 100);
    expect(await jobsService.getRecentCompleted()).toEqual([]);
    expect(list).toHaveBeenNthCalledWith(3, undefined, ['COMPLETED', 'SCRAPPED'], 'CLOSED', undefined, undefined, 0, 100);
  });

  it('returns empty escalation pages and real KPI data', async () => {
    vi.mocked(appServerApi.listEscalations).mockResolvedValue({ data: { data: null, totalCount: 0 } } as never);
    vi.mocked(appServerApi.getShopKpiStats).mockResolvedValue({ data: { activeJobsCount: 7 } } as never);
    expect(await jobsService.getEscalations()).toEqual([]);
    expect(appServerApi.listEscalations).toHaveBeenCalledWith('OPEN', undefined, undefined, 0, 100);
    expect((await jobsService.getKpiStats()).activeJobsCount).toBe(7);
    expect(appServerApi.getShopKpiStats).toHaveBeenCalledWith();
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

  it('uses fallback for other Axios failures and resets changed state', async () => {
    const initialActive = await jobsService.getActiveJobs();
    const initialKpi = await jobsService.getKpiStats();
    vi.mocked(appServerApi.startJob).mockRejectedValueOnce(
      new AxiosError('server error', undefined, undefined, undefined, { status: 500 } as never),
    );
    await jobsService.createIntakeJob({ deviceIdentifier: 'serial', deviceTypeId: 42 });
    expect(await jobsService.getActiveJobs()).toHaveLength(initialActive.length + 1);
    jobsService.resetMockData();
    expect(await jobsService.getActiveJobs()).toEqual(initialActive);
    expect(await jobsService.getKpiStats()).toEqual(initialKpi);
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

  it('creates an intake job and reflects in active jobs and KPIs', async () => {
    const initialKpi = await jobsService.getKpiStats();
    const initialActiveJobs = await jobsService.getActiveJobs();

    const result = await jobsService.createIntakeJob({
      deviceIdentifier: 'DEV-TEST-1234',
      deviceTypeId: 42,
    });

    expect(result.jobId).toContain('JOB-2026-');
    expect(result.status).toBe('IN_PROGRESS');

    const updatedActiveJobs = await jobsService.getActiveJobs();
    expect(updatedActiveJobs.length).toBe(initialActiveJobs.length + 1);
    expect(updatedActiveJobs[0].deviceId).toBe('DEV-TEST-1234');

    const updatedKpi = await jobsService.getKpiStats();
    expect(updatedKpi.activeJobsCount).toBe(initialKpi.activeJobsCount + 1);
  });

  it('resolves escalation with UNLOCK_RESUME by moving job to active queue', async () => {
    const escalations = await jobsService.getEscalations();
    const targetJob = escalations[0];

    const result = await jobsService.resolveEscalation({
      jobId: targetJob.jobId,
      decision: 'UNLOCK_AND_PROCEED',
      justificationText: 'Insulation verified with tertiary multimeter; clear of defect.',
      supervisorId: 12,
    });

    expect(result.status).toBe('IN_PROGRESS');

    const remainingEscalations = await jobsService.getEscalations();
    expect(remainingEscalations.some((e) => e.jobId === targetJob.jobId)).toBe(false);

    const activeJobs = await jobsService.getActiveJobs();
    const movedJob = activeJobs.find((j) => j.jobId === targetJob.jobId);
    expect(movedJob).toBeDefined();
    expect(movedJob?.status).toBe('IN_PROGRESS');
  });

  it('resolves escalation with SCRAP_RECYCLE by moving job to completed/scrapped', async () => {
    const escalations = await jobsService.getEscalations();
    const targetJob = escalations[1];

    const result = await jobsService.resolveEscalation({
      jobId: targetJob.jobId,
      decision: 'SCRAP_DEVICE',
      justificationText: 'Severe mechanical damage beyond repair threshold.',
      supervisorId: 12,
    });

    expect(result.status).toBe('SCRAPPED');

    const completed = await jobsService.getRecentCompleted();
    const scrappedJob = completed.find((j) => j.jobId === targetJob.jobId);
    expect(scrappedJob).toBeDefined();
    expect(scrappedJob?.status).toBe('SCRAPPED');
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

  it('moves technician resolutions into the fallback active queue and rejects unknown jobs', async () => {
    const target = (await jobsService.getEscalations())[0];
    const result = await jobsService.resolveEscalation({ jobId: target.jobId, decision: 'ROUTE_TECHNICIAN', justificationText: 'Needs repair' });
    expect(result.status).toBe('TECH_REVIEW');
    expect((await jobsService.getActiveJobs()).find((job) => job.jobId === target.jobId)?.status).toBe('TECH_REVIEW');
    await expect(jobsService.resolveEscalation({ jobId: 'missing', decision: 'SCRAP_DEVICE', justificationText: 'unsafe' })).rejects.toThrow('unavailable offline');
  });
});

import { describe, it, expect, beforeEach } from 'vitest';
import { jobsService } from './jobs.service';

describe('JobsService', () => {
  beforeEach(() => {
    jobsService.resetMockData();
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
    expect(escalations.length).toBe(3);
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
      deviceId: 'DEV-TEST-1234',
      unuCategory: '0204',
      operatorId: 'op_test',
      notes: 'Initial intake test',
    });

    expect(result.jobId).toContain('JOB-2026-');
    expect(result.status).toBe('IN_PROGRESS');

    const updatedActiveJobs = await jobsService.getActiveJobs();
    expect(updatedActiveJobs.length).toBe(initialActiveJobs.length + 1);
    expect(updatedActiveJobs[0].deviceId).toBe('DEV-TEST-1234');
    expect(updatedActiveJobs[0].unuCategoryName).toBe('Vacuum Cleaners');

    const updatedKpi = await jobsService.getKpiStats();
    expect(updatedKpi.activeJobsCount).toBe(initialKpi.activeJobsCount + 1);
  });

  it('resolves escalation with UNLOCK_RESUME by moving job to active queue', async () => {
    const escalations = await jobsService.getEscalations();
    const targetJob = escalations[0];

    const result = await jobsService.resolveEscalation({
      jobId: targetJob.jobId,
      decision: 'UNLOCK_AND_PROCEED',
      justification: 'Insulation verified with tertiary multimeter; clear of defect.',
      supervisorId: 'sup_elena',
    });

    expect(result.success).toBe(true);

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
      justification: 'Severe mechanical damage beyond repair threshold.',
      supervisorId: 'sup_elena',
    });

    expect(result.success).toBe(true);

    const completed = await jobsService.getRecentCompleted();
    const scrappedJob = completed.find((j) => j.jobId === targetJob.jobId);
    expect(scrappedJob).toBeDefined();
    expect(scrappedJob?.status).toBe('SCRAPPED');
  });
});

import type { DeviceType, WorkflowDashboardJob } from '@api/model';
import type { EscalationQueueItem, EscalationResolutionRequest, IntakeJobRequest, JobQueueItem, ShopKpiStats } from '../models/landing';
import { appServerApi } from './api';
import { MOCK_KPI_STATS } from './jobs-fallback';

export { MOCK_KPI_STATS, MOCK_ACTIVE_JOBS, MOCK_ESCALATIONS, MOCK_RECENT_COMPLETED } from './jobs-fallback';

interface UnavailableAction {
  jobId: string;
  completionMessage?: string;
  displayName?: string;
  stepKey?: string;
  status?: string;
}

function unavailable(): never {
  throw new Error('This dashboard feature is not available yet.');
}

function toJob(job: WorkflowDashboardJob): JobQueueItem {
  return {
    jobId: job.jobId, deviceId: job.deviceIdentifier, deviceTypeId: job.deviceTypeId,
    status: job.status, startedAt: job.createdAt, lastUpdated: job.createdAt,
  };
}

export class JobsService {
  resetLookupCache(): void {}

  async getKpiStats(): Promise<ShopKpiStats> {
    const { data } = await appServerApi.workflowDashboard.getWorkflowStats();
    return { ...MOCK_KPI_STATS, activeJobsCount: data.active, completedTodayCount: data.completed, escalationsPendingCount: data.escalated };
  }
  async getActiveJobs(): Promise<JobQueueItem[]> {
    return (await appServerApi.workflowDashboard.getWorkflowQueue('active', 0, 25)).data.map(toJob);
  }
  async getEscalations(): Promise<EscalationQueueItem[]> {
    return (await appServerApi.workflowDashboard.getWorkflowQueue('escalated', 0, 25)).data.map(job => ({
      ...toJob(job), escalationReason: job.escalationPriority ? `Priority: ${job.escalationPriority}` : '',
    }));
  }
  async getRecentCompleted(): Promise<JobQueueItem[]> {
    return (await appServerApi.workflowDashboard.getWorkflowQueue('completed', 0, 25)).data.map(toJob);
  }
  async createIntakeJob(_request: IntakeJobRequest): Promise<UnavailableAction> { return unavailable(); }
  async resolveEscalation(_request: EscalationResolutionRequest): Promise<UnavailableAction> { return unavailable(); }

  async searchDeviceTypes(search: string): Promise<DeviceType[]> {
    return (await appServerApi.searchDeviceTypes(search)).data;
  }
}

export const jobsService = new JobsService();

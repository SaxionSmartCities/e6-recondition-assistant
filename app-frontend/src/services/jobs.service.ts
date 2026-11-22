import type { UNUCategoryOption, EscalationResolutionRequest, IntakeJobRequest } from '../models/landing';
import { UNU_CATEGORIES_PRESETS } from '../models/landing';
import type { DeviceType, EscalationQueueItem, JobQueueItem, Page, ShopKpiStats, StepAction } from '@api/model';
import axios from 'axios';
import { appServerApi, AuthenticationError } from './api';
import { JobsFallback } from './jobs-fallback';

export { MOCK_KPI_STATS, MOCK_ACTIVE_JOBS, MOCK_ESCALATIONS, MOCK_RECENT_COMPLETED } from './jobs-fallback';

const PAGE_SIZE = 100;

function rethrowAuthenticationError(error: unknown): void {
  if (error instanceof AuthenticationError ||
      (axios.isAxiosError(error) && (error.response?.status === 401 || error.response?.status === 403))) {
    throw error;
  }
}

async function readPages<T>(load: (page: number) => Promise<Page>): Promise<T[]> {
  const items: T[] = [];
  for (let pageIndex = 0; ; pageIndex++) {
    const page = await load(pageIndex);
    const data = (page.data ?? []) as T[];
    items.push(...data);
    if (data.length === 0 || (page.totalCount != null && items.length >= page.totalCount) ||
        (page.totalCount == null && data.length < PAGE_SIZE)) return items;
  }
}

export class JobsService {
  private fallback = new JobsFallback();

  async getKpiStats(): Promise<ShopKpiStats> {
    try {
      return (await appServerApi.getShopKpiStats()).data;
    } catch (error) {
      rethrowAuthenticationError(error);
      return this.fallback.getKpiStats();
    }
  }

  async getActiveJobs(): Promise<JobQueueItem[]> {
    try {
      return await readPages<JobQueueItem>(async (page) =>
        (await appServerApi.listJobs(undefined, undefined, 'OPEN', undefined, undefined, page, PAGE_SIZE)).data);
    } catch (error) {
      rethrowAuthenticationError(error);
      return this.fallback.getActiveJobs();
    }
  }

  async getEscalations(): Promise<EscalationQueueItem[]> {
    try {
      return await readPages<EscalationQueueItem>(async (page) =>
        (await appServerApi.listEscalations('OPEN', undefined, undefined, page, PAGE_SIZE)).data);
    } catch (error) {
      rethrowAuthenticationError(error);
      return this.fallback.getEscalations();
    }
  }

  async getRecentCompleted(): Promise<JobQueueItem[]> {
    try {
      return await readPages<JobQueueItem>(async (page) =>
        (await appServerApi.listJobs(undefined, ['COMPLETED', 'SCRAPPED'], 'CLOSED', undefined, undefined, page, PAGE_SIZE)).data);
    } catch (error) {
      rethrowAuthenticationError(error);
      return this.fallback.getRecentCompleted();
    }
  }

  async getUNUCategories(): Promise<UNUCategoryOption[]> {
    return UNU_CATEGORIES_PRESETS;
  }

  async searchDeviceTypes(search: string): Promise<DeviceType[]> {
    return (await appServerApi.searchDeviceTypes(search)).data;
  }

  async createIntakeJob(request: IntakeJobRequest): Promise<StepAction> {
    try {
      return (await appServerApi.startJob(request)).data;
    } catch (error) {
      rethrowAuthenticationError(error);
      return this.fallback.createIntakeJob(request);
    }
  }

  async resolveEscalation(request: EscalationResolutionRequest): Promise<StepAction> {
    try {
      const { jobId, ...resolution } = request;
      return (await appServerApi.resolveEscalation(jobId, resolution)).data;
    } catch (error) {
      rethrowAuthenticationError(error);
      return this.fallback.resolveEscalation(request);
    }
  }

  resetMockData(): void {
    this.fallback.resetMockData();
  }
}

export const jobsService = new JobsService();

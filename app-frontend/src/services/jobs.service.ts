import type { UNUCategoryOption, EscalationResolutionRequest, IntakeJobRequest } from '../models/landing';
import { UNU_CATEGORIES_PRESETS } from '../models/landing';
import type { DeviceFamily, DeviceType, EscalationQueueItem, JobQueueItem, Page, ShopKpiStats, StepAction, StepSubmission } from '@api/model';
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
  private deviceTypes = new Map<number, Promise<DeviceType>>();
  private deviceFamilies = new Map<number, Promise<DeviceFamily>>();

  resetLookupCache(): void {
    this.deviceTypes = new Map();
    this.deviceFamilies = new Map();
  }

  private lookup<T>(cache: Map<number, Promise<T>>, id: number, load: () => Promise<T>): Promise<T> {
    const existing = cache.get(id);
    if (existing) return existing;
    const request = load().catch((error: unknown) => {
      if (cache.get(id) === request) cache.delete(id);
      throw error;
    });
    cache.set(id, request);
    return request;
  }

  private async enrichQueue<T extends JobQueueItem>(items: T[]): Promise<T[]> {
    const types = this.deviceTypes;
    const families = this.deviceFamilies;
    return Promise.all(items.map(async (item) => {
      const category = item.unuCategory;
      const parsedId = category != null && /^\d+$/.test(category) ? Number(category) : NaN;
      const categoryId = Number.isSafeInteger(parsedId) ? parsedId : undefined;
      const typeRequest = item.deviceTypeId != null && (!item.deviceTypeName || (!item.unuCategoryName && category == null))
        ? this.lookup(types, item.deviceTypeId, async () => (await appServerApi.getDeviceType(item.deviceTypeId!)).data).catch(() => undefined)
        : Promise.resolve(undefined);
      const familyRequest = !item.unuCategoryName && categoryId != null
        ? this.lookup(families, categoryId, async () => (await appServerApi.getDeviceFamily(categoryId)).data).catch(() => undefined)
        : Promise.resolve(undefined);
      const [type, categoryFamily] = await Promise.all([typeRequest, familyRequest]);
      let family = categoryFamily;
      if (!item.unuCategoryName && category == null && type?.deviceFamily) {
        family = type.deviceFamily;
        if (!family.displayName && family.id != null) {
          const id = family.id;
          family = await this.lookup(families, id, async () => (await appServerApi.getDeviceFamily(id)).data)
            .catch(() => undefined);
        }
      }
      const deviceTypeName = item.deviceTypeName || type?.displayName;
      const unuCategoryName = item.unuCategoryName || family?.displayName;
      return { ...item, ...(deviceTypeName ? { deviceTypeName } : {}), ...(unuCategoryName ? { unuCategoryName } : {}) };
    }));
  }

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
      const items = await readPages<JobQueueItem>(async (page) =>
        (await appServerApi.listJobs(undefined, undefined, 'OPEN', undefined, undefined, page, PAGE_SIZE)).data);
      return this.enrichQueue(items);
    } catch (error) {
      rethrowAuthenticationError(error);
      return this.fallback.getActiveJobs();
    }
  }

  async getEscalations(): Promise<EscalationQueueItem[]> {
    try {
      const items = await readPages<EscalationQueueItem>(async (page) =>
        (await appServerApi.listEscalations('OPEN', undefined, undefined, page, PAGE_SIZE)).data);
      return this.enrichQueue(items);
    } catch (error) {
      rethrowAuthenticationError(error);
      return this.fallback.getEscalations();
    }
  }

  async getRecentCompleted(): Promise<JobQueueItem[]> {
    try {
      const items = await readPages<JobQueueItem>(async (page) =>
        (await appServerApi.listJobs(undefined, ['COMPLETED', 'SCRAPPED'], 'CLOSED', undefined, undefined, page, PAGE_SIZE)).data);
      return this.enrichQueue(items);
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

  async getCurrentAction(jobId: string): Promise<StepAction> {
    return (await appServerApi.getCurrentAction(jobId)).data;
  }

  async submitStepAction(jobId: string, key: string, submission: StepSubmission): Promise<StepAction> {
    return (await appServerApi.submitStepAction(jobId, key, submission)).data;
  }

  async createIntakeJob(request: IntakeJobRequest): Promise<Omit<StepAction, 'actionRevision'>> {
    try {
      return (await appServerApi.startJob(request)).data;
    } catch (error) {
      rethrowAuthenticationError(error);
      return this.fallback.createIntakeJob(request);
    }
  }

  async resolveEscalation(request: EscalationResolutionRequest): Promise<Omit<StepAction, 'actionRevision'>> {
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
